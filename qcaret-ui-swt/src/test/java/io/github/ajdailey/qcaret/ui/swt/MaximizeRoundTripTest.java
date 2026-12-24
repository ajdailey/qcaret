package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import java.time.Duration;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A main window restored maximized, as a session restore opens it, saves the client size it was
 * placed at after an unmaximize, through the running platform's {@code WindowPlacement}. Regression
 * rationale: GTK 3 under Wayland restored such a window 52 px larger each way, so every session
 * grew the saved window; under an X11 GNOME Shell it opened restored and shrank at the next
 * unmaximize. Two more maximize and unmaximize cycles keep the saved size. Skips where the platform
 * does not maximize a shell (Xvfb without a window manager).
 *
 * <p>SWT 3.136.0 on GTK 4 reads the surface state with GTK 3's bit values, so a maximized shell
 * reads {@code getMinimized()} true and {@code getMaximized()} false; {@link #isMaximized} reads
 * either.
 */
@Tag("swt")
class MaximizeRoundTripTest {
  private static final Duration BOUND = Duration.ofSeconds(10);
  private static final int WIDTH = 700;
  private static final int HEIGHT = 500;
  private Display display;

  @BeforeEach
  void createDisplay() {
    display = new Display();
  }

  @AfterEach
  void disposeDisplay() {
    display.dispose();
  }

  @Test
  void unmaximizeSavesThePlacedClientSize() {
    Shell probe = new Shell(display);
    probe.setSize(300, 200);
    probe.open();
    probe.setMaximized(true);
    assumeTrue(filled(probe, 300, 200), "the platform did not maximize a shell");
    probe.dispose();

    final MainWindow window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    window.place(new WindowGeometry.Request(null, null, WIDTH, HEIGHT), null);
    final Shell shell = window.shell();
    shell.setMaximized(true);
    window.open();
    assertTrue(filled(shell, WIDTH, HEIGHT), "opened maximized");
    shell.setMaximized(false);
    assertTrue(maximized(shell, false), "unmaximized");
    final int slack = ScaleSlack.of(shell);
    BooleanSupplier saved =
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            WindowGeometry.Request bounds = window.windowBounds();
            return bounds.width() != null
                && Math.abs(bounds.width() - WIDTH) <= slack
                && Math.abs(bounds.height() - HEIGHT) <= slack;
          }
        };
    assertTrue(EventLoop.runUntil(display, saved, BOUND), "saved " + window.windowBounds());
    settle();
    assertTrue(saved.getAsBoolean(), "saved after settling " + window.windowBounds());
    for (int cycle = 1; cycle <= 2; cycle++) {
      shell.setMaximized(true);
      assertTrue(filled(shell, WIDTH, HEIGHT), "maximized, cycle " + cycle);
      shell.setMaximized(false);
      assertTrue(maximized(shell, false), "unmaximized, cycle " + cycle);
      settle();
      assertTrue(saved.getAsBoolean(), "saved, cycle " + cycle + ": " + window.windowBounds());
    }
    window.dispose();
  }

  /**
   * Dispatches events for 1 s, so a later configure can move the saved size. A fixed wait: the
   * check is that nothing moves it, and no event marks a window manager's last configure.
   */
  private void settle() {
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return false;
          }
        },
        Duration.ofSeconds(1));
  }

  /**
   * Waits until a shell reads maximized and its client area has grown past a size. Without a window
   * manager {@code getMaximized} reads true at once and the size stays. An unmaximize sent before
   * the maximized size lands lets that late resize record the maximized client area as the normal
   * one (measured on GTK 4).
   *
   * @param target the shell
   * @param width a client width the maximized shell exceeds
   * @param height a client height the maximized shell exceeds
   * @return true when the shell filled within the bound
   */
  private boolean filled(final Shell target, final int width, final int height) {
    return EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            Rectangle area = target.getClientArea();
            return isMaximized(target) && area.width > width && area.height > height;
          }
        },
        BOUND);
  }

  private boolean maximized(final Shell target, final boolean state) {
    return EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return isMaximized(target) == state;
          }
        },
        BOUND);
  }

  private static boolean isMaximized(Shell target) {
    return target.getMaximized()
        || ("1".equals(System.getenv("SWT_GTK4")) && target.getMinimized());
  }
}
