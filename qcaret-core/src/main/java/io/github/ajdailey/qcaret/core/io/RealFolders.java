package io.github.ajdailey.qcaret.core.io;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Tells a folder and a file from what stands in their place: a symbolic link, a Windows junction, a
 * FIFO. Code that lists, locks or cleans QCaret's own folders asks here first, so an entry planted
 * in a settings folder others can write leads it nowhere else. An entry can be replaced after the
 * answer, so a clean-up also deletes by the names QCaret writes only. Every method blocks: call it
 * on a worker, or before the Display exists.
 */
public final class RealFolders {
  private RealFolders() {}

  /**
   * Reports whether an entry is a folder itself. Links in the folders above it are followed.
   *
   * @param folder the entry
   * @return false for a link, a junction, any other entry, a missing one and one that cannot be
   *     read
   */
  public static boolean isFolder(Path folder) {
    try {
      BasicFileAttributes attributes = attributes(folder);
      if (!attributes.isDirectory()) {
        return false;
      }
      // Windows: a junction and a cloud folder are both reparse points; only a junction leads away.
      return !attributes.isOther()
          || folder.toRealPath().equals(folder.toRealPath(LinkOption.NOFOLLOW_LINKS));
    } catch (IOException e) {
      return false;
    }
  }

  /**
   * Reports whether an entry is a regular file itself.
   *
   * @param file the entry
   * @return false for a link, a FIFO, a device, a folder, a missing entry and one that cannot be
   *     read
   */
  public static boolean isFile(Path file) {
    try {
      return attributes(file).isRegularFile();
    } catch (IOException e) {
      return false;
    }
  }

  /**
   * Refuses a folder that is a link or a junction.
   *
   * @param folder an existing folder
   * @throws IOException {@code <folder> is a link, not a folder}
   */
  public static void check(Path folder) throws IOException {
    if (!isFolder(folder)) {
      throw new IOException(folder + " is a link, not a folder");
    }
  }

  private static BasicFileAttributes attributes(Path entry) throws IOException {
    return Files.readAttributes(entry, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
  }
}
