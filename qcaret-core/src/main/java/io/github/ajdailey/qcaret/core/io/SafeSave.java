package io.github.ajdailey.qcaret.core.io;

import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.AccessDeniedException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.DosFileAttributeView;
import java.nio.file.attribute.DosFileAttributes;
import java.nio.file.attribute.GroupPrincipal;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;

/**
 * Saves a user file without leaving it partly written. The content goes to a temporary file {@code
 * .<name>.<random>.qcaret-tmp} in the target's directory, forced to disk, then moved over the
 * target with {@code ATOMIC_MOVE}. Replacing a file, the temporary file is owner-only while it is
 * written, takes the target's group first and its POSIX permissions or DOS attributes before the
 * move; a new file takes the default mode. Where ACLs replace POSIX permissions (Windows), a target
 * whose ACL differs from the one a new file in its directory gets is replaced by a temporary file
 * created in a private directory beside it ({@link AtomicFiles#privateDirectory}) and given the
 * target's ACL before the content is written. A symbolic link is resolved first, dangling or not,
 * so the link stays a link.
 *
 * <p>The target is written in place (truncate, write, force) instead when it has more than one hard
 * link, its owner is not the user the temporary file is created as, that user cannot give the
 * temporary file its group, its directory is not writable, the target's ACL cannot be read or given
 * to the temporary file, or the move still fails after {@value #MOVE_ATTEMPTS} attempts (Windows
 * sharing violations). An in-place write that fails partway leaves the target partly written, and a
 * cancel does not stop one that has begun.
 *
 * <p>A save with a baseline reads the target's stamp again just before the move, so a change
 * another program made during the write fails the save too.
 *
 * <p>A save with a baseline whose target does not exist never replaces a file created there during
 * the write: the temporary file takes the name with a hard link on POSIX and with a move that
 * refuses an existing name on Windows. On a POSIX file system without hard links the move checks
 * the name just before the rename, and a file created between the two is replaced.
 */
public final class SafeSave {
  /** Move attempts before the in-place fallback. */
  static final int MOVE_ATTEMPTS = 5;

  private static final long MOVE_RETRY_MILLIS = 100;
  private static final Set<PosixFilePermission> OWNER_ONLY =
      Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
  private static final SecureRandom RANDOM = new SecureRandom();

  private SafeSave() {}

  /**
   * Saves a file.
   *
   * @param target the file as the user named it; its parent directory must exist
   * @param baseline the stamp from the load or the last save, or {@link FileStamp#ABSENT} when no
   *     file was there; a target that exists with another stamp fails the save. Null replaces any
   *     target, for a caller whose user chose that
   * @param content writes the bytes, BOM included; may run twice, and need not check {@code token}
   * @param token checked before the target is touched and on each write to the temporary file; a
   *     cancel then leaves the target unchanged, and a cancel during an in-place write has no
   *     effect
   * @return the saved file's stamp, the next save's baseline
   * @throws ExternalModificationException when the target changed or appeared since {@code
   *     baseline}; the target is unchanged
   * @throws CancellationException when canceled before the target is replaced
   * @throws AccessDeniedException when the target exists and is not writable; nothing is written
   * @throws IOException when the target is the file named to {@link SafePaths#holdLock}, or the
   *     write fails; an atomic save leaves the target unchanged
   */
  @WorkerThread
  public static FileStamp save(
      Path target, FileStamp baseline, ContentWriter content, CancellationToken token)
      throws IOException {
    FileStamp current = FileStamp.read(target);
    if (baseline != null && current != null && !baseline.equals(current)) {
      throw new ExternalModificationException(String.valueOf(target.getFileName()), current);
    }
    Path real = current != null ? target.toRealPath() : AtomicFiles.linkEnd(target);
    if (current != null) {
      SafePaths.checkNotHeld(real);
      if (!Files.isWritable(real)) {
        throw new AccessDeniedException(null, null, "The file is not writable");
      }
    }
    Path dir = real.getParent();
    if (dir == null) {
      throw new IOException("No parent folder");
    }
    token.check();
    if (current != null && (hardLinked(real) || !Files.isWritable(dir))) {
      return inPlace(real, content, token);
    }
    Path temp = tempIn(dir, real);
    createTemp(temp, current != null);
    Path staging = null;
    boolean moved = false;
    try {
      if (current != null && !(sameOwner(real, temp) && sameGroup(real, temp))) {
        Files.delete(temp);
        return inPlace(real, content, token);
      }
      List<AclEntry> acl;
      try {
        acl = current == null ? null : differingAcl(real, temp);
      } catch (IOException e) {
        Files.delete(temp);
        return inPlace(real, content, token);
      }
      if (acl != null) {
        Files.delete(temp);
        try {
          staging = AtomicFiles.privateDirectory(dir);
          temp = tempIn(staging, real);
          Files.createFile(temp);
          Files.getFileAttributeView(temp, AclFileAttributeView.class).setAcl(acl);
        } catch (IOException e) {
          return inPlace(real, content, token);
        }
      }
      write(temp, content, token, true, StandardOpenOption.WRITE);
      if (current != null) {
        copyAttributes(real, temp);
      }
      token.check();
      if (current == null && baseline != null) {
        moveToNew(temp, real);
        moved = true;
        return FileStamp.read(real);
      }
      if (baseline != null) {
        FileStamp now = FileStamp.read(real);
        if (now != null && !now.equals(baseline)) {
          throw new ExternalModificationException(String.valueOf(target.getFileName()), now);
        }
      }
      moved = move(temp, real);
      if (!moved) {
        return inPlace(real, content, token);
      }
      return FileStamp.read(real);
    } finally {
      if (!moved) {
        Files.deleteIfExists(temp);
      }
      if (staging != null) {
        AtomicFiles.deleteStaging(staging);
      }
    }
  }

