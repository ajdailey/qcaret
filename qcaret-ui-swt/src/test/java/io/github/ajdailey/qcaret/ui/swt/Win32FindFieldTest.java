package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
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
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.file.Path;
import java.time.Duration;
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
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * On win32, from screen pixels: the find field holding {@code 0}, in a main window built light,
 * unfocused behind modal Preferences, through three Dark -> Light round trips with no rebuild (the
 * window waits for its dialog, and the switch back to light cancels the wait). Under dark it reads
 * {@code #2b2b2b}; under light the system list background, never {@code #212121}, the color of the
 * dark theme SWT gives a field colored under the dark setting (measured in QLogg FIX7e). Skipped
 * where the screen does not show the field's first dark fill.
 */
@Tag("swt")
class Win32FindFieldTest {
  private static final Duration BOUND = Duration.ofSeconds(30);
  private static final RGB FIELD = new RGB(0x2b, 0x2b, 0x2b);
  private static final RGB THEMED = new RGB(0x21, 0x21, 0x21);
  private static final int ROUND_TRIPS = 3;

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
    try {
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
    } finally {
      display.dispose();
    }
    workers.close();
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void aWaitingLightWindowsFindFieldReadsTheSideAfterRoundTrips() {
    assumeTrue("win32".equals(SWT.getPlatform()), "win32 text field theme");
    open();
    controller.documents().newDocument();
    controller.execute(CommandId.FIND);
    final Text field = window.findBar().field();
    field.setText("0");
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
    Shell dialog = window.preferencesDialog().shell();
    Rectangle bounds = window.shell().getBounds();
    dialog.setLocation(bounds.x + bounds.width + 10, bounds.y);
    RGB light = display.getSystemColor(SWT.COLOR_LIST_BACKGROUND).getRGB();
    for (int i = 0; i < ROUND_TRIPS; i++) {
      for (boolean dark : new boolean[] {true, false}) {
        switchTo(dark);
        RGB ground = ground(field);
        String step = "round trip " + i + (dark ? ", dark" : ", light");
        if (i == 0 && dark) {
          // The dark field has no theme defect, so its color shows the screen.
          assumeTrue(
              ground.equals(field.getBackground().getRGB()),
              "the screen shows the field; ground " + ground);
        }
        assertNotEquals(THEMED, ground, step);
        assertEquals(dark ? FIELD : light, ground, step);
      }
    }
    assertTrue(dialog.isDisposed(), "the first Preferences is replaced");
    assertFalse(window.preferencesDialog().shell().isDisposed(), "a Preferences stays open");
    assertSame(window, slot.window(), "no rebuild");
  }

  /** Opens one light main window through a {@link WindowSet} whose rebuild waits for a dialog. */
  private void open() {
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
    SwtThemeService theme = SwtThemeService.open(display, ThemeMode.LIGHT);
    set =
        new WindowSet(
            workers,
            new SwtUiDispatcher(display),
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf"))),
            Preferences.DEFAULTS.withTheme(ThemeMode.LIGHT),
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
    window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    slot = new MainWindowSlot(window);
    controller = new ApplicationController(set, slot);
    window.attach(controller);
    views.add(slot, controller);
    window.place(new WindowGeometry.Request(0, 0, 640, 420), null);
    window.open();
  }

  /** Switches the theme through the settings, as Preferences does, and waits for the field. */
  private void switchTo(boolean dark) {
    set.settings().set(set.settings().current().withTheme(dark ? ThemeMode.DARK : ThemeMode.LIGHT));
    settle();
  }

  private boolean runUntil(BooleanSupplier condition) {
    return EventLoop.runUntil(display, condition, BOUND);
  }

  /** Reads the field's client area from the screen until two reads match; returns its mode. */
  private RGB ground(final Text field) {
    final ImageData[] shot = {null};
    runUntil(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            display.update();
            ImageData previous = shot[0];
            shot[0] = capture(field);
            return previous != null && Arrays.equals(previous.data, shot[0].data);
          }
        });
    return Pixels.mode(shot[0]);
  }

  private ImageData capture(Text field) {
    Rectangle area = field.getClientArea();
    Point origin = field.toDisplay(area.x, area.y);
    Image image = new Image(display, Math.max(2, area.width), Math.max(2, area.height));
    GC gc = new GC(display);
    try {
      gc.copyArea(image, origin.x, origin.y);
      return Pixels.read(image, field);
    } finally {
      gc.dispose();
      image.dispose();
    }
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
