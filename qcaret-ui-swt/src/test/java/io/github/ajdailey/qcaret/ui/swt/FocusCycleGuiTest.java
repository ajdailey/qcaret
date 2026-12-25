package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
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
import io.github.ajdailey.qcaret.app.view.MarkdownViewMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.markdown.MarkdownPane;
import io.github.ajdailey.qcaret.ui.swt.platform.AccessibleName;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.io.IOException;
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
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Focus Next Region and Focus Previous Region in a real window: every region in order each way with
 * a split tab and the four docks shown, two moves in one event-loop turn, the editor and the file
 * tab row alone without docks, a Markdown preview in Split and in Preview, an arrow key on the
 * focused file tab row, F6 and Shift+F6 posted as keys, each twice with no wait between, Shift+F10
 * on the file tab row opening its selected tab's menu, a click on another tab focusing its editor
 * from the tab row and from a dock, and a tab shown again focusing its last-focused split half.
 * Each dock's list carries the dock's accessible name. {@link WindowFocusCycle} skips a tab row
 * with no tab and a hidden, disabled or zero-size control, selects the first row of a list it
 * focuses with rows and no selection, and counts from a {@link PendingFocus} area until a FocusIn
 * outside it; a FocusIn inside nested pending areas drops the innermost one and every older one.
 */
