package io.github.ajdailey.qcaret.core.io;

import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import io.github.ajdailey.qcaret.core.util.os.FolderTrust;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import io.github.ajdailey.qcaret.core.util.os.ReparsePoints;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.regex.Pattern;

/**
 * Validation for every path that comes from outside the process. An editor opens whatever file its
 * user names, so a user file path is canonicalized and its file type checked rather than contained;
 * files QCaret owns are contained in their directory.
 */
public final class SafePaths {
  private static final Pattern CHILD_NAME = Pattern.compile("[A-Za-z0-9._-]+");
  private static final Set<PosixFilePermission> OWNER_DIR =
      PosixFilePermissions.fromString("rwx------");

  private static final List<HeldLock> HELD = new CopyOnWriteArrayList<HeldLock>();

  /** Real paths {@link #settingsDirectory} accepts, with every folder under them, unchecked. */
  private static final Set<Path> ACCEPTED = new CopyOnWriteArraySet<Path>();

  /** Paths whose parent folders and links passed {@link FolderTrust#ancestorRefusal}. */
  private static final Set<Path> PARENTS_TRUSTED = new CopyOnWriteArraySet<Path>();

  private SafePaths() {}

  /** A lock file this process holds. */
  private record HeldLock(Path file, Path real, Object fileKey, String refusal) {}

  /**
   * Names a lock file this process holds. {@link #userFile(Path)} and {@link SafeSave#save} then
   * reject it under any name, hard links included: a save replaces the file, the lock stays on the
   * old one, and the next process to try the lock takes the new one.
   *
   * @param file the lock file
   * @param refusal the message of the rejection, shown to the user
   * @throws IOException when the file cannot be read
   */
  public static void holdLock(Path file, String refusal) throws IOException {
    Object key = Files.readAttributes(file, BasicFileAttributes.class).fileKey();
    HELD.add(new HeldLock(file.toAbsolutePath().normalize(), file.toRealPath(), key, refusal));
  }

  /**
   * Forgets a file named to {@link #holdLock}; call before the lock closes.
   *
   * @param file the path given to {@link #holdLock}
   */
  public static void releaseLock(Path file) {
    Path named = file.toAbsolutePath().normalize();
    for (HeldLock held : HELD) {
      if (held.file().equals(named)) {
        HELD.remove(held);
      }
    }
  }

  /**
   * Rejects a file named to {@link #holdLock}.
   *
   * @param real the real path of an existing file
   * @throws IOException with the refusal when it is such a file, or when it cannot be read
   */
  static void checkNotHeld(Path real) throws IOException {
    for (HeldLock held : HELD) {
      Object key = held.fileKey();
      if (real.equals(held.real())
          || (key != null
              && key.equals(Files.readAttributes(real, BasicFileAttributes.class).fileKey()))) {
        throw new IOException(held.refusal());
      }
    }
  }

  /**
   * Validates a user file path from the command line, a handoff, the recent list or a session. The
   * path is made absolute and normalized; an existing path resolves to its real path and must be a
   * regular file (a FIFO blocks the reader and a device never ends) and not a file named to {@link
   * #holdLock}; a missing path needs an existing parent directory, where a save creates the file.
   *
   * @param path the path as given; a relative path resolves against the working directory
   * @return the real path of an existing file, or the absolute path of a missing one under its
   *     parent's real path
   * @throws IOException naming the reason when the path is rejected
   */
  public static Path userFile(Path path) throws IOException {
    checkForm(path.toString());
    Path absolute = path.toAbsolutePath().normalize();
    if (Files.exists(absolute)) {
      Path real = absolute.toRealPath();
      if (!OsTraits.current().regularOpen().isRegular(real)) {
        throw new IOException(real + " is not a regular file");
      }
      checkNotHeld(real);
      return real;
    }
    Path parent = absolute.getParent();
    Path name = absolute.getFileName();
    if (parent == null || name == null || !Files.isDirectory(parent)) {
      throw new IOException(absolute + " does not exist and has no parent folder");
    }
    return parent.toRealPath().resolve(name);
  }