  private static Path tempIn(Path dir, Path real) {
    return dir.resolve("." + real.getFileName() + "." + randomHex() + ".qcaret-tmp");
  }

  /**
   * Compares the target's ACL with the one the temporary file took from the directory, where ACLs
   * replace POSIX permissions.
   *
   * @return the target's ACL when the two differ, else null
   * @throws IOException when an ACL cannot be read
   */
  private static List<AclEntry> differingAcl(Path real, Path temp) throws IOException {
    if (temp.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      return null;
    }
    AclFileAttributeView view = Files.getFileAttributeView(real, AclFileAttributeView.class);
    if (view == null) {
      return null;
    }
    List<AclEntry> acl = view.getAcl();
    if (acl.equals(Files.getFileAttributeView(temp, AclFileAttributeView.class).getAcl())) {
      return null;
    }
    return acl;
  }

  private static void createTemp(Path temp, boolean replacing) throws IOException {
    if (replacing && temp.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      Files.createFile(temp, PosixFilePermissions.asFileAttribute(OWNER_ONLY));
    } else {
      Files.createFile(temp);
    }
  }

  /** The truncate is the last point a cancel can stop: past it the old content is gone. */
  private static FileStamp inPlace(Path real, ContentWriter content, CancellationToken token)
      throws IOException {
    token.check();
    write(
        real,
        content,
        token,
        false,
        StandardOpenOption.WRITE,
        StandardOpenOption.TRUNCATE_EXISTING);
    return FileStamp.read(real);
  }

  /** Writes and forces a file; each write counts a step and, when cancelable, checks the token. */
  private static void write(
      Path file,
      ContentWriter content,
      CancellationToken token,
      boolean cancelable,
      StandardOpenOption... options)
      throws IOException {
    try (FileChannel channel = FileChannel.open(file, options)) {
      OutputStream out = Channels.newOutputStream(channel);
      content.write(new CountedOutput(out, token, cancelable));
      out.flush();
      channel.force(true);
    }
  }

