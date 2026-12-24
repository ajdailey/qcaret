package io.github.ajdailey.qcaret.ui.swt.platform;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.ui.swt.EventLoop;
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
import org.eclipse.swt.accessibility.AccessibleEvent;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The show-menu action, the tab folder children and the tab frames' group role and name {@link
 * CocoaAccessibleLabels} adds. The listener cases run on every platform; the cocoa cases send
 * {@code accessibilityPerformAction:} and {@code accessibilityAttributeValue:} to the views, the
 * path VoiceOver and an {@code AXUIElement} client take, and first record what SWT alone answers to
 * {@code target/diagnostics/cocoa-accessible/}. They pin against the Basic preview's {@code
 * AXShowMenu} opening nothing, against pane elements no top-down walk reaches, and against a tab's
 * frame read as {@code SWTComposite} (macOS 27, G2).
 */
@Tag("swt")
class CocoaAccessibleLabelsTest {
  private static final Duration BOUND = EventLoop.BOUND;

  /** SWT alone can show no menu for the action; no event says so. */
  private static final Duration NO_MENU = Duration.ofSeconds(2);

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
  void aTabsControlIsNamedByTheTabsText() {
    CTabFolder folder = folder();
    CTabItem item = folder.getItem(0);
    item.setText("a && b");
    Composite other = new Composite(folder, SWT.NONE);
    AccessibleEvent event = new AccessibleEvent(folder.getAccessible());
    event.childID = ACC.CHILDID_SELF;
    CocoaAccessibleLabels.tabName(folder, item.getControl()).getName(event);
    assertEquals("a & b", event.result);
    event.result = null;
    CocoaAccessibleLabels.tabName(folder, item.getControl()).getDescription(event);
    assertEquals("a & b", event.result);
    event.result = null;
    CocoaAccessibleLabels.tabName(folder, other).getName(event);
    assertNull(event.result, "a control no tab holds keeps its name");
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
            final long deadline = System.nanoTime() + BOUND.toNanos();
            // The menu's tracking loop runs timers; close the menu once its window shows.
            display.timerExec(
                20,
                new Runnable() {
                  @Override
                  public void run() {
                    if (!menuShown() && System.nanoTime() < deadline) {
                      display.timerExec(20, this);
                    } else if (!menu.isDisposed()) {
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
    ready(text);
    long view = CocoaObjc.view(text);
    report.append("SWT alone: actions ").append(CocoaObjc.actionNames(view)).append('\n');
    CocoaObjc.perform(view, CocoaAccessibleLabels.SHOW_MENU);
    EventLoop.runUntil(display, shownOnce(shown), NO_MENU);
    awaitMenuGone();
    report.append("SWT alone: shown ").append(shown[0]).append('\n');
    shown[0] = 0;
    at[0] = null;
    new CocoaAccessibleLabels().openMenuOnAction(text);
    report.append("with the action: actions ").append(CocoaObjc.actionNames(view)).append('\n');
    CocoaObjc.perform(view, CocoaAccessibleLabels.SHOW_MENU);
    EventLoop.runUntil(display, shownOnce(shown), BOUND);
    report.append("with the action: shown ").append(shown[0]).append(" at ").append(at[0]);
    CocoaObjc.save("show-menu", report);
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
    assertTrue(EventLoop.awaitPaint(display, shell, BOUND), "the shell paints");
    long view = CocoaObjc.view(folder);
    long target = CocoaObjc.view(selected);
    long frame = CocoaObjc.view(folder.getSelection().getControl());
    report.append("SWT alone: reached ").append(reaches(view, target, 0)).append('\n');
    new CocoaAccessibleLabels().listChildControls(folder);
    boolean reached = reaches(view, target, 0);
    String role = CocoaObjc.stringAttribute(frame, "AXRole");
    String description = CocoaObjc.stringAttribute(frame, "AXDescription");
    long tabs = CocoaObjc.attribute(view, "AXTabs");
    long tabCount = tabs == 0 ? 0 : CocoaObjc.send(tabs, "count", 0);
    report
        .append("with the listing: reached ")
        .append(reached)
        .append(", AXTabs ")
        .append(tabCount)
        .append(", frame ")
        .append(role)
        .append(" \"")
        .append(description)
        .append("\" (")
        .append(CocoaObjc.stringAttribute(frame, "AXRoleDescription"))
        .append(')');
    CocoaObjc.save("folder-children", report);
    assertTrue(reached, report.toString());
    assertEquals(2, tabCount, report.toString());
    assertEquals("AXGroup", role, report.toString());
    assertEquals("tab 0", description, report.toString());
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
    long children = CocoaObjc.attribute(element, "AXChildren");
    long count = children == 0 ? 0 : CocoaObjc.send(children, "count", 0);
    for (long i = 0; i < count; i++) {
      if (reaches(CocoaObjc.send(children, "objectAtIndex:", i), target, depth + 1)) {
        return true;
      }
    }
    return false;
  }

  /** Waits for focus in a control and a paint of the shell. */
  private void ready(final Control control) {
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return control.isFocusControl();
              }
            },
            BOUND),
        "focus in " + control);
    assertTrue(EventLoop.awaitPaint(display, shell, BOUND), "the shell paints");
  }

  private void awaitMenuGone() {
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return !menuShown();
              }
            },
            BOUND),
        "the menu window closes");
  }

  /** Returns whether a visible window other than the shell's has a menu class name. */
  private boolean menuShown() {
    long own = CocoaObjc.window(CocoaObjc.view(shell));
    for (Long window : CocoaObjc.windows()) {
      long id = window.longValue();
      if (id != own && CocoaObjc.visible(id) && CocoaObjc.className(id).contains("Menu")) {
        return true;
      }
    }
    return false;
  }
}
