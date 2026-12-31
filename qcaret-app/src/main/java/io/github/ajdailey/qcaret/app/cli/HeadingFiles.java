package io.github.ajdailey.qcaret.app.cli;

import io.github.ajdailey.qcaret.core.markdown.HeadingPath;

/**
 * Splits {@code file.md#heading} into a file and its {@link FileRequest#heading}. A path naming an
 * existing file keeps its {@code #} ({@link HeadingPath#resolve}).
 */
public final class HeadingFiles {
  private HeadingFiles() {}

  /**
   * Reports whether a file's name can end with a heading. Reads no file.
   *
   * @param file the file as parsed
   * @return true when {@link #resolve} must look at the file system
   */
  public static boolean mayName(FileRequest file) {
    return file.heading() == null && HeadingPath.split(file.path()).heading() != null;
  }

  /**
   * Returns a file with its heading split off. Reads the file system, so it can block without end
   * on a network drive.
   *
   * @param file the file as parsed
   * @return the file; {@code file} itself when it names no heading
   */
  public static FileRequest resolve(FileRequest file) {
    HeadingPath split = file.heading() == null ? HeadingPath.resolve(file.path()) : null;
    if (split == null || split.heading() == null) {
      return file;
    }
    return new FileRequest(
        split.path(),
        file.line(),
        file.column(),
        file.readOnly(),
        file.encoding(),
        split.heading());
  }
}
