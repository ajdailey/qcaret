package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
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
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.MenuBehavior;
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
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The workspace browser's multiple selection: Shift and Ctrl clicks posted through XTest, the row
 * menu over several rows and from the keyboard below the focused row, Open, Copy Path, Enter on the
 * focused row, Delete of several after one prompt, and a drag of several files; with {@code
 * -Dqcaret.screenshots=<dir>}, the menu over several rows and their delete prompt as PNG in the
 * light and the dark theme.
 */
@Tag("swt")
class WorkspaceMultiSelectTest {
  private static final Duration BOUND = EventLoop.BOUND;

  /** X keysyms of the left Shift and Control keys. */
  private static final int SHIFT = 0xffe1;

  private static final int CONTROL = 0xffe3;

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private Path root;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  @BeforeEach
  void open() throws Exception {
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
    window.place(
        new WindowGeometry.Request(
            0, 0, WindowGeometry.DEFAULT_WIDTH, WindowGeometry.DEFAULT_HEIGHT),
        null);
    window.open();
    root = Files.createDirectory(temp.resolve("mock-project")).toRealPath();
    write("alpha/one.txt");
    write("beta/two.txt");
    write("notes.txt");
    write("todo.txt");
    controller.workspace().set(root);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return root.equals(controller.workspace().root());
          }
        },
        "workspace set");
  }

  private void write(String relative) throws IOException {
    Path file = root.resolve(relative);
    Files.createDirectories(file.getParent());
    Files.writeString(file, "mock " + relative + "\n", StandardCharsets.UTF_8);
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

  private WorkspaceDock browser() {
    controller.execute(CommandId.WORKSPACE_BROWSER);
    final WorkspaceDock dock = window.workspaceDock();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return dock.texts(null).equals(List.of("alpha/", "beta/", "notes.txt", "todo.txt"));
          }
        },
        "rows");
    // Row bounds for a posted click are valid once the tree has painted its rows.
    assertTrue(EventLoop.awaitPaint(display, dock.tree(), BOUND), "rows painted");
    return dock;
  }

  private static TreeItem row(WorkspaceDock dock, String text) {
    for (TreeItem item : dock.tree().getItems()) {
      if (item.getText().equals(text)) {
        return item;
      }
    }
    throw new AssertionError(text);
  }

  /** Selects rows, the last one focused, as clicks would. */
  private static void select(WorkspaceDock dock, String... texts) {
    TreeItem[] items = new TreeItem[texts.length];
    for (int i = 0; i < texts.length; i++) {
      items[i] = row(dock, texts[i]);
    }
    dock.tree().setSelection(items);
    dock.selection().focus(items[items.length - 1]);
  }

  private static List<String> selectedTexts(Tree tree) {
    List<String> texts = new ArrayList<String>();
    for (TreeItem item : tree.getSelection()) {
      texts.add(item.getText());
    }
    return texts;
  }

  /** Runs the menu's detect step for the selection, as a keyboard menu request does. */
  private static Menu menu(WorkspaceDock dock) {
    Event event = new Event();
    event.detail = SWT.MENU_KEYBOARD;
    dock.tree().notifyListeners(SWT.MenuDetect, event);
    return dock.tree().getMenu();
  }

  private static MenuItem item(Menu menu, UiText label) {
    for (MenuItem item : menu.getItems()) {
      if (item.getText().equals(label.text())) {
        return item;
      }
    }
    throw new AssertionError(label.text());
  }

  /** Waits until the tabs are the named files, in any order, besides an untitled one. */
  private void awaitTabs(final List<String> names) {
    BooleanSupplier shown =
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            List<String> open = tabTexts();
            open.remove(UiText.TAB_UNTITLED.format(1));
            return open.containsAll(names) && open.size() == names.size();
          }
        };
    assertTrue(EventLoop.runUntil(display, shown, BOUND), "tabs " + names + ", was " + tabTexts());
  }

  private List<String> tabTexts() {
    List<String> open = new ArrayList<String>();
    for (CTabItem item : window.tabs().getItems()) {
      open.add(item.getText());
    }
    return open;
  }

  @Test
  void shiftClickSelectsARangeAndCtrlClickTogglesARow() {
    assumeTrue("gtk".equals(SWT.getPlatform()), "posted clicks are checked on GTK only");
    WorkspaceDock dock = browser();
    final Tree tree = dock.tree();
    assertTrue((tree.getStyle() & SWT.MULTI) != 0);
    click(dock, "alpha/", 0);
    awaitSelection(tree, List.of("alpha/"));
    click(dock, "notes.txt", SHIFT);
    awaitSelection(tree, List.of("alpha/", "beta/", "notes.txt"));
    assertEquals(root.resolve("notes.txt"), dock.selection().focused().path());
    click(dock, "beta/", CONTROL);
    awaitSelection(tree, List.of("alpha/", "notes.txt"));
    assertEquals(root.resolve("alpha"), dock.selection().focused().path(), "first selected");
    click(dock, "todo.txt", CONTROL);
    awaitSelection(tree, List.of("alpha/", "notes.txt", "todo.txt"));
    assertEquals(root.resolve("todo.txt"), dock.selection().focused().path());
  }

  private void awaitSelection(final Tree tree, final List<String> texts) {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return selectedTexts(tree).equals(texts);
          }
        },
        "selected " + texts + ", was " + selectedTexts(tree));
  }

  @Test
  void theRowMenuOverSeveralRowsOffersWhatAppliesToThemAll() {
    WorkspaceDock dock = browser();
    select(dock, "alpha/", "notes.txt", "todo.txt");
    Menu menu = menu(dock);
    for (UiText label :
        List.of(
            UiText.WORKSPACE_OPEN,
            UiText.WORKSPACE_OPEN_DEFAULT,
            UiText.WORKSPACE_COPY_PATH,
            UiText.WORKSPACE_DELETE)) {
      assertTrue(item(menu, label).getEnabled(), label.text());
    }
    for (UiText label :
        List.of(
            UiText.WORKSPACE_SEARCH_FOLDER,
            UiText.WORKSPACE_RENAME,
            UiText.WORKSPACE_NEW_FILE,
            UiText.WORKSPACE_SET_FOLDER)) {
      assertFalse(item(menu, label).getEnabled(), label.text() + " on a focused file");
    }
    select(dock, "notes.txt", "alpha/");
    menu = menu(dock);
    assertTrue(item(menu, UiText.WORKSPACE_NEW_FOLDER).getEnabled(), "focused folder");
    assertTrue(item(menu, UiText.WORKSPACE_SET_FOLDER).getEnabled(), "focused folder");
    assertFalse(item(menu, UiText.WORKSPACE_SEARCH_FOLDER).getEnabled());
  }

  @Test
  void aKeyboardMenuShowsBelowTheFocusedRowAndActsOnTheSelection() {
    WorkspaceDock dock = browser();
    select(dock, "notes.txt", "alpha/");
    Tree tree = dock.tree();
    Point pointer = tree.toDisplay(0, 0);
    Event event = new Event();
    event.x = pointer.x;
    event.y = pointer.y;
    event.detail = SWT.MENU_KEYBOARD;
    tree.notifyListeners(SWT.MenuDetect, event);
    Point shift = MenuBehavior.PLATFORM.popupLocation(new Point(0, 0));
    Point at = tree.toControl(event.x - shift.x, event.y - shift.y);
    assertSame(row(dock, "alpha/"), tree.getItem(new Point(at.x + 1, at.y - 1)), "menu at " + at);
    assertEquals(List.of("alpha/", "notes.txt"), selectedTexts(tree));
    assertTrue(item(tree.getMenu(), UiText.WORKSPACE_SET_FOLDER).getEnabled(), "focused folder");
  }

  @Test
  void openAndCopyPathTakeEverySelectedRow() {
    WorkspaceDock dock = browser();
    select(dock, "alpha/", "notes.txt", "todo.txt");
    item(menu(dock), UiText.WORKSPACE_COPY_PATH).notifyListeners(SWT.Selection, new Event());
    assertEquals(
        String.join(
            System.lineSeparator(),
            root.resolve("alpha").toString(),
            root.resolve("notes.txt").toString(),
            root.resolve("todo.txt").toString()),
        window.clipboardText());
    item(menu(dock), UiText.WORKSPACE_OPEN).notifyListeners(SWT.Selection, new Event());
    awaitTabs(List.of("notes.txt", "todo.txt"));
  }

  @Test
  void enterOpensTheFocusedRowOnly() {
    WorkspaceDock dock = browser();
    select(dock, "notes.txt", "todo.txt");
    Event enter = new Event();
    enter.item = row(dock, "todo.txt");
    dock.tree().notifyListeners(SWT.DefaultSelection, enter);
    awaitTabs(List.of("todo.txt"));
    // A marker opened after Enter: once it shows and nothing loads, no second row opened.
    Path marker = temp.resolve("marker.txt");
    try {
      Files.writeString(marker, "mock marker\n", StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new AssertionError(e);
    }
    controller.documents().open(List.of(marker));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return tabTexts().contains("marker.txt") && controller.documents().loading() == 0;
          }
        },
        "the marker");
    awaitTabs(List.of("todo.txt", "marker.txt"));
  }

  @Test
  void theDeleteKeyDeletesSeveralEntriesAfterOnePrompt() {
    final WorkspaceDock dock = browser();
    select(dock, "beta/", "notes.txt");
    Event key = new Event();
    key.keyCode = SWT.DEL;
    dock.tree().notifyListeners(SWT.KeyDown, key);
    awaitDeletePrompt();
    String text = String.join("\n", labels(window.deleteDialog().shell()));
    assertTrue(text.contains(UiText.DELETE_MANY_MESSAGE.format(2)), text);
    assertTrue(text.contains("beta, notes.txt"), text);
    assertTrue(
        text.contains(
            UiText.DELETE_MANY_ONE_FOLDER.format(
                "beta", UiText.count(1, UiText.COUNT_FILE, UiText.COUNT_FILES))),
        text);
    window.deleteDialog().delete().notifyListeners(SWT.Selection, new Event());
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return dock.texts(null).equals(List.of("alpha/", "todo.txt"));
          }
        },
        "beta and notes.txt deleted");
    assertFalse(Files.exists(root.resolve("beta")));
    assertFalse(Files.exists(root.resolve("notes.txt")));
  }

  @Test
  void theOpenManyPromptDefaultsToCancelAndOpenRunsTheOpen() {
    final AtomicReference<Boolean> opened = new AtomicReference<Boolean>(false);
    Runnable open =
        new Runnable() {
          @Override
          public void run() {
            opened.set(true);
          }
        };
    window.askOpenMany(11, open);
    OpenManyDialog dialog = window.openManyDialog();
    assertEquals(dialog.cancel(), dialog.shell().getDefaultButton());
    assertTrue(labels(dialog.shell()).contains(UiText.OPEN_MANY_MESSAGE.format(11)));
    dialog.cancel().notifyListeners(SWT.Selection, new Event());
    assertTrue(dialog.shell().isDisposed());
    assertFalse(opened.get());
    window.askOpenMany(11, open);
    window.openManyDialog().openButton().notifyListeners(SWT.Selection, new Event());
    assertTrue(opened.get());
  }

  private void awaitDeletePrompt() {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.deleteDialog() != null && !window.deleteDialog().shell().isDisposed();
          }
        },
        "delete prompt");
  }

  private static List<String> labels(Composite parent) {
    List<String> texts = new ArrayList<String>();
    for (Control child : parent.getChildren()) {
      if (child instanceof Label label) {
        texts.add(label.getText());
      } else if (child instanceof Composite composite) {
        texts.addAll(labels(composite));
      }
    }
    return texts;
  }

  @Test
  void aDragOfSeveralRowsCarriesEveryFileAndOpensThem() {
    WorkspaceDock dock = browser();
    select(dock, "alpha/", "notes.txt", "todo.txt");
    String[] data = dock.drag().data();
    assertArrayEquals(
        new String[] {root.resolve("notes.txt").toString(), root.resolve("todo.txt").toString()},
        data);
    window.dropped(data);
    awaitTabs(List.of("notes.txt", "todo.txt"));
  }

  /**
   * Drags two selected rows onto the editor through XTest, the pointer pressed on one of them. GTK
   * 3 only: GTK 4 SWT selects the pressed row alone before the drag starts, so one file goes
   * (measured).
   */
  @Test
  void twoSelectedFilesDraggedOntoTheEditorBothOpen() {
    assumeTrue(
        "gtk".equals(SWT.getPlatform()) && !gtk4(), "posted multi-row drags are checked on GTK 3");
    WorkspaceDock dock = browser();
    controller.documents().newDocument();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.tabs().getItemCount() == 1 && window.activeText() != null;
          }
        },
        "the untitled tab");
    click(dock, "notes.txt", 0);
    click(dock, "todo.txt", CONTROL);
    awaitSelection(dock.tree(), List.of("notes.txt", "todo.txt"));
    StyledText text = window.activeText();
    Rectangle area = text.getClientArea();
    Point from = center(dock, "notes.txt");
    Point to = text.toDisplay(area.width / 2, area.height / 2);
    xtest(
        XTEST_DRAG,
        String.valueOf(from.x),
        String.valueOf(from.y),
        String.valueOf(to.x),
        String.valueOf(to.y));
    awaitTabs(List.of("notes.txt", "todo.txt"));
  }

  private static boolean gtk4() {
    return "1".equals(System.getenv("SWT_GTK4"));
  }

  /**
   * Returns a top-level row's name cell center on the display; GTK 4 bounds start below the header.
   */
  private static Point center(WorkspaceDock dock, String text) {
    Rectangle bounds = row(dock, text).getBounds(0);
    int header = gtk4() ? dock.tree().getHeaderHeight() : 0;
    return dock.tree()
        .toDisplay(bounds.x + bounds.width / 2, header + bounds.y + bounds.height / 2);
  }

  /**
   * Clicks a row's name with a modifier key held, or none for 0: moves the pointer and waits for
   * the motion to arrive, then presses and releases and waits for the release.
   */
  private void click(WorkspaceDock dock, String text, int keysym) {
    final Point at = center(dock, text);
    final List<Integer> types = new ArrayList<Integer>();
    Listener record =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            types.add(event.type);
          }
        };
    int[] watched = {SWT.MouseEnter, SWT.MouseMove, SWT.MouseUp};
    for (int type : watched) {
      display.addFilter(type, record);
    }
    try {
      boolean there = at.equals(display.getCursorLocation());
      xtest(XTEST_MOVE, String.valueOf(at.x), String.valueOf(at.y));
      if (!there) {
        await(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return types.contains(SWT.MouseEnter) || types.contains(SWT.MouseMove);
              }
            },
            "pointer motion to " + at);
      }
      xtest(XTEST_CLICK, String.valueOf(keysym));
      await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return types.contains(SWT.MouseUp);
            }
          },
          "button release at " + at);
    } finally {
      for (int type : watched) {
        display.removeFilter(type, record);
      }
    }
  }

  private static final String XTEST_MOVE =
      """
      import ctypes, sys
      x11 = ctypes.CDLL("libX11.so.6")
      xtst = ctypes.CDLL("libXtst.so.6")
      x11.XOpenDisplay.restype = ctypes.c_void_p
      d = ctypes.c_void_p(x11.XOpenDisplay(None))
      xtst.XTestFakeMotionEvent(d, -1, int(sys.argv[1]), int(sys.argv[2]), 0)
      x11.XFlush(d)
      x11.XCloseDisplay(d)
      """;

  /**
   * Presses a modifier, clicks and releases the modifier. The X server applies each request in
   * order, so the button events carry the modifier's state.
   */
  private static final String XTEST_CLICK =
      """
      import ctypes, sys
      x11 = ctypes.CDLL("libX11.so.6")
      xtst = ctypes.CDLL("libXtst.so.6")
      x11.XOpenDisplay.restype = ctypes.c_void_p
      d = ctypes.c_void_p(x11.XOpenDisplay(None))
      key = int(sys.argv[1])
      code = x11.XKeysymToKeycode(d, key) if key else 0
      if code:
          xtst.XTestFakeKeyEvent(d, code, True, 0)
      xtst.XTestFakeButtonEvent(d, 1, True, 0)
      xtst.XTestFakeButtonEvent(d, 1, False, 0)
      if code:
          xtst.XTestFakeKeyEvent(d, code, False, 0)
      x11.XFlush(d)
      x11.XCloseDisplay(d)
      """;

  /**
   * Presses, moves in steps and releases. The sleeps pace the input: SWT detects a drag only from
   * motion that arrives while the UI thread runs, and the drop target needs a hover before release.
   */
  private static final String XTEST_DRAG =
      """
      import ctypes, sys, time
      x11 = ctypes.CDLL("libX11.so.6")
      xtst = ctypes.CDLL("libXtst.so.6")
      x11.XOpenDisplay.restype = ctypes.c_void_p
      d = ctypes.c_void_p(x11.XOpenDisplay(None))
      x0, y0, x1, y1 = (int(v) for v in sys.argv[1:5])
      def move(x, y):
          xtst.XTestFakeMotionEvent(d, -1, x, y, 0)
          x11.XFlush(d)
          time.sleep(0.03)
      move(x0, y0)
      xtst.XTestFakeButtonEvent(d, 1, True, 0)
      x11.XFlush(d)
      time.sleep(0.1)
      for step in range(1, 21):
          move(x0 + (x1 - x0) * step // 20, y0 + (y1 - y0) * step // 20)
      time.sleep(0.3)
      move(x1 + 1, y1)
      xtst.XTestFakeButtonEvent(d, 1, False, 0)
      x11.XFlush(d)
      x11.XCloseDisplay(d)
      """;

  /**
   * Runs an XTest script from a separate process, so the UI thread keeps reading events, and waits
   * for it with the event loop running. The caller waits for the input's effect.
   */
  private void xtest(String script, String... args) {
    List<String> command = new ArrayList<String>(List.of("python3", "-I", "-c", script));
    command.addAll(List.of(args));
    Process python;
    try {
      python =
          new ProcessBuilder(command)
              .redirectErrorStream(true)
              .redirectOutput(ProcessBuilder.Redirect.DISCARD)
              .start();
    } catch (IOException e) {
      python = null;
    }
    assumeTrue(python != null, "no python3 for posted input");
    final Process gesture = python;
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !gesture.isAlive();
          }
        },
        "the posted input");
    assumeTrue(gesture.exitValue() == 0, "no python3 with libXtst for posted input");
  }

  /**
   * Saves the row menu over three selected rows ({@code workspace-multi-menu-<theme>.png}) and
   * their delete prompt ({@code workspace-multi-delete-<theme>.png}).
   */
  @Test
  void screenshotsWhenAsked() {
    String dir = System.getProperty("qcaret.screenshots");
    assumeTrue(dir != null, "qcaret.screenshots not set");
    WorkspaceDock dock = browser();
    for (final Palette palette : new Palette[] {Palette.LIGHT, Palette.DARK}) {
      controller.execute(palette.dark() ? CommandId.THEME_DARK : CommandId.THEME_LIGHT);
      await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return window.palette().equals(palette);
            }
          },
          "palette");
      String theme = palette.dark() ? "dark" : "light";
      select(dock, "alpha/", "notes.txt", "todo.txt");
      Menu menu = menu(dock);
      Rectangle at = row(dock, "todo.txt").getBounds();
      menu.setLocation(dock.tree().toDisplay(at.x + 20, at.y + at.height));
      final boolean[] shown = new boolean[1];
      Listener show =
          new Listener() {
            @Override
            public void handleEvent(Event event) {
              shown[0] = true;
            }
          };
      menu.addListener(SWT.Show, show);
      menu.setVisible(true);
      await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return shown[0];
            }
          },
          "menu shown");
      menu.removeListener(SWT.Show, show);
      capture(dir, "workspace-multi-menu-" + theme, window.shell());
      menu.setVisible(false);
      Event key = new Event();
      key.keyCode = SWT.DEL;
      dock.tree().notifyListeners(SWT.KeyDown, key);
      awaitDeletePrompt();
      capture(dir, "workspace-multi-delete-" + theme, window.deleteDialog().shell());
      window.deleteDialog().shell().close();
    }
  }

  /** Copies the main window's screen area to a PNG once a control has painted. */
  private void capture(String dir, String name, Control painted) {
    assertTrue(EventLoop.awaitPaint(display, painted, BOUND), name + " painted");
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
    loader.save(Path.of(dir, name + ".png").toString(), SWT.IMAGE_PNG);
    image.dispose();
  }
}
