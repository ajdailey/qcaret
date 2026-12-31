package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.core.document.DocumentFiles;
import io.github.ajdailey.qcaret.core.document.LoadCost;
import java.nio.file.Path;

/** The notice for a file that is not opened because of its size. */
final class TooLargeText {
  private TooLargeText() {}

  /**
   * Returns the notice: for a file over {@link DocumentFiles#MAX_BYTES}, that it never opens as
   * text; for any other, the memory it needs and the {@code -Xmx} value that makes room.
   *
   * @param path the file
   * @param cost its load cost
   * @param available the bytes free for documents
   * @param maxHeap the maximum heap in bytes
   * @return the text
   */
  static String of(Path path, LoadCost cost, long available, long maxHeap) {
    String name = String.valueOf(path.getFileName());
    if (cost.fileBytes() > DocumentFiles.MAX_BYTES) {
      return UiText.OPEN_OVER_LIMIT.format(name, mebibytes(cost.fileBytes()));
    }
    long needed = cost.reserveBytes();
    long suggested = Math.max(1, (maxHeap + (needed - available)) / (1L << 30) + 1);
    return UiText.OPEN_TOO_LARGE.format(
        name,
        mebibytes(cost.fileBytes()),
        mebibytes(needed),
        mebibytes(available),
        mebibytes(maxHeap),
        suggested);
  }

  private static double mebibytes(long bytes) {
    return bytes / (double) (1L << 20);
  }
}
