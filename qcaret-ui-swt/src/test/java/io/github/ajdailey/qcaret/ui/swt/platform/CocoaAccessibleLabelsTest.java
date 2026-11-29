package io.github.ajdailey.qcaret.ui.swt.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.ui.swt.EventLoop;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.accessibility.ACC;
import org.eclipse.swt.accessibility.AccessibleActionEvent;
import org.eclipse.swt.accessibility.AccessibleActionListener;
import org.eclipse.swt.accessibility.AccessibleControlEvent;
import org.eclipse.swt.accessibility.AccessibleControlListener;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Widget;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The show-menu action and the tab folder children {@link CocoaAccessibleLabels} adds. The listener
 * cases run on every platform; the cocoa cases send {@code accessibilityPerformAction:} and {@code
 * accessibilityAttributeValue:} to the views, the path VoiceOver and an {@code AXUIElement} client
 * take, and first record what SWT alone answers to {@code target/diagnostics/cocoa-accessible/}.
 * They pin against the Basic preview's {@code AXShowMenu} opening nothing and against pane elements
 * no top-down walk reaches (macOS 27, G2).
 */
@Tag("swt")
class CocoaAccessibleLabelsTest {
  private static final Duration BOUND = Duration.ofSeconds(10);
  private static final String COCOA = "org.eclipse.swt.internal.cocoa.";

  private Display display;
  private Shell shell;
  private final StringBuilder report = new StringBuilder();

  @BeforeEach
  void open() {
    display = new Display();
    shell = new Shell(display);
    shell.setLayout(null);
    shell.setBounds(100, 100, 480, 320);
  }

  @AfterEach
  void close() {
    display.dispose();
  }

