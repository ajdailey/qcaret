package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.ResultsInput;
import io.github.ajdailey.qcaret.app.view.SearchForm;
import io.github.ajdailey.qcaret.app.view.SearchScope;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.CocoaObjc;
import io.github.ajdailey.qcaret.ui.swt.platform.KeyboardMenu;
import io.github.ajdailey.qcaret.ui.swt.platform.MenuBehavior;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import io.github.ajdailey.qcaret.ui.swt.platform.RunningPlatform;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Keyboard menus in a real window on the macOS runners only: {@code AXShowMenu} on the editor and
 * the Basic preview shows the menu's top left at the caret line's bottom left; the editor, with the
 * pointer off the window, and the Search Results, Bookmarks and Workspace Browser rows list the
 * action, and three calls in a row each open the menu; on Bookmarks and the Browser ten rapid calls
 * follow, each menu at the selected row's {@link KeyboardMenu#below}. Every file tab lists QCaret's
 * {@code AXShowMenu} as its only action, described as {@code ACCESSIBLE_SHOW_MENU}, and the
 * selected tab's action opens its menu below it; an unselected tab's selects that tab and opens its
 * menu below it. The menu's place is read from its window in {@code NSApp.windows} while it tracks.
 * Each case records the requested point, AppKit's rise above it, and every window frame to {@code
 * target/diagnostics/cocoa-accessible/}. Pins against menus whose top sat 34 pt above the caret
 * line's bottom, a results menu that opened on some calls only, an editor menu that opened only
 * with the pointer over the text, Bookmarks and Browser menus that opened on about half the calls,
 * a results menu about 10 pt above a row the table scrolled 9 pt to show, and a tab whose only
 * action, an undescribed {@code AXPress}, VoiceOver named "action 1" (macOS 27, G2), and an
 * unselected tab whose action opened the selected tab's menu (G2 rc2).
 */
@Tag("swt")
class CocoaWindowMenuTest {
  private static final Duration BOUND = Duration.ofSeconds(30);
  private static final String SHOW_MENU = "AXShowMenu";
  private static final int CALLS = 3;
  private static final int RAPID_CALLS = 10;
  private static final int TOP_SLACK = 2;
  private static final int LEFT_SLACK = 8;

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
  private final StringBuilder report = new StringBuilder();

