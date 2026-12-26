package io.github.ajdailey.qcaret.ui.swt.platform;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.accessibility.Accessible;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Scrollable;
import org.eclipse.swt.widgets.Widget;

/**
 * Cocoa calls for the macOS accessibility, menu and print tests, through SWT's internal {@code
 * org.eclipse.swt.internal.cocoa} classes by reflection: views, {@code objc_msgSend}, strings,
 * window frames in display coordinates, a scroll view's print, and the SWT fields the diagnostics
 * read. Call on the UI thread of a cocoa Display.
 */
public final class CocoaObjc {
  private static final String COCOA = "org.eclipse.swt.internal.cocoa.";

  private CocoaObjc() {}

  /** Returns a control's view. */
  public static long view(Control control) {
    try {
      Field view = Control.class.getDeclaredField("view");
      view.setAccessible(true);
      return id(view.get(control));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /**
   * Draws a scrollable control's {@code NSScrollView} into a GC, as {@code Control.print} draws the
   * control's own view, so a table's or tree's header and the scroll position show.
   *
   * @param control a control with a scroll view
   * @param gc the GC to draw into
   */
  public static void printFrame(Scrollable control, GC gc) {
    try {
      Field field = Scrollable.class.getDeclaredField("scrollView");
      field.setAccessible(true);
      Object scrollView = field.get(control);
      Object bounds = scrollView.getClass().getMethod("bounds").invoke(scrollView);
      Object context = GC.class.getField("handle").get(gc);
      scrollView
          .getClass()
          .getMethod("displayRectIgnoringOpacity", bounds.getClass(), context.getClass())
          .invoke(scrollView, bounds, context);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /** Returns an accessibility attribute's value of an element. */
  static long attribute(long element, String name) {
    return send(element, "accessibilityAttributeValue:", nsString(name));
  }

  /** Returns an accessibility attribute's string value, or null. */
  static String stringAttribute(long element, String name) {
    long value = attribute(element, name);
    return value == 0 ? null : string(value);
  }

  /** Returns the names an element's {@code accessibilityActionNames} lists. */
  public static List<String> actionNames(long element) {
    long names = send(element, "accessibilityActionNames", 0);
    long count = names == 0 ? 0 : send(names, "count", 0);
    List<String> list = new ArrayList<String>();
    for (long i = 0; i < count; i++) {
      list.add(string(send(names, "objectAtIndex:", i)));
    }
    return list;
  }

  /** Returns an element's {@code AXChildren}. */
  public static List<Long> children(long element) {
    long children = attribute(element, "AXChildren");
    long count = children == 0 ? 0 : send(children, "count", 0);
    List<Long> list = new ArrayList<Long>();
    for (long i = 0; i < count; i++) {
      list.add(Long.valueOf(send(children, "objectAtIndex:", i)));
    }
    return list;
  }

  /** Returns an element's {@code accessibilityActionDescription:} of an action name, or null. */
  public static String actionDescription(long element, String action) {
    long description = send(element, "accessibilityActionDescription:", nsString(action));
    return description == 0 ? null : string(description);
  }

  /** Sends {@code accessibilityPerformAction:} with an action name. */
  public static void perform(long element, String action) {
    send(element, "accessibilityPerformAction:", nsString(action));
  }

  /** Returns the windows {@code NSApp.windows} lists. */
  public static List<Long> windows() {
    try {
      Class<?> type = cocoa("NSApplication");
      long app = id(type.getMethod("sharedApplication").invoke(null));
      long windows = send(app, "windows", 0);
      long count = windows == 0 ? 0 : send(windows, "count", 0);
      List<Long> list = new ArrayList<Long>();
      for (long i = 0; i < count; i++) {
        list.add(Long.valueOf(send(windows, "objectAtIndex:", i)));
      }
      return list;
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /** Reports whether a window is visible. */
  public static boolean visible(long window) {
    return (send(window, "isVisible", 0) & 0xff) != 0;
  }

  /** Returns an object's class name. */
  public static String className(long id) {
    return string(send(id, "className", 0));
  }

  /** Returns a window's frame in SWT display coordinates, origin at the primary screen's top. */
  public static Rectangle frame(long window) {
    try {
      Object wrapped = cocoa("NSWindow").getConstructor(long.class).newInstance(window);
      Object rect = wrapped.getClass().getMethod("frame").invoke(wrapped);
      double x = rect.getClass().getField("x").getDouble(rect);
      double y = rect.getClass().getField("y").getDouble(rect);
      double width = rect.getClass().getField("width").getDouble(rect);
      double height = rect.getClass().getField("height").getDouble(rect);
      double top = primaryHeight() - (y + height);
      return new Rectangle(
          (int) Math.round(x),
          (int) Math.round(top),
          (int) Math.round(width),
          (int) Math.round(height));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /** Returns the window of a view. */
  public static long window(long view) {
    return send(view, "window", 0);
  }

  /** Returns {@code Display.lastHandledMenuForEventId}, the event SWT's last menuForEvent took. */
  static long lastMenuEvent(Display display) {
    try {
      Field field = Display.class.getDeclaredField("lastHandledMenuForEventId");
      field.setAccessible(true);
      return field.getLong(display);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /** Removes every accessible action listener of an accessible. */
  static void clearActions(Accessible accessible) {
    try {
      Field field = Accessible.class.getDeclaredField("accessibleActionListeners");
      field.setAccessible(true);
      List<?> listeners = (List<?>) field.get(accessible);
      if (listeners != null) {
        listeners.clear();
      }
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  /** Writes a diagnostics report to {@code target/diagnostics/cocoa-accessible/}. */
  public static void save(String name, CharSequence report) {
    try {
      Path dir = Files.createDirectories(Path.of("target", "diagnostics", "cocoa-accessible"));
      Files.writeString(dir.resolve(name + ".txt"), report.toString(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Sends a selector with no argument, or with one when it ends in a colon. */
  static long send(long id, String selector, long arg) {
    try {
      Class<?> os = cocoa("OS");
      long sel = (long) os.getMethod("sel_registerName", String.class).invoke(null, selector);
      if (selector.endsWith(":")) {
        return (long)
            os.getMethod("objc_msgSend", long.class, long.class, long.class)
                .invoke(null, id, sel, arg);
      }
      return (long) os.getMethod("objc_msgSend", long.class, long.class).invoke(null, id, sel);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  static long nsString(String value) {
    try {
      return id(cocoa("NSString").getMethod("stringWith", String.class).invoke(null, value));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  static String string(long id) {
    try {
      Class<?> type = cocoa("NSString");
      Object string = type.getConstructor(long.class).newInstance(id);
      return (String) type.getMethod("getString").invoke(string);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static double primaryHeight() throws ReflectiveOperationException {
    Object screens = cocoa("NSScreen").getMethod("screens").invoke(null);
    long first = send(id(screens), "objectAtIndex:", 0);
    Object screen = cocoa("NSScreen").getConstructor(long.class).newInstance(first);
    Object rect = screen.getClass().getMethod("frame").invoke(screen);
    return rect.getClass().getField("height").getDouble(rect);
  }

  private static Class<?> cocoa(String name) throws ClassNotFoundException {
    return Class.forName(COCOA + name, false, Widget.class.getClassLoader());
  }

  private static long id(Object object) throws ReflectiveOperationException {
    return cocoa("id").getField("id").getLong(object);
  }
}