  /**
   * Validates a user file path given as text.
   *
   * @param path the path as given
   * @return as {@link #userFile(Path)}
   * @throws IOException when the text is not a path or the path is rejected
   */
  public static Path userFile(String path) throws IOException {
    checkForm(path);
    try {
      return userFile(Path.of(path));
    } catch (InvalidPathException e) {
      throw new PathFormException(
          PathFormException.Reason.INVALID, "Not a valid path: " + e.getReason(), e);
    }
  }

  /**
   * Validates a settings directory: made absolute and normalized, created with owner-only
   * permissions where the file system supports POSIX permissions, then resolved to its real path,
   * which must be a folder no other account can change ({@link FolderTrust#refusal}), under parent
   * folders and links no other account can rename or replace ({@link FolderTrust#ancestorRefusal},
   * on the path as given and on the real path), unless named to {@link #acceptUntrusted}. A path
   * whose parents passed is not walked again.
   *
   * @param path the directory as given
   * @return the real path of the directory
   * @throws ParentFolderException when only a parent folder or link is refused
   * @throws IOException when it cannot be created, is not a directory, or another account owns it
   *     or can write it; the message names the reason
   */
  public static Path settingsDirectory(Path path) throws IOException {
    return settingsDirectory(path, OsTraits.current().folderTrust());
  }

  /**
   * Validates a settings directory as {@link #settingsDirectory(Path)}, with a given check.
   *
   * @param path the directory as given
   * @param trust the folder check
   * @return the real path of the directory
   * @throws IOException as {@link #settingsDirectory(Path)}
   */
  static Path settingsDirectory(Path path, FolderTrust trust) throws IOException {
    checkForm(path.toString());
    Path absolute = path.toAbsolutePath().normalize();
    if (Files.exists(absolute) && !Files.isDirectory(absolute)) {
      throw new IOException(absolute.toRealPath() + " is not a folder");
    }
    if (absolute.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      Files.createDirectories(absolute, PosixFilePermissions.asFileAttribute(OWNER_DIR));
    } else {
      Files.createDirectories(absolute);
    }
    Path real = absolute.toRealPath();
    if (!Files.isDirectory(real)) {
      throw new IOException(real + " is not a folder");
    }
    if (accepted(real)) {
      return real;
    }
    String refusal = trust.refusal(real);
    if (refusal != null) {
      throw new IOException(refusal);
    }
    refusal = parentRefusal(absolute, trust);
    if (refusal == null && !real.equals(absolute)) {
      refusal = parentRefusal(real, trust);
    }
    if (refusal != null) {
      throw new ParentFolderException(refusal);
    }
    return real;
  }

