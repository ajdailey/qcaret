package io.github.ajdailey.qcaret.ui.swt.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.ui.swt.EventLoop;
import java.time.Duration;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.internal.DPIUtil;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Each {@link WindowPlacement} class on any platform: only {@link GtkWindowPlacement} and {@link
 * Gtk4WindowPlacement} maximize a shell again after {@code open}, {@link Win32WindowPlacement#fit}
 * moves and shrinks a shell into a work area, and {@link Win32WindowPlacement#pixels} reads the
 * whole pixels a location and size stand for. On win32 {@link Win32WindowPlacement#restore} gives a
 * shell another shell's bounds to the pixel, {@link Win32WindowPlacement#restack} stacks shells
 * without activating them, and {@code openInPlace} opens a shell at the stacking place of the one
 * it replaces.
 */
@Tag("swt")
class WindowPlacementTest {
  private Display display;
  private Shell shell;

  @BeforeEach
  void open() {
    display = new Display();
    shell = new Shell(display);
  }

  @AfterEach
  void close() {
    display.dispose();
  }

  @Test
  void onlyGtkMaximizesAgainAfterOpen() {
    Shell probe = new Shell(display);
    probe.setSize(300, 200);
    probe.open();
    probe.setMaximized(true);
    assumeTrue(maximized(probe, true), "the platform did not maximize a shell");
    probe.dispose();
    shell.setSize(300, 200);
    shell.open();
    assertTrue(maximized(shell, false));
    Point size = shell.getSize();
    WindowPlacement[] none = {new Win32WindowPlacement(), new NativeWindowPlacement()};
    for (WindowPlacement placement : none) {
      placement.afterOpen(shell, true, size);
      assertFalse(shell.getMaximized(), placement.getClass().getSimpleName());
    }
    WindowPlacement[] gtk = {new GtkWindowPlacement(), new Gtk4WindowPlacement()};
    for (WindowPlacement placement : gtk) {
      String name = placement.getClass().getSimpleName();
      placement.afterOpen(shell, false, size);
      assertFalse(shell.getMaximized(), name);
      placement.afterOpen(shell, true, size);
      assertTrue(maximized(shell, true), name + " maximizes a restored shell");
      shell.setMaximized(false);
      assertTrue(maximized(shell, false), name);
    }
  }

  @Test
  void win32FitMovesAndShrinksAShellIntoAWorkArea() {
    shell.setBounds(10, 10, 300, 900);
    Rectangle work = new Rectangle(40, 30, 600, 400);
    Win32WindowPlacement.fit(shell, work);
    Rectangle bounds = shell.getBounds();
    assertEquals(300, bounds.width);
    assertEquals(400, bounds.height);
    if (!"1".equals(System.getenv("SWT_GTK4"))) {
      // GTK 4 cannot position a shell.
      assertEquals(40, bounds.x);
      assertEquals(30, bounds.y);
    }
  }

  /**
   * G1 P-PLACE2: at 150 % the first rebuild moved origins and sizes that are no multiple of 3 px by
   * 1 px. With monitor-specific scaling SWT reads a window's bounds as whole points ({@code
   * DPIUtil.pixelToPoint}) and sets them back through {@code DPIUtil.pointToPixel}; the fractional
   * points of a size and a client offset hold the pixels.
   */
  @Test
  void win32PixelsSurviveWhereWholePointsDrift() {
    // Hex Viewer, Keyboard Shortcuts y, replace report y, comparison x, user guide x and width.
    int[][] g1 = {
      {640, 520, 640, 330},
      {130, 520, 600, 420},
      {40, 460, 700, 380},
      {1300, 90, 500, 300},
      {640, 100, 640, 600}
    };
    for (int[] window : g1) {
      for (int pixels : window) {
        int roundTrip = DPIUtil.pointToPixel(DPIUtil.pixelToPoint(pixels, 150), 150);
        assertEquals(pixels % 3 == 1 ? pixels + 1 : pixels, roundTrip, "whole points: " + pixels);
      }
      Point.OfFloat offset = new Point.OfFloat(-window[0] / 1.5f, -window[1] / 1.5f);
      Point.OfFloat size = new Point.OfFloat(window[2] / 1.5f, window[3] / 1.5f);
      assertArrayEquals(
          new int[] {-window[0], -window[1], window[2], window[3]},
          Win32WindowPlacement.pixels(offset, size, 1.5f));
    }
    assertArrayEquals(
        new int[] {40, 30, 300, 200},
        Win32WindowPlacement.pixels(new Point(40, 30), new Point(300, 200), 1f));
    assertEquals(
        0,
        Win32WindowPlacement.pixels(new Point(427, 347), new Point(200, 100), 1.5f).length,
        "640.5 px is no whole pixel");
  }

  @Test
  void win32RestoreGivesAShellAnotherShellsBoundsToThePixel() {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 placement");
    Shell source = new Shell(display);
    source.setBounds(60, 50, 401, 301);
    Rectangle read = source.getBounds();
    new Win32WindowPlacement().restore(shell, source);
    assertEquals(read, shell.getBounds());
    assertEquals(source.getSize(), shell.getSize(), "size in points");
    assertEquals(
        display.map(null, source, 0, 0), display.map(null, shell, 0, 0), "client area offset");
    new Win32WindowPlacement().redrawFrame(shell);
    assertEquals(read, shell.getBounds(), "a frame redraw keeps the bounds");
  }

  /** Only win32 restacks: the list's first shell ends on top, and none is activated. */
  @Test
  void win32RestacksWithoutActivating() {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 stacking");
    shell.setBounds(40, 40, 600, 400);
    shell.open();
    Shell first = new Shell(shell);
    Shell second = new Shell(shell);
    first.setBounds(60, 60, 200, 150);
    second.setBounds(80, 80, 200, 150);
    first.open();
    second.open();
    shell.setActive();
    assertTrue(active(shell), "the main shell is active");
    new Win32WindowPlacement().restack(List.of(first, second));
    assertSame(shell, display.getActiveShell(), "restack activates nothing");
    assertTrue(Win32Windows.above(first, second), "first above second");
    new Win32WindowPlacement().restack(List.of(second, first));
    assertTrue(Win32Windows.above(second, first), "second above first");
  }

  /**
   * The running platform opens a replacement; win32 opens it directly above the shell it replaces
   * without activating it, and activates it when the replaced shell is active.
   */
  @Test
  void openInPlaceOpensAtTheReplacedShellsPlace() {
    shell.setBounds(40, 40, 600, 400);
    shell.open();
    Shell lower = new Shell(shell);
    Shell upper = new Shell(shell);
    lower.setBounds(60, 60, 200, 150);
    upper.setBounds(80, 80, 200, 150);
    lower.open();
    upper.open();
    Shell next = new Shell(shell);
    WindowPlacement.PLATFORM.openInPlace(next, lower);
    assertTrue(next.isVisible(), "opened");
    if (!"win32".equals(SWT.getPlatform())) {
      return;
    }
    shell.setActive();
    assertTrue(active(shell), "the main shell is active");
    Shell inactive = new Shell(shell);
    new Win32WindowPlacement().openInPlace(inactive, lower);
    assertSame(shell, display.getActiveShell(), "an inactive replacement activates nothing");
    assertTrue(Win32Windows.above(upper, inactive), "the upper shell stays above");
    assertTrue(Win32Windows.above(inactive, lower), "above the replaced shell");
    lower.setActive();
    assertTrue(active(lower), "the replaced shell is active");
    Shell activated = new Shell(shell);
    new Win32WindowPlacement().openInPlace(activated, lower);
    assertTrue(active(activated), "an active shell's replacement is active");
  }

  private boolean active(final Shell target) {
    return EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return display.getActiveShell() == target;
          }
        },
        Duration.ofSeconds(5));
  }

  private boolean maximized(final Shell target, final boolean state) {
    return EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return target.getMaximized() == state;
          }
        },
        Duration.ofSeconds(5));
  }
}
