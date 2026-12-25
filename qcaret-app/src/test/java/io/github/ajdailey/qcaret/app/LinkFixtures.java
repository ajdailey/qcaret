package io.github.ajdailey.qcaret.app;

import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;

/** Folders and symbolic links for the settings-link tests. */
public final class LinkFixtures {
  private LinkFixtures() {}

  /**
   * Creates a folder only the user can write, whatever the umask.
   *
   * @param folder the folder to create
   * @return the folder
   * @throws IOException when it cannot be created
   */
  public static Path ownFolder(Path folder) throws IOException {
    Files.createDirectories(folder);
    if (folder.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
    }
    return folder;
  }

  /**
   * Creates a folder every account can write; skips the test without POSIX permissions.
   *
   * @param folder the folder to create
   * @return the folder
   * @throws IOException when it cannot be created
   */
  public static Path sharedFolder(Path folder) throws IOException {
    assumeTrue(folder.getFileSystem().supportedFileAttributeViews().contains("posix"));
    Files.createDirectories(folder);
    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwxrwxrwx"));
    return folder;
  }

  /**
   * Creates a symbolic link; skips the test where links cannot be made.
   *
   * @param link the link
   * @param target the path it names
   */
  public static void link(Path link, Path target) {
    try {
      Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
  }
}
