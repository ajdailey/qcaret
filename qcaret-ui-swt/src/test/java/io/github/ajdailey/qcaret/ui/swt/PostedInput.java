package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.ui.swt.platform.RunningPlatform;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;

/**
 * Posts pointer clicks and key chords as a user's input on GTK: through {@link Display#post} on GTK
 * 3, and through XTest from {@code python3} with {@code libXtst} on GTK 4, where {@code
 * Display.post} fails. {@link #xtestClick} clicks through XTest on GTK 3 too, since a posted mouse
 * event does not reach a {@code CTabFolder} under Xvfb. Skips the test where neither reaches the
 * display. Posted pointer events end the test JVM on cocoa and miss native geometry on win32, so
 * callers run on GTK only. A key chord first dispatches every pending event: GTK 3 rebuilds a
 * window's accelerator table in an idle callback after a menu item's accelerator is added, as when
 * the item enables, and a key that arrives first misses the accelerator and reaches the focused
 * control. A posted click waits for the window system to deliver the pointer motion before the
 * press (see {@link #move}); every other posted event is followed by a drain, and the caller waits
 * for the input's effect.
 */
final class PostedInput {
  private static final String XTEST =
      """
      import ctypes, sys
      x11 = ctypes.CDLL("libX11.so.6")
      xtst = ctypes.CDLL("libXtst.so.6")
      x11.XOpenDisplay.restype = ctypes.c_void_p
      d = ctypes.c_void_p(x11.XOpenDisplay(None))
      args = sys.argv[1:]
      if args[0] == "click":
          xtst.XTestFakeMotionEvent(d, -1, int(args[1]), int(args[2]), 0)
          x11.XFlush(d)
          xtst.XTestFakeButtonEvent(d, 1, True, 0)
          xtst.XTestFakeButtonEvent(d, 1, False, 0)
      else:
          codes = [x11.XKeysymToKeycode(d, int(k, 16)) for k in args[1:]]
          for c in codes:
              xtst.XTestFakeKeyEvent(d, c, True, 0)
          for c in reversed(codes):
              xtst.XTestFakeKeyEvent(d, c, False, 0)
      x11.XFlush(d)
      x11.XCloseDisplay(d)
      """;

  private PostedInput() {}

  /** Skips the running test off GTK. */
  static void assumeGtk() {
    assumeTrue("gtk".equals(SWT.getPlatform()), "posted input is checked on GTK only");
  }

  /**
   * Clicks the primary button at a display point.
   *
   * @param display the Display
   * @param at the point in display coordinates
   */
  static void click(Display display, Point at) {
    if (!gtk4()) {
      move(display, at);
      post(display, mouse(SWT.MouseDown, at, 1));
      post(display, mouse(SWT.MouseUp, at, 1));
      return;
    }
    xtest(display, "click", String.valueOf(at.x), String.valueOf(at.y));
  }

  /**
   * Clicks the primary button at a display point through XTest on GTK 3 and GTK 4.
   *
   * @param display the Display
   * @param at the point in display coordinates
   */
  static void xtestClick(Display display, Point at) {
    xtest(display, "click", String.valueOf(at.x), String.valueOf(at.y));
  }

  /**
   * Presses F6, with Shift when asked, then releases the keys.
   *
   * @param display the Display
   * @param shift true for Shift+F6
   */
  static void f6(Display display, boolean shift) {
    drain(display);
    if (gtk4()) {
      if (shift) {
        xtest(display, "keys", "ffe1", "ffc3");
      } else {
        xtest(display, "keys", "ffc3");
      }
      return;
    }
    if (shift) {
      post(display, key(SWT.KeyDown, SWT.SHIFT, 0));
    }
    post(display, key(SWT.KeyDown, SWT.F6, 0));
    post(display, key(SWT.KeyUp, SWT.F6, 0));
    if (shift) {
      post(display, key(SWT.KeyUp, SWT.SHIFT, 0));
    }
  }

  /**
   * Presses Ctrl, Shift and a lower-case letter together, then releases them.
   *
   * @param display the Display
   * @param letter the letter, {@code a} to {@code z}
   */
  static void ctrlShift(Display display, char letter) {
    drain(display);
    if (!gtk4()) {
      post(display, key(SWT.KeyDown, SWT.CTRL, 0));
      post(display, key(SWT.KeyDown, SWT.SHIFT, 0));
      post(display, key(SWT.KeyDown, 0, letter));
      post(display, key(SWT.KeyUp, 0, letter));
      post(display, key(SWT.KeyUp, SWT.SHIFT, 0));
      post(display, key(SWT.KeyUp, SWT.CTRL, 0));
      return;
    }
    xtest(display, "keys", "ffe3", "ffe1", Integer.toHexString(letter));
  }

