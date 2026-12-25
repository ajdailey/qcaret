package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.ui.swt.platform.Contrast;
import java.util.HashMap;
import java.util.Map;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Monitor;

/**
 * Reads an image a test drew or captured into, in logical coordinates at any monitor zoom. The read
 * takes the image at the control's monitor zoom ({@code Image.getImageData(int)}), where the drawn
 * pixels are exact, and samples each logical pixel at the first device pixel of its block. On cocoa
 * {@code Image.getImageData()} redraws a 200 % image at 100 % with interpolation, which blends fill
 * edges and glyphs into colors no assertion expects. On a 200 % cocoa display {@code GC.copyArea}
 * draws only into the image's 200 % representation, so {@code getImageData()} reads a capture as
 * white.
 */
public final class Pixels {
  private Pixels() {}

  /**
   * Copies a screen area from the Display and reads it at the zoom of the monitor holding the
   * area's center, or the primary monitor when none holds it.
   *
   * @param display the Display
   * @param area the area in display coordinates
   * @return the pixels, one per logical pixel; at 100 % what {@code getImageData()} returns
   */
  public static ImageData screen(Display display, Rectangle area) {
    Image image = new Image(display, area.width, area.height);
    GC gc = new GC(display);
    try {
      gc.copyArea(image, area.x, area.y);
      return read(image, zoom(display, area));
    } finally {
      gc.dispose();
      image.dispose();
    }
  }

  /**
   * Returns an image's pixels, one per logical pixel.
   *
   * @param image the image, sized in logical pixels
   * @param on the control whose monitor sets the zoom
   * @return the pixels, as wide and high as {@link Image#getBounds}; at 100 % {@code
   *     image.getImageData()}
   */
  static ImageData read(Image image, Control on) {
    return read(image, on.getMonitor().getZoom());
  }

  private static ImageData read(Image image, int zoom) {
    if (zoom == 100) {
      return image.getImageData();
    }
    Rectangle bounds = image.getBounds();
    return logical(image.getImageData(zoom), bounds.width, bounds.height);
  }

  private static int zoom(Display display, Rectangle area) {
    int x = area.x + area.width / 2;
    int y = area.y + area.height / 2;
    for (Monitor monitor : display.getMonitors()) {
      if (monitor.getBounds().contains(x, y)) {
        return monitor.getZoom();
      }
    }
    return display.getPrimaryMonitor().getZoom();
  }

  /**
   * Samples device pixels down to a logical size, taking the first device pixel of each block.
   *
   * @param device the pixels at the monitor zoom
   * @param width the logical width
   * @param height the logical height
   * @return {@code device} when it already has the logical size, else a new image of that size
   */
  static ImageData logical(ImageData device, int width, int height) {
    if (device.width == width && device.height == height) {
      return device;
    }
    ImageData logical = new ImageData(width, height, device.depth, device.palette);
    for (int y = 0; y < height; y++) {
      int sourceY = (int) ((long) y * device.height / height);
      for (int x = 0; x < width; x++) {
        logical.setPixel(x, y, device.getPixel((int) ((long) x * device.width / width), sourceY));
      }
    }
    return logical;
  }

  /**
   * Returns the top-left part of an image.
   *
   * @param data the image
   * @param width the width to keep, at most {@code data.width}
   * @param height the height to keep, at most {@code data.height}
   * @return a new image of that size
   */
  static ImageData crop(ImageData data, int width, int height) {
    ImageData part = new ImageData(width, height, data.depth, data.palette);
    int[] row = new int[width];
    for (int y = 0; y < height; y++) {
      data.getPixels(0, y, width, row, 0);
      part.setPixels(0, y, width, row, 0);
    }
    return part;
  }

  /** Returns the most frequent color. */
  static RGB mode(ImageData data) {
    return mode(data, new Rectangle(0, 0, data.width, data.height));
  }

  /** Returns the most frequent color inside an area. */
  static RGB mode(ImageData data, Rectangle area) {
    Map<Integer, Integer> counts = new HashMap<Integer, Integer>();
    int best = 0;
    int bestCount = -1;
    for (int y = Math.max(0, area.y); y < Math.min(data.height, area.y + area.height); y++) {
      for (int x = Math.max(0, area.x); x < Math.min(data.width, area.x + area.width); x++) {
        int pixel = data.getPixel(x, y);
        Integer count = counts.get(pixel);
        int next = count == null ? 1 : count + 1;
        counts.put(pixel, next);
        if (next > bestCount) {
          best = pixel;
          bestCount = next;
        }
      }
    }
    return data.palette.getRGB(best);
  }

  /** Returns the color of highest contrast on a ground, or the ground when none differs. */
  static RGB strongest(ImageData data, RGB ground) {
    RGB best = ground;
    double max = 1;
    for (int y = 0; y < data.height; y++) {
      for (int x = 0; x < data.width; x++) {
        RGB rgb = data.palette.getRGB(data.getPixel(x, y));
        double value = Contrast.ratio(rgb, ground);
        if (value > max) {
          max = value;
          best = rgb;
        }
      }
    }
    return best;
  }
}
