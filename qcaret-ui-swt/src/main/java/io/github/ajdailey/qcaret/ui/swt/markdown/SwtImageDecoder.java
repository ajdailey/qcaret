package io.github.ajdailey.qcaret.ui.swt.markdown;

import io.github.ajdailey.qcaret.app.view.DecodedImage;
import io.github.ajdailey.qcaret.app.view.MarkdownImageDecoder;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import io.github.ajdailey.qcaret.app.view.PictureMemory;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.graphics.ImageData;

/**
 * Decodes image bytes through {@link Pictures}, first frame only, and scales them to the request: a
 * given width and height, one of them with the other from the aspect ratio, or a share of the
 * pane's width; then no wider than the pane. Touches no widget, so it runs on a worker.
 */
final class SwtImageDecoder implements MarkdownImageDecoder {
  /** No side is longer: an image of one pixel by thousands scales to any height. */
  private static final int MAX_SIDE = 1 << 20;

  private final int maxWidth;
  private volatile String thread;

  /**
   * Creates a decoder for a pane's width.
   *
   * @param maxWidth the widest image, at least 1
   */
  SwtImageDecoder(int maxWidth) {
    this.maxWidth = Math.max(1, maxWidth);
  }

  @Override
  public int maxWidth() {
    return maxWidth;
  }

  @Override
  public DecodedImage decode(
      byte[] bytes,
      final MarkdownImageRequest request,
      PictureMemory memory,
      BooleanSupplier canceled) {
    thread = Thread.currentThread().getName();
    ImageData data =
        Pictures.load(
            bytes,
            memory,
            new Pictures.Scale() {
              @Override
              public int[] of(int width, int height) {
                return size(width, height, request, maxWidth);
              }
            },
            canceled);
    return data == null ? null : new SwtDecodedImage(data);
  }

  /**
   * Computes the size an image shows at.
   *
   * @param width the image's width
   * @param height the image's height
   * @param request the requested size
   * @param maxWidth the pane's width
   * @return width and height, each at least 1
   */
  static int[] size(int width, int height, MarkdownImageRequest request, int maxWidth) {
    long w = width;
    long h = height;
    if (request.width() > 0 && request.height() > 0) {
      w = request.width();
      h = request.height();
    } else if (request.width() > 0 || request.percent() > 0) {
      w = request.width() > 0 ? request.width() : (long) maxWidth * request.percent() / 100;
      h = height * w / Math.max(1, width);
    } else if (request.height() > 0) {
      h = request.height();
      w = width * h / Math.max(1, height);
    }
    if (w > maxWidth) {
      h = h * maxWidth / w;
      w = maxWidth;
    }
    return new int[] {(int) Math.clamp(w, 1, MAX_SIDE), (int) Math.clamp(h, 1, MAX_SIDE)};
  }

  /** Returns the name of the thread that decoded last, or null before a decode; for tests. */
  String thread() {
    return thread;
  }
}