@Tag("swt")
class FocusCycleGuiTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  @AfterEach
  void close() {
    try {
      if (controller != null) {
        controller.quit();
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.shell().isDisposed();
              }
            },
            BOUND);
      }
    } finally {
      if (display != null && !display.isDisposed()) {
        display.dispose();
      }
      assertNull(failure.get());
    }
  }

  @Test
  void focusRegionCommandsVisitEveryShownRegionInOrderEachWay() throws IOException {
    openWindow();
    openFile("one.txt", "mock line a\nmock line b\n");
    openFile("two.md", "# Mock title\n\n## Mock part\n");
    controller.execute(CommandId.SPLIT_HORIZONTAL);
    controller.workspace().set(temp.toRealPath());
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return controller.workspace().root() != null;
          }
        },
        "workspace set");
    controller.execute(CommandId.WORKSPACE_BROWSER);
    controller.execute(CommandId.SEARCH_RESULTS);
    controller.execute(CommandId.BOOKMARKS_LIST);
    controller.execute(CommandId.MARKDOWN_OUTLINE);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.workspaceShown()
                && window.resultsShown()
                && window.bookmarksShown()
                && window.outlineShown();
          }
        },
        "every dock shown");
    // Markdown opens in Split under the default preferences, so the preview is a stop.
    focusFirst(window.activeEditors().get(0).text());
    List<String> forward = new ArrayList<String>();
    for (int i = 0; i < 8; i++) {
      forward.add(move(CommandId.FOCUS_NEXT_REGION));
    }
    assertEquals(
        List.of(
            "editor 2",
            "preview",
            "file tabs",
            "workspace",
            "results",
            "bookmarks",
            "outline",
            "editor 1"),
        forward);
    List<String> backward = new ArrayList<String>();
    for (int i = 0; i < 8; i++) {
      backward.add(move(CommandId.FOCUS_PREVIOUS_REGION));
    }
    assertEquals(
        List.of(
            "outline",
            "bookmarks",
            "results",
            "workspace",
            "file tabs",
            "preview",
            "editor 2",
            "editor 1"),
        backward);
  }

  @Test
  void twoMovesBeforeAnyEventIsDispatchedReachTheSecondRegionEachWay() throws IOException {
    openTwoFilesWithBookmarks();
    controller.execute(CommandId.FOCUS_NEXT_REGION);
    controller.execute(CommandId.FOCUS_NEXT_REGION);
    assertEquals("bookmarks", awaitFocus("bookmarks"));
    controller.execute(CommandId.FOCUS_PREVIOUS_REGION);
    controller.execute(CommandId.FOCUS_PREVIOUS_REGION);
    assertEquals("editor 1", awaitFocus("editor 1"));
  }

  @Test
  void f6PostedTwiceWithNoWaitBetweenReachesTheSecondRegionEachWay() throws IOException {
    PostedInput.assumeGtk();
    openTwoFilesWithBookmarks();
    List<String> events = recordInput();
    PostedInput.f6(display, false);
    PostedInput.f6(display, false);
    assertEquals("bookmarks", awaitFocus("bookmarks"), "F6 twice from the editor " + events);
    PostedInput.f6(display, false);
    PostedInput.f6(display, false);
    assertEquals("file tabs", awaitFocus("file tabs"), "F6 twice from Bookmarks " + events);
    PostedInput.f6(display, true);
    PostedInput.f6(display, true);
    assertEquals(
        "bookmarks", awaitFocus("bookmarks"), "Shift+F6 twice from the file tab row " + events);
  }

  @Test
  void withoutDocksTheEditorAndTheFileTabRowAlternate() throws IOException {
    openWindow();
    openFile("one.txt", "mock line a\n");
    focusFirst(window.activeEditor().text());
    assertEquals("file tabs", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("editor 1", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("file tabs", move(CommandId.FOCUS_PREVIOUS_REGION));
    controller.execute(CommandId.BOOKMARKS_LIST);
    awaitBookmarks();
    assertEquals("bookmarks", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("editor 1", move(CommandId.FOCUS_NEXT_REGION));
  }

  @Test
  void aMarkdownPreviewIsAStopInSplitAndTheOnlyViewInPreview() throws IOException {
    openWindow();
    openFile("doc.md", "# Mock title\n\nmock text\n");
    // Before grammar detection ends, Source still sets the tab's pick, so the open mode is not
    // applied later, and Split changes nothing.
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return controller.documents().activeMarkdown();
          }
        },
        "Markdown grammar");
    controller.execute(CommandId.MARKDOWN_SOURCE);
    awaitMode(MarkdownViewMode.SOURCE);
    focusFirst(window.activeEditor().text());
    assertEquals("file tabs", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("editor 1", move(CommandId.FOCUS_NEXT_REGION));
    controller.execute(CommandId.MARKDOWN_SPLIT);
    awaitMode(MarkdownViewMode.SPLIT);
    focusFirst(window.activeEditor().text());
    assertEquals("preview", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("file tabs", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("editor 1", move(CommandId.FOCUS_NEXT_REGION));
    controller.execute(CommandId.MARKDOWN_PREVIEW);
    awaitMode(MarkdownViewMode.PREVIEW);
    assertEquals("file tabs", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("preview", move(CommandId.FOCUS_NEXT_REGION));
    assertEquals("file tabs", move(CommandId.FOCUS_PREVIOUS_REGION));
  }

  @Test
  void anArrowKeyOnTheFocusedFileTabRowShowsTheNeighborAndKeepsTheFocus() throws IOException {
    openTwoFiles();
    assertEquals("file tabs", move(CommandId.FOCUS_NEXT_REGION));
    final CTabFolder tabs = window.tabs();
    Event left = new Event();
    left.keyCode = SWT.ARROW_LEFT;
    tabs.notifyListeners(SWT.KeyDown, left);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return tabs.getSelectionIndex() == 0;
          }
        },
        "the first tab shown");
    EventLoop.drain(display, BOUND);
    assertEquals("file tabs", region(display.getFocusControl()));
  }

  @Test
  void shiftF10AfterF6ToTheFileTabRowOpensTheSelectedTabsMenu() throws IOException {
    PostedInput.assumeGtk();
    openTwoFiles();
    // Shown in each failure message, to name a posted key that did not arrive.
    List<String> events = recordInput();
    CTabFolder tabs = window.tabs();
    PostedInput.f6(display, true);
    assertEquals("file tabs", awaitFocus("file tabs"), "Shift+F6 from the editor " + events);
    PostedInput.f6(display, false);
    assertEquals("editor 1", awaitFocus("editor 1"), "F6 from the file tab row " + events);
    PostedInput.f6(display, false);
    assertEquals("file tabs", awaitFocus("file tabs"), "F6 from the editor " + events);
    CTabItem selected = tabs.getSelection();
    // The window's one tab menu, created hidden so a listener can see it open.
    Menu menu = window.showTabMenu(tabs.getSelectionIndex());
    menu.setVisible(false);
    final List<Integer> details = new ArrayList<Integer>();
    tabs.addListener(
        SWT.MenuDetect,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            details.add(event.detail);
          }
        });
    final boolean[] shown = new boolean[1];
    menu.addListener(
        SWT.Show,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            shown[0] = true;
          }
        });
    events.add("focus " + display.getFocusControl() + ", active " + display.getActiveShell());
    PostedInput.shiftF10(display);
    boolean opened =
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return shown[0];
              }
            },
            BOUND);
    menu.setVisible(false);
    EventLoop.drain(display, BOUND);
    assertTrue(opened, "the tab menu opened; MenuDetect " + details + "; " + events);
    assertEquals(List.of(SWT.MENU_KEYBOARD), details);
    assertSame(selected, tabs.getSelection());
  }

  @Test
  void aClickOnAnotherTabOfTheFocusedFileTabRowFocusesItsEditor() throws IOException {
    PostedInput.assumeGtk();
    openTwoFiles();
    PostedInput.f6(display, false);
    assertEquals("file tabs", awaitFocus("file tabs"), "F6 from the editor");
    final CTabFolder tabs = window.tabs();
    clickTab(tabs.getItem(0));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return tabs.getSelectionIndex() == 0;
          }
        },
        "the clicked tab shown");
    assertEquals("editor 1", awaitFocus("editor 1"));
    clickTab(tabs.getItem(0));
    assertEquals("file tabs", awaitFocus("file tabs"), "a click on the selected tab");
  }

  @Test
  void aClickOnAnotherTabFromADockFocusesItsEditor() throws IOException {
    PostedInput.assumeGtk();
    openTwoFiles();
    controller.execute(CommandId.BOOKMARKS_LIST);
    awaitBookmarks();
    focusFirst(window.bookmarksDock().table());
    final CTabFolder tabs = window.tabs();
    clickTab(tabs.getItem(0));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return tabs.getSelectionIndex() == 0;
          }
        },
        "the clicked tab shown");
    assertEquals("editor 1", awaitFocus("editor 1"));
  }

  /** G2 P-FOCUS: VoiceOver read the Workspace Browser, Search Results and Bookmarks as "table". */
  @Test
  void eachDockListCarriesItsDocksAccessibleName() throws IOException {
    openWindow();
    openFile("one.txt", "mock line a\n");
    controller.workspace().set(temp.toRealPath());
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return controller.workspace().root() != null;
          }
        },
        "workspace set");
    controller.execute(CommandId.WORKSPACE_BROWSER);
    controller.execute(CommandId.SEARCH_RESULTS);
    controller.execute(CommandId.BOOKMARKS_LIST);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.workspaceShown() && window.resultsShown() && window.bookmarksShown();
          }
        },
        "every dock shown");
    assertEquals(
        UiText.ACCESSIBLE_WORKSPACE_BROWSER.text(),
        AccessibleName.of(window.workspaceDock().tree()).name());
    assertEquals(
        UiText.ACCESSIBLE_SEARCH_RESULTS.text(),
        AccessibleName.of(window.resultsDock().table()).name());
    assertEquals(
        UiText.ACCESSIBLE_BOOKMARKS.text(),
        AccessibleName.of(window.bookmarksDock().table()).name());
  }

  /**
   * G2 P-FOCUS: on cocoa a click on another tab and back focused the first split half. Showing the
   * tab again here focuses its first half as cocoa did, and the click's action still focuses the
   * half focused last.
   */
  @Test
  void aTabShownAgainFocusesItsLastFocusedSplitHalf() throws IOException {
    openWindow();
    openFile("one.txt", "mock line a\nmock line b\n");
    controller.execute(CommandId.SPLIT_HORIZONTAL);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.activeEditors().size() == 2;
          }
        },
        "split");
    final List<EditorPane> halves = window.activeEditors();
    assertEquals(2, halves.size());
    focusFirst(halves.get(1).text());
    CTabFolder tabs = window.tabs();
    EditorTab split = (EditorTab) tabs.getItem(0).getData();
    openFile("two.txt", "mock line c\n");
    assertEquals(1, tabs.getSelectionIndex());
    split.frame.addListener(
        SWT.Show,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            halves.get(0).text().forceFocus();
          }
        });
    tabs.setSelection(0);
    split.focusShown();
    assertEquals("editor 2", awaitFocus("editor 2"));
  }

  @Test
  void aListTakingFocusWithRowsAndNoSelectionSelectsItsFirstRow() {
    display = new Display();
    Shell shell = new Shell(display);
    shell.setLayout(new FillLayout(SWT.VERTICAL));
    Text start = new Text(shell, SWT.BORDER);
    Table table = new Table(shell, SWT.BORDER | SWT.SINGLE);
    for (int i = 0; i < 3; i++) {
      new TableItem(table, SWT.NONE).setText("mock row " + i);
    }
    Tree tree = new Tree(shell, SWT.BORDER | SWT.SINGLE);
    for (int i = 0; i < 3; i++) {
      new TreeItem(tree, SWT.NONE).setText("mock node " + i);
    }
    Table chosen = new Table(shell, SWT.BORDER | SWT.SINGLE);
    for (int i = 0; i < 3; i++) {
      new TableItem(chosen, SWT.NONE).setText("mock chosen " + i);
    }
    chosen.setSelection(2);
    Table empty = new Table(shell, SWT.BORDER | SWT.SINGLE);
    shell.setSize(300, 500);
    shell.open();
    focusFirst(shell, start);
    WindowFocusCycle cycle = new WindowFocusCycle(shell, new PendingFocus(shell));
    cycle.addRegion(start, start);
    cycle.addRegion(table, table);
    cycle.addRegion(tree, tree);
    cycle.addRegion(chosen, chosen);
    cycle.addRegion(empty, empty);
    assertTrue(cycle.move(true));
    assertEquals(0, table.getSelectionIndex());
    assertTrue(cycle.move(true));
    assertEquals(1, tree.getSelectionCount());
    assertSame(tree.getItem(0), tree.getSelection()[0]);
    assertTrue(cycle.move(true));
    assertEquals(2, chosen.getSelectionIndex(), "a selection is kept");
    assertTrue(cycle.move(true));
    assertEquals(0, empty.getSelectionCount());
  }

  @Test
  void aTabRowWithNoTabAndAHiddenDisabledOrEmptyControlAreSkipped() {
    display = new Display();
    Shell shell = new Shell(display);
    shell.setLayout(new FillLayout(SWT.VERTICAL));
    Canvas first = new Canvas(shell, SWT.BORDER);
    CTabFolder empty = new CTabFolder(shell, SWT.TOP);
    CTabFolder filled = new CTabFolder(shell, SWT.TOP);
    new CTabItem(filled, SWT.NONE).setText("mock tab");
    Text hidden = new Text(shell, SWT.BORDER);
    Text disabled = new Text(shell, SWT.BORDER);
    Text last = new Text(shell, SWT.BORDER);
    shell.setSize(300, 400);
    shell.open();
    hidden.setVisible(false);
    disabled.setEnabled(false);
    focusFirst(shell, first);
    WindowFocusCycle cycle = new WindowFocusCycle(shell, new PendingFocus(shell));
    cycle.addRegion(first, first);
    cycle.addTabRow(empty);
    cycle.addTabRow(filled);
    cycle.addRegion(hidden, hidden);
    cycle.addRegion(disabled, disabled);
    cycle.addRegion(last, last);
    assertTrue(cycle.move(true));
    assertSame(filled, display.getFocusControl());
    assertTrue(cycle.move(true));
    assertSame(last, display.getFocusControl());
    assertTrue(cycle.move(true));
    assertSame(first, display.getFocusControl());
    assertTrue(cycle.move(false));
    assertSame(last, display.getFocusControl());
    WindowFocusCycle alone = new WindowFocusCycle(shell, new PendingFocus(shell));
    alone.addRegion(last, last);
    alone.addTabRow(empty);
    assertFalse(alone.move(true), "the only shown region holds focus");
    assertSame(last, display.getFocusControl());
  }

  @Test
  void aMoveCountsFromAPendingRegionUntilAFocusInElsewhere() {
    display = new Display();
    Shell shell = new Shell(display);
    shell.setLayout(new FillLayout(SWT.VERTICAL));
    Text first = new Text(shell, SWT.BORDER);
    Text second = new Text(shell, SWT.BORDER);
    Text third = new Text(shell, SWT.BORDER);
    shell.setSize(300, 300);
    shell.open();
    focusFirst(shell, first);
    final PendingFocus pending = new PendingFocus(shell);
    WindowFocusCycle cycle = new WindowFocusCycle(shell, pending);
    cycle.addRegion(first, first);
    cycle.addRegion(second, second);
    cycle.addRegion(third, third);
    // A move into the second region whose FocusIn has not arrived.
    pending.add(second);
    assertTrue(cycle.move(true));
    assertSame(third, display.getFocusControl());
    assertTrue(awaitNoPending(pending), "the third region's FocusIn drops both areas");
    pending.add(second);
    first.notifyListeners(SWT.FocusIn, new Event());
    assertNull(pending.newest(), "a FocusIn outside every pending area drops them");
    assertTrue(cycle.move(false));
    assertSame(second, display.getFocusControl());
  }

  @Test
  void aFocusInInNestedPendingAreasDropsTheInnermostAndTheOlderOnes() {
    display = new Display();
    Shell shell = new Shell(display);
    shell.setLayout(new FillLayout(SWT.VERTICAL));
    Composite outer = new Composite(shell, SWT.NONE);
    outer.setLayout(new FillLayout());
    Text inner = new Text(outer, SWT.BORDER);
    Text other = new Text(shell, SWT.BORDER);
    shell.setSize(300, 300);
    shell.open();
    PendingFocus pending = new PendingFocus(shell);
    pending.add(other);
    pending.add(outer);
    pending.add(inner);
    inner.notifyListeners(SWT.FocusIn, new Event());
    assertNull(pending.newest(), "the inner area and every older one are dropped");
  }

  private void openWindow() {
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
    window.place(new WindowGeometry.Request(40, 40, 1000, 700), null);
    window.open();
    ScreenProbe.parkPointer(window.shell());
    // The Markdown preview and Outline need the grammar set.
    controller.loadGrammars();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return controller.grammars().set() != null;
          }
        },
        "grammars");
  }

  /** Opens two plain files and focuses the second one's editor. */
  private void openTwoFiles() throws IOException {
    openWindow();
    openFile("one.txt", "mock line a\nmock line b\n");
    openFile("two.txt", "mock line c\nmock line d\n");
    focusFirst(window.activeEditor().text());
  }

  /** Opens two plain files, shows Bookmarks and focuses the second file's editor. */
  private void openTwoFilesWithBookmarks() throws IOException {
    openWindow();
    openFile("one.txt", "mock line a\nmock line b\n");
    openFile("two.txt", "mock line c\nmock line d\n");
    controller.execute(CommandId.BOOKMARKS_LIST);
    awaitBookmarks();
    focusFirst(window.activeEditor().text());
  }

  private void openFile(String name, String text) throws IOException {
    Path file = Files.writeString(temp.resolve(name), text, StandardCharsets.UTF_8);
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
        name);
    EventLoop.drain(display, BOUND);
  }

  private void focusFirst(Control control) {
    focusFirst(window.shell(), control);
  }

  /** Activates the shell and focuses a control, or skips where the desktop gives no focus. */
  private void focusFirst(Shell shell, final Control control) {
    shell.forceActive();
    control.forceFocus();
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return control.isFocusControl() || !control.forceFocus();
          }
        },
        Duration.ofSeconds(10));
    assumeTrue(control.isFocusControl(), "the window cannot take focus on this desktop");
  }

  /**
   * Records each key, menu request, focus, activation, pointer entry and hover, and Show the
   * display sends from now on, after the pointer position.
   */
  private List<String> recordInput() {
    final List<String> events = new ArrayList<String>();
    events.add("pointer " + display.getCursorLocation() + " over " + display.getCursorControl());
    Listener record =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            events.add(
                event.type + " " + event.keyCode + "/" + event.stateMask + " " + event.widget);
          }
        };
    int[] types = {
      SWT.KeyDown,
      SWT.KeyUp,
      SWT.MenuDetect,
      SWT.FocusIn,
      SWT.FocusOut,
      SWT.Activate,
      SWT.Deactivate,
      SWT.MouseEnter,
      SWT.MouseHover,
      SWT.Show
    };
    for (int type : types) {
      display.addFilter(type, record);
    }
    return events;
  }

  /** Clicks a tab a third of the way across, clear of its close button. */
  private void clickTab(CTabItem item) {
    Rectangle bounds = item.getBounds();
    PostedInput.xtestClick(
        display,
        item.getParent().toDisplay(bounds.x + bounds.width / 3, bounds.y + bounds.height / 2));
  }

  private void await(BooleanSupplier condition, String what) {
    assertTrue(EventLoop.runUntil(display, condition, BOUND), what);
  }

  private void awaitBookmarks() {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.bookmarksShown();
          }
        },
        "bookmarks shown");
  }

  /** Waits until the selected tab's preview slot has applied a Markdown mode. */
  private void awaitMode(final MarkdownViewMode mode) {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            EditorTab tab = (EditorTab) window.tabs().getSelection().getData();
            return tab.preview != null && tab.preview.mode() == mode;
          }
        },
        mode.toString());
  }

  /**
   * Runs a command and returns the region that holds focus once it leaves the region that held it
   * before, or after {@link #BOUND} when focus stays.
   */
  private String move(CommandId command) {
    final String before = region(display.getFocusControl());
    controller.execute(command);
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !before.equals(region(display.getFocusControl()));
          }
        },
        BOUND);
    EventLoop.drain(display, BOUND);
    return region(display.getFocusControl());
  }

  /** Dispatches events until every pending move's FocusIn has arrived. */
  private boolean awaitNoPending(final PendingFocus pending) {
    return EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return pending.newest() == null;
          }
        },
        BOUND);
  }

  /** Waits for focus in a region and returns the region that holds it. */
  private String awaitFocus(final String wanted) {
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return wanted.equals(region(display.getFocusControl()));
          }
        },
        BOUND);
    return region(display.getFocusControl());
  }

  private String region(Control focus) {
    if (focus == null) {
      return "none";
    }
    List<EditorPane> panes = window.activeEditors();
    for (int i = 0; i < panes.size(); i++) {
      if (focus == panes.get(i).text()) {
        return "editor " + (i + 1);
      }
    }
    MarkdownPane preview = window.activePreview();
    if (preview != null && focus == preview.text()) {
      return "preview";
    }
    if (focus == window.tabs()) {
      return "file tabs";
    }
    if (inside(focus, window.workspaceDock().control())) {
      return "workspace";
    }
    if (inside(focus, window.resultsDock().control())) {
      return "results";
    }
    if (inside(focus, window.bookmarksDock().control())) {
      return "bookmarks";
    }
    if (inside(focus, window.outlineDock().control())) {
      return "outline";
    }
    return focus.toString();
  }

  private static boolean inside(Control focus, Control area) {
    for (Control control = focus; control != null; control = control.getParent()) {
      if (control == area) {
        return true;
      }
    }
    return false;
  }
}