  /**
   * Moves the temporary file over the target, retrying an access or sharing failure.
   *
   * @return false when every attempt failed with an access or sharing error
   */
  private static boolean move(Path temp, Path real) throws IOException {
    for (int attempt = 1; ; attempt++) {
      try {
        Files.move(temp, real, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        return true;
      } catch (AtomicMoveNotSupportedException e) {
        return false;
      } catch (AccessDeniedException e) {
        if (attempt == MOVE_ATTEMPTS) {
          return false;
        }
      } catch (FileSystemException e) {
        if (attempt == MOVE_ATTEMPTS) {
          return false;
        }
      }
      awaitRetry();
    }
  }

  private static void awaitRetry() {
    try {
      Thread.sleep(MOVE_RETRY_MILLIS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new CancellationException("Interrupted while saving");
    }
  }

  /**
   * Gives the temporary file a name no file has, retrying an access or sharing failure. There is no
   * in-place fallback: it would overwrite a file that appeared.
   *
   * @throws ExternalModificationException when a file has the name by now
   */
  private static void moveToNew(Path temp, Path real) throws IOException {
    for (int attempt = 1; ; attempt++) {
      try {
        takeName(temp, real);
        return;
      } catch (FileAlreadyExistsException e) {
        FileStamp appeared = FileStamp.read(real);
        if (appeared != null) {
          throw new ExternalModificationException(String.valueOf(real.getFileName()), appeared);
        }
        // Gone again, or a dangling link.
        if (attempt == MOVE_ATTEMPTS) {
          throw e;
        }
      } catch (FileSystemException e) {
        if (attempt == MOVE_ATTEMPTS) {
          throw e;
        }
      }
      awaitRetry();
    }
  }

  /** Moves without replacing. A POSIX rename replaces, so there a hard link takes the name. */
  private static void takeName(Path temp, Path real) throws IOException {
    if (temp.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      boolean linked = false;
      try {
        Files.createLink(real, temp);
        linked = true;
      } catch (FileAlreadyExistsException e) {
        throw e;
      } catch (IOException | UnsupportedOperationException e) {
        // No hard links here (exFAT, some network shares): the checked move below.
      }
      if (linked) {
        try {
          Files.delete(temp);
        } catch (IOException e) {
          // Saved; only the temporary name is left behind.
        }
        return;
      }
    }
    Files.move(temp, real);
  }

  private static boolean hardLinked(Path real) throws IOException {
    if (!real.getFileSystem().supportedFileAttributeViews().contains("unix")) {
      return false;
    }
    Object links = Files.getAttribute(real, "unix:nlink");
    return links instanceof Integer count && count > 1;
  }

  private static boolean sameOwner(Path real, Path temp) throws IOException {
    if (!real.getFileSystem().supportedFileAttributeViews().contains("owner")) {
      return true;
    }
    UserPrincipal owner = Files.getOwner(real);
    return owner.equals(Files.getOwner(temp));
  }

  /** Gives the temporary file the target's group; false when the user cannot. True on Windows. */
  private static boolean sameGroup(Path real, Path temp) throws IOException {
    PosixFileAttributeView view = Files.getFileAttributeView(temp, PosixFileAttributeView.class);
    if (view == null) {
      return true;
    }
    GroupPrincipal group = Files.readAttributes(real, PosixFileAttributes.class).group();
    if (group.equals(view.readAttributes().group())) {
      return true;
    }
    try {
      view.setGroup(group);
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  private static void copyAttributes(Path real, Path temp) throws IOException {
    PosixFileAttributeView posix =
        Files.getFileAttributeView(real, PosixFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
    if (posix != null) {
      Files.setPosixFilePermissions(temp, posix.readAttributes().permissions());
      return;
    }
    DosFileAttributeView dos = Files.getFileAttributeView(temp, DosFileAttributeView.class);
    if (dos != null) {
      DosFileAttributes from = Files.readAttributes(real, DosFileAttributes.class);
      dos.setHidden(from.isHidden());
      dos.setSystem(from.isSystem());
      dos.setArchive(true);
    }
  }

  private static String randomHex() {
    byte[] bytes = new byte[6];
    RANDOM.nextBytes(bytes);
    return HexFormat.of().formatHex(bytes);
  }

  /** Counts the writes and stops a cancelable one on a cancel. */
  private static final class CountedOutput extends OutputStream {
    private final OutputStream out;
    private final CancellationToken token;
    private final boolean cancelable;

    CountedOutput(OutputStream out, CancellationToken token, boolean cancelable) {
      this.out = out;
      this.token = token;
      this.cancelable = cancelable;
    }

    private void step() {
      if (cancelable) {
        token.check();
      }
      token.step();
    }

    @Override
    public void write(int b) throws IOException {
      step();
      out.write(b);
    }

    @Override
    public void write(byte[] bytes, int offset, int length) throws IOException {
      step();
      out.write(bytes, offset, length);
    }
  }
}
