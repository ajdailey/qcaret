package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.MarkdownOpenMode;
import io.github.ajdailey.qcaret.app.config.Options;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.WindowSet;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.PreferencesForm;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.app.view.WorkspaceNode;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.ChromeColors;
import io.github.ajdailey.qcaret.ui.swt.platform.Contrast;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Slider;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.ToolItem;
import org.eclipse.swt.widgets.Tree;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/**
 * A live theme Apply with Preferences and Keyboard Shortcuts open, through a real {@link WindowSet}
 * whose main window rebuild waits for Preferences. On win32 Preferences is replaced in place,
 * keeping an unapplied field, the tab and the bounds, and Keyboard Shortcuts stays with its filter;
 * elsewhere both stay. On win32, from screen pixels while both stay open with a Hex Viewer: after
 * Light -> Dark the Preferences page, the Keyboard Shortcuts table, the editor's horizontal scroll
 * track, the Workspace Browser's vertical scroll track and path field, holding the folder, and the
 * title bars of the main window, Keyboard Shortcuts and the Hex Viewer read dark, and after the
 * switch back light, from a light and a dark start; under dark the Hex Viewer's scroll track
 * matches the Workspace Browser's; the checked Markdown switch item keeps its text at {@link
 * #GLYPH} contrast on its fill. Pins against faults seen on Windows 11 at 150%: the page stayed
 * light until the dialog closed, the track read {@code #f0f0f0} until the rebuild, the title bars
 * kept their creation side until a restart, and the Hex Viewer's track read {@code #202020} where
 * the others read {@code #171717}; a main window field holding text stayed {@code #2b2b2b} after
 * Dark -> Light, and after Light -> Dark from a light start the checked toggles drew the dark glyph
 * on the dark fill. Screen tests skip where the screen does not show the window.
 */
