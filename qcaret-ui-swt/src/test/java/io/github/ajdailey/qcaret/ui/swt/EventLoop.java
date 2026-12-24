package io.github.ajdailey.qcaret.ui.swt;

import java.time.Duration;
import java.util.Arrays;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Monitor;
import org.eclipse.swt.widgets.Widget;

/** Drives an SWT event loop in tests until a condition holds, with no fixed sleep. */
public final class EventLoop {
  /** The shared wait bound. A passing test never reaches it. */
  public static final Duration BOUND = Duration.ofSeconds(30);

  private static boolean screenLogged;

  private EventLoop() {}

  /**
   * Dispatches events until the condition holds or the bound passes. A repeating 20 ms timer wakes
   * {@code Display.sleep} so the condition is rechecked without other events. Do not use an empty
   * queue as the condition: the timer queues an event after every sleep, so the condition holds
   * only by chance and the call can run to its bound (measured on QLogg's Windows runners). Use
   * {@link #drain} instead.
   *
   * @param display the Display, on the calling thread
   * @param condition checked between events
   * @param bound the longest wait
   * @return true when the condition held
   */
  public static boolean runUntil(final Display display, BooleanSupplier condition, Duration bound) {
    logScreen(display);
    long deadline = System.nanoTime() + bound.toNanos();
    final boolean[] stop = new boolean[1];
    Runnable wake =
        new Runnable() {
          @Override
          public void run() {
            if (!stop[0] && !display.isDisposed()) {
              display.timerExec(20, this);
            }
          }
        };
    display.timerExec(20, wake);
    try {
      while (!condition.getAsBoolean()) {
        if (System.nanoTime() > deadline || display.isDisposed()) {
          return condition.getAsBoolean();
        }
        if (!display.readAndDispatch()) {
          display.sleep();
        }
      }
      return true;
    } finally {
      stop[0] = true;
    }
  }

  /**
   * Dispatches until no event, timer, idle callback or posted runnable is pending, or the bound
   * passes. A timer or frame callback scheduled for later is not pending, so the drain can end
   * before it fires: wait for its effect with {@link #runUntil}.
   *
   * @param display the Display, on the calling thread
   * @param bound the longest wait
   * @return true when nothing was pending at the end
   */
  public static boolean drain(Display display, Duration bound) {
    long deadline = System.nanoTime() + bound.toNanos();
    while (display.readAndDispatch()) {
      if (System.nanoTime() > deadline) {
        return false;
      }
    }
    return true;
  }

  /**
   * Drains pending events, redraws the control and its children, dispatches until the control or a
   * descendant receives a Paint event, and drains again. A capture taken after it shows the
   * control's state once every queued update has run. Listens through a Display filter, which makes
   * every control send Paint.
   *
   * @param display the Display, on the calling thread
   * @param control the control to paint, visible
   * @param bound the longest wait for each step
   * @return true when the paint arrived
   */
  public static boolean awaitPaint(Display display, final Control control, Duration bound) {
    drain(display, bound);
    final boolean[] painted = new boolean[1];
    Listener filter =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (within(event.widget, control)) {
              painted[0] = true;
            }
          }
        };
    display.addFilter(SWT.Paint, filter);
    try {
      Point size = control.getSize();
      control.redraw(0, 0, size.x, size.y, true);
      boolean arrived =
          runUntil(
              display,
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return painted[0] || control.isDisposed();
                }
              },
              bound);
      drain(display, bound);
      return arrived && painted[0];
    } finally {
      if (!display.isDisposed()) {
        display.removeFilter(SWT.Paint, filter);
      }
    }
  }

  /**
   * Copies a screen area.
   *
   * @param display the Display
   * @param area the area in display coordinates
   * @return the pixels
   */
  public static ImageData screen(Display display, Rectangle area) {
    Image image = new Image(display, area.width, area.height);
    GC gc = new GC(display);
    try {
      gc.copyArea(image, area.x, area.y);
      return image.getImageData();
    } finally {
      gc.dispose();
      image.dispose();
    }
  }

  /**
   * Dispatches until a screen area differs from an earlier copy, or the bound passes. A native
   * pop-up, such as a menu, a combo list or a tooltip, sends no event once drawn, so its pixels are
   * polled.
   *
   * @param display the Display, on the calling thread
   * @param area the area in display coordinates
   * @param before the area's copy from {@link #screen} before the pop-up opened
   * @param bound the longest wait
   * @return true when the area changed
   */
  public static boolean awaitScreenChange(
      final Display display, final Rectangle area, final ImageData before, Duration bound) {
    return runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !Arrays.equals(before.data, screen(display, area).data);
          }
        },
        bound);
  }

  private static boolean within(Widget widget, Control ancestor) {
    if (!(widget instanceof Control)) {
      return false;
    }
    Control control = (Control) widget;
    while (control != null) {
      if (control == ancestor) {
        return true;
      }
      control = control.getParent();
    }
    return false;
  }

  /**
   * Prints the primary monitor's bounds and client area once per test JVM, so a run's log shows the
   * screen its size-dependent tests had.
   */
  private static void logScreen(Display display) {
    if (screenLogged) {
      return;
    }
    screenLogged = true;
    Monitor primary = display.getPrimaryMonitor();
    if (primary != null) {
      System.out.println(
          "Screen: primary monitor "
              + primary.getBounds()
              + ", client area "
              + primary.getClientArea());
    }
  }
}
