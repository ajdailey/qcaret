package io.github.ajdailey.qcaret.app.about;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

/**
 * The user guide shipped in the jar, in two forms built from {@code docs/user-guide.md}:
 *
 * <ul>
 *   <li>The Markdown source and its PNG images, which {@link #text} and {@link #image} read for the
 *       guide tab. Nothing is written to disk.
 *   <li>One self-contained HTML page with its images inlined, which {@link #writeCopy} puts in the
 *       settings directory's {@code cache} folder for the system browser; the page loads nothing
 *       from elsewhere.
 * </ul>
 */
public final class UserGuide {
  /** The page's resource name. */
  static final String RESOURCE = "/io/github/ajdailey/qcaret/app/guide/guide.html";

  /** The folder of the Markdown source and its images in the jar. */
  static final String SOURCE_FOLDER = "/io/github/ajdailey/qcaret/app/guide/";

  /** The Markdown source's resource name. */
  static final String MARKDOWN = SOURCE_FOLDER + "user-guide.md";

  /**
   * The folder the guide tab's relative image paths resolve against. It names no folder on disk:
   * {@link #image} maps a path under it to a resource.
   */
  public static final Path TAB_FOLDER = Path.of("qcaret-user-guide");

  /** The cache folder's name in the settings directory. */
  public static final String FOLDER = "cache";

  /** The copy's name in the cache folder. */
  public static final String FILE = "guide.html";

  private UserGuide() {}

  /**
   * Reads the guide's Markdown source. Blocks; call on a worker.
   *
   * @return the source
   * @throws IOException when the build has no guide or the resource cannot be read
   */
  @WorkerThread
  public static String text() throws IOException {
    return new String(read(MARKDOWN), StandardCharsets.UTF_8);
  }

  /**
   * Reads an image of the guide. Blocks; call on a worker.
   *
   * @param path a path under {@link #TAB_FOLDER}, as the guide's image references resolve
   * @return the image's bytes
   * @throws IOException for a path outside {@link #TAB_FOLDER} or an image the build lacks
   */
  @WorkerThread
  public static byte[] image(Path path) throws IOException {
    Path relative = path.normalize();
    if (!relative.startsWith(TAB_FOLDER) || relative.equals(TAB_FOLDER)) {
      throw new IOException("Not an image of the user guide: " + path);
    }
    StringBuilder name = new StringBuilder(SOURCE_FOLDER);
    for (int i = TAB_FOLDER.getNameCount(); i < relative.getNameCount(); i++) {
      if (i > TAB_FOLDER.getNameCount()) {
        name.append('/');
      }
      name.append(relative.getName(i));
    }
    return read(name.toString());
  }

  private static byte[] read(String resource) throws IOException {
    try (InputStream in = UserGuide.class.getResourceAsStream(resource)) {
      if (in == null) {
        throw new IOException("The user guide is not included in this build: " + resource);
      }
      return in.readAllBytes();
    }
  }

  /**
   * Copies the page to {@code <settings>/cache/guide.html}, creating the folder owner-only and
   * replacing the file, or a symbolic link in its place, atomically; streams it, so the page is
   * never held in the heap. Blocks; call on a worker.
   *
   * @param settings the settings directory
   * @return the copy
   * @throws IOException when the build has no guide, or the folder or the file cannot be written
   */
  @WorkerThread
  public static Path writeCopy(Path settings) throws IOException {
    try (InputStream page = UserGuide.class.getResourceAsStream(RESOURCE)) {
      if (page == null) {
        throw new IOException("The user guide is not included in this build");
      }
      Path folder = SafePaths.settingsDirectory(SafePaths.child(settings, FOLDER));
      Path copy = SafePaths.child(folder, FILE);
      AtomicFiles.writeReplacingLink(copy, page);
      return copy;
    }
  }
}