@Tag("swt")
class LiveSwitchTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  /** Luminance under which an area reads dark: the dark track {@code #171717} is 0.01. */
  private static final double DARK = 0.2;

  /** Luminance over which an area reads light: the light track {@code #f0f0f0} is 0.87. */
  private static final double LIGHT = 0.8;

  /** Least contrast of a checked item's text on its fill: a dark glyph on it read 1.35. */
  private static final double GLYPH = 3;

  /** Pixels left out at each edge: a dark control's edge rows are light outlines. */
  private static final int INSET = 3;

  /**
   * Largest channel difference between two dark scroll tracks that match: 0x16 to 0x17 on Windows
   * 11.
   */
  private static final int SAME_TRACK = 3;

  @TempDir Path temp;

  private final List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
  private Display display;
  private Workers workers;
  private WindowSet set;
  private MainWindow window;
  private MainWindowSlot slot;
  private ApplicationController controller;

  @AfterEach
  void close() {
    if (display == null) {
      return;
    }
    if (slot != null && slot.window().preferencesDialog() != null) {
      slot.window().preferencesDialog().shell().close();
    }
    set.quit();
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return slot == null || slot.window().shell().isDisposed();
          }
        },
        BOUND);
    display.setDarkThemePreferred(false);
    display.dispose();
    workers.close();
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void aSwitchReplacesPreferencesOnWin32AndKeepsItsFields() throws IOException {
    open(false);
    PreferencesDialog old = window.preferencesDialog();
    old.folder().select(PreferencesForm.Group.FILES.ordinal());
    old.rightMargin().setText("97");
    Rectangle bounds = old.shell().getBounds();
    ShortcutsWindow shortcuts = window.shortcutsWindow();
    shortcuts.filter().setText("mock");
    switchTo(true);
    PreferencesDialog now = window.preferencesDialog();
    assertSame(window, slot.window(), "the rebuild waits for Preferences");
    assertSame(shortcuts, window.shortcutsWindow(), "Keyboard Shortcuts recolored in place");
    assertFalse(shortcuts.shell().isDisposed(), "Keyboard Shortcuts open");
    assertEquals("mock", shortcuts.filter().getText(), "Keyboard Shortcuts filter kept");
    if (!"win32".equals(SWT.getPlatform())) {
      assertSame(old, now, "Preferences follows the theme live");
      return;
    }
    assertNotSame(old, now, "Preferences replaced");
    assertTrue(old.shell().isDisposed(), "the old dialog closed");
    assertFalse(now.shell().isDisposed(), "the new dialog open");
    assertEquals("97", now.rightMargin().getText(), "unapplied field kept");
    assertEquals(PreferencesForm.Group.FILES.ordinal(), now.folder().selection(), "tab kept");
    assertEquals(bounds, now.shell().getBounds(), "bounds kept");
  }

  @Test
  void aLightStartsDialogsAndScrollTracksFollowALiveApply() throws IOException {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 native theme");
    open(false);
    openHexViewer();
    assumeScreen();
    applyAndAssert(true);
    applyAndAssert(false);
  }

  @Test
  void aDarkStartsDialogsAndScrollTracksFollowALiveApply() throws IOException {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 native theme");
    open(true);
    openHexViewer();
    assumeScreen();
    applyAndAssert(false);
    applyAndAssert(true);
  }

  /**
   * Opens one main window through a {@link WindowSet} whose rebuild waits for a dialog, with a
   * Markdown document, so the toolbar shows the Markdown switch with Source checked, and the
   * Workspace Browser listing a folder of 80 files, then Preferences below the window and Keyboard
   * Shortcuts to its right, inside the work area.
   */
  private void open(boolean dark) throws IOException {
    ThemeMode mode = dark ? ThemeMode.DARK : ThemeMode.LIGHT;
    display = new Display();
    workers =
        new Workers(
            1,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failures.add(error);
              }
            });
    SwtThemeService theme = SwtThemeService.open(display, mode);
    // Preferences rereads the file at opening; a file holding another theme switches it live.
    ConfigStore config =
        new ConfigStore(
            new SettingsLocation(
                SettingsMode.EXPLICIT, Files.createDirectories(temp.resolve("conf"))));
    Preferences preferences =
        Preferences.DEFAULTS
            .withTheme(mode)
            .withOptions(Options.DEFAULTS.withMarkdownOpenMode(MarkdownOpenMode.SOURCE));
    assertTrue(config.save(Preferences.DEFAULTS, preferences));
    set =
        new WindowSet(
            workers,
            new SwtUiDispatcher(display),
            config,
            preferences,
            theme,
            new MemoryBudget(Runtime.getRuntime().maxMemory(), 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    final WindowViews views =
        new WindowViews(
            display,
            new WindowViews.Factory() {
              @Override
              public MainWindow create(ApplicationController controller) {
                MainWindow rebuilt =
                    new MainWindow(display, controller.theme().palette(), new RecordingPrograms());
                rebuilt.attach(controller);
                return rebuilt;
              }
            },
            new ShownMenus(
                display,
                new Predicate<Menu>() {
                  @Override
                  public boolean test(Menu menu) {
                    return menu.getVisible();
                  }
                }));
    theme.setWindowRebuild(views);
    window = new MainWindow(display, dark ? Palette.DARK : Palette.LIGHT, new RecordingPrograms());
    slot = new MainWindowSlot(window);
    controller = new ApplicationController(set, slot);
    window.attach(controller);
    views.add(slot, controller);
    window.place(new WindowGeometry.Request(0, 0, 700, 300), null);
    window.open();
    controller.loadGrammars();
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return controller.grammars().set() != null;
              }
            }),
        "grammars");
    final Path guide = Files.writeString(temp.resolve("mock-guide.md"), "# Mock guide\n");
    controller.documents().open(List.of(guide));
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.markdownSwitch().items()[0] != null;
              }
            }),
        "Markdown switch shown");
    final Path root = Files.createDirectory(temp.resolve("mock-files")).toRealPath();
    for (int i = 0; i < 80; i++) {
      Files.writeString(root.resolve(String.format("mock-%02d.txt", i)), "mock\n");
    }
    controller.workspace().set(root);
    controller.execute(CommandId.WORKSPACE_BROWSER);
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.workspaceDock() != null
                    && window.workspaceDock().tree().getItemCount() >= 80;
              }
            }),
        "Workspace Browser rows");
    controller.execute(CommandId.PREFERENCES);
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.preferencesDialog() != null;
              }
            }),
        "Preferences open");
    Rectangle bounds = window.shell().getBounds();
    Rectangle work = window.shell().getMonitor().getClientArea();
    int top = bounds.y + bounds.height + 10;
    window
        .preferencesDialog()
        .shell()
        .setBounds(bounds.x, top, 640, Math.min(500, work.y + work.height - top - 10));
    controller.execute(CommandId.KEYBOARD_SHORTCUTS);
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.shortcutsWindow() != null;
              }
            }),
        "Keyboard Shortcuts open");
    int left = bounds.x + bounds.width + 10;
    window
        .shortcutsWindow()
        .shell()
        .setBounds(left, bounds.y, Math.min(360, work.x + work.width - left - 10), bounds.height);
    settle();
  }

  /**
   * Opens a Hex Viewer on one workspace file below Keyboard Shortcuts and beside Preferences,
   * narrower than a row, so its horizontal scroll bar shows. The Hex Viewer opens last and stays
   * the active window, so it sits in the bottom row: Windows 11 draws the active window's shadow
   * down to about 80 px below it, and a title bar there read luminance 0.67 under light.
   */
  private void openHexViewer() throws IOException {
    Path file = temp.resolve("mock-files").toRealPath().resolve("mock-00.txt");
    controller
        .workspace()
        .openInHexViewer(new WorkspaceNode(file, "mock-00.txt", WorkspaceNode.Kind.FILE));
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.hexViews().windows().size() == 1;
              }
            }),
        "Hex Viewer open");
    Rectangle bounds = window.shell().getBounds();
    Rectangle work = window.shell().getMonitor().getClientArea();
    int left = bounds.x + 650;
    int top = bounds.y + bounds.height + 10;
    hexWindow()
        .shell()
        .setBounds(
            left,
            top,
            Math.min(360, work.x + work.width - left - 10),
            Math.min(400, work.y + work.height - top - 10));
    assertTrue(
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return hexWindow().pane().horizontalBar().getVisible();
              }
            }),
        "Hex Viewer horizontal bar shown");
    settle();
  }

  private HexWindow hexWindow() {
    return window.hexViews().windows().get(0);
  }

  /** Aborts the running test unless a screen read shows the main window. */
  private void assumeScreen() {
    ScreenProbe.parkPointer(window.shell());
    ScreenProbe.assumeShows(window.shell());
  }

  /**
   * Sets the theme in the Preferences form and presses Apply, as the user does, then reads every
   * area and asserts them together. Keyboard Shortcuts and the scroll tracks change inside the
   * switch, so they are read before the Preferences replacement, which a later UI turn opens; the
   * page is read after a bounded wait for it, whether or not it came.
   */
  private void applyAndAssert(final boolean dark) {
    final PreferencesDialog dialog = window.preferencesDialog();
    dialog.theme().select(dark ? ThemeMode.DARK.ordinal() : ThemeMode.LIGHT.ordinal());
    assertTrue(dialog.apply(), "Apply took the form");
    settle();
    final double table = luminance(shortcutsTable());
    final double track = luminance(track());
    final RGB dockRgb = dockTrack();
    final double dock = luminance(dockRgb);
    final double path = luminance(pathField());
    final int caption = captionHeight(window.shortcutsWindow().shell());
    final double mainTitle = luminance(titleBar(window.shell(), caption));
    final double shortcutsTitle = luminance(titleBar(window.shortcutsWindow().shell(), caption));
    final double hexTitle = luminance(titleBar(hexWindow().shell(), caption));
    final RGB hexTrack = hexTrack();
    final String toggles = togglesRead();
    runUntil(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.preferencesDialog() != dialog;
          }
        });
    settle();
    final double page = settledPage(dark);
    final String side = dark ? "dark" : "light";
    assertAll(
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, page, "Preferences page under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, table, "Keyboard Shortcuts table under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, track, "editor scroll track under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, dock, "Workspace Browser scroll track under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, path, "Workspace Browser path field under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, mainTitle, "main window title bar under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, shortcutsTitle, "Keyboard Shortcuts title bar under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, hexTitle, "Hex Viewer title bar under " + side);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSide(dark, luminance(hexTrack), "Hex Viewer scroll track under " + side);
            if (dark) {
              assertTrue(
                  near(hexTrack, dockRgb),
                  "Hex Viewer scroll track " + hexTrack + ", Workspace Browser's " + dockRgb);
            }
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertTrue(toggles.isEmpty(), "checked Markdown switch item under " + side + toggles);
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertNotSame(dialog, window.preferencesDialog(), "Preferences replaced");
          }
        },
        new Executable() {
          @Override
          public void execute() {
            assertSame(window, slot.window(), "the rebuild waits for Preferences");
          }
        });
  }

  private static void assertSide(boolean dark, double luminance, String what) {
    if (dark) {
      assertTrue(luminance < DARK, what + ", luminance " + luminance);
    } else {
      assertTrue(luminance > LIGHT, what + ", luminance " + luminance);
    }
  }

  /** Switches the theme through the settings, as a system setting change does. */
  private void switchTo(boolean dark) {
    PreferencesDialog dialog = window.preferencesDialog();
    set.settings().set(set.settings().current().withTheme(dark ? ThemeMode.DARK : ThemeMode.LIGHT));
    waitForReplacement(dialog);
  }

  private void waitForReplacement(final PreferencesDialog old) {
    if ("win32".equals(SWT.getPlatform())) {
      assertTrue(
          runUntil(
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return window.preferencesDialog() != old;
                }
              }),
          "Preferences replaced");
    }
    settle();
  }

  /** Returns the mode of the Keyboard Shortcuts table inside its edges. */
  private RGB shortcutsTable() {
    ShortcutsWindow shortcuts = window.shortcutsWindow();
    assertFalse(shortcuts.shell().isDisposed(), "Keyboard Shortcuts open");
    Point size = shortcuts.table().getSize();
    return mode(
        shortcuts.table(), new Rectangle(INSET, INSET, size.x - 2 * INSET, size.y - 2 * INSET));
  }

  /**
   * Returns the mode of the lower half of the Workspace Browser's vertical scroll track, above its
   * down arrow; the thumb sits at the top.
   */
  private RGB dockTrack() {
    Tree tree = window.workspaceDock().tree();
    assertNotNull(tree.getVerticalBar(), "Workspace Browser vertical bar");
    assertTrue(tree.getVerticalBar().getVisible(), "Workspace Browser vertical bar shown");
    Point size = tree.getSize();
    int bar = tree.getVerticalBar().getSize().x;
    int x = size.x - tree.getBorderWidth() - bar / 2;
    return mode(tree, new Rectangle(x, size.y / 2, 1, size.y / 2 - 2 * bar));
  }

  /**
   * Reads each checked Markdown switch item inside its edges: the fill is the mode, the text the
   * color of highest contrast on it. Returns an empty string when every checked item shows and its
   * text reaches {@link #GLYPH}, else the readings.
   */
  private String togglesRead() {
    StringBuilder read = new StringBuilder();
    int checked = 0;
    for (ToolItem toggle : window.markdownSwitch().items()) {
      if (toggle == null || !toggle.getSelection()) {
        continue;
      }
      checked++;
      if (window.toolbarRow().hidden().contains(toggle)) {
        read.append(", ").append(toggle.getText()).append(" behind More");
        continue;
      }
      Rectangle item = toggle.getBounds();
      Point origin = toggle.getParent().toDisplay(item.x, item.y);
      ImageData shot =
          stableShot(
              toggle.getParent(),
              new Rectangle(
                  origin.x + INSET,
                  origin.y + INSET,
                  item.width - 2 * INSET,
                  item.height - 2 * INSET));
      RGB fill = Pixels.mode(shot);
      RGB glyph = Pixels.strongest(shot, fill);
      double contrast = Contrast.ratio(glyph, fill);
      if (contrast < GLYPH) {
        read.append(", ").append(toggle.getText()).append(" text ").append(glyph);
        read.append(" on fill ").append(fill).append(", ").append(contrast);
      }
    }
    if (checked == 0) {
      read.append(", none checked");
    }
    return read.toString();
  }

  /** Returns the mode of the Workspace Browser's path field inside its edges. */
  private RGB pathField() {
    Text path = window.workspaceDock().bar().path();
    assertTrue(path.getCharCount() > 0, "the path field holds the folder");
    Point size = path.getSize();
    return mode(path, new Rectangle(INSET, INSET, size.x - 2 * INSET, size.y - 2 * INSET));
  }

  private static boolean near(RGB a, RGB b) {
    return Math.abs(a.red - b.red) <= SAME_TRACK
        && Math.abs(a.green - b.green) <= SAME_TRACK
        && Math.abs(a.blue - b.blue) <= SAME_TRACK;
  }

  /** Returns the height of a shell's title bar and top frame: a shell without a menu bar. */
  private static int captionHeight(Shell shell) {
    return shell.toDisplay(0, 0).y - shell.getBounds().y;
  }

  /**
   * Returns the mode of a shell's title bar: the row halfway down a title bar {@code caption} high,
   * from 30% to 60% of the shell's width inside the work area, between the title and the buttons.
   */
  private RGB titleBar(Shell shell, int caption) {
    Rectangle bounds = shell.getBounds();
    Rectangle work = shell.getMonitor().getClientArea();
    int left = bounds.x + bounds.width * 3 / 10;
    int right = Math.min(bounds.x + bounds.width * 6 / 10, work.x + work.width);
    return modeAt(shell, new Rectangle(left, bounds.y + caption / 2, right - left, 1));
  }

  /**
   * Returns the mode of the Hex Viewer's horizontal scroll track between the thumb, which sits at
   * the left, and the right arrow, inside the work area. An arrow is as wide as the bar is high.
   */
  private RGB hexTrack() {
    Slider bar = hexWindow().pane().horizontalBar();
    assertTrue(bar.getVisible(), "Hex Viewer horizontal bar shown");
    assertEquals(bar.getMinimum(), bar.getSelection(), "Hex Viewer thumb at the left");
    Point size = bar.getSize();
    Point origin = bar.toDisplay(0, 0);
    Rectangle work = bar.getMonitor().getClientArea();
    int track = size.x - 2 * size.y;
    int thumbEnd =
        origin.x + size.y + track * bar.getThumb() / (bar.getMaximum() - bar.getMinimum());
    int left = thumbEnd + INSET;
    int right = Math.min(origin.x + size.x - size.y, work.x + work.width) - INSET;
    assertTrue(right > left, "Hex Viewer track shown right of the thumb");
    return modeAt(bar, new Rectangle(left, origin.y + size.y / 2, right - left, 1));
  }

  /**
   * Reads the Preferences page's luminance until it reads on the theme's side or {@link #BOUND}
   * passes, and returns the last read. Windows 11 draws the replacement blended with the window
   * under it while its opening animation runs, as the sibling log viewer measured on {@code
   * windows-11-arm}.
   */
  private double settledPage(final boolean dark) {
    final double[] read = new double[1];
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            display.update();
            read[0] = luminance(page());
            return dark ? read[0] < DARK : read[0] > LIGHT;
          }
        },
        BOUND);
    return read[0];
  }

  /** Returns the mode of the shown Preferences page inside its edges and the work area. */
  private RGB page() {
    PreferencesDialog dialog = window.preferencesDialog();
    assertFalse(dialog.shell().isDisposed(), "Preferences open");
    Composite page = dialog.folder().page(dialog.folder().selection());
    Point size = page.getSize();
    Point origin = page.toDisplay(0, 0);
    Rectangle work = page.getMonitor().getClientArea();
    int height = Math.min(size.y - 2 * INSET, work.y + work.height - origin.y - 2 * INSET);
    return mode(page, new Rectangle(INSET, INSET, size.x - 2 * INSET, height));
  }

  /** Returns the mode of the middle half of the editor's horizontal scroll bar's middle row. */
  private RGB track() {
    StyledText text = editor(window.shell());
    assertNotNull(text.getHorizontalBar(), "editor horizontal bar");
    assertTrue(text.getHorizontalBar().getVisible(), "editor horizontal bar shown");
    Point size = text.getSize();
    int bar = text.getHorizontalBar().getSize().y;
    int y = text.getClientArea().height + bar / 2;
    return mode(text, new Rectangle(size.x / 4, y, size.x / 2, 1));
  }

  private static StyledText editor(Shell shell) {
    List<Control> pending = new ArrayList<Control>();
    pending.add(shell);
    while (!pending.isEmpty()) {
      Control at = pending.remove(0);
      if (at instanceof StyledText found
          && found.isVisible()
          && found.getData(ChromeColors.PALETTE_COLORED) != null
          && (found.getStyle() & SWT.H_SCROLL) != 0) {
        return found;
      }
      if (at instanceof Composite composite) {
        pending.addAll(Arrays.asList(composite.getChildren()));
      }
    }
    throw new AssertionError("no editor");
  }

  /**
   * Reads an area of a control's bounds from the screen until two reads match; returns its mode.
   */
  private RGB mode(Control control, Rectangle area) {
    Point origin = control.getParent().toDisplay(control.getLocation());
    return modeAt(
        control, new Rectangle(origin.x + area.x, origin.y + area.y, area.width, area.height));
  }

  /**
   * Returns the mode of an area of the screen, in display coordinates, read by {@link #stableShot}.
   */
  private RGB modeAt(Control control, Rectangle area) {
    return Pixels.mode(stableShot(control, area));
  }

  /** Reads an area of the screen, in display coordinates, until two reads match. */
  private ImageData stableShot(final Control control, final Rectangle area) {
    final ImageData[] shot = {null};
    runUntil(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            display.update();
            ImageData previous = shot[0];
            shot[0] = capture(control, area);
            return previous != null && Arrays.equals(previous.data, shot[0].data);
          }
        });
    return shot[0];
  }

  private ImageData capture(Control control, Rectangle area) {
    Image image = new Image(display, Math.max(1, area.width), Math.max(1, area.height));
    GC gc = new GC(display);
    try {
      gc.copyArea(image, area.x, area.y);
      return Pixels.read(image, control);
    } finally {
      gc.dispose();
      image.dispose();
    }
  }

  private static double luminance(RGB rgb) {
    return 0.2126 * channel(rgb.red) + 0.7152 * channel(rgb.green) + 0.0722 * channel(rgb.blue);
  }

  private static double channel(int value) {
    double c = value / 255.0;
    return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
  }

  private boolean runUntil(BooleanSupplier condition) {
    return EventLoop.runUntil(display, condition, BOUND);
  }

  /** Dispatches every pending event, then paints every window's pending damage. */
  private void settle() {
    EventLoop.drain(display, BOUND);
    display.update();
  }
}