  /**
   * Reports whether a name below a folder is a symbolic link or, on Windows, a junction. QCaret
   * deletes nothing by itself behind one: whoever can write the settings folder can put it there.
   *
   * @param base the folder, which can be reached through links itself
   * @param path a path below it
   * @return true when a name of {@code path} after {@code base} leads elsewhere
   * @throws IOException when a name does not exist or cannot be read
   */
  public static boolean passesLink(Path base, Path path) throws IOException {
    Path from = base.toAbsolutePath().normalize();
    Path at = from.toRealPath();
    for (Path name : from.relativize(path.toAbsolutePath().normalize())) {
      Path entry = at.resolve(name);
      at = entry.toRealPath();
      if (ReparsePoints.leadsAway(entry)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Checks the parent folders and links of a settings directory that need not exist yet, as {@link
   * #settingsDirectory} does.
   *
   * @param folder the directory as given
   * @return null when they pass or the directory is under one named to {@link #acceptUntrusted},
   *     else the reason
   * @throws IOException when the path text is rejected
   */
  public static String parentRefusal(Path folder) throws IOException {
    checkForm(folder.toString());
    Path absolute = folder.toAbsolutePath().normalize();
    if (accepted(namedPath(absolute))) {
      return null;
    }
    return parentRefusal(absolute, OsTraits.current().folderTrust());
  }

  private static String parentRefusal(Path path, FolderTrust trust) {
    if (PARENTS_TRUSTED.contains(path)) {
      return null;
    }
    String refusal = trust.ancestorRefusal(path);
    if (refusal == null) {
      PARENTS_TRUSTED.add(path);
    }
    return refusal;
  }

  /**
   * Returns a path with its existing part resolved to a real path and its missing names appended.
   */
  private static Path namedPath(Path absolute) throws IOException {
    Path existing = absolute;
    while (existing != null && !Files.exists(existing)) {
      existing = existing.getParent();
    }
    if (existing == null) {
      throw new IOException("No part of " + absolute + " exists");
    }
    return existing.toRealPath().resolve(existing.relativize(absolute));
  }

  /**
   * Makes {@link #settingsDirectory} skip the folder and parent checks for a folder and every
   * folder under it: a refused portable or {@code --settings} folder, or a folder with a refused
   * parent, runs with a WARN, and the subfolders it creates inherit the folder's access on Windows.
   * {@link SettingsLinks} still checks each folder a link passes through. A missing folder is named
   * by the real path of its nearest existing parent and the names below it.
   *
   * @param folder the folder
   * @throws IOException when no part of it exists
   */
  public static void acceptUntrusted(Path folder) throws IOException {
    ACCEPTED.add(namedPath(folder.toAbsolutePath().normalize()));
  }

  private static boolean accepted(Path real) {
    for (Path folder : ACCEPTED) {
      if (real.startsWith(folder)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Resolves a fixed file name inside a directory QCaret owns.
   *
   * @param base the directory
   * @param name a name matching {@code [A-Za-z0-9._-]+}
   * @return the file, which lies inside base
   * @throws IOException when the name is not a plain name or resolves outside base
   */
  public static Path child(Path base, String name) throws IOException {
    if (name == null
        || !CHILD_NAME.matcher(name).matches()
        || name.equals(".")
        || name.equals("..")) {
      throw new IOException("Not a plain file name");
    }
    Path normalized = base.toAbsolutePath().normalize();
    Path file = normalized.resolve(name).normalize();
    if (!file.startsWith(normalized) || file.equals(normalized)) {
      throw new IOException("File name resolves outside " + normalized);
    }
    return file;
  }

  /**
   * Rejects a name for a new or renamed entry that the file system would change: a name ending in a
   * dot or space where the system drops them.
   *
   * @param name one file name
   * @throws IOException naming the reason
   */
  public static void checkNewName(String name) throws IOException {
    checkNewName(name, OsTraits.current());
  }

  /**
   * Rejects a name the system would change ({@link DeviceNames#checkNewName}).
   *
   * @param name one file name
   * @param os the system the name is for
   * @throws IOException naming the reason
   */
  static void checkNewName(String name, OsTraits os) throws IOException {
    os.deviceNames().checkNewName(name);
  }

  /**
   * Rejects a path's text on this system ({@link #checkForm(String, OsTraits)}).
   *
   * @param path the path text
   * @throws PathFormException naming the reason
   */
  public static void checkForm(String path) throws PathFormException {
    checkForm(path, OsTraits.current());
  }

  /**
   * Rejects an empty path, a NUL character, and a device form ({@link DeviceNames#opensDevice}).
   *
   * @param path the path text
   * @param os the system the path is for
   * @throws PathFormException naming the reason
   */
  public static void checkForm(String path, OsTraits os) throws PathFormException {
    if (path == null || path.isEmpty()) {
      throw new PathFormException(PathFormException.Reason.EMPTY, "Empty path", null);
    }
    if (path.indexOf('\0') >= 0) {
      throw new PathFormException(
          PathFormException.Reason.NUL, "Path contains a NUL character", null);
    }
    if (os.deviceNames().opensDevice(path)) {
      throw new PathFormException(
          PathFormException.Reason.DEVICE, "Path names a Windows device", null);
    }
  }
}