  /**
   * Presses Ctrl and a lower-case letter together, then releases them.
   *
   * @param display the Display
   * @param letter the letter, {@code a} to {@code z}
   */
  static void ctrl(Display display, char letter) {
    drain(display);
    if (!gtk4()) {
      post(display, key(SWT.KeyDown, SWT.CTRL, 0));
      post(display, key(SWT.KeyDown, 0, letter));
      post(display, key(SWT.KeyUp, 0, letter));
      post(display, key(SWT.KeyUp, SWT.CTRL, 0));
      return;
    }
    xtest(display, "keys", "ffe3", Integer.toHexString(letter));
  }

  /**
   * Presses Shift and F10 together, then releases them.
   *
   * @param display the Display
   */
  static void shiftF10(Display display) {
    drain(display);
    if (!gtk4()) {
      post(display, key(SWT.KeyDown, SWT.SHIFT, 0));
      post(display, key(SWT.KeyDown, SWT.F10, 0));
      post(display, key(SWT.KeyUp, SWT.F10, 0));
      post(display, key(SWT.KeyUp, SWT.SHIFT, 0));
      return;
    }
    xtest(display, "keys", "ffe1", "ffc7");
  }

  /**
   * Posts a pointer motion and waits until the window system has delivered it. On GTK the wait ends
   * at the next SWT MouseMove, not a MouseEnter: X sends every crossing event of a move before its
   * motion, and a GtkButton takes a click only after its own enter event, so a press that comes
   * first is lost. Elsewhere the wait ends when the cursor location reaches the target: the
   * windows-aarch64 runner sent no MouseMove for a move onto a ToolBar item. Returns at once when
   * the pointer is already there.
   *
   * @param display the Display
   * @param at the point in display coordinates
   */
  static void move(Display display, final Point at) {
    drain(display);
    if (at.equals(display.getCursorLocation())) {
      return;
    }
    if (!RunningPlatform.GTK) {
      hover(display, at);
      return;
    }
    final boolean[] moved = new boolean[1];
    Listener filter =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            moved[0] = true;
          }
        };
    display.addFilter(SWT.MouseMove, filter);
    try {
      assertTrue(display.post(mouse(SWT.MouseMove, at, 0)), "Display.post failed");
      EventLoop.runUntil(
          display,
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return moved[0];
            }
          },
          EventLoop.BOUND);
    } finally {
      display.removeFilter(SWT.MouseMove, filter);
    }
    assertTrue(moved[0], "no MouseMove at " + at);
  }

  /**
   * Posts a pointer motion and waits until the cursor location reaches the target, then drains. For
   * a caller that waits on its own effect of the motion afterwards: on GTK a native child such as a
   * WebKit view can take the motion without an SWT MouseMove reaching the Display.
   *
   * @param display the Display
   * @param at the point in display coordinates
   */
  static void hover(Display display, final Point at) {
    drain(display);
    if (at.equals(display.getCursorLocation())) {
      return;
    }
    assertTrue(display.post(mouse(SWT.MouseMove, at, 0)), "Display.post failed");
    final Display shown = display;
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return at.equals(shown.getCursorLocation());
          }
        },
        EventLoop.BOUND);
    drain(display);
    assertEquals(at, display.getCursorLocation(), "the pointer moved");
  }

  private static boolean gtk4() {
    return "1".equals(System.getenv("SWT_GTK4"));
  }

  private static Event mouse(int type, Point at, int button) {
    Event event = new Event();
    event.type = type;
    event.x = at.x;
    event.y = at.y;
    event.button = button;
    return event;
  }

  private static Event key(int type, int keyCode, int character) {
    Event event = new Event();
    event.type = type;
    event.keyCode = keyCode;
    event.character = (char) character;
    return event;
  }

  private static void post(Display display, Event event) {
    assertTrue(display.post(event), "Display.post failed");
    drain(display);
  }

  private static void xtest(Display display, String... args) {
    List<String> command = new ArrayList<String>(List.of("python3", "-I", "-c", XTEST));
    command.addAll(List.of(args));
    int exit;
    try {
      Process python =
          new ProcessBuilder(command)
              .redirectErrorStream(true)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .start();
      exit = python.waitFor();
    } catch (IOException e) {
      exit = -1;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new AssertionError(e);
    }
    assumeTrue(exit == 0, "no python3 with libXtst for posted input");
    drain(display);
  }

  private static void drain(Display display) {
    EventLoop.drain(display, EventLoop.BOUND);
  }
}
