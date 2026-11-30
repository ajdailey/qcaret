package io.github.ajdailey.qcaret.ui.swt.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.ui.swt.EventLoop;
import java.time.Duration;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Each {@link WindowPlacement} class on any platform: only {@link Gtk4WindowPlacement} maximizes a
 * shell again after {@code open}, {@link Win32WindowPlacement#fit} moves and shrinks a shell into a
 * work area, and {@link Win32WindowPlacement#pixels} reads the whole pixels bounds stand for. On
 * win32 {@link Win32WindowPlacement#restore} gives a shell another shell's bounds to the pixel.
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
  void onlyGtk4MaximizesAgainAfterOpen() {
    Shell probe = new Shell(display);
    probe.setSize(300, 200);
    probe.open();
    probe.setMaximized(true);
    assumeTrue(maximized(probe, true), "the platform did not maximize a shell");
    probe.dispose();
    shell.setSize(300, 200);
    shell.open();
    assertTrue(maximized(shell, false));
    WindowPlacement[] none = {
      new Win32WindowPlacement(), new NativeWindowPlacement(), new GtkWindowPlacement()
    };
    for (WindowPlacement placement : none) {
      placement.afterOpen(shell, true);
      assertFalse(shell.getMaximized(), placement.getClass().getSimpleName());
    }
    Gtk4WindowPlacement gtk4 = new Gtk4WindowPlacement();
    gtk4.afterOpen(shell, false);
    assertFalse(shell.getMaximized());
    gtk4.afterOpen(shell, true);
    assertTrue(maximized(shell, true), "Gtk4WindowPlacement maximizes a restored shell");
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
   * G1 P-KEEP: at 150 % four windows came back 1 px off after the first rebuild, since {@code
   * setBounds} rounds a width of 200.67 points to 201, 302 px for 301.
   */
  @Test
  void win32PixelsAreTheWholePixelsBoundsStandFor() {
    Rectangle.OfFloat read = new Rectangle.OfFloat(201 / 1.5f, 100f, 301 / 1.5f, 200 / 1.5f);
    assertArrayEquals(new int[] {201, 150, 301, 200}, Win32WindowPlacement.pixels(read, 1.5f));
    assertArrayEquals(
        new int[] {40, 30, 300, 200},
        Win32WindowPlacement.pixels(new Rectangle.OfFloat(40, 30, 300, 200), 1f));
    assertEquals(
        0,
        Win32WindowPlacement.pixels(new Rectangle.OfFloat(0f, 0f, 200.5f, 100f), 1.5f).length,
        "300.75 px is no whole pixel");
  }

  @Test
  void win32RestoreGivesAShellAnotherShellsBoundsToThePixel() {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 placement");
    Shell source = new Shell(display);
    source.setBounds(60, 50, 401, 301);
    Rectangle read = source.getBounds();
    new Win32WindowPlacement().restore(shell, read);
    Rectangle restored = shell.getBounds();
    assertEquals(read, restored);
    assertTrue(read instanceof Rectangle.OfFloat, "getBounds returns float bounds");
    Rectangle.OfFloat wanted = (Rectangle.OfFloat) read;
    Rectangle.OfFloat now = (Rectangle.OfFloat) restored;
    assertEquals(wanted.getWidth(), now.getWidth(), 0.01f, "width in points");
    assertEquals(wanted.getHeight(), now.getHeight(), 0.01f, "height in points");
    new Win32WindowPlacement().redrawFrame(shell);
    assertEquals(read, shell.getBounds(), "a frame redraw keeps the bounds");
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
