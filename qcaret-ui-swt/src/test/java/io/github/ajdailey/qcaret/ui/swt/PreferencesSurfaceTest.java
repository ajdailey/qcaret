package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.MarkdownOpenMode;
import io.github.ajdailey.qcaret.app.config.NewLineEnding;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.PreferencesForm;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.editor.SwtKeys;
import io.github.ajdailey.qcaret.ui.swt.platform.DialogTabs;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.TabFolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Preferences dialog on a real window: validation, Apply, Cancel and Restore Defaults, the
 * Shortcuts tab, a theme switch while it shows, its remembered size. With {@code
 * -Dqcaret.screenshots=<dir>}, each group as a PNG.
 */
@Tag("swt")
class PreferencesSurfaceTest {
  private static final Duration BOUND = Duration.ofSeconds(10);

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
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp)),
            Preferences.DEFAULTS,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(1L << 30, 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys(), PlatformTraits.PLATFORM.linuxKeys()),
            false);
    window.attach(controller);
    controller.documents().newDocument();
    window.open();
  }

  @AfterEach
  void close() {
    try {
      display.setDarkThemePreferred(false);
      workers.close();
    } finally {
      display.dispose();
      assertNull(failure.get());
    }
  }

  private PreferencesDialog dialog() {
    controller.execute(CommandId.PREFERENCES);
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.preferencesDialog() != null
                    && !window.preferencesDialog().shell().isDisposed();
              }
            },
            BOUND));
    return window.preferencesDialog();
  }

  @Test
  void anInvalidFieldIsNamedAndTheDialogStaysOnItsTab() {
    PreferencesDialog dialog = dialog();
    dialog.pollSeconds().setText("0");
    assertFalse(dialog.apply());
    assertEquals(PreferencesForm.Group.FILES.ordinal(), dialog.folder().selection());
    assertTrue(
        dialog.message().getText().startsWith("Seconds between"), dialog.message().getText());
    assertFalse(dialog.shell().isDisposed());
    assertEquals(5, controller.preferences().options().pollSeconds());
    dialog.pollSeconds().setText("9");
    assertTrue(dialog.apply());
    assertEquals("", dialog.message().getText());
    assertEquals(9, controller.preferences().options().pollSeconds());
    dialog.shell().dispose();
  }

  @Test
  void restoreDefaultsChangesNothingUntilApplied() {
    PreferencesDialog dialog = dialog();
    dialog.pollSeconds().setText("9");
    assertTrue(dialog.apply());
    dialog.restoreDefaults();
    assertEquals("5", dialog.pollSeconds().getText());
    assertEquals(9, controller.preferences().options().pollSeconds());
    dialog.shell().dispose();
    assertEquals(9, controller.preferences().options().pollSeconds());
  }

  @Test
  void theMarkdownOpenModeRoundTrips() {
    PreferencesDialog dialog = dialog();
    assertEquals(1, dialog.openMode().getSelectionIndex());
    assertEquals(UiText.MARKDOWN_OPEN_SPLIT.text(), dialog.openMode().getText());
    dialog.openMode().select(2);
    assertTrue(dialog.apply());
    assertEquals(MarkdownOpenMode.PREVIEW, controller.preferences().options().markdownOpenMode());
    dialog.shell().dispose();
    dialog = dialog();
    assertEquals(2, dialog.openMode().getSelectionIndex());
    dialog.openMode().select(0);
    assertTrue(dialog.apply());
    assertEquals(MarkdownOpenMode.SOURCE, controller.preferences().options().markdownOpenMode());
    dialog.restoreDefaults();
    assertEquals(1, dialog.openMode().getSelectionIndex());
    dialog.shell().dispose();
  }

  @Test
  void clearHistoryAsksThenClearsAtOnceAndAnOpenFindBarFollows() {
    Preferences current = controller.settings().current();
    controller
        .settings()
        .set(
            current.withState(
                current
                    .state()
                    .withHistory(List.of("needle"), List.of("/mock"), List.of("*.mock"))
                    .withReplacements(List.of("thread"))));
    controller.execute(CommandId.REPLACE);
    final HistoryField field = window.findBar().fieldHistory();
    field.text().setText("typed");
    assertEquals(List.of("needle"), field.items());
    PreferencesDialog dialog = dialog();
    ClearHistoryDialog prompt = dialog.askClearHistory();
    prompt.cancel();
    assertTrue(prompt.shell().isDisposed());
    assertEquals(1, field.items().size());
    dialog.askClearHistory().clear();
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return field.items().isEmpty();
              }
            },
            BOUND));
    assertEquals(List.of(), window.findBar().replaceHistory().items());
    assertEquals("typed", field.text().getText());
    dialog.shell().close();
    assertEquals(List.of(), controller.settings().current().state().texts());
    assertEquals(List.of(), controller.settings().current().state().directories());
    assertEquals(List.of(), controller.settings().current().state().masks());
    assertEquals(List.of(), controller.settings().current().state().replacements());
  }

  private boolean fileHasHistory() {
    try {
      Path conf = temp.resolve("qcaret.conf");
      return Files.exists(conf) && Files.readString(conf).contains("search.history.text.0=needle");
    } catch (IOException e) {
      return false;
    }
  }

  /**
   * A directory at {@code qcaret.conf} fails the read and the write without making the settings
   * directory read-only, which would turn saving off for the process.
   */
  @Test
  void aClearHistoryTheFileRefusesSaysSoKeepsTheSettingsAndARetryClearsIt() throws Exception {
    Preferences current = controller.settings().current();
    controller
        .settings()
        .set(
            current
                .withOptions(current.options().withCompletionChars(3))
                .withState(current.state().withHistory(List.of("needle"), List.of(), List.of())));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return fileHasHistory();
          }
        });
    PreferencesDialog dialog = dialog();
    Path conf = temp.resolve("qcaret.conf");
    byte[] saved = Files.readAllBytes(conf);
    Files.delete(conf);
    Path blocker = Files.createDirectory(conf).resolve("blocker");
    Files.writeString(blocker, "x");
    dialog.askClearHistory().clear();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return UiText.PREFERENCES_HISTORY_NOT_REMOVED.text().equals(window.noticeText());
          }
        });
    assertEquals(3, controller.preferences().options().completionChars());
    assertEquals(List.of(), controller.settings().current().state().texts());
    Files.delete(blocker);
    Files.delete(conf);
    Files.write(conf, saved);
    window.endNotice(UiText.PREFERENCES_HISTORY_NOT_REMOVED.text());
    dialog.askClearHistory().clear();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !fileHasHistory();
          }
        });
    assertEquals(List.of(), controller.settings().current().state().texts());
    assertEquals(3, controller.preferences().options().completionChars());
    assertEquals("", window.noticeText());
    dialog.shell().dispose();
  }

  private void await(BooleanSupplier condition) {
    assertTrue(EventLoop.runUntil(display, condition, BOUND), window.noticeText());
  }

  @Test
  void aSecondOpenRaisesTheSameDialog() {
    PreferencesDialog first = dialog();
    assertSame(first, dialog());
    first.shell().dispose();
  }

  @Test
  void aKeyIsRefusedWhenItTypesOrIsTakenAndTheCommandTakesAFreeOne() {
    PreferencesDialog dialog = dialog();
    dialog.folder().select(PreferencesForm.Group.KEYS.ordinal());
    dialog.select(CommandId.COMPARE_DOCUMENTS);
    dialog.addCaptured();
    assertEquals(UiText.PREFERENCES_KEY_NO_KEY.text(), dialog.keyMessage().getText());
    dialog.record(new KeyStroke(0, 'k'));
    dialog.addCaptured();
    assertTrue(dialog.keyMessage().getText().contains("types text"));
    dialog.record(new KeyStroke(KeyStroke.PRIMARY, 's'));
    dialog.addCaptured();
    assertTrue(dialog.keyMessage().getText().contains("Save"), dialog.keyMessage().getText());
    KeyStroke free = new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT, 'k');
    dialog.record(free);
    dialog.addCaptured();
    assertEquals("", dialog.keyMessage().getText());
    dialog.record(free);
    dialog.addCaptured();
    assertEquals(
        UiText.PREFERENCES_KEY_ALREADY.format(
            free.text(PlatformTraits.PLATFORM.macKeys()), CommandId.COMPARE_DOCUMENTS.title()),
        dialog.keyMessage().getText());
    Menu bar = window.shell().getMenuBar();
    MenuItem item = window.menuBar().item(CommandId.COMPARE_DOCUMENTS);
    assertTrue(dialog.apply());
    assertEquals(free, controller.keymap().accelerator(CommandId.COMPARE_DOCUMENTS));
    assertSame(item, window.menuBar().item(CommandId.COMPARE_DOCUMENTS));
    assertEquals(SwtKeys.accelerator(free), item.getAccelerator());
    assertTrue(
        item.getText().contains(free.text(PlatformTraits.PLATFORM.macKeys())), item.getText());
    dialog.select(CommandId.COMPARE_DOCUMENTS);
    dialog.selectKey(0);
    dialog.removeSelected();
    assertTrue(dialog.apply());
    assertNull(controller.keymap().accelerator(CommandId.COMPARE_DOCUMENTS));
    assertEquals(0, item.getAccelerator());
    assertEquals(CommandId.COMPARE_DOCUMENTS.label(), item.getText());
    // A key change keeps the bar; on GTK 4 a replaced bar crashed the JVM when a dialog closed.
    assertSame(bar, window.shell().getMenuBar());
    final PreferencesDialog closed = dialog;
    closed.shell().close();
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return closed.shell().isDisposed() && !display.readAndDispatch();
              }
            },
            BOUND));
  }

  @Test
  void theKeysTabButtonsHaveDistinctMnemonicsWithTheDialogButtons() {
    PreferencesDialog dialog = dialog();
    List<Button> keys = new ArrayList<Button>();
    buttons(dialog.folder().page(PreferencesForm.Group.KEYS.ordinal()), keys);
    List<String> texts = new ArrayList<String>();
    for (Button button : keys) {
      texts.add(button.getText());
    }
    assertEquals(
        List.of("Clear", "A&dd", "&Remove", "Default &Keys", "Re&store All Defaults"), texts);
    List<Button> all = new ArrayList<Button>(keys);
    for (Control child : dialog.shell().getChildren()) {
      if (child != dialog.folder().control()) {
        buttons(child, all);
      }
    }
    List<Character> mnemonics = new ArrayList<Character>();
    for (Button button : all) {
      String text = button.getText();
      int at = text.indexOf('&');
      if (at >= 0) {
        char mnemonic = Character.toLowerCase(text.charAt(at + 1));
        assertFalse(mnemonics.contains(mnemonic), text + " in " + mnemonics);
        mnemonics.add(mnemonic);
      }
    }
    dialog.shell().dispose();
  }

  /**
   * Each page's mnemonics differ from each other and from the dialog's buttons: Alt+A on the Editor
   * page toggled Auto-close instead of pressing Apply.
   */
  @Test
  void noPageSharesAMnemonicWithItselfOrTheDialogButtons() {
    PreferencesDialog dialog = dialog();
    Control folder = dialog.folder().control();
    for (int i = 0; i < dialog.folder().count(); i++) {
      List<Control> roots = new ArrayList<Control>(List.of(dialog.shell().getChildren()));
      roots.add(dialog.folder().page(i));
      assertEquals(
          List.of(), Mnemonics.clashes(roots, folder), tabText(dialog.folder(), i) + " page");
    }
    dialog.shell().dispose();
  }

  @Test
  void restoreAllDefaultsDropsEveryKeyOverride() {
    PreferencesDialog dialog = dialog();
    dialog.folder().select(PreferencesForm.Group.KEYS.ordinal());
    KeyStroke free = new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT, 'k');
    dialog.select(CommandId.COMPARE_DOCUMENTS);
    dialog.record(free);
    dialog.addCaptured();
    dialog.select(CommandId.SAVE);
    dialog.selectKey(0);
    dialog.removeSelected();
    assertTrue(dialog.apply());
    assertEquals(free, controller.keymap().accelerator(CommandId.COMPARE_DOCUMENTS));
    assertNull(controller.keymap().accelerator(CommandId.SAVE));
    push(dialog, UiText.BUTTON_RESET_ALL_KEYS);
    assertTrue(dialog.apply());
    assertNull(controller.keymap().accelerator(CommandId.COMPARE_DOCUMENTS));
    assertEquals(
        new KeyStroke(KeyStroke.PRIMARY, 's'), controller.keymap().accelerator(CommandId.SAVE));
    assertTrue(controller.preferences().shortcuts().keys().isEmpty());
    dialog.shell().dispose();
  }

  @Test
  void theSessionRestoreBoxIsSavedAndRestoredToOn() {
    PreferencesDialog dialog = dialog();
    Button box = find(dialog, UiText.PREFERENCES_SESSION_RESTORE);
    assertTrue(box.getSelection());
    box.setSelection(false);
    assertTrue(dialog.apply());
    assertFalse(controller.preferences().options().sessionRestore());
    dialog.restoreDefaults();
    assertTrue(box.getSelection());
    assertFalse(controller.preferences().options().sessionRestore());
    dialog.shell().dispose();
  }

  /** Adds the push buttons under a control, in order. */
  /** Returns a tab's title from either dialog folder class. */
  private static String tabText(DialogTabs tabs, int index) {
    Composite folder = tabs.control();
    return folder instanceof CTabFolder dark
        ? dark.getItem(index).getText()
        : ((TabFolder) folder).getItem(index).getText();
  }

  private static void buttons(Control control, List<Button> found) {
    if (control instanceof Button button && (button.getStyle() & SWT.PUSH) != 0) {
      found.add(button);
    }
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        buttons(child, found);
      }
    }
  }

  private static Button find(PreferencesDialog dialog, UiText label) {
    List<Control> pending = new ArrayList<Control>(List.of(dialog.shell().getChildren()));
    while (!pending.isEmpty()) {
      Control control = pending.remove(pending.size() - 1);
      if (control instanceof Button button && button.getText().equals(label.text())) {
        return button;
      }
      if (control instanceof Composite composite) {
        pending.addAll(List.of(composite.getChildren()));
      }
    }
    throw new AssertionError("no " + label);
  }

  private static void push(PreferencesDialog dialog, UiText label) {
    find(dialog, label).notifyListeners(SWT.Selection, new Event());
  }

  @Test
  void aThemeSwitchLeavesTheDialogWorking() {
    PreferencesDialog dialog = dialog();
    dialog.theme().select(ThemeMode.DARK.ordinal());
    assertTrue(dialog.apply());
    assertSame(Palette.DARK, window.palette());
    controller.execute(CommandId.THEME_LIGHT);
    assertSame(Palette.LIGHT, window.palette());
    assertFalse(dialog.shell().isDisposed());
    dialog.restoreDefaults();
    assertTrue(dialog.apply());
    assertSame(Palette.LIGHT, window.palette());
    dialog.shell().dispose();
  }

  /** G2: an open dialog kept showing Theme: Dark after View > Theme > Light. */
  @Test
  void anOpenDialogShowsAThemeChosenFromTheMenuAndKeepsItsEdits() {
    PreferencesDialog dialog = dialog();
    dialog.pollSeconds().setText("7");
    controller.execute(CommandId.THEME_DARK);
    assertEquals(ThemeMode.DARK.ordinal(), dialog.theme().getSelectionIndex());
    controller.execute(CommandId.THEME_SYSTEM);
    assertEquals(ThemeMode.SYSTEM.ordinal(), dialog.theme().getSelectionIndex());
    controller.execute(CommandId.THEME_LIGHT);
    assertEquals(ThemeMode.LIGHT.ordinal(), dialog.theme().getSelectionIndex());
    assertEquals("7", dialog.pollSeconds().getText());
    dialog.shell().dispose();
  }

  @Test
  void theViewTabAndTheNewFileListsRoundTrip() {
    PreferencesDialog dialog = dialog();
    assertEquals(
        UiText.PREFERENCES_TAB_VIEW.text(),
        tabText(dialog.folder(), PreferencesForm.Group.VIEW.ordinal()));
    assertEquals(0, dialog.newLineEnding().getSelectionIndex());
    assertEquals("UTF-8", dialog.newEncoding().getText());
    assertFalse(dialog.view().wordWrap().getSelection());
    assertTrue(dialog.view().toolbar().getSelection());
    assertFalse(dialog.view().memoryIndicator().getSelection());
    dialog.view().wordWrap().setSelection(true);
    dialog.view().toolbar().setSelection(false);
    dialog.view().memoryIndicator().setSelection(true);
    dialog.newLineEnding().select(1);
    dialog.newEncoding().select(dialog.newEncoding().indexOf("windows-1252"));
    assertTrue(dialog.apply());
    Preferences p = controller.preferences();
    assertTrue(p.state().view().wordWrap());
    assertFalse(p.state().toolbar());
    assertEquals(NewLineEnding.CRLF, p.options().newLineEnding());
    assertEquals("windows-1252", p.options().newEncoding());
    assertFalse(controller.documents().wrap());
    assertFalse(window.toolbarRow().row().getVisible());
    assertTrue(p.state().memoryIndicator());
    assertTrue(window.memoryGauge().control().getVisible());
    dialog.shell().dispose();
    PreferencesDialog again = dialog();
    assertTrue(again.view().wordWrap().getSelection());
    assertFalse(again.view().toolbar().getSelection());
    assertTrue(again.view().memoryIndicator().getSelection());
    assertEquals(1, again.newLineEnding().getSelectionIndex());
    assertEquals("windows-1252", again.newEncoding().getText());
    again.restoreDefaults();
    assertFalse(again.view().wordWrap().getSelection());
    assertEquals(0, again.newLineEnding().getSelectionIndex());
    again.shell().dispose();
  }

  @Test
  void theDefaultWorkspaceShowsClearsAndRestoresItsDefault() throws IOException {
    Path folder = Files.createDirectories(temp.resolve("default")).toRealPath();
    Preferences current = controller.settings().current();
    controller
        .settings()
        .set(current.withOptions(current.options().withWorkspaceDefault(folder.toString())));
    PreferencesDialog dialog = dialog();
    WorkspaceDefaultRow row = dialog.workspaceDefault();
    assertEquals(folder.toString(), row.field().getText());
    assertFalse(row.field().getEditable());
    assertEquals(UiText.PREFERENCES_WORKSPACE_DEFAULT_NONE.text(), row.field().getMessage());
    assertTrue(row.chooseButton().isEnabled());
    dialog.restoreDefaults();
    assertEquals("", row.field().getText());
    assertEquals(folder.toString(), controller.preferences().options().workspaceDefault());
    row.show(folder.toString());
    row.clearButton().notifyListeners(SWT.Selection, null);
    assertEquals("", row.field().getText());
    assertTrue(dialog.apply());
    assertEquals("", controller.preferences().options().workspaceDefault());
    dialog.shell().dispose();
  }

  @Test
  void aNewSizeIsRememberedAtClose() {
    PreferencesDialog dialog = dialog();
    dialog.shell().setSize(700, 560);
    final int width = dialog.shell().getSize().x;
    dialog.shell().dispose();
    assertNotNull(controller.dialogSize("preferences"));
    assertEquals(width, controller.dialogSize("preferences").width());
    PreferencesDialog again = dialog();
    assertEquals(width, again.shell().getSize().x);
    again.shell().dispose();
  }

  // A GTK 4 TabFolder can report a wrapping label's one-line width as its own, which opened
  // QLogg's Preferences over 1024 px wide. The work area clamps the shell, so the preferred width
  // is checked too.
  @Test
  void preferencesOpensNarrowerThan1024() {
    PreferencesDialog dialog = dialog();
    int preferred = dialog.shell().computeSize(SWT.DEFAULT, SWT.DEFAULT).x;
    assertTrue(preferred < 1024, "preferred width " + preferred);
    assertTrue(dialog.shell().getSize().x < 1024, "width " + dialog.shell().getSize().x);
    for (int i = 0; i < dialog.folder().count(); i++) {
      int page = dialog.folder().page(i).computeSize(SWT.DEFAULT, SWT.DEFAULT).x;
      assertTrue(page < 1024, "page " + i + " width " + page);
    }
    dialog.shell().dispose();
  }

  @Test
  void screenshotsWhenAsked() {
    String dir = System.getProperty("qcaret.screenshots");
    assumeTrue(dir != null, "qcaret.screenshots not set");
    PreferencesDialog dialog = dialog();
    dialog.shell().forceActive();
    String[] names = {"editor", "view", "files", "search", "appearance", "keys"};
    for (int i = 0; i < names.length; i++) {
      dialog.folder().select(i);
      capture(dir, "preferences-" + names[i]);
    }
    dialog.folder().select(PreferencesForm.Group.FILES.ordinal());
    dialog.pollSeconds().setText("0");
    dialog.apply();
    capture(dir, "preferences-invalid");
    dialog.shell().dispose();
    controller.execute(CommandId.THEME_DARK);
    PreferencesDialog dark = dialog();
    dark.shell().forceActive();
    dark.workspaceDefault().show(temp.getRoot().resolve("projects").resolve("site").toString());
    dark.folder().select(PreferencesForm.Group.SEARCH.ordinal());
    capture(dir, "preferences-search-dark");
    dark.shell().dispose();
  }

  private void pause(int millis) {
    final long until = System.nanoTime() + millis * 1_000_000L;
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

  /** Copies the screen to a PNG. */
  private void capture(String dir, String name) {
    pause(700);
    Rectangle bounds = display.getBounds();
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
