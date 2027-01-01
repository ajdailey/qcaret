package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.core.markdown.Picture;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

/**
 * Checks the image files of one Browser preview page before they reach the browser control, which
 * on macOS unpacks them in QCaret's own process. An exported page has no such check: it opens in a
 * browser of its own.
 */
final class PagePictures {
  /** The most pixels of one page, 1 GB unpacked; 64 MiB of ordinary photos hold fewer. */
  static final long MAX_PIXELS = 1L << 28;

  private final Set<Path> refused = new HashSet<Path>();
  private long pixels;

  /**
   * Takes an image, unless it would pass the page's limit. A refused file stays refused and is not
   * read again.
   *
   * @param path the file; an SVG, which holds no pixels of its own, is not checked
   * @param bytes the file's content
   * @return false when the page must leave it out
   */
  boolean take(Path path, byte[] bytes) {
    if ("image/svg+xml".equals(MarkdownHtmlWriter.mediaType(path))) {
      return true;
    }
    if (refused.contains(path)) {
      return false;
    }
    Picture picture = Picture.read(bytes);
    if (picture == null || pixels + picture.canvas() > MAX_PIXELS) {
      refused.add(path);
      return false;
    }
    pixels += picture.canvas();
    return true;
  }
}
