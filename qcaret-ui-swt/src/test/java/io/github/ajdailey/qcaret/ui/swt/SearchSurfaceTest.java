package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.config.UiState;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.EditorController;
import io.github.ajdailey.qcaret.app.editor.OverviewMarks;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.Rgb;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.ResultsInput;
import io.github.ajdailey.qcaret.app.view.SearchScope;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.document.Selection;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import io.github.ajdailey.qcaret.ui.swt.search.ResultsDock;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Slider;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * HyperSearch and the overview strip in a real window: the dialog runs a tree search into the dock,
 * two sets stay listed newest first, Enter on a match opens its file with the match selected, F4
 * steps on, a match row shows a control char as {@code <1B>} and highlights the match; the strip
 * marks find matches, scrolls on a click, hides from the View menu, recolors on a theme switch and
 * exists in each view of a split; the slider follows wheel, page and fold scrolling and scrolls the
 * text; the find bar's fields offer the saved history. With {@code -Dqcaret.screenshots=<dir>} it
 * saves {@code find-history.png} there, the list open.
 */
@Tag("swt")
class SearchSurfaceTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  @BeforeEach
  void open() {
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
    window.place(new WindowGeometry.Request(null, null, 700, 500), null);
    window.open();
  }

  @AfterEach
  void close() {
    try {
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
    } finally {
      display.dispose();
      assertNull(failure.get());
    }
  }

  private void await(BooleanSupplier condition, String what) {
    assertTrue(EventLoop.runUntil(display, condition, BOUND), what);
  }

  private void drain() {
    while (display.readAndDispatch()) {
      // Runs queued work.
    }
  }

  private EditorPane openFile(Path file) {
    final int before = window.tabs().getItemCount();
    controller.documents().open(java.util.List.of(file));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.tabs().getItemCount() == before + 1
                && controller.documents().loading() == 0;
          }
        },
        String.valueOf(file.getFileName()));
    drain();
    return window.activeEditor();
  }

  /** Runs the dialog with a text and scope, and waits for the newest set to end. */
  private void search(String text, SearchScope scope, Path directory) {
    controller.execute(CommandId.HYPERSEARCH);
    drain();
    SearchDialog dialog = window.searchDialog();
    assertNotNull(dialog);
    dialog.text().text().setText(text);
    dialog.scope().select(scope.ordinal());
    dialog.scope().notifyListeners(SWT.Selection, new Event());
    if (directory != null) {
      dialog.directory().text().setText(directory.toString());
    }
    final ResultsInput results = controller.search();
    final int before = results.setCount();
    dialog.search();
    assertTrue(dialog.shell().isDisposed());
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return results.setCount() == before + 1 && !results.running(0);
          }
        },
        "search for " + text);
    drain();
  }

  @Test
  void theDockListsRetainedSetsAndOpensAMatch() throws Exception {
    Path tree = Files.createDirectories(temp.resolve("tree"));
    Files.writeString(tree.resolve("a.txt"), "one key\nkey two\n", StandardCharsets.UTF_8);
    Files.createDirectories(tree.resolve("sub"));
    Files.writeString(tree.resolve("sub").resolve("b.txt"), "key\n", StandardCharsets.UTF_8);
    search("key", SearchScope.TREE, tree);
    assertTrue(window.resultsShown());
    search("two", SearchScope.TREE, tree);
    ResultsDock dock = window.resultsDock();
    Table view = dock.table();
    assertEquals(5, view.getItemCount());
    assertTrue(dock.text(0).startsWith("- \"two\""), dock.text(0));
    assertEquals(2, dock.row(1));
    assertTrue(dock.text(2).startsWith("- \"key\""), dock.text(2));
    assertTrue(dock.text(dock.row(1, 0)).startsWith("    + a.txt"), dock.text(3));
    assertTrue(dock.text(dock.row(1, 1)).startsWith("    + b.txt"), dock.text(4));
    dock.activate(dock.row(1, 0));
    assertEquals(7, view.getItemCount());
    assertEquals("        2: key two", dock.text(dock.row(1, 0, 1)));
    dock.activate(dock.row(1, 0, 1));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.tabs().getItemCount() == 1
                && controller.documents().loading() == 0
                && controller.documents().activeEditor() != null
                && !controller
                    .documents()
                    .activeEditor()
                    .selections()
                    .selections()
                    .primary()
                    .isEmpty();
          }
        },
        "a.txt opens");
    EditorController editor = controller.documents().activeEditor();
    assertEquals(Selection.of(8, 11), editor.selections().selections().primary());
    controller.execute(CommandId.NEXT_RESULT);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.tabs().getItemCount() == 2 && controller.documents().loading() == 0;
          }
        },
        "b.txt opens");
    assertEquals(
        Selection.of(0, 3),
        controller.documents().activeEditor().selections().selections().primary());
    assertEquals(dock.row(1, 1, 0), view.getSelectionIndex());
    assertEquals("        1: key", dock.text(view.getSelectionIndex()));
    dock.press(UiText.RESULTS_CLEAR_ALL);
    assertEquals(0, view.getItemCount());
    controller.execute(CommandId.SEARCH_RESULTS);
    assertFalse(window.resultsShown());
  }

  @Test
  void aMatchRowShowsControlCharsAsHexAndHighlightsTheMatch() throws Exception {
    Path tree = Files.createDirectories(temp.resolve("tree"));
    Files.writeString(
        tree.resolve("c.txt"),
        "alpha beta \u001b gamma key\tdelta epsilon zeta\n",
        StandardCharsets.UTF_8);
    search("key", SearchScope.TREE, tree);
    ResultsDock dock = window.resultsDock();
    dock.activate(dock.row(0, 0));
    int row = dock.row(0, 0, 0);
    assertEquals("        1: alpha beta <1B> gamma key delta epsilon zeta", dock.text(row));
    assertEquals("key", dock.highlightedText(row));
  }

  private static String lines(int count, int... needles) {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < count; i++) {
      boolean needle = false;
      for (int n : needles) {
        needle |= n == i;
      }
      text.append(needle ? "needle " : "line ").append(i).append('\n');
    }
    return text.toString();
  }

  private void awaitFindRows(final EditorPane pane, final int... lines) {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            OverviewMarks marks = pane.overviewMarks();
            if (marks.height() == 0) {
              return false;
            }
            for (int line : lines) {
              int row = OverviewMarks.rowOf(line, marks.lineCount(), marks.height());
              if ((marks.rows()[row] & OverviewMarks.FIND) == 0) {
                return false;
              }
            }
            return true;
          }
        },
        "find marks");
  }

  @Test
  void theStripMarksFindMatchesScrollsAndFollowsTheView() throws Exception {
    final EditorPane pane =
        openFile(Files.writeString(temp.resolve("strip.txt"), lines(1000, 100, 900)));
    Canvas strip = pane.overviewStrip();
    assertTrue(strip.isVisible());
    assertTrue(strip.getSize().y > 100);
    controller.execute(CommandId.FIND);
    window.findBar().field().setText("needle");
    awaitFindRows(pane, 100, 900);
    StyledText text = pane.text();
    Event click = new Event();
    click.button = 1;
    click.y = OverviewMarks.rowOf(900, 1001, strip.getClientArea().height);
    strip.notifyListeners(SWT.MouseDown, click);
    strip.notifyListeners(SWT.MouseUp, click);
    int visible = text.getClientArea().height / text.getLineHeight();
    assertTrue(
        Math.abs(text.getTopIndex() - (900 - visible / 2)) <= 12, "top " + text.getTopIndex());
    Slider bar = pane.verticalBar();
    assertEquals(text.getTopIndex(), bar.getSelection());
    assertEquals(1001, bar.getMaximum());
    bar.setSelection(10);
    bar.notifyListeners(SWT.Selection, new Event());
    assertEquals(10, text.getTopIndex());
    Event wheel = new Event();
    wheel.count = -3;
    text.notifyListeners(SWT.MouseVerticalWheel, wheel);
    assertEquals(13, text.getTopIndex());
    assertEquals(13, bar.getSelection());
    wheel = new Event();
    wheel.count = -3;
    bar.notifyListeners(SWT.MouseVerticalWheel, wheel);
    assertEquals(16, text.getTopIndex(), "the wheel over the slider");
    assertEquals(16, bar.getSelection());
    wheel = new Event();
    wheel.count = 3;
    strip.notifyListeners(SWT.MouseVerticalWheel, wheel);
    assertEquals(13, text.getTopIndex(), "the wheel over the overview strip");
    assertEquals(13, bar.getSelection());
    controller.execute(CommandId.OVERVIEW_STRIP);
    drain();
    assertFalse(strip.isVisible());
    controller.execute(CommandId.OVERVIEW_STRIP);
    drain();
    assertTrue(strip.isVisible());
    Color[] light = pane.overviewColors();
    assertEquals(rgb(Palette.LIGHT.gutter()), light[0].getRGB());
    controller.execute(CommandId.THEME_DARK);
    drain();
    Color[] dark = pane.overviewColors();
    assertEquals(rgb(Palette.DARK.gutter()), dark[0].getRGB());
    assertEquals(rgb(Palette.DARK.overviewFind()), dark[2].getRGB());
    controller.execute(CommandId.SPLIT_HORIZONTAL);
    drain();
    assertEquals(2, window.activeEditors().size());
    for (EditorPane view : window.activeEditors()) {
      assertTrue(view.overviewStrip().isVisible());
      awaitFindRows(view, 100, 900);
    }
  }

  /** Presses Enter in a find bar field and waits for the search to end. */
  private void pressEnter(Text field) {
    key(field, SWT.CR);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !controller.find().state().running();
          }
        },
        "search ends");
    drain();
  }

  @Test
  void theFindBarOffersTheSavedHistory() throws Exception {
    openFile(Files.writeString(temp.resolve("find.txt"), lines(20, 3, 9)));
    controller.execute(CommandId.REPLACE);
    drain();
    HistoryField history = window.findBar().fieldHistory();
    Text field = history.text();
    Text replace = window.findBar().replaceField();
    Point size = field.getSize();
    field.setText("needle");
    pressEnter(field);
    field.setText("line");
    pressEnter(field);
    assertEquals(List.of("line", "needle"), history.items());
    assertEquals("line", field.getText());
    replace.setText("thread");
    pressEnter(replace);
    assertEquals(List.of("thread"), window.findBar().replaceHistory().items());
    assertEquals("thread", replace.getText());
    history.show(-1);
    history.choose(1);
    assertFalse(history.listVisible());
    assertEquals("needle", field.getText());
    assertEquals("needle", controller.find().state().text());
    historyScreenshot(history);
    field.setText("z".repeat(UiState.MAX_ENTRY_CHARS));
    pressEnter(field);
    assertEquals(3, history.items().size());
    window.shell().layout(true, true);
    assertEquals(size, field.getSize());
    controller.execute(CommandId.HYPERSEARCH);
    drain();
    assertEquals(history.items(), window.searchDialog().text().items());
    window.searchDialog().shell().close();
  }

  private static void key(Control control, int keyCode) {
    Event event = new Event();
    event.keyCode = keyCode;
    control.notifyListeners(SWT.KeyDown, event);
  }

  /**
   * The history list: the arrow opens it, Down and Up move its highlight without a search, Enter
   * closes it and finds the highlighted entry, Esc closes only the list, and the list's shell goes
   * with the window. A cocoa native list ran a tracking loop that kept the process alive after a
   * quit, took no Enter, and searched on each highlight.
   */
  @Test
  void theHistoryListMovesWithoutSearchingAndClosesWithItsWindow() throws Exception {
    openFile(Files.writeString(temp.resolve("find.txt"), lines(20, 3, 9)));
    controller.execute(CommandId.FIND);
    drain();
    FindBar bar = window.findBar();
    HistoryField history = bar.fieldHistory();
    Text field = history.text();
    field.setText("needle");
    pressEnter(field);
    field.setText("line");
    pressEnter(field);
    field.setText("typed");
    drain();
    history.arrow().notifyListeners(SWT.Selection, new Event());
    assertTrue(history.listVisible());
    assertEquals(-1, history.highlighted());
    key(field, SWT.ARROW_DOWN);
    key(field, SWT.ARROW_DOWN);
    assertEquals(1, history.highlighted());
    key(field, SWT.ARROW_UP);
    assertEquals(0, history.highlighted());
    drain();
    assertEquals("typed", field.getText());
    assertEquals("typed", controller.find().state().text());
    key(field, SWT.ARROW_DOWN);
    pressEnter(field);
    assertFalse(history.listVisible());
    assertEquals("needle", field.getText());
    assertEquals("needle", controller.find().state().text());
    assertTrue(bar.control().isVisible());
    key(field, SWT.ARROW_DOWN);
    assertTrue(history.listVisible());
    key(field, SWT.ESC);
    drain();
    assertFalse(history.listVisible());
    assertTrue(bar.control().isVisible());
    key(field, SWT.ESC);
    drain();
    assertFalse(bar.control().isVisible());
    controller.execute(CommandId.FIND);
    drain();
    history.show(0);
    final Shell list = history.popup();
    assertNotNull(list);
    controller.quit();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.shell().isDisposed();
          }
        },
        "quit");
    assertTrue(list.isDisposed());
    assertEquals(0, display.getShells().length);
  }

  /** Saves the screen as {@code find-history.png} under {@code qcaret.screenshots}, when set. */
  private void historyScreenshot(final HistoryField field) {
    String dir = System.getProperty("qcaret.screenshots");
    if (dir == null) {
      return;
    }
    field.show(0);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return field.listVisible();
          }
        },
        "the list shows");
    assertTrue(EventLoop.awaitPaint(display, field.popup(), BOUND), "list painted");
    assertTrue(EventLoop.awaitPaint(display, window.shell(), BOUND), "window painted");
    Rectangle bounds = window.shell().getBounds();
    Image image = new Image(display, bounds.width, bounds.height);
    GC gc = new GC(display);
    try {
      gc.copyArea(image, bounds.x, bounds.y);
    } finally {
      gc.dispose();
    }
    ImageLoader loader = new ImageLoader();
    loader.data = new ImageData[] {image.getImageData()};
    loader.save(Path.of(dir, "find-history.png").toString(), SWT.IMAGE_PNG);
    image.dispose();
    field.hide();
  }

  private static org.eclipse.swt.graphics.RGB rgb(Rgb value) {
    return new org.eclipse.swt.graphics.RGB(value.red(), value.green(), value.blue());
  }

  @Test
  void theSliderFollowsPagesAndFolds() throws Exception {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < 100; i++) {
      text.append("block ").append(i).append(" {\n  a\n  b\n}\n");
    }
    final EditorPane pane = openFile(Files.writeString(temp.resolve("fold.txt"), text.toString()));
    final Slider bar = pane.verticalBar();
    controller.execute(CommandId.PAGE_DOWN);
    controller.execute(CommandId.PAGE_DOWN);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return pane.text().getTopIndex() > 0 && pane.text().getTopIndex() == bar.getSelection();
          }
        },
        "slider after Page Down");
    final EditorController editor = controller.documents().activeEditor();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return editor.projection().foldRegionCount() > 0;
          }
        },
        "fold regions");
    controller.execute(CommandId.FOLD_ALL);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return bar.getMaximum() == editor.projection().rowCount()
                && editor.projection().rowCount() < 300;
          }
        },
        "slider after Fold All");
  }
}
