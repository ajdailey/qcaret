package io.github.ajdailey.qcaret.app.view;

/** The heap that decoding pictures may take. Thread-safe. */
public interface PictureMemory {
  /**
   * Reserves heap before a decode.
   *
   * @param bytes at least 0
   * @return false, reserving nothing, when it cannot be had
   */
  boolean reserve(long bytes);

  /**
   * Returns heap reserved earlier.
   *
   * @param bytes what the decode reserved
   */
  void release(long bytes);
}
