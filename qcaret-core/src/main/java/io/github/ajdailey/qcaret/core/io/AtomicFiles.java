package io.github.ajdailey.qcaret.core.io;

import io.github.ajdailey.qcaret.core.util.os.Accounts;
import java.io.BufferedOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.FileSystem;
import java.nio.file.FileSystemException;
import java.nio.file.FileSystemLoopException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryFlag;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Replaces a file in one step: the content goes to a temporary file in the target's directory,
 * owner-only where POSIX permissions exist, which then moves over the target with {@code
 * ATOMIC_MOVE}. A reader sees the old file or the new one, never a partial write. Nothing goes to
 * {@code java.io.tmpdir}. Where POSIX permissions do not exist (Windows) the move, and a {@link
 * #deleteIfExists(Path)}, is tried for up to a quarter of a second: a file open elsewhere without
 * delete sharing, or being replaced by another writer, refuses the move or delete for that moment.
 *
 * <p>{@link #write} resolves a target that is a symbolic link first, dangling or not, as {@link
 * SafeSave} does: the link stays a link, the temporary file goes in the directory of the file it
 * names, and that file is replaced. {@link #writeOwnerOnly} and {@link #writeReplacingLink} replace
 * the link itself, so the content is never written where a link points. A settings file goes
 * through {@link SettingsLinks#resolve} first, then {@link #writeReplacingLink}.
 */
public final class AtomicFiles {
  private static final Set<PosixFilePermission> OWNER_FILE =
      PosixFilePermissions.fromString("rw-------");

  /** Most symbolic links {@link #linkEnd} follows. */
  private static final int MAX_LINKS = 40;

  /** Bytes a {@link ContentWriter}'s file takes before they are forced to disk. */
  static final int FORCE_BYTES = 8 << 20;

  /** Bytes read from a stream at a time. */
  private static final int COPY_BUFFER = 64 * 1024;

  /** Tries of a move or delete on a file system without POSIX permissions. */
  private static final int MOVE_ATTEMPTS = 10;

  /** Milliseconds between tries of a refused move or delete. */
  private static final long MOVE_RETRY_MILLIS = 25;

  /** The step {@link #tryMove} repeats. */
  interface Move {
    /**
     * Moves or deletes the file.
     *
     * @throws IOException when the step fails
     */
    void run() throws IOException;
  }

  private static final Runnable NO_ACTION =
      new Runnable() {
        @Override
        public void run() {}
      };

  private AtomicFiles() {}

  /**
   * Deletes a file if it exists. Where the file system has no POSIX permissions (Windows), a delete
   * that throws a {@code FileSystemException} is tried again, as a move is.
   *
   * @param file the file
   * @return true when this call deleted it
   * @throws IOException the last refusal, or any other failure at once; an interrupt during the
   *     wait ends the tries with the refusal and keeps the interrupt status
   */
  public static boolean deleteIfExists(Path file) throws IOException {
    return deleteIfExists(file, NO_ACTION);
  }

  /**
   * Deletes a file if it exists, as {@link #deleteIfExists(Path)} does.
   *
   * @param file the file
   * @param refused runs after each refused try that is tried again
   * @return true when this call deleted it
   * @throws IOException as {@link #deleteIfExists(Path)}
   */
  static boolean deleteIfExists(final Path file, Runnable refused) throws IOException {
    final boolean[] deleted = new boolean[1];
    boolean posix = file.getFileSystem().supportedFileAttributeViews().contains("posix");
    retry(
        new Move() {
          @Override
          public void run() throws IOException {
            deleted[0] = Files.deleteIfExists(file);
          }
        },
        posix ? 1 : MOVE_ATTEMPTS,
        refused);
    return deleted[0];
  }

  /**
   * Writes a file atomically.
   *
   * @param file the target, in an existing directory
   * @param content the bytes
   * @throws IOException when the temporary file cannot be written or moved; the target is then
   *     unchanged and the temporary file deleted
   */
  public static void write(Path file, byte[] content) throws IOException {
    write(file, content, null, false, true);
  }

  /**
   * Writes a file atomically from a stream, which is read to its end and not closed.
   *
   * @param file the target, in an existing directory
   * @param content the bytes
   * @throws IOException when the stream, the temporary file or the move fails; the target is then
   *     unchanged and the temporary file deleted
   */
  public static void write(Path file, InputStream content) throws IOException {
    write(file, null, content, false, true);
  }

  /**
   * Writes a file atomically as {@link #write(Path, byte[])}, except that a target that is a
   * symbolic link is replaced, not followed.
   *
   * @param file the target, in an existing directory
   * @param content the bytes
   * @throws IOException as {@link #write(Path, byte[])}
   */
  public static void writeReplacingLink(Path file, byte[] content) throws IOException {
    write(file, content, null, false, false);
  }

  /**
   * Writes a file atomically from a stream as {@link #write(Path, InputStream)}, except that a
   * target that is a symbolic link is replaced, not followed.
   *
   * @param file the target, in an existing directory
   * @param content the bytes
   * @throws IOException as {@link #write(Path, InputStream)}
   */
  public static void writeReplacingLink(Path file, InputStream content) throws IOException {
    write(file, null, content, false, false);
  }

  /**
   * Writes a secret atomically: as {@link #write}, and where the file system has ACLs but no POSIX
   * permissions (Windows), the temporary file is created in a new directory beside the target whose
   * ACL is first replaced by one inheritable entry for the current user, so the file has that one
   * entry from creation and no other account can open it. The file's ACL is then set to that entry
   * explicitly, its owner to the user, and the directory is deleted after the move.
   *
   * @param file the target, in an existing directory
   * @param content the bytes
   * @throws IOException when the temporary file cannot be written, restricted or moved; the target
   *     is then unchanged and the temporary file deleted
   */
  public static void writeOwnerOnly(Path file, byte[] content) throws IOException {
    write(file, content, null, true, false);
  }

  /**
   * Writes a secret atomically from a writer and forces it to disk before the move: as {@link
   * #writeOwnerOnly(Path, byte[])}, for content too large to hold as one array. Content over
   * {@value #FORCE_BYTES} bytes is also forced each time it has grown by that many, so the writer
   * goes on only as fast as the disk takes the bytes.
   *
   * @param file the target, in an existing directory
   * @param content writes the bytes
   * @throws IOException when the writer, the temporary file or the move fails; the target is then
   *     unchanged and the temporary file deleted
   */
  public static void writeOwnerOnly(Path file, final ContentWriter content) throws IOException {
    Path dir = parent(file);
    if (!aclOnly(dir)) {
      writeOwnerOnly(dir, file, content);
      return;
    }
    Path staging = privateDirectory(dir);
    try {
      writeOwnerOnly(staging, file, content);
    } finally {
      deleteStaging(staging);
    }
  }

  private static void writeOwnerOnly(Path dir, Path file, ContentWriter content)
      throws IOException {
    Path temp = createTemp(dir);
    boolean moved = false;
    try {
      ownerOnlyAcl(temp, false);
      try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE);
          OutputStream out = new BufferedOutputStream(new ForcedOutput(channel))) {
        content.write(out);
        out.flush();
        channel.force(true);
      }
      replace(temp, file);
      moved = true;
    } finally {
      if (!moved) {
        Files.deleteIfExists(temp);
      }
    }
  }

  /** Writes to a channel and forces it each {@link #FORCE_BYTES}. */
  private static final class ForcedOutput extends FilterOutputStream {
    private final FileChannel channel;
    private int since;

    ForcedOutput(FileChannel channel) {
      super(Channels.newOutputStream(channel));
      this.channel = channel;
    }

    @Override
    public void write(byte[] bytes, int from, int length) throws IOException {
      out.write(bytes, from, length);
      since += length;
      if (since >= FORCE_BYTES) {
        since = 0;
        channel.force(false);
      }
    }
  }

  private static Path parent(Path file) throws IOException {
    Path dir = file.toAbsolutePath().getParent();
    if (dir == null) {
      throw new IOException("No parent folder");
    }
    return dir;
  }

  /** True where the file system has ACLs and no POSIX permissions (Windows). */
  private static boolean aclOnly(Path dir) {
    Set<String> views = dir.getFileSystem().supportedFileAttributeViews();
    return views.contains("acl") && !views.contains("posix");
  }

  /**
   * Creates a directory whose ACL is one entry for the current user, inherited by files and
   * directories created in it. Where POSIX permissions exist, the directory keeps its default mode.
   *
   * @param dir the parent
   * @return the new directory
   * @throws IOException when it cannot be created or restricted; it is then deleted
   */
  static Path privateDirectory(Path dir) throws IOException {
    Path staging = Files.createTempDirectory(dir, ".qcaret-");
    boolean restricted = false;
    try {
      ownerOnlyAcl(staging, true);
      restricted = true;
      return staging;
    } finally {
      if (!restricted) {
        Files.deleteIfExists(staging);
      }
    }
  }

  /** Deletes a staging directory; a leftover holds no file, since its file was moved or deleted. */
  static void deleteStaging(Path staging) {
    try {
      Files.deleteIfExists(staging);
    } catch (IOException e) {
      // Nothing to recover: the directory is empty.
    }
  }

  private static Path createTemp(Path dir) throws IOException {
    if (dir.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      return Files.createTempFile(
          dir, ".qcaret-", ".tmp", PosixFilePermissions.asFileAttribute(OWNER_FILE));
    }
    return Files.createTempFile(dir, ".qcaret-", ".tmp");
  }

  /**
   * Returns where a path's symbolic links end, the absolute path when it is not a link.
   *
   * @param target the path
   * @return the path the last link names
   * @throws IOException when a link cannot be read; {@link FileSystemLoopException} past {@value
   *     #MAX_LINKS} links
   */
  static Path linkEnd(Path target) throws IOException {
    Path end = target.toAbsolutePath();
    for (int links = 0; Files.isSymbolicLink(end); links++) {
      if (links == MAX_LINKS) {
        throw new FileSystemLoopException(target.toString());
      }
      end = end.resolveSibling(Files.readSymbolicLink(end));
    }
    return end;
  }

  private static void write(
      Path target, byte[] content, InputStream source, boolean restrict, boolean follow)
      throws IOException {
    Path file = follow ? linkEnd(target) : target;
    Path dir = parent(file);
    if (!restrict || !aclOnly(dir)) {
      write(dir, file, content, source, restrict);
      return;
    }
    Path staging = privateDirectory(dir);
    try {
      write(staging, file, content, source, true);
    } finally {
      deleteStaging(staging);
    }
  }

  /**
   * Writes the content to a temporary file in {@code dir}, then moves it over {@code file}.
   *
   * @param restrict true to replace the temporary file's ACL with one entry for the current user
   */
  private static void write(
      Path dir, Path file, byte[] content, InputStream source, boolean restrict)
      throws IOException {
    Path temp = createTemp(dir);
    boolean moved = false;
    try {
      if (restrict) {
        ownerOnlyAcl(temp, false);
      }
      try (OutputStream out = Files.newOutputStream(temp)) {
        if (source == null) {
          out.write(content);
        } else {
          byte[] buffer = new byte[COPY_BUFFER];
          int read;
          while ((read = source.read(buffer)) >= 0) {
            out.write(buffer, 0, read);
          }
        }
      }
      replace(temp, file);
      moved = true;
    } finally {
      if (!moved) {
        Files.deleteIfExists(temp);
      }
    }
  }

  private static void replace(final Path temp, final Path file) throws IOException {
    boolean posix = temp.getFileSystem().supportedFileAttributeViews().contains("posix");
    tryMove(
        new Move() {
          @Override
          public void run() throws IOException {
            Files.move(
                temp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
          }
        },
        posix ? 1 : MOVE_ATTEMPTS);
  }

  /**
   * Runs a move, again after a file system refusal until the attempts are used.
   *
   * @param move the move
   * @param attempts the most tries
   * @throws IOException the last refusal, or any other failure at once
   */
  static void tryMove(Move move, int attempts) throws IOException {
    retry(move, attempts, NO_ACTION);
  }

  /** Runs {@link #tryMove}'s loop, calling {@code refused} before each wait. */
  private static void retry(Move move, int attempts, Runnable refused) throws IOException {
    int attempt = 1;
    while (true) {
      try {
        move.run();
        return;
      } catch (FileSystemException e) {
        if (attempt >= attempts) {
          throw e;
        }
        attempt++;
        refused.run();
        try {
          Thread.sleep(MOVE_RETRY_MILLIS);
        } catch (InterruptedException interrupted) {
          Thread.currentThread().interrupt();
          throw e;
        }
      }
    }
  }

  /**
   * Leaves one ACL entry, full access for the user, where POSIX permissions do not exist. A file
   * also gets the user as its owner, which an elevated process does not give it.
   *
   * @param path a file, or a directory whose entry {@code inherit} passes to new children
   */
  private static void ownerOnlyAcl(Path path, boolean inherit) throws IOException {
    if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      return;
    }
    AclFileAttributeView view = Files.getFileAttributeView(path, AclFileAttributeView.class);
    if (view == null) {
      return;
    }
    UserPrincipal user = currentUser(path.getFileSystem(), view);
    AclEntry.Builder entry =
        AclEntry.newBuilder()
            .setType(AclEntryType.ALLOW)
            .setPrincipal(user)
            .setPermissions(EnumSet.allOf(AclEntryPermission.class));
    if (inherit) {
      entry.setFlags(AclEntryFlag.FILE_INHERIT, AclEntryFlag.DIRECTORY_INHERIT);
    }
    view.setAcl(List.of(entry.build()));
    if (!inherit && !user.equals(view.getOwner())) {
      view.setOwner(user);
    }
  }

  /**
   * Returns the user running this process. A new file's owner is not that user in an elevated
   * process, where Windows makes {@code BUILTIN\Administrators} the owner.
   *
   * @return the user; the file's owner when no name resolves ({@link Accounts#user})
   */
  private static UserPrincipal currentUser(FileSystem system, AclFileAttributeView view)
      throws IOException {
    try {
      return Accounts.user(system, System.getProperty("user.name"));
    } catch (IOException e) {
      return view.getOwner();
    }
  }
}