  @Test
  void theShowMenuActionSendsAKeyboardMenuDetect() {
    StyledText text = text(shell);
    final int[] detail = {-1};
    text.addListener(
        SWT.MenuDetect,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            detail[0] = event.detail;
            event.doit = false;
          }
        });
    AccessibleActionListener listener = CocoaAccessibleLabels.showMenu(text);
    AccessibleActionEvent event = new AccessibleActionEvent(text.getAccessible());
    listener.getActionCount(event);
    assertEquals(1, event.count);
    event.index = 0;
    listener.getName(event);
    assertEquals(CocoaAccessibleLabels.SHOW_MENU, event.result);
    event.result = null;
    listener.doAction(event);
    assertEquals(ACC.OK, event.result);
    assertEquals(SWT.MENU_KEYBOARD, detail[0]);
  }

  @Test
  void theFolderListsItsVisibleControlsAfterItsTabsOutsideAxTabs() {
    CTabFolder folder = folder();
    AccessibleControlListener listener = CocoaAccessibleLabels.childControls(folder);
    AccessibleControlEvent children = new AccessibleControlEvent(folder.getAccessible());
    children.childID = ACC.CHILDID_SELF;
    children.detail = 2;
    listener.getChildCount(children);
    assertTrue(children.detail >= CocoaAccessibleLabels.TABS_MARK);
    Object[] tabs = {Integer.valueOf(0), Integer.valueOf(1)};
    children.children = tabs;
    listener.getChildren(children);
    assertArrayEquals(tabs, children.children, "AXTabs keeps the tabs alone");
    children.detail = ACC.VISIBLE;
    listener.getChildren(children);
    List<Object> expected = new ArrayList<Object>();
    expected.add(Integer.valueOf(0));
    expected.add(Integer.valueOf(1));
    for (Control child : folder.getChildren()) {
      if (child.getVisible()) {
        expected.add(child.getAccessible());
      }
    }
    assertTrue(expected.size() > 2);
    assertArrayEquals(expected.toArray(), children.children);
  }

  @Test
  void axShowMenuOpensASetMenuOnlyControlsMenu() {
    assumeTrue(RunningPlatform.COCOA, "AXShowMenu is a cocoa action");
    StyledText text = text(shell);
    text.setBounds(10, 10, 300, 200);
    final Menu menu = new Menu(text);
    new MenuItem(menu, SWT.PUSH).setText("Copy");
    text.setMenu(menu);
    final int[] shown = {0};
    final Point[] at = {null};
    menu.addListener(
        SWT.Show,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            shown[0]++;
            display.timerExec(
                300,
                new Runnable() {
                  @Override
                  public void run() {
                    if (!menu.isDisposed()) {
                      menu.setVisible(false);
                    }
                  }
                });
          }
        });
    text.addListener(
        SWT.MenuDetect,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            at[0] = new Point(event.x, event.y);
            report.append("MenuDetect detail ").append(event.detail).append('\n');
          }
        });
    shell.open();
    text.setFocus();
    settle(1000);
    long view = viewId(text);
    report.append("SWT alone: actions ").append(actionNames(view)).append('\n');
    send(view, "accessibilityPerformAction:", nsString(CocoaAccessibleLabels.SHOW_MENU));
    settle(2000);
    report.append("SWT alone: shown ").append(shown[0]).append('\n');
    shown[0] = 0;
    at[0] = null;
    new CocoaAccessibleLabels().openMenuOnAction(text);
    report.append("with the action: actions ").append(actionNames(view)).append('\n');
    send(view, "accessibilityPerformAction:", nsString(CocoaAccessibleLabels.SHOW_MENU));
    EventLoop.runUntil(display, shownOnce(shown), BOUND);
    report.append("with the action: shown ").append(shown[0]).append(" at ").append(at[0]);
    save("show-menu");
    assertEquals(1, shown[0], report.toString());
    Point caret = text.toDisplay(text.getLocationAtOffset(text.getCaretOffset()));
    assertEquals(caret.y + text.getLineHeight(), at[0].y, report.toString());
  }

  @Test
  void aTopDownWalkFromTheFolderReachesTheSelectedTabsText() {
    assumeTrue(RunningPlatform.COCOA, "AXChildren is a cocoa attribute");
    CTabFolder folder = folder();
    StyledText selected =
        (StyledText) ((Composite) folder.getSelection().getControl()).getChildren()[0];
    shell.open();
    settle(1000);
    long view = viewId(folder);
    long target = viewId(selected);
    report.append("SWT alone: reached ").append(reaches(view, target, 0)).append('\n');
    new CocoaAccessibleLabels().listChildControls(folder);
    boolean reached = reaches(view, target, 0);
    long tabs = attribute(view, "AXTabs");
    long tabCount = tabs == 0 ? 0 : send(tabs, "count", 0);
    report
        .append("with the listing: reached ")
        .append(reached)
        .append(", AXTabs ")
        .append(tabCount);
    save("folder-children");
    assertTrue(reached, report.toString());
    assertEquals(2, tabCount, report.toString());
  }

  private CTabFolder folder() {
    CTabFolder folder = new CTabFolder(shell, SWT.TOP | SWT.FLAT);
    folder.setBounds(10, 10, 440, 260);
    for (int i = 0; i < 2; i++) {
      CTabItem item = new CTabItem(folder, SWT.NONE);
      item.setText("tab " + i);
      Composite frame = new Composite(folder, SWT.NONE);
      frame.setLayout(new FillLayout());
      text(frame);
      item.setControl(frame);
    }
    folder.setSelection(0);
    return folder;
  }

  private static StyledText text(Composite parent) {
    StyledText text = new StyledText(parent, SWT.MULTI | SWT.READ_ONLY | SWT.WRAP);
    text.setText("one\ntwo\nthree");
    text.setSelection(4);
    return text;
  }

  private static BooleanSupplier shownOnce(final int[] shown) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return shown[0] > 0;
      }
    };
  }

  /** Reports whether a walk of {@code AXChildren} from an element reaches the target, depth 12. */
  private boolean reaches(long element, long target, int depth) {
    if (element == target) {
      return true;
    }
    if (depth > 12) {
      return false;
    }
    long children = attribute(element, "AXChildren");
    long count = children == 0 ? 0 : send(children, "count", 0);
    for (long i = 0; i < count; i++) {
      if (reaches(send(children, "objectAtIndex:", i), target, depth + 1)) {
        return true;
      }
    }
    return false;
  }

  private String actionNames(long view) {
    long names = send(view, "accessibilityActionNames", 0);
    long count = names == 0 ? 0 : send(names, "count", 0);
    List<String> list = new ArrayList<String>();
    for (long i = 0; i < count; i++) {
      list.add(string(send(names, "objectAtIndex:", i)));
    }
    return list.toString();
  }

  private void settle(long millis) {
    final long until = System.nanoTime() + Duration.ofMillis(millis).toNanos();
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return System.nanoTime() > until;
          }
        },
        BOUND);
  }

  private void save(String name) {
    try {
      Path dir = Files.createDirectories(Path.of("target", "diagnostics", "cocoa-accessible"));
      Files.writeString(dir.resolve(name + ".txt"), report.toString(), StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  private static long attribute(long element, String name) {
    return send(element, "accessibilityAttributeValue:", nsString(name));
  }

  private static long viewId(Control control) {
    try {
      Field view = Control.class.getDeclaredField("view");
      view.setAccessible(true);
      return id(view.get(control));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static long nsString(String value) {
    try {
      Class<?> type = Class.forName(COCOA + "NSString", false, Widget.class.getClassLoader());
      return id(type.getMethod("stringWith", String.class).invoke(null, value));
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static String string(long id) {
    try {
      Class<?> type = Class.forName(COCOA + "NSString", false, Widget.class.getClassLoader());
      Object string = type.getConstructor(long.class).newInstance(id);
      return (String) type.getMethod("getString").invoke(string);
    } catch (ReflectiveOperationException e) {
      throw new AssertionError(e);
    }
  }

  private static long id(Object object) throws ReflectiveOperationException {
    Class<?> id = Class.forName(COCOA + "id", false, Widget.class.getClassLoader());
    return id.getField("id").getLong(object);
  }

  /** Sends a selector with no argument, or with one when it ends in a colon. */
  private static long send(long id, String selector, long arg) {
    try {
      Class<?> os = Class.forName(COCOA + "OS", false, Widget.class.getClassLoader());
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
}
