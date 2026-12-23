package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.about.UserGuide;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.PreviewRenderer;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Help > User Guide in a window, explicit mode with Browser chosen: the guide shows in the tab's
 * Basic pane, the Display holds no {@link Browser}, and nothing is written to the settings
 * directory. No {@code Browser} means WebView2 and WebKitGTK never start, on GTK 4 too. Help > User
 * Guide in Browser launches through the window's {@link RecordingPrograms}.
 */
@Tag("swt")
class GuideTabWindowTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
  private final RecordingPrograms programs = new RecordingPrograms();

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
    window = new MainWindow(display, Palette.LIGHT, programs);
    Preferences browser =
        Preferences.DEFAULTS.withOptions(
            Preferences.DEFAULTS.options().withPreviewRenderer(PreviewRenderer.BROWSER));
    controller =
        new ApplicationController(
            workers,
            new SwtUiDispatcher(display),
            window,
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf"))),
            browser,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(Runtime.getRuntime().maxMemory(), 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    window.attach(controller);
    window.place(new WindowGeometry.Request(null, null, 900, 600), null);
    window.open();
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

  private PreviewSlot slot() {
    return ((EditorTab) window.tabs().getSelection().getData()).preview;
  }

  private static boolean holdsBrowser(Control control) {
    if (control instanceof Browser) {
      return true;
    }
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        if (holdsBrowser(child)) {
          return true;
        }
      }
    }
    return false;
  }

  @Test
  void theGuideShowsInBasicWithNoBrowserAndWritesNothing() {
    controller.execute(CommandId.USER_GUIDE);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            PreviewSlot slot = window.tabs().getSelection() == null ? null : slot();
            return slot != null
                && slot.created() != null
                && slot.created().text().getText().contains("Open files");
          }
        },
        "Basic shows the guide");
    assertNull(slot().browserPane());
    assertTrue(controller.documents().activeEditor().document().isReadOnly());
    for (Shell shell : display.getShells()) {
      assertFalse(holdsBrowser(shell), shell.getText());
    }
    assertFalse(Files.exists(temp.resolve("conf").resolve(UserGuide.FOLDER)));
  }

  /**
   * Regression: a GUI test that reached the desktop launch started the default browser, which held
   * the test process's output open after the tests ended. The guide copy goes to the window's
   * {@link RecordingPrograms}, which starts nothing, and the notice names the file.
   */
  @Test
  void theGuideFallbackLaunchesThroughTheWindowsPrograms() {
    controller.execute(CommandId.USER_GUIDE_IN_BROWSER);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !programs.launched.isEmpty()
                && UiText.NOTICE_GUIDE_AT
                    .format(Path.of(programs.launched.get(0)))
                    .equals(window.noticeText());
          }
        },
        "the guide notice");
    assertEquals(1, programs.launched.size());
    Path copy = Path.of(programs.launched.get(0));
    assertEquals(UserGuide.FILE, copy.getFileName().toString());
    assertTrue(Files.isRegularFile(copy));
  }
}
