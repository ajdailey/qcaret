package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.core.markdown.Picture;

/**
 * Checks the image files of one Browser preview page before they reach the browser control, which
 * on macOS unpacks them in QCaret's own process. An exported page has no such check: it opens in a
 * browser of its own.
 */
final class PagePictures {
  /** The most pixels of one page, 1 GB unpacked; 64 MiB of ordinary photos hold fewer. */
  static final long MAX_PIXELS = 1L << 28;

  private long pixels;

  /**
   * Takes an image, unless it would pass the page's limit.
   *
   * @param mediaType its media type; an SVG, which holds no pixels of its own, is not checked
   * @param bytes the file's content
   * @return false when the page must leave it out
   */
  boolean take(String mediaType, byte[] bytes) {
    if ("image/svg+xml".equals(mediaType)) {
      return true;
    }
    Picture picture = Picture.read(bytes);
    if (picture == null || pixels + picture.canvas() > MAX_PIXELS) {
      return false;
    }
    pixels += picture.canvas();
    return true;
  }
}
