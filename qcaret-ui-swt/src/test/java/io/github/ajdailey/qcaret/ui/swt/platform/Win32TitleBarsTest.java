package io.github.ajdailey.qcaret.ui.swt.platform;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.ui.swt.EventLoop;
import java.util.HashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

/**
 * {@link Win32TitleBars} on an open shell created under the light native setting, from screen
 * pixels: {@link Win32TitleBars#set} turns its title bar dark and back. {@code
 * aTitleBarTurnsWithoutAFrameRedraw} measures {@link Shell#setDarkThemePreferred} alone, without
 * the {@code SWP_FRAMECHANGED} redraw {@code set} adds. Skipped where the screen does not show the
 * shell.
 */
@Tag("swt")
@EnabledOnOs(OS.WINDOWS)
class Win32TitleBarsTest {
  /** The shell's client color, read back to check that the screen shows the shell. */
  private static final RGB PROBE = new RGB(0x12, 0x9a, 0x56);

  @Test
  void setTurnsAnOpenTitleBarDarkAndBack() {
    turn(true);
  }

  @Test
  void aTitleBarTurnsWithoutAFrameRedraw() {
    turn(false);
  }

  private static void turn(boolean product) {
    Display display = new Display();
    try {
      display.setDarkThemePreferred(false);
      Shell shell = new Shell(display);
      Color probe = new Color(PROBE);
      shell.setBackground(probe);
      shell.setText("mock");
      shell.setBounds(40, 40, 480, 240);
      shell.open();
      shell.forceActive();
      Rectangle client = shell.getClientArea();
      final Display shown = display;
      final Point origin = shell.toDisplay(client.width / 2, client.height / 2);
      assumeTrue(
          EventLoop.runUntil(
              display,
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  shown.update();
                  return PROBE.equals(mode(shown, new Rectangle(origin.x, origin.y, 1, 1)));
                }
              },
              EventLoop.BOUND),
          "the screen shows the shell");
      assertTrue(waitFor(display, shell, false), "light title bar at creation");
      set(shell, true, product);
      assertTrue(waitFor(display, shell, true), "dark title bar after the switch");
      set(shell, false, product);
      assertTrue(waitFor(display, shell, false), "light title bar after the switch back");
      shell.dispose();
    } finally {
      display.dispose();
    }
  }

  private static void set(Shell shell, boolean dark, boolean product) {
    if (product) {
      Win32TitleBars.set(shell, dark);
    } else {
      shell.setDarkThemePreferred(dark);
    }
  }

  /** Reads the title bar until it shows the side or the bound passes. */
  private static boolean waitFor(final Display display, final Shell shell, final boolean dark) {
    return EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            display.update();
            double luminance = luminance(caption(display, shell));
            return dark ? luminance < 0.2 : luminance > 0.8;
          }
        },
        EventLoop.BOUND);
  }

  /** Returns the mode of the row halfway down the title bar, from 30% to 60% of the width. */
  private static RGB caption(Display display, Shell shell) {
    Rectangle bounds = shell.getBounds();
    int top = shell.toDisplay(0, 0).y - bounds.y;
    int left = bounds.x + bounds.width * 3 / 10;
    return mode(
        display,
        new Rectangle(left, bounds.y + top / 2, bounds.x + bounds.width * 6 / 10 - left, 1));
  }

  private static RGB mode(Display display, Rectangle area) {
    Image image = new Image(display, area.width, area.height);
    GC gc = new GC(display);
    try {
      gc.copyArea(image, area.x, area.y);
      ImageData data = image.getImageData();
      Map<Integer, Integer> counts = new HashMap<Integer, Integer>();
      int best = 0;
      int bestCount = -1;
      for (int y = 0; y < data.height; y++) {
        for (int x = 0; x < data.width; x++) {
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
    } finally {
      gc.dispose();
      image.dispose();
    }
  }

  private static double luminance(RGB rgb) {
    return 0.2126 * channel(rgb.red) + 0.7152 * channel(rgb.green) + 0.0722 * channel(rgb.blue);
  }

  private static double channel(int value) {
    double c = value / 255.0;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  }
}
