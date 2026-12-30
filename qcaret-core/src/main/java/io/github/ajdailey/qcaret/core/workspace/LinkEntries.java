package io.github.ajdailey.qcaret.core.workspace;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.io.LinkHops;
import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * How one directory's symbolic links list. {@link LinkHops#follow} finds where a link leads before
 * anything reads its target, since a stat of a target on another computer connects to it. In a
 * directory on the network, a link on the directory's own share or {@code /net} host is followed.
 */
final class LinkEntries {
  /**
   * How a link lists.
   *
   * @param kind the row's kind
   * @param attributes the row's size and time
   * @param network true for a link to another computer
   */
  record Found(DirectoryListing.Kind kind, BasicFileAttributes attributes, boolean network) {}

  private final Path directory;
  private final DeviceNames names;

  /** The directory's real path, resolved at its first link. */
  private Path real;

  /**
   * Creates the reader.
   *
   * @param directory the directory listed, already opened
   * @param names the system's device names
   */
  LinkEntries(Path directory, DeviceNames names) {
    this.directory = directory;
    this.names = names;
  }

  /**
   * Returns how a link lists. Reads no target on another computer or a device.
   *
   * @param link the link, an entry of the directory
   * @param own the link's own attributes
   * @return a link to another computer as a directory and a link to a device, a broken link or a
   *     link loop as a file, each with {@code own}; any other as its target
   */
  @WorkerThread
  Found find(Path link, BasicFileAttributes own) {
    if (real == null) {
      real = realDirectory();
    }
    Path folder = real;
    LinkHops.Kind reach;
    try {
      reach = LinkHops.follow(folder.resolve(link.getFileName()), names).kind();
    } catch (IOException e) {
      return new Found(DirectoryListing.Kind.FILE, own, false);
    }
    return switch (reach) {
      case NETWORK -> new Found(DirectoryListing.Kind.DIRECTORY, own, true);
      case DEVICE -> new Found(DirectoryListing.Kind.FILE, own, false);
      case LOCAL -> target(folder, link, own);
    };
  }

  private Path realDirectory() {
    try {
      return directory.toRealPath();
    } catch (IOException e) {
      return directory.toAbsolutePath().normalize();
    }
  }

  /** Returns a link as its target lists, or as a file when the target cannot be read. */
  private static Found target(Path folder, Path link, BasicFileAttributes own) {
    BasicFileAttributes attributes;
    try {
      attributes = Files.readAttributes(link, BasicFileAttributes.class);
    } catch (IOException e) {
      return new Found(DirectoryListing.Kind.FILE, own, false);
    }
    if (!attributes.isDirectory()) {
      return new Found(DirectoryListing.Kind.FILE, attributes, false);
    }
    return new Found(
        cycle(folder, link) ? DirectoryListing.Kind.CYCLE : DirectoryListing.Kind.DIRECTORY,
        attributes,
        false);
  }

  /** Reports whether a link's target contains the folder. */
  private static boolean cycle(Path folder, Path link) {
    try {
      return folder.startsWith(link.toRealPath());
    } catch (IOException e) {
      return true;
    }
  }
}
