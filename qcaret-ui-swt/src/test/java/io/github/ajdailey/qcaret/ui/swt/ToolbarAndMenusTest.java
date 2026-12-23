package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.MenuTable;
import io.github.ajdailey.qcaret.app.command.ShortcutOverrides;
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
import io.github.ajdailey.qcaret.core.document.Selection;
import io.github.ajdailey.qcaret.core.document.SelectionSet;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.editor.SwtKeys;
import io.github.ajdailey.qcaret.ui.swt.platform.AccessibleName;
import io.github.ajdailey.qcaret.ui.swt.platform.AtkNames;
import io.github.ajdailey.qcaret.ui.swt.platform.MenuBehavior;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import io.github.ajdailey.qcaret.ui.swt.platform.RunningPlatform;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.accessibility.ACC;
import org.eclipse.swt.accessibility.AccessibleEvent;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.ToolBar;
import org.eclipse.swt.widgets.ToolItem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The main toolbar, the editor menu, the tab menu's close and folder items, the line-number toggle,
 * the macOS Window menu controls, the tool windows' main menus and the accessible names in a real
 * window. Popups are never shown to a pump: each test hides one before draining, since a win32
 * popup would hold the test in its loop.
 */
@Tag("swt")
class ToolbarAndMenusTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private ConfigStore config;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  @BeforeEach
  void open() throws Exception {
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
    config = new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf")));
    controller =
        new ApplicationController(
            workers,
            new SwtUiDispatcher(display),
            window,
            config,
            Preferences.DEFAULTS,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(Runtime.getRuntime().maxMemory(), 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    window.attach(controller);
    window.place(new WindowGeometry.Request(null, null, 800, 500), null);
    window.open();
    drain();
  }

  @AfterEach
  void close() {
    try {
      controller.documents().dispose();
      workers.close();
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

  private void openFile(String name, String text) throws Exception {
    Path file = temp.resolve(name);
    Files.writeString(file, text, StandardCharsets.UTF_8);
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
        "open");
    drain();
  }

  private MenuItem item(CommandId command) {
    return window.menuBar().item(command);
  }

  private ToolItem button(CommandId command) {
    return window.mainToolBar().item(command);
  }

  private void click(CommandId command) {
    button(command).notifyListeners(SWT.Selection, new Event());
    drain();
  }

  /** Sends the pointer's context menu request at an offset and returns the hidden popup. */
  private Menu rightClick(StyledText text, int offset) {
    Point at = text.getLocationAtOffset(offset);
    Point point = text.toDisplay(at.x + 1, at.y + 1);
    Event event = new Event();
    event.x = point.x;
    event.y = point.y;
    event.detail = SWT.MENU_MOUSE;
    return menuFor(text, event);
  }

  private Menu menuFor(StyledText text, Event event) {
    text.notifyListeners(SWT.MenuDetect, event);
    Menu menu = window.editorMenu().menu();
    assertNotNull(menu);
    menu.setVisible(false);
    return menu;
  }

  private static MenuItem entry(Menu menu, CommandId command) {
    for (MenuItem item : menu.getItems()) {
      if (item.getData() == command) {
        return item;
      }
    }
    throw new AssertionError(command.name());
  }

  private SelectionSet selections() {
    return controller.documents().activeEditor().selections().selections();
  }

  private void select(int anchor, int caret) {
    controller.documents().activeEditor().selectFromView(anchor, caret);
    drain();
  }

  @Test
  void theToolbarHoldsTheCommandsInOrderWithIconsAndKeysInTheToolTips() {
    ToolBar bar = window.mainToolBar().bar();
    assertTrue(bar.getVisible());
    assertEquals(MainToolBar.COMMANDS.length, bar.getItemCount());
    Keymap keymap = controller.keymap();
    for (int i = 0; i < MainToolBar.COMMANDS.length; i++) {
      CommandId command = MainToolBar.COMMANDS[i];
      ToolItem item = bar.getItem(i);
      if (command == null) {
        assertTrue((item.getStyle() & SWT.SEPARATOR) != 0);
        continue;
      }
      assertSame(item, button(command));
      assertNotNull(item.getImage(), command.name());
      String tip = item.getToolTipText();
      assertTrue(tip.startsWith(command.title()), tip);
      assertTrue(tip.contains(keymap.keysText(command)), tip);
    }
    assertTrue(
        bar.getBounds().y < window.tabs().getParent().getParent().getParent().getBounds().y + 1);
  }

  @Test
  void aKeyChangeReachesTheToolTip() {
    KeyStroke stroke = new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT, 'k');
    Keymap changed =
        controller
            .keymap()
            .withOverrides(ShortcutOverrides.NONE.with(CommandId.SAVE, List.of(stroke)));
    window.setKeymap(changed);
    String keys = changed.keysText(CommandId.SAVE);
    assertEquals(
        CommandId.SAVE.title() + " (" + keys + ")", button(CommandId.SAVE).getToolTipText());
  }

  @Test
  void theButtonsRunTheirCommandsAndFollowTheCommandStates() throws Exception {
    assertTrue(button(CommandId.NEW).getEnabled());
    assertFalse(button(CommandId.SAVE).getEnabled());
    assertFalse(button(CommandId.CUT).getEnabled());
    click(CommandId.NEW);
    assertEquals(1, window.tabs().getItemCount());
    assertTrue(button(CommandId.SAVE).getEnabled());
    assertFalse(button(CommandId.CUT).getEnabled());
    assertFalse(button(CommandId.COPY).getEnabled());
    assertFalse(button(CommandId.UNDO).getEnabled());
    assertFalse(button(CommandId.SAVE_ALL).getEnabled());
    controller.documents().activeEditor().type("typed");
    drain();
    assertTrue(button(CommandId.SAVE_ALL).getEnabled());
    assertTrue(button(CommandId.UNDO).getEnabled());
    assertFalse(button(CommandId.REDO).getEnabled());
    click(CommandId.UNDO);
    assertEquals("", window.activeText().getText());
    drain();
    assertFalse(button(CommandId.UNDO).getEnabled());
    click(CommandId.REDO);
    assertEquals("typed", window.activeText().getText());
    controller.documents().activeEditor().selectFromView(0, 5);
    drain();
    assertTrue(button(CommandId.CUT).getEnabled());
    assertTrue(item(CommandId.COPY).getEnabled());
    click(CommandId.FIND);
    assertTrue(window.findBar().control().getVisible());
    int before = window.editorFont().getFontData()[0].getHeight();
    click(CommandId.ZOOM_IN);
    assertEquals(before + 1, window.editorFont().getFontData()[0].getHeight());
    click(CommandId.ZOOM_OUT);
    assertEquals(before, window.editorFont().getFontData()[0].getHeight());
    controller.execute(CommandId.READ_ONLY);
    drain();
    assertFalse(button(CommandId.PASTE).getEnabled());
    assertTrue(button(CommandId.COPY).getEnabled());
  }

  @Test
  void viewToolbarHidesTheRowAndSavesTheChoice() throws Exception {
    final Composite bar = window.toolbarRow().row();
    int shownTop = window.tabs().toDisplay(0, 0).y;
    MenuItem toggle = window.menuBar().item(CommandId.TOOLBAR);
    window.menuBar().sync(CommandGroup.VIEW);
    assertTrue(toggle.getSelection());
    toggle.notifyListeners(SWT.Selection, new Event());
    drain();
    assertFalse(bar.getVisible());
    assertFalse(toggle.getSelection());
    assertTrue(window.tabs().toDisplay(0, 0).y < shownTop);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !config.load().state().toolbar();
          }
        },
        "saved");
    controller.execute(CommandId.TOOLBAR);
    drain();
    assertTrue(bar.getVisible());
    assertEquals(shownTop, window.tabs().toDisplay(0, 0).y);
  }

  /**
   * GTK 4 SWT 3.136.0 lays out an image-only item at its padding alone, 12 px wide, and draws no
   * icon: its picture measures 0 high for any width under GTK 4.14.
   */
  @Test
  void everyButtonIsWideEnoughForItsIcon() {
    for (CommandId command : MainToolBar.COMMANDS) {
      if (command != null) {
        ToolItem item = button(command);
        Image image = item.getImage();
        assertNotNull(image, command.name());
        assertTrue(
            item.getBounds().width > image.getBounds().width
                && item.getBounds().height > image.getBounds().height,
            command.name() + " " + item.getBounds());
      }
    }
  }

  @Test
  void theButtonsTakeTheOtherInkOnADarkBackground() {
    // Hidden, the ink comes from getBackground on every platform: GTK 4 draws no set color.
    window.setToolbarShown(false);
    ToolBar bar = window.mainToolBar().bar();
    bar.setBackground(new Color(240, 240, 240));
    window.toolIcons().reink();
    Image light = button(CommandId.SAVE).getImage();
    bar.setBackground(new Color(30, 30, 30));
    window.toolIcons().reink();
    assertTrue(window.toolIcons().darkBackground());
    assertNotSame(light, button(CommandId.SAVE).getImage());
    assertTrue(light.isDisposed());
  }

  /** Items for Undo, Cut and Copy stay disabled here: their keys are not accelerators. */
  @Test
  void editKeysWorkInEveryFocusWhateverTheItemsShow() throws Exception {
    assumeTrue(
        "gtk".equals(SWT.getPlatform()) && !"1".equals(System.getenv("SWT_GTK4")),
        "keys posted through Display.post: GTK 3 only");
    openFile("keys.txt", "alpha\n");
    final StyledText text = window.activeText();
    window.shell().forceActive();
    controller.execute(CommandId.FIND);
    drain();
    final Text field = window.findBar().field();
    field.setText("needle");
    field.setSelection(new Point(0, 6));
    field.setFocus();
    drain();
    assertFalse(item(CommandId.CUT).getEnabled());
    assertFalse(item(CommandId.COPY).getEnabled());
    assertFalse(item(CommandId.UNDO).getEnabled());
    press('x');
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return field.getText().isEmpty();
          }
        },
        "Ctrl+X in the find field");
    assertEquals("needle", clipboard());
    press('v');
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return "needle".equals(field.getText());
          }
        },
        "Ctrl+V in the find field");
    field.setSelection(new Point(0, 3));
    press('c');
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return "nee".equals(clipboard());
          }
        },
        "Ctrl+C in the find field");
    controller.documents().activeEditor().type("typed");
    drain();
    assertEquals(true, item(CommandId.UNDO).getEnabled());
    press('z');
    drain();
    assertEquals("typedalpha\n", text.getText());

    controller.documents().activeEditor().selectFromView(0, 5);
    controller.execute(CommandId.READ_ONLY);
    drain();
    text.setFocus();
    drain();
    assertTrue(item(CommandId.COPY).getEnabled());
    press('c');
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return "typed".equals(clipboard());
          }
        },
        "Ctrl+C in a read-only view");
  }

  private void press(char key) {
    post(SWT.KeyDown, SWT.CTRL, 0);
    post(SWT.KeyDown, 0, key);
    post(SWT.KeyUp, 0, key);
    post(SWT.KeyUp, SWT.CTRL, 0);
    drain();
  }

  private void post(int type, int keyCode, int character) {
    Event event = new Event();
    event.type = type;
    event.keyCode = keyCode;
    event.character = (char) character;
    assertTrue(display.post(event));
  }

  private String clipboard() {
    Clipboard clipboard = new Clipboard(display);
    try {
      return (String) clipboard.getContents(TextTransfer.getInstance());
    } finally {
      clipboard.dispose();
    }
  }

  @Test
  void aThemeSwitchReinksFromTheDrawnBackgroundAndFadesDisabledButtons() {
    assumeTrue("gtk".equals(SWT.getPlatform()), "a theme switch re-inks on GTK only");
    final ToolIcons icons = window.toolIcons();
    assertFalse(icons.darkBackground());
    assertSame(icons.get(ToolIcons.SAVE), button(CommandId.SAVE).getImage());
    controller.execute(CommandId.THEME_DARK);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return icons.darkBackground();
          }
        },
        "dark ink");
    assertFalse(button(CommandId.SAVE).getEnabled());
    assertNotSame(icons.get(ToolIcons.SAVE), button(CommandId.SAVE).getImage());
    assertSame(icons.get(ToolIcons.NEW), button(CommandId.NEW).getImage());
    click(CommandId.NEW);
    assertSame(icons.get(ToolIcons.SAVE), button(CommandId.SAVE).getImage());
    controller.execute(CommandId.THEME_LIGHT);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !icons.darkBackground();
          }
        },
        "light ink");
  }

  @Test
  void menuItemsShowTheirCommandsIconsAndCheckItemsNone() {
    assumeFalse("cocoa".equals(SWT.getPlatform()) || gtk4(), "no menu images");
    ToolIcons icons = window.menuIcons().icons();
    assertSame(icons.get(ToolIcons.NEW), item(CommandId.NEW).getImage());
    assertSame(icons.get(ToolIcons.HELP), item(CommandId.USER_GUIDE).getImage());
    assertNotSame(icons.get(ToolIcons.NEW), item(CommandId.TOOLBAR).getImage());
    for (CommandId command : CommandId.values()) {
      MenuItem menuItem = window.menuBar().item(command);
      if (menuItem != null && command.check() && menuItem.getImage() != null) {
        assertSame(icons.blank(), menuItem.getImage(), command.name());
      }
    }
  }

  @Test
  void theEditorMenuShowsTheMenuBarsIcons() throws Exception {
    assumeFalse("cocoa".equals(SWT.getPlatform()) || gtk4(), "no menu images");
    openFile("icons.txt", "one\n");
    Menu menu = rightClick(window.activeText(), 1);
    ToolIcons icons = window.menuIcons().icons();
    assertSame(icons.get(ToolIcons.SELECT_ALL), entry(menu, CommandId.SELECT_ALL).getImage());
    assertSame(item(CommandId.SELECT_ALL).getImage(), entry(menu, CommandId.SELECT_ALL).getImage());
  }

  @Test
  void listingCascadesCarryNoIcons() {
    Menu file = window.menuBar().menu(CommandGroup.FILE);
    for (MenuItem holder : file.getItems()) {
      if (holder.getMenu() != null) {
        for (MenuItem entry : holder.getMenu().getItems()) {
          assertNull(entry.getImage(), entry.getText());
        }
      }
    }
  }

  @Test
  void editCascadesListTheEncodeDecodeAndLineCommandsInOrder() {
    Menu codecs = item(CommandId.BASE64_ENCODE).getParent();
    assertEquals(
        Arrays.asList(
            CommandId.BASE64_ENCODE,
            CommandId.BASE64_DECODE,
            null,
            CommandId.URL_ENCODE,
            CommandId.URL_DECODE,
            null,
            CommandId.XML_ESCAPE,
            CommandId.XML_UNESCAPE,
            null,
            CommandId.JSON_ESCAPE,
            CommandId.JSON_UNESCAPE),
        commandsOf(codecs));
    Menu edit = window.menuBar().menu(CommandGroup.EDIT);
    int caseHolder = edit.indexOf(item(CommandId.SWAP_CASE).getParent().getParentItem());
    MenuItem holder = edit.getItem(caseHolder + 1);
    assertSame(codecs, holder.getMenu());
    assertEquals(UiText.MENU_ENCODE_DECODE.text(), holder.getText());
    assertEquals(
        Arrays.asList(
            CommandId.DUPLICATE,
            CommandId.DELETE_LINE,
            CommandId.MOVE_LINES_UP,
            CommandId.MOVE_LINES_DOWN,
            CommandId.JOIN_LINES,
            null,
            CommandId.REMOVE_DUPLICATE_LINES,
            CommandId.REMOVE_BLANK_LINES,
            CommandId.REVERSE_LINES,
            CommandId.TRIM_LEADING_WHITESPACE,
            CommandId.TRIM_TRAILING_WHITESPACE,
            CommandId.WRAP_PARAGRAPH,
            null,
            CommandId.INDENT_TO_SPACES,
            CommandId.INDENT_TO_TABS),
        commandsOf(item(CommandId.REVERSE_LINES).getParent()));
    assertEquals(
        Arrays.asList(
            CommandId.SORT_LINES_ASCENDING,
            CommandId.SORT_LINES_DESCENDING,
            CommandId.SORT_LINES_IGNORE_CASE,
            CommandId.SORT_LINES_NUMERIC),
        commandsOf(item(CommandId.SORT_LINES_NUMERIC).getParent()));
  }

  /** Returns a menu's commands in order, null for a separator. */
  private List<CommandId> commandsOf(Menu menu) {
    List<CommandId> out = new ArrayList<CommandId>();
    for (MenuItem entry : menu.getItems()) {
      CommandId found = null;
      for (CommandId command : CommandId.values()) {
        if (item(command) == entry) {
          found = command;
        }
      }
      assertTrue(found != null || (entry.getStyle() & SWT.SEPARATOR) != 0, entry.getText());
      out.add(found);
    }
    return out;
  }

  /**
   * Minimize and Zoom are command-table items on cocoa only, first in the Window menu, and act on
   * the active window the main window owns.
   */
  @Test
  void theWindowMenuCarriesMinimizeAndZoomOnlyWhereThePlatformAsks() {
    Menu windowMenu = window.menuBar().menu(CommandGroup.WINDOW);
    boolean controls = RunningPlatform.COCOA;
    assertEquals(controls, windowMenu.getItem(0).getData() == CommandId.MINIMIZE);
    if (controls) {
      assertEquals(CommandId.ZOOM_WINDOW, windowMenu.getItem(1).getData());
      assertTrue((windowMenu.getItem(2).getStyle() & SWT.SEPARATOR) != 0);
      assertEquals(CommandId.NEW_WINDOW, windowMenu.getItem(3).getData());
    } else {
      assertEquals(CommandId.NEW_WINDOW, windowMenu.getItem(0).getData());
    }
    Shell tool = new Shell(window.shell(), SWT.SHELL_TRIM);
    Shell nested = new Shell(tool, SWT.SHELL_TRIM);
    Shell other = new Shell(display);
    try {
      assertSame(tool, ActiveWindow.ownedBy(window.shell(), tool));
      assertSame(nested, ActiveWindow.ownedBy(window.shell(), nested));
      assertSame(window.shell(), ActiveWindow.ownedBy(window.shell(), window.shell()));
      assertSame(window.shell(), ActiveWindow.ownedBy(window.shell(), other));
      assertSame(window.shell(), ActiveWindow.ownedBy(window.shell(), null));
    } finally {
      other.dispose();
      tool.dispose();
    }
  }

  @Test
  void aToolWindowRunsTheMainMenusInItsMainWindowAndClosesItselfWhereThePlatformGivesThem() {
    ToolMenuBars menus =
        new ToolMenuBars(window.shell(), controller, window.menuIcons(), controller.keymap());
    MenuBehavior cocoa = PlatformTraits.of("cocoa", false).menuBehavior();
    Shell tool = new Shell(window.shell(), SWT.SHELL_TRIM);
    cocoa.toolWindowMenus(tool, ToolMenuBars.of(window.shell()));
    Shell nested = new Shell(tool, SWT.SHELL_TRIM);
    cocoa.toolWindowMenus(nested, ToolMenuBars.of(tool));
    assertNotNull(tool.getMenuBar());
    assertNotNull(nested.getMenuBar());
    assertEquals(2, menus.bars().size());
    assertSame(ToolMenuBars.NONE, ToolMenuBars.of(new Shell(display)));
    int tabs = window.tabs().getItemCount();
    MenuItem fresh = menus.bars().get(0).item(CommandId.NEW);
    assertSame(tool, fresh.getParent().getShell());
    fresh.notifyListeners(SWT.Selection, new Event());
    drain();
    assertEquals(tabs + 1, window.tabs().getItemCount());
    Menu before = tool.getMenuBar();
    menus.rebuild(
        controller
            .keymap()
            .withOverrides(
                ShortcutOverrides.NONE.with(
                    CommandId.RELOAD, List.of(new KeyStroke(0, KeyStroke.F1 + 4)))));
    assertSame(before, tool.getMenuBar());
    assertEquals(
        SwtKeys.accelerator(new KeyStroke(0, KeyStroke.F1 + 4)),
        menus.bars().get(0).item(CommandId.RELOAD).getAccelerator());
    assertNotNull(tool.getMenuBar().getItem(0).getMenu());
    nested.dispose();
    assertEquals(1, menus.bars().size());
    int open = window.tabs().getItemCount();
    MenuItem close = menus.bars().get(0).item(CommandId.CLOSE);
    menus.syncEnablement();
    assertTrue(close.getEnabled());
    close.notifyListeners(SWT.Selection, new Event());
    drain();
    assertTrue(tool.isDisposed());
    assertEquals(open, window.tabs().getItemCount());
    assertTrue(menus.bars().isEmpty());
    for (String platform : new String[] {"win32", "gtk"}) {
      Shell plain = new Shell(window.shell(), SWT.SHELL_TRIM);
      PlatformTraits.of(platform, false)
          .menuBehavior()
          .toolWindowMenus(plain, ToolMenuBars.of(window.shell()));
      assertNull(plain.getMenuBar(), platform);
      plain.dispose();
    }
  }

  @Test
  void dialogsGiveTheMainMenusToModelessShellsOnlyOnCocoa() {
    Shell tool = Dialogs.shell(window.shell(), "Tool", false);
    Shell modal = Dialogs.shell(window.shell(), "Modal", true);
    assertEquals(RunningPlatform.COCOA, tool.getMenuBar() != null);
    assertNull(modal.getMenuBar());
    modal.dispose();
    tool.dispose();
  }

  @Test
  void theTabButtonsTheOverviewStripAndEachViewCarryAccessibleNames() throws Exception {
    openFile("named.txt", "alpha\n");
    AccessibleName group = AccessibleName.of(window.tabButtons().control());
    assertEquals(UiText.ACCESSIBLE_TAB_BUTTONS.text(), group.name());
    for (Canvas button : window.tabButtons().buttons()) {
      AccessibleName name = AccessibleName.of(button);
      assertEquals(button.getToolTipText(), name.name());
    }
    AccessibleName overview = AccessibleName.of(window.activeEditor().overviewStrip());
    assertEquals(UiText.ACCESSIBLE_OVERVIEW.text(), overview.name());
    final AccessibleName view = AccessibleName.of(window.activeText());
    assertEquals("named.txt", window.tabs().getSelection().getText());
    assertEquals("named.txt", view.name());
    controller.documents().activeEditor().type("typed");
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            String title = window.tabs().getSelection().getText();
            return !"named.txt".equals(title) && title.equals(view.name());
          }
        },
        "the view's name follows the dirty title");
    String title = view.name();
    controller.execute(CommandId.SPLIT_HORIZONTAL);
    drain();
    List<EditorPane> panes = window.activeEditors();
    assertEquals(2, panes.size());
    assertEquals(
        UiText.ACCESSIBLE_VIEW_TOP.format(title), AccessibleName.of(panes.get(0).text()).name());
    assertEquals(
        UiText.ACCESSIBLE_VIEW_BOTTOM.format(title), AccessibleName.of(panes.get(1).text()).name());
    controller.execute(CommandId.SPLIT_VERTICAL);
    drain();
    assertEquals(
        UiText.ACCESSIBLE_VIEW_LEFT.format(title), AccessibleName.of(panes.get(0).text()).name());
    assertEquals(
        UiText.ACCESSIBLE_VIEW_RIGHT.format(title), AccessibleName.of(panes.get(1).text()).name());
    controller.execute(CommandId.UNSPLIT);
    drain();
    assertEquals(title, AccessibleName.of(window.activeText()).name());
  }

  @Test
  void theToolbarItemsAndTheOutlineCarryAccessibleNames() throws Exception {
    openFile("named.txt", "mock\n");
    ToolBar bar = window.mainToolBar().bar();
    ToolBarNames names = ToolBarNames.of(bar);
    int named = 0;
    for (int i = 0; i < bar.getItemCount(); i++) {
      AccessibleEvent event = new AccessibleEvent(bar.getAccessible());
      event.childID = i;
      names.getName(event);
      if (bar.getItem(i).getData() instanceof CommandId command) {
        assertEquals(command.title(), event.result);
        named++;
      } else {
        assertNull(event.result);
      }
    }
    int buttons = 0;
    for (CommandId command : MainToolBar.COMMANDS) {
      buttons += command == null ? 0 : 1;
    }
    assertEquals(buttons, named);
    AccessibleEvent self = new AccessibleEvent(bar.getAccessible());
    self.childID = ACC.CHILDID_SELF;
    names.getName(self);
    assertNull(self.result);
    assertEquals(
        UiText.ACCESSIBLE_OUTLINE.text(), AccessibleName.of(window.outlineDock().tree()).name());
    if ((RunningPlatform.GTK && !RunningPlatform.GTK4)) {
      for (CommandId command : MainToolBar.COMMANDS) {
        if (command != null) {
          assertEquals(command.title(), AtkNames.of(window.mainToolBar().item(command)));
        }
      }
      assertEquals(UiText.ACCESSIBLE_OUTLINE.text(), AtkNames.of(window.outlineDock().tree()));
    }
  }

  @Test
  void aKeyChangeRebuildsTheMenuBarWithItsIcons() {
    assumeFalse("cocoa".equals(SWT.getPlatform()) || gtk4(), "no menu images");
    window.setKeymap(controller.keymap());
    ToolIcons icons = window.menuIcons().icons();
    assertSame(icons.get(ToolIcons.OPEN), item(CommandId.OPEN).getImage());
  }

  @Test
  void aThemeSwitchReinksMenuItemsBothWaysAndFadesDisabledOnes() {
    assumeTrue("gtk".equals(SWT.getPlatform()) && !gtk4(), "menu images: GTK 3 only");
    final ToolIcons icons = window.menuIcons().icons();
    assertFalse(icons.darkBackground());
    Image light = item(CommandId.NEW).getImage();
    assertSame(icons.get(ToolIcons.SAVE), item(CommandId.SAVE).getImage());
    controller.execute(CommandId.THEME_DARK);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return icons.darkBackground();
          }
        },
        "light ink");
    assertTrue(light.isDisposed());
    assertFalse(item(CommandId.SAVE).getEnabled());
    assertNotSame(icons.get(ToolIcons.SAVE), item(CommandId.SAVE).getImage());
    assertSame(icons.get(ToolIcons.NEW), item(CommandId.NEW).getImage());
    click(CommandId.NEW);
    window.menuBar().syncEnablement();
    assertSame(icons.get(ToolIcons.SAVE), item(CommandId.SAVE).getImage());
    controller.execute(CommandId.THEME_LIGHT);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !icons.darkBackground();
          }
        },
        "dark ink");
    assertSame(icons.get(ToolIcons.NEW), item(CommandId.NEW).getImage());
  }

  private static boolean gtk4() {
    return "1".equals(System.getenv("SWT_GTK4"));
  }

  @Test
  void aNarrowWindowKeepsItsWidthAndTheEditor() throws Exception {
    openFile("narrow.txt", "text\n");
    window.shell().setSize(240, 400);
    drain();
    int client = window.shell().getClientArea().width;
    assertTrue(window.toolbarRow().row().getBounds().width <= client);
    assertTrue(window.tabs().getBounds().width <= client);
    assertTrue(window.tabs().getBounds().height > 100);
  }

  @Test
  void aRightClickInTheSelectionKeepsItAndOneOutsideMovesTheCaret() throws Exception {
    openFile("menu.txt", "one two three\nfour\n");
    StyledText text = window.activeText();
    select(4, 7);
    rightClick(text, 5);
    assertEquals(SelectionSet.of(List.of(Selection.of(4, 7)), 0), selections());
    rightClick(text, 10);
    assertEquals(SelectionSet.caret(10), selections());
  }

  @Test
  void aRightClickInASecondaryCaretsSelectionKeepsThemAll() throws Exception {
    openFile("multi.txt", "one two three\n");
    controller.documents().activeEditor().selectionsFromView(new int[] {0, 3, 4, 7}, 0);
    drain();
    rightClick(window.activeText(), 5);
    assertEquals(2, selections().size());
  }

  @Test
  void aKeyboardMenuMovesNothing() throws Exception {
    openFile("keys.txt", "one two three\n");
    select(4, 7);
    Event event = new Event();
    event.detail = SWT.MENU_KEYBOARD;
    menuFor(window.activeText(), event);
    assertEquals(SelectionSet.of(List.of(Selection.of(4, 7)), 0), selections());
  }

  @Test
  void theEditorMenuRunsItsCommandsAndShowsTheirKeys() throws Exception {
    openFile("run.txt", "one two\n");
    StyledText text = window.activeText();
    select(0, 3);
    Menu menu = rightClick(text, 1);
    int top = 0;
    String cascade = null;
    for (MenuTable.Entry entry : MenuTable.editorEntries()) {
      String submenu = MenuTable.editorSubmenu(entry.command());
      if (submenu == null || !submenu.equals(cascade)) {
        top += entry.separatorBefore() ? 2 : 1;
      }
      cascade = submenu;
    }
    assertEquals(top, menu.getItemCount());
    MenuItem copy = entry(menu, CommandId.COPY);
    assertTrue(copy.getText().endsWith("\t" + controller.keymap().menuKeyText(CommandId.COPY)));
    copy.notifyListeners(SWT.Selection, new Event());
    assertEquals("one", window.clipboardText());
    entry(menu, CommandId.TOGGLE_BOOKMARK).notifyListeners(SWT.Selection, new Event());
    drain();
    assertTrue(window.menuBar().states().enabled(CommandId.NEXT_BOOKMARK));
    entry(menu, CommandId.SELECT_ALL).notifyListeners(SWT.Selection, new Event());
    drain();
    assertEquals("one two\n", text.getSelectionText());
    assertSame(menu, rightClick(text, 1));
  }

  @Test
  void theEditorMenuFollowsTheCommandStates() throws Exception {
    openFile("state.txt", "one\n");
    Menu plain = rightClick(window.activeText(), 1);
    assertFalse(entry(plain, CommandId.TOGGLE_FOLD).getEnabled());
    assertFalse(entry(plain, CommandId.COPY).getEnabled());
    controller.documents().activeEditor().selectFromView(0, 3);
    controller.execute(CommandId.READ_ONLY);
    drain();
    Menu menu = rightClick(window.activeText(), 1);
    assertFalse(entry(menu, CommandId.CUT).getEnabled());
    assertFalse(entry(menu, CommandId.PASTE).getEnabled());
    assertTrue(entry(menu, CommandId.COPY).getEnabled());
  }

  @Test
  void theEditorMenuActsOnTheViewItOpenedOver() throws Exception {
    openFile("split.txt", "one two\n");
    controller.execute(CommandId.SPLIT_HORIZONTAL);
    drain();
    List<EditorPane> panes = window.activeEditors();
    assertEquals(2, panes.size());
    StyledText first = panes.get(0).text();
    StyledText second = panes.get(1).text();
    first.setFocus();
    drain();
    Menu menu = rightClick(second, 2);
    assertSame(panes.get(1), window.activeEditor());
    entry(menu, CommandId.SELECT_ALL).notifyListeners(SWT.Selection, new Event());
    drain();
    assertEquals("one two\n", second.getSelectionText());
    assertEquals("", first.getSelectionText());
  }

  @Test
  void aKeyChangeReachesTheEditorMenu() throws Exception {
    openFile("key.txt", "one\n");
    Menu before = rightClick(window.activeText(), 1);
    KeyStroke stroke = new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT, 'k');
    Keymap changed =
        controller
            .keymap()
            .withOverrides(ShortcutOverrides.NONE.with(CommandId.COPY, List.of(stroke)));
    window.setKeymap(changed);
    assertTrue(before.isDisposed());
    MenuItem copy = entry(rightClick(window.activeText(), 1), CommandId.COPY);
    assertTrue(copy.getText().endsWith("\t" + changed.keysText(CommandId.COPY)));
  }

  private MenuItem tabEntry(Menu menu, UiText label) {
    for (MenuItem item : menu.getItems()) {
      if (item.getText().equals(label.text())) {
        return item;
      }
    }
    throw new AssertionError(label.name());
  }

  @Test
  void theTabMenuClosesEachSide() throws Exception {
    openFile("a.txt", "a");
    openFile("b.txt", "b");
    openFile("c.txt", "c");
    openFile("d.txt", "d");
    Menu first = window.showTabMenu(0);
    first.setVisible(false);
    assertFalse(tabEntry(first, UiText.TAB_CLOSE_LEFT).getEnabled());
    assertTrue(tabEntry(first, UiText.TAB_CLOSE_RIGHT).getEnabled());
    assertTrue(tabEntry(first, UiText.TAB_OPEN_FOLDER).getEnabled());
    Menu second = window.showTabMenu(1);
    second.setVisible(false);
    tabEntry(second, UiText.TAB_CLOSE_LEFT).notifyListeners(SWT.Selection, new Event());
    drain();
    assertEquals(3, window.tabs().getItemCount());
    assertEquals("b.txt", window.tabs().getItem(0).getText());
    assertEquals("d.txt", window.tabs().getSelection().getText());
    Menu third = window.showTabMenu(0);
    third.setVisible(false);
    tabEntry(third, UiText.TAB_CLOSE_RIGHT).notifyListeners(SWT.Selection, new Event());
    drain();
    assertEquals(1, window.tabs().getItemCount());
    assertEquals("b.txt", window.tabs().getSelection().getText());
    Menu last = window.showTabMenu(0);
    last.setVisible(false);
    assertFalse(tabEntry(last, UiText.TAB_CLOSE_RIGHT).getEnabled());
  }

  @Test
  void anUntitledTabHasNoFolder() {
    controller.execute(CommandId.NEW);
    drain();
    Menu menu = window.showTabMenu(0);
    menu.setVisible(false);
    assertFalse(tabEntry(menu, UiText.TAB_OPEN_FOLDER).getEnabled());
  }

  /**
   * The built menus, walked with every top menu shown once: the menu bar titles, each menu and
   * cascade, including Encoding's charset cascades and View > Syntax, and the editor and tab menus.
   * No two items of one menu share a mnemonic; no menu is exempt.
   */
  @Test
  void noBuiltMenuRepeatsAMnemonic() throws Exception {
    controller.loadGrammars();
    openFile("letters.java", "class A {}\n");
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !window.menuBar().states().syntaxMenu().isEmpty();
          }
        },
        "grammars listed");
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.menuBar().otherEncodings(true).getEnabled();
          }
        },
        "charsets listed");
    for (CommandGroup group : CommandGroup.values()) {
      Menu menu = window.menuBar().menu(group);
      if (menu != null) {
        menu.notifyListeners(SWT.Show, new Event());
      }
    }
    assertTrue(window.menuBar().item(CommandId.RELOAD_GRAMMARS).getParent().getItemCount() > 2);
    assertMnemonics("menu bar", window.shell().getMenuBar());
    Menu windows = window.menuBar().menu(CommandGroup.WINDOW);
    assertTrue(windows.getItem(windows.getItemCount() - 1).getText().startsWith("&1 "));
    assertMnemonics("editor menu", rightClick(window.activeText(), 1));
    Menu tab = window.showTabMenu(0);
    tab.setVisible(false);
    assertMnemonics("tab menu", tab);
  }

  private static void assertMnemonics(String name, Menu menu) {
    List<Character> seen = new ArrayList<Character>();
    for (MenuItem item : menu.getItems()) {
      if ((item.getStyle() & SWT.SEPARATOR) != 0) {
        continue;
      }
      String text = item.getText();
      int tab = text.indexOf('\t');
      String label = tab < 0 ? text : text.substring(0, tab);
      if (item.getMenu() != null) {
        assertMnemonics(name + " > " + label, item.getMenu());
      }
      for (int i = 0; i < label.length() - 1; i++) {
        if (label.charAt(i) == '&' && label.charAt(i + 1) == '&') {
          i++;
        } else if (label.charAt(i) == '&') {
          char key = Character.toLowerCase(label.charAt(i + 1));
          assertFalse(seen.contains(key), name + ": '" + key + "' again in " + label);
          seen.add(key);
          break;
        }
      }
    }
  }

  @Test
  void viewLineNumbersNarrowsTheGutterOfEveryViewAndLaterOnes() throws Exception {
    openFile("numbers.txt", "one\ntwo\n");
    EditorPane pane = window.activeEditor();
    int shown = pane.gutterWidth();
    int margin = pane.text().getLeftMargin();
    MenuItem toggle = window.menuBar().item(CommandId.LINE_NUMBERS);
    window.menuBar().sync(CommandGroup.VIEW);
    assertTrue(toggle.getSelection());
    toggle.notifyListeners(SWT.Selection, new Event());
    drain();
    assertFalse(toggle.getSelection());
    int hidden = pane.gutterWidth();
    assertTrue(hidden < shown);
    assertEquals(margin - (shown - hidden), pane.text().getLeftMargin());
    assertTrue(pane.foldColumn() >= EditorPane.BOOKMARK_COLUMN);
    controller.execute(CommandId.SPLIT_VERTICAL);
    drain();
    assertEquals(hidden, window.activeEditors().get(1).gutterWidth());
    openFile("later.txt", "one\n");
    assertEquals(hidden, window.activeEditor().gutterWidth());
    controller.execute(CommandId.LINE_NUMBERS);
    drain();
    assertEquals(shown, window.activeEditor().gutterWidth());
    assertEquals(shown, pane.gutterWidth());
  }
}
