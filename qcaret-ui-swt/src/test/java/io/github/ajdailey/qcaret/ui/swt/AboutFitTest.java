package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.about.AboutInfo;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Help > About after a live theme switch each way: the dialog's client area holds its content and
 * every label shows all its lines. Regression: on a user's GTK desktop, About opened after View >
 * Theme System -> Dark too small, its text cut off.
 */
@Tag("swt")
class AboutFitTest {
  private static final Duration BOUND = EventLoop.BOUND;

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  private void open(ThemeMode start) {
    display = new Display();
    workers =
        new Workers(
            1,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failure.set(error);
              }
            });
    SwtThemeService system = SwtThemeService.open(display, start);
    window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    controller =
        new ApplicationController(
            workers,
            new SwtUiDispatcher(display),
            window,
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp)),
            Preferences.DEFAULTS.withTheme(start),
            system,
            new MemoryBudget(1L << 30, 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    window.attach(controller);
    controller.documents().newDocument();
    window.open();
    assertTrue(EventLoop.awaitPaint(display, window.shell(), BOUND), "main window painted");
    if (start != ThemeMode.SYSTEM) {
      awaitNativeTheme(start == ThemeMode.DARK);
    }
  }

  @AfterEach
  void close() {
    try {
      if (display != null) {
        try {
          display.setDarkThemePreferred(false);
          workers.close();
        } finally {
          display.dispose();
        }
      }
    } finally {
      assertNull(failure.get());
    }
  }

  @Test
  void aboutFitsAfterSystemToDark() {
    switchThenAbout(ThemeMode.SYSTEM, CommandId.THEME_DARK);
  }

  @Test
  void aboutFitsAfterLightToDark() {
    switchThenAbout(ThemeMode.LIGHT, CommandId.THEME_DARK);
  }

  @Test
  void aboutFitsAfterDarkToLight() {
    switchThenAbout(ThemeMode.DARK, CommandId.THEME_LIGHT);
  }

  @Test
  void aboutGrowsBackToItsContentWhenItShowsSmaller() {
    open(ThemeMode.LIGHT);
    AboutInfo info =
        new AboutInfo(
            "0.0.0-mock", "21 (mock)", "Mock OS", "SWT mock", temp, SettingsMode.EXPLICIT);
    AboutDialog about =
        new AboutDialog(
            window.shell(),
            info,
            Icons.Variant.LIGHT,
            new Runnable() {
              @Override
              public void run() {}
            },
            window,
            new RecordingPrograms());
    about.open();
    assertTrue(EventLoop.awaitPaint(display, about.shell(), BOUND), "About painted");
    awaitFit(about.shell());
    Point full = about.shell().getSize();
    about.shell().setSize(full.x - 120, full.y - 80);
    about.fit();
    awaitFit(about.shell());
    about.shell().dispose();
  }

  private void switchThenAbout(ThemeMode start, CommandId theme) {
    open(start);
    controller.execute(theme);
    awaitNativeTheme(theme == CommandId.THEME_DARK);
    controller.execute(CommandId.ABOUT);
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return window.shell().getShells().length == 1;
              }
            },
            BOUND));
    awaitFit(window.shell().getShells()[0]);
  }

  /**
   * Waits for GTK to restyle the main window to the theme: its native background turns dark or
   * light. Native chrome follows a switch on GTK only, so other platforms drain pending events.
   */
  private void awaitNativeTheme(final boolean dark) {
    if (!"gtk".equals(SWT.getPlatform())) {
      EventLoop.drain(display, BOUND);
      return;
    }
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return ToolIcons.dark(window.shell().getBackground()) == dark;
              }
            },
            BOUND),
        "native background " + window.shell().getBackground() + ", dark " + dark);
  }

  /** Waits for the dialog to fit its content, and fails with the last misfit. */
  private void awaitFit(final Shell dialog) {
    EventLoop.runUntil(
        display,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return misfit(dialog) == null;
          }
        },
        BOUND);
    assertNull(misfit(dialog));
  }

  /**
   * Describes how the dialog fails to fit, or returns null: its client area holds its content and
   * every wrapping label shows all its lines. At a fractional zoom the content size rounds up and
   * the client area and trim round to nearest, so a client area that holds the content in device
   * pixels can read one point short ({@link ScaleSlack}).
   */
  private static String misfit(Shell dialog) {
    Rectangle area = dialog.getClientArea();
    Point outer = dialog.computeSize(SWT.DEFAULT, SWT.DEFAULT, true);
    Rectangle trim = dialog.computeTrim(0, 0, 0, 0);
    int slack = ScaleSlack.of(dialog);
    if (area.width + slack < outer.x - trim.width || area.height + slack < outer.y - trim.height) {
      return "client " + area + " under content " + outer + " less trim " + trim;
    }
    return labelMisfit(dialog);
  }

  private static String labelMisfit(Control control) {
    if (control instanceof Label label && (label.getStyle() & SWT.WRAP) != 0) {
      Rectangle bounds = label.getBounds();
      int needed = label.computeSize(bounds.width, SWT.DEFAULT, true).y;
      if (bounds.height < needed) {
        return label.getText() + ": " + bounds + " needs " + needed;
      }
    }
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        String misfit = labelMisfit(child);
        if (misfit != null) {
          return misfit;
        }
      }
    }
    return null;
  }
}
