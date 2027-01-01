package io.github.ajdailey.qcaret.ui.swt.markdown;

import io.github.ajdailey.qcaret.app.view.PictureMemory;
import io.github.ajdailey.qcaret.core.markdown.Picture;
import java.io.ByteArrayInputStream;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWTException;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;

/**
 * Decodes image files with {@link ImageLoader}, the first frame or page alone, while the heap the
 * decode takes is reserved from the {@link PictureMemory}. A file of some kilobytes can unpack to
 * gigabytes, so none is decoded before {@link Picture} read its size. Touches no widget.
 */
final class Pictures {
  /** The heap a scaled copy takes per pixel; assumed, above the 5 of a color with alpha. */
  private static final int SCALED_BYTES = 8;

  /** The longest side of an image cairo draws; a longer one fails on the UI thread. */
  private static final int MAX_SIDE = 32767;

  /** The size a decoded picture is scaled to. */
  interface Scale {
    /**
     * Returns the size to scale to; the size given for none.
     *
     * @param width the picture's width
     * @param height the picture's height
     * @return width and height, each at least 1
     */
    int[] of(int width, int height);
  }

  /** For a decode nobody cancels. */
  static final BooleanSupplier ON =
      new BooleanSupplier() {
        @Override
        public boolean getAsBoolean() {
          return false;
        }
      };

  /** Keeps a picture at its own size. */
  static final Scale OWN =
      new Scale() {
        @Override
        public int[] of(int width, int height) {
          return new int[] {width, height};
        }
      };

  private Pictures() {}

  /**
   * Decodes and scales a picture.
   *
   * @param file the file's content
   * @param memory the decode's heap is reserved from it, until this method returns
   * @param scale gives the size to scale to
   * @param canceled stops before the decode, which itself runs to its end
   * @return the picture, or null after a cancel, for a file SWT does not decode, one whose size
   *     {@link Picture} cannot read and one too large for the memory
   */
  static ImageData load(byte[] file, PictureMemory memory, Scale scale, BooleanSupplier canceled) {
    Picture picture = Picture.read(file);
    if (picture == null) {
      return null;
    }
    long scaled = area(scale.of(picture.width(), picture.height()));
    long cost = picture.cost() + scaled * SCALED_BYTES;
    if (canceled.getAsBoolean() || !memory.reserve(cost)) {
      return null;
    }
    try {
      ImageData[] frames = new ImageLoader().load(new ByteArrayInputStream(picture.bytes()));
      if (frames.length == 0) {
        return null;
      }
      ImageData data = frames[0];
      int[] size = scale.of(data.width, data.height);
      if (size[0] == data.width && size[1] == data.height) {
        return data;
      }
      // The header can give another size than the data.
      return area(size) > scaled ? null : data.scaledTo(size[0], size[1]);
    } catch (SWTException e) {
      return null;
    } finally {
      memory.release(cost);
    }
  }

  /**
   * Shrinks a size in its proportions to sides the toolkit draws.
   *
   * @param width the width
   * @param height the height
   * @return width and height, each from 1 to {@value #MAX_SIDE}
   */
  static int[] fit(long width, long height) {
    long longest = Math.max(width, height);
    if (longest <= MAX_SIDE) {
      return new int[] {(int) Math.max(1, width), (int) Math.max(1, height)};
    }
    return new int[] {
      (int) Math.max(1, width * MAX_SIDE / longest), (int) Math.max(1, height * MAX_SIDE / longest)
    };
  }

  private static long area(int[] size) {
    return (long) size[0] * size[1];
  }
}