  @BeforeEach
  void open() throws Exception {
    assumeTrue(RunningPlatform.COCOA, "AXShowMenu and NSApp.windows are cocoa");
    Files.createDirectories(temp.resolve("conf"));
    display = new Display();
    workers =
        new Workers(
            2,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failure.set(error);
              }
            });
    window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    controller =
        new ApplicationController(
            workers,
            new SwtUiDispatcher(display),
            window,
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf"))),
            Preferences.DEFAULTS,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(Runtime.getRuntime().maxMemory(), 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    window.attach(controller);
    window.place(new WindowGeometry.Request(null, null, 900, 600), null);
    window.open();
    painted(window.shell());
    report.append("macOS ").append(System.getProperty("os.version")).append('\n');
  }

  @AfterEach
  void close() {
    if (display == null) {
      return;
    }
    try {
      controller.documents().dispose();
      workers.close();
    } finally {
      display.dispose();
      assertNull(failure.get());
    }
  }

  @Test
  void theEditorsKeyboardMenuShowsAtTheCaretLinesBottom() throws Exception {
    openFile("lines.txt", "one\ntwo\nthree\nfour\n");
    controller.documents().activeEditor().selectFromView(8, 8);
    StyledText text = window.activeText();
    caretAt(text, 8);
    focus(text);
    boolean placed = placed("editor", below(text), CocoaObjc.view(text));
    CocoaObjc.save("window-editor-menu-place", report);
    assertTrue(placed, report.toString());
  }

  @Test
  void theEditorsShowMenuActionOpensAtTheCaretWithThePointerOffTheWindow() throws Exception {
    openFile("pointer.txt", "one\ntwo\nthree\nfour\n");
    controller.documents().activeEditor().selectFromView(8, 8);
    StyledText text = window.activeText();
    caretAt(text, 8);
    focus(text);
    final Point off = offWindow();
    display.setCursorLocation(off);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return display.getCursorLocation().equals(off);
          }
        },
        "the pointer at " + off);
    long view = CocoaObjc.view(text);
    List<String> actions = CocoaObjc.actionNames(view);
    report.append("actions ").append(actions).append(", pointer at ").append(off).append('\n');
    int opened = 0;
    for (int i = 0; i < CALLS; i++) {
      Point pointer = display.getCursorLocation();
      report.append("call ").append(i + 1).append(", pointer ").append(pointer).append(": ");
      assertFalse(window.shell().getBounds().contains(pointer), report.toString());
      opened += placed("editor", below(text), view) ? 1 : 0;
      EventLoop.drain(display, BOUND);
    }
    CocoaObjc.save("window-editor-show-menu-pointer-off", report);
    assertTrue(actions.contains(SHOW_MENU), report.toString());
    assertEquals(CALLS, opened, report.toString());
  }

  @Test
  void thePreviewsKeyboardMenuShowsAtTheCaretLinesBottom() throws Exception {
    controller.loadGrammars();
    openFile("notes.md", "# Title\n\nPreview one\n\nPreview two\n\nPreview three\n");
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return controller.documents().activeMarkdown();
          }
        },
        "Markdown tab");
    controller.execute(CommandId.MARKDOWN_SPLIT);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.activePreview() != null
                && window.activePreview().text().getLineCount() > 3;
          }
        },
        "the preview");
    StyledText text = window.activePreview().text();
    int line = text.getOffsetAtLine(2);
    text.setSelection(line, line + 4);
    focus(text);
    boolean placed = placed("preview", below(text), CocoaObjc.view(text));
    CocoaObjc.save("window-preview-menu-place", report);
    assertTrue(placed, report.toString());
  }

  @Test
  void searchResultsListsTheShowMenuActionAndOpensOnEachCall() throws Exception {
    Table table = searchResults(1);
    table.setSelection(1);
    table.notifyListeners(SWT.Selection, new Event());
    focus(table);
    long view = CocoaObjc.view(table);
    List<String> actions = CocoaObjc.actionNames(view);
    report.append("actions ").append(actions).append('\n');
    int opened = 0;
    for (int i = 0; i < CALLS; i++) {
      Rectangle frame = showMenu(view);
      report.append("call ").append(i + 1).append(": menu window ").append(frame).append('\n');
      opened += frame == null ? 0 : 1;
      EventLoop.drain(display, BOUND);
    }
    CocoaObjc.save("window-results-show-menu", report);
    assertTrue(actions.contains(SHOW_MENU), report.toString());
    assertEquals(CALLS, opened, report.toString());
  }

  @Test
  void bookmarksListsTheShowMenuActionAndOpensAtTheRowOnEachCall() throws Exception {
    openFile("marks.txt", "zero\none\ntwo\nthree\n");
    for (int line = 1; line <= 3; line++) {
      int offset = controller.documents().activeEditor().document().text().offsetOfLine(line);
      controller.documents().activeEditor().selectFromView(offset, offset);
      controller.execute(CommandId.TOGGLE_BOOKMARK);
    }
    controller.execute(CommandId.BOOKMARKS_LIST);
    final Table table = window.bookmarksDock().table();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return table.getItemCount() == 3;
          }
        },
        "three bookmarks");
    table.setSelection(1);
    table.notifyListeners(SWT.Selection, new Event());
    focus(table);
    int opened = opensAtTheRow("bookmarks", CocoaObjc.view(table), KeyboardMenu.below(table));
    CocoaObjc.save("window-bookmarks-show-menu", report);
    assertEquals(CALLS + RAPID_CALLS, opened, report.toString());
  }

  @Test
  void theWorkspaceBrowserListsTheShowMenuActionAndOpensAtTheRowOnEachCall() throws Exception {
    Path root = Files.createDirectories(temp.resolve("ws"));
    for (String name : List.of("a.txt", "b.txt", "c.txt")) {
      Files.writeString(root.resolve(name), "mock\n");
    }
    final Path real = root.toRealPath();
    controller.workspace().set(real);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return real.equals(controller.workspace().root());
          }
        },
        "workspace set");
    controller.execute(CommandId.WORKSPACE_BROWSER);
    final Tree tree = window.workspaceDock().tree();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return tree.getItemCount() == 3;
          }
        },
        "three rows");
    TreeItem row = tree.getItem(1);
    tree.setSelection(row);
    tree.notifyListeners(SWT.Selection, new Event());
    focus(tree);
    int opened = opensAtTheRow("browser", CocoaObjc.view(tree), KeyboardMenu.below(tree, row));
    CocoaObjc.save("window-browser-show-menu", report);
    assertEquals(CALLS + RAPID_CALLS, opened, report.toString());
  }

  @Test
  void eachFileTabsShowMenuActionIsDescribedAndOpensTheSelectedTabsMenu() throws Exception {
    openFile("first.txt", "one\n");
    openFile("second.txt", "two\n");
    CTabFolder tabs = window.tabs();
    tabs.setSelection(0);
    tabs.forceFocus();
    focused(tabs);
    painted(tabs);
    List<Long> elements = CocoaObjc.children(CocoaObjc.view(tabs));
    List<List<String>> actions = new ArrayList<List<String>>();
    List<String> descriptions = new ArrayList<String>();
    // AXChildren lists the tabs, then the folder's child controls (listChildControls).
    int count = Math.min(tabs.getItemCount(), elements.size());
    for (int i = 0; i < count; i++) {
      long tab = elements.get(i).longValue();
      actions.add(CocoaObjc.actionNames(tab));
      descriptions.add(CocoaObjc.actionDescription(tab, SHOW_MENU));
    }
    report.append("children ").append(elements.size()).append(", tab actions ").append(actions);
    report.append(", described ").append(descriptions).append('\n');
    CocoaObjc.save("window-file-tab-action-names", report);
    assertEquals(tabs.getItemCount(), count, report.toString());
    for (int i = 0; i < count; i++) {
      assertEquals(List.of(SHOW_MENU), actions.get(i), report.toString());
      assertEquals(UiText.ACCESSIBLE_SHOW_MENU.text(), descriptions.get(i), report.toString());
    }
    boolean placed =
        placed(
            "file tab",
            KeyboardMenu.below(tabs, tabs.getSelection()),
            elements.get(tabs.getSelectionIndex()).longValue());
    CocoaObjc.save("window-file-tab-action-place", report);
    assertTrue(placed, report.toString());
  }

  @Test
  void anUnselectedTabsShowMenuActionSelectsItAndOpensItsMenuBelowIt() throws Exception {
    openFile("first.txt", "one\n");
    openFile("second.txt", "two\n");
    CTabFolder tabs = window.tabs();
    tabs.setSelection(0);
    // VoiceOver acts on a tab while the keyboard focus stays in the editor.
    focus(window.activeText());
    painted(tabs);
    List<Long> elements = CocoaObjc.children(CocoaObjc.view(tabs));
    assertTrue(elements.size() > 1, report.toString());
    Rectangle frame = showMenu(elements.get(1).longValue());
    report.append("selected after the action ").append(tabs.getSelectionIndex());
    report.append(", focus ").append(display.getFocusControl()).append('\n');
    assertEquals(1, tabs.getSelectionIndex(), report.toString());
    assertTrue(tabs.isFocusControl(), report.toString());
    boolean placed = near("unselected file tab", KeyboardMenu.below(tabs, tabs.getItem(1)), frame);
    CocoaObjc.save("window-file-tab-unselected-action", report);
    assertTrue(placed, report.toString());
  }

  @Test
  void aSearchResultsRowPastTheBottomGetsItsMenuBelowTheShownRow() throws Exception {
    // AppKit moves a pop-up menu that would pass the screen's visible bottom up to fit (macOS 15
    // runners: 21 pt with the window centered; 125 pt on a 1024x768 screen with it at the top).
    Rectangle screen = display.getPrimaryMonitor().getClientArea();
    window.shell().setLocation(window.shell().getLocation().x, screen.y);
    painted(window.shell());
    report.append("screen client area ").append(screen).append('\n');
    Table table = searchResults(200);
    Rectangle frame = table.getBounds();
    int bottom =
        table.toControl(
                table
                    .getParent()
                    .toDisplay(frame.x, frame.y + frame.height - table.getBorderWidth()))
            .y;
    TableItem row = null;
    for (int y = bottom - 1; row == null && y > bottom - 200; y--) {
      row = table.getItem(new Point(20, y));
    }
    assertTrue(row != null, "a row above the visible bottom " + bottom);
    Rectangle shown = row.getBounds(0);
    if (shown.y + table.getItemHeight() <= bottom + 1) {
      row = table.getItem(table.indexOf(row) + 1);
    }
    Rectangle cut = row.getBounds(0);
    assertTrue(
        cut.y + table.getItemHeight() > bottom + 1,
        "row " + cut + " past the visible bottom " + bottom);
    table.select(table.indexOf(row));
    table.notifyListeners(SWT.Selection, new Event());
    focus(table);
    Rectangle before = row.getBounds(0);
    report
        .append("row ")
        .append(table.indexOf(row))
        .append(" display bottom before ")
        .append(table.toDisplay(before.x, before.y + before.height))
        .append(", table bottom ")
        .append(table.getParent().toDisplay(frame.x, frame.y + frame.height))
        .append('\n');
    Rectangle menu = showMenu(CocoaObjc.view(table));
    Point expected = KeyboardMenu.below(table);
    assertTrue(menu != null, report.toString());
    boolean fits = expected.y + menu.height <= screen.y + screen.height;
    boolean near = atThePoint(menu, expected, screen);
    report
        .append("results: expected ")
        .append(expected)
        .append(", menu window ")
        .append(menu)
        .append(
            fits ? ", fits below: top at the point" : ", passes the screen: moved up, on screen")
        .append(near ? "" : " FAR")
        .append('\n');
    CocoaObjc.save("window-results-scrolled-row-menu", report);
    assertTrue(near, report.toString());
  }

  /**
   * Runs a search over files that each hold one match and returns the Search Results table once it
   * ends: one set row, then one collapsed group row per file.
   */
  private Table searchResults(int files) throws Exception {
    Path tree = Files.createDirectories(temp.resolve("tree"));
    for (int i = 0; i < files; i++) {
      Files.writeString(tree.resolve(String.format("f%03d.txt", i)), "key " + i + "\n");
    }
    final ResultsInput results = controller.search();
    controller
        .search()
        .run(
            new SearchForm(
                "key",
                false,
                true,
                false,
                SearchScope.TREE,
                tree.toString(),
                "",
                "",
                false,
                "",
                List.of(),
                List.of(),
                List.of()));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return results.setCount() == 1 && !results.running(0);
          }
        },
        "search ends");
    Table table = window.resultsDock().table();
    painted(table);
    return table;
  }

  /**
   * Checks that a view lists {@code AXShowMenu}, performs it three times with a drain of pending
   * events between calls and ten times without one, and returns how many calls showed the menu at a
   * row's point.
   */
  private int opensAtTheRow(String label, long view, Point expected) {
    List<String> actions = CocoaObjc.actionNames(view);
    report.append(label).append(" actions ").append(actions).append('\n');
    assertTrue(actions.contains(SHOW_MENU), report.toString());
    Rectangle screen = display.getPrimaryMonitor().getClientArea();
    int opened = 0;
    for (int i = 0; i < CALLS + RAPID_CALLS; i++) {
      Rectangle menu = showMenu(view);
      boolean near = menu != null && atThePoint(menu, expected, screen);
      report
          .append("call ")
          .append(i + 1)
          .append(": expected ")
          .append(expected)
          .append(", menu window ")
          .append(menu)
          .append(near ? "" : " FAR")
          .append('\n');
      opened += near ? 1 : 0;
      if (i < CALLS) {
        EventLoop.drain(display, BOUND);
      }
    }
    return opened;
  }

  /**
   * Returns whether a menu's top left sits at a point or, when the menu passes the screen's visible
   * bottom and AppKit moves it up to fit, above the point and on screen.
   */
  private static boolean atThePoint(Rectangle menu, Point expected, Rectangle screen) {
    int screenBottom = screen.y + screen.height;
    boolean fits = expected.y + menu.height <= screenBottom;
    return Math.abs(menu.x - expected.x) <= LEFT_SLACK
        && (fits
            ? Math.abs(menu.y - expected.y) <= TOP_SLACK
            : menu.y < expected.y && menu.y >= screen.y && menu.y + menu.height <= screenBottom);
  }

  /** Performs {@code AXShowMenu} once and checks the menu's top left against a point. */
  private boolean placed(String label, Point expected, long view) {
    return near(label, expected, showMenu(view));
  }

  /** Checks a menu window's top left against a point and records both. */
  private boolean near(String label, Point expected, Rectangle frame) {
    Point requested = MenuBehavior.PLATFORM.popupLocation(expected);
    boolean near =
        frame != null
            && Math.abs(frame.x - expected.x) <= LEFT_SLACK
            && Math.abs(frame.y - expected.y) <= TOP_SLACK;
    report
        .append(label)
        .append(": expected ")
        .append(expected)
        .append(", requested ")
        .append(requested)
        .append(", menu window ")
        .append(frame);
    if (frame != null) {
      report
          .append(", rise above the requested point ")
          .append(requested.y - frame.y)
          .append(", top - expected ")
          .append(frame.y - expected.y);
    }
    report.append(near ? "" : " FAR").append('\n');
    return near;
  }

  /**
   * Performs {@code AXShowMenu} on a view and returns the frame of the menu's window, read while
   * the menu tracks once a visible menu-class window is listed, or null when no menu showed. Waits
   * for the menu window to close before returning.
   */
  private Rectangle showMenu(long view) {
    final Rectangle[] frame = {null};
    final int[] state = {0};
    Listener show =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (!(event.widget instanceof Menu menu) || state[0] != 0) {
              return;
            }
            state[0] = 1;
            final long deadline = System.nanoTime() + BOUND.toNanos();
            // The menu's tracking loop runs timers; poll for its window there.
            display.timerExec(
                20,
                new Runnable() {
                  @Override
                  public void run() {
                    if (!menuShown() && System.nanoTime() < deadline) {
                      display.timerExec(20, this);
                      return;
                    }
                    frame[0] = menuWindow();
                    state[0] = 2;
                    if (!menu.isDisposed()) {
                      menu.setVisible(false);
                    }
                  }
                });
          }
        };
    display.addFilter(SWT.Show, show);
    try {
      CocoaObjc.perform(view, SHOW_MENU);
      EventLoop.runUntil(
          display,
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return state[0] == 2;
            }
          },
          BOUND);
    } finally {
      display.removeFilter(SWT.Show, show);
    }
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !menuShown();
          }
        },
        "the menu window closes");
    return frame[0];
  }

  /** Returns whether a visible window other than the main window has a menu class name. */
  private boolean menuShown() {
    long own = CocoaObjc.window(CocoaObjc.view(window.shell()));
    for (Long each : CocoaObjc.windows()) {
      long id = each.longValue();
      if (id != own && CocoaObjc.visible(id) && CocoaObjc.className(id).contains("Menu")) {
        return true;
      }
    }
    return false;
  }

  /** Returns the frame of the visible window that is not the main window, a menu's by class. */
  private Rectangle menuWindow() {
    long own = CocoaObjc.window(CocoaObjc.view(window.shell()));
    Rectangle found = null;
    boolean menuClass = false;
    for (Long each : CocoaObjc.windows()) {
      long id = each.longValue();
      boolean visible = CocoaObjc.visible(id);
      String name = CocoaObjc.className(id);
      Rectangle frame = CocoaObjc.frame(id);
      report.append("  window ").append(name).append(' ').append(frame);
      report.append(visible ? " visible" : "").append(id == own ? " shell" : "").append('\n');
      if (visible && id != own && (!menuClass || name.contains("Menu"))) {
        menuClass = name.contains("Menu");
        found = frame;
      }
    }
    return found;
  }

  /** Returns a point on the primary monitor outside the main window, beside, below or above it. */
  private Point offWindow() {
    Rectangle screen = display.getPrimaryMonitor().getClientArea();
    Rectangle shell = window.shell().getBounds();
    Point[] candidates = {
      new Point(shell.x + shell.width + 40, shell.y + 40),
      new Point(shell.x + 40, shell.y + shell.height + 40),
      new Point(shell.x - 40, shell.y + 40),
      new Point(shell.x + 40, shell.y - 40)
    };
    for (Point candidate : candidates) {
      if (screen.contains(candidate)) {
        return candidate;
      }
    }
    return new Point(screen.x + screen.width - 2, screen.y + screen.height - 2);
  }

  /** Returns the caret line's bottom left, where a keyboard menu's top left belongs. */
  private static Point below(StyledText text) {
    int caret = text.getCaretOffset();
    Point at = text.getLocationAtOffset(caret);
    return text.toDisplay(at.x, at.y + text.getLineHeight(caret));
  }

  private void openFile(String name, String content) throws Exception {
    Path file = Files.writeString(temp.resolve(name), content, StandardCharsets.UTF_8);
    final int before = window.tabs().getItemCount();
    controller.documents().open(List.of(file));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.tabs().getItemCount() == before + 1
                && controller.documents().loading() == 0;
          }
        },
        "open " + name);
    painted(window.shell());
  }

  private void await(BooleanSupplier condition, String what) {
    assertTrue(EventLoop.runUntil(display, condition, BOUND), what);
  }

  private void painted(Control control) {
    assertTrue(EventLoop.awaitPaint(display, control, BOUND), "a paint of " + control);
  }

  private void focused(final Control control) {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return control.isFocusControl();
          }
        },
        "focus in " + control);
  }

  /** Focuses a control, then waits for the focus and a paint of the control. */
  private void focus(Control control) {
    control.setFocus();
    focused(control);
    painted(control);
  }

  private void caretAt(final StyledText text, final int offset) {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return text.getCaretOffset() == offset;
          }
        },
        "the caret at " + offset);
  }
}
