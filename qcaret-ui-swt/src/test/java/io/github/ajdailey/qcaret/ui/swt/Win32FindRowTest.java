package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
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
import io.github.ajdailey.qcaret.app.controller.WindowSet;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * On win32, from screen pixels: the find row of a main window behind modal Preferences under Dark,
 * where the window is disabled. After a light start and a switch to Dark the window waits for its
 * rebuild; after a dark start it needs none. Either way the Previous button's face and the Match
 * Case box read dark, and the find field's top three rows read as those of a field created under
 * the dark setting beside it. Pins against the light-built window's {@code #fdfdfd} faces with
 * black text, white boxes and light field borders (G1 FIELDTHEME, OBERON). After the switch back to
 * Light the face and box read light again. Skipped where the screen does not show the window.
 */
@Tag("swt")
class Win32FindRowTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  /** Luminance under which a face or box reads dark: {@code #333333} is 0.03, white 1. */
  private static final double DARK = 0.2;

  /** Luminance over which a face or box reads light: {@code #fdfdfd} is 0.98. */
  private static final double LIGHT = 0.8;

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
  void aLightBuiltWindowsFindRowReadsDarkBehindPreferences() {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 native theme");
    open(false);
    switchTo(true);
    assertSame(window, slot.window(), "the rebuild waits for Preferences");
    assertFindRowDark();
    switchTo(false);
    assertSame(window, slot.window(), "no rebuild after the switch back");
    double face = luminance(mode(previous(), whole(previous())));
    assertTrue(face > LIGHT, "Previous face under light, luminance " + face);
    double box = luminance(mode(matchCase(), box(matchCase())));
    assertTrue(box > LIGHT, "Match Case box under light, luminance " + box);
  }

  @Test
  void aDarkBuiltWindowsFindRowReadsDarkBehindPreferences() {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 native theme");
    open(true);
    assertFindRowDark();
  }

  /**
   * Opens one main window through a {@link WindowSet} whose rebuild waits for a dialog, shows the
   * find bar with {@code 0} and opens Preferences below the window.
   */
  private void open(boolean dark) {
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
    set =
        new WindowSet(
            workers,
            new SwtUiDispatcher(display),
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf"))),
            Preferences.DEFAULTS.withTheme(mode),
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
                MainWindow rebuilt = new MainWindow(display, controller.theme().palette());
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
    window = new MainWindow(display, dark ? Palette.DARK : Palette.LIGHT);
    slot = new MainWindowSlot(window);
    controller = new ApplicationController(set, slot);
    window.attach(controller);
    views.add(slot, controller);
    window.place(new WindowGeometry.Request(0, 0, 1000, 360), null);
    window.open();
    controller.documents().newDocument();
    controller.execute(CommandId.FIND);
    window.findBar().field().setText("0");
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
    window.preferencesDialog().shell().setLocation(bounds.x, bounds.y + bounds.height + 10);
    settle();
    ScreenProbe.parkPointer(window.shell());
    ScreenProbe.assumeShows(window.shell());
  }

  private void assertFindRowDark() {
    double face = luminance(mode(previous(), whole(previous())));
    assertTrue(face < DARK, "Previous face under dark, luminance " + face);
    double box = luminance(mode(matchCase(), box(matchCase())));
    assertTrue(box < DARK, "Match Case box under dark, luminance " + box);
    Text field = window.findBar().field();
    Text reference = dark(field);
    assertEquals(rows(reference), rows(field), "the find field's top rows");
  }

  /**
   * Returns a field created now, under the dark setting, over the notice label at the find field's
   * height and width, holding {@code 0}.
   */
  private Text dark(Text field) {
    Composite row = field.getParent();
    while (row.getParent() != window.findBar().control()) {
      row = row.getParent();
    }
    Control notice = null;
    for (Control child : row.getChildren()) {
      if (child instanceof org.eclipse.swt.widgets.Label) {
        notice = child;
      }
    }
    assertNotNull(notice, "the notice label");
    Text reference = new Text(row, SWT.SINGLE | SWT.BORDER);
    GridData excluded = new GridData();
    excluded.exclude = true;
    reference.setLayoutData(excluded);
    reference.setText("0");
    Point origin = row.toControl(field.getParent().toDisplay(field.getLocation()));
    Point size = field.getSize();
    reference.setBounds(notice.getLocation().x, origin.y, size.x, size.y);
    reference.moveAbove(null);
    settle();
    return reference;
  }

  /** Returns the modes of a field's top three rows over the middle half of its width. */
  private List<RGB> rows(Text field) {
    Point size = field.getSize();
    List<RGB> modes = new ArrayList<RGB>();
    for (int y = 0; y < 3; y++) {
      modes.add(mode(field, new Rectangle(size.x / 4, y, size.x / 2, 1)));
    }
    return modes;
  }

  private Button previous() {
    return button(UiText.BUTTON_PREVIOUS.text());
  }

  private Button matchCase() {
    return button(UiText.FIND_MATCH_CASE.text());
  }

  private Button button(String text) {
    List<Control> pending = new ArrayList<Control>();
    pending.add(window.findBar().control());
    while (!pending.isEmpty()) {
      Control at = pending.remove(0);
      if (at instanceof Button found && text.equals(found.getText())) {
        return found;
      }
      if (at instanceof Composite composite) {
        pending.addAll(Arrays.asList(composite.getChildren()));
      }
    }
    throw new AssertionError("no button " + text);
  }

  private static Rectangle whole(Control control) {
    Point size = control.getSize();
    return new Rectangle(0, 0, size.x, size.y);
  }

  /** Returns a 3 by 3 square inside the check box, 6 pixels in from its left edge. */
  private static Rectangle box(Control control) {
    return new Rectangle(5, control.getSize().y / 2 - 1, 3, 3);
  }

  /** Switches the theme through the settings, as Preferences does, and lets the window settle. */
  private void switchTo(boolean dark) {
    set.settings().set(set.settings().current().withTheme(dark ? ThemeMode.DARK : ThemeMode.LIGHT));
    settle();
  }

  /**
   * Reads an area of a control's bounds from the screen until two reads match; returns its mode.
   */
  private RGB mode(final Control control, final Rectangle area) {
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
    return Pixels.mode(shot[0]);
  }

  private ImageData capture(Control control, Rectangle area) {
    Point origin = control.getParent().toDisplay(control.getLocation());
    Image image = new Image(display, Math.max(1, area.width), Math.max(1, area.height));
    GC gc = new GC(display);
    try {
      gc.copyArea(image, origin.x + area.x, origin.y + area.y);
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

  private void settle() {
    runUntil(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !display.readAndDispatch();
          }
        });
    display.update();
  }
}
