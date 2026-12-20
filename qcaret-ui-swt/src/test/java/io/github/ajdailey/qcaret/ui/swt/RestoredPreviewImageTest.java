package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.PreviewRenderer;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.config.WindowState;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.markdown.MarkdownImage;
import io.github.ajdailey.qcaret.ui.swt.markdown.MarkdownPane;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.ImageLoader;
import org.eclipse.swt.graphics.PaletteData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A restored Markdown tab's first Basic render on a real window started as the launcher does. */
@Tag("swt")
class RestoredPreviewImageTest {
  private static final Duration BOUND = Duration.ofSeconds(30);
  private static final RGB RED = new RGB(255, 0, 0);
  private static final int SIDE = 80;
  private static final long PRINT_NANOS = 250_000_000L;

  @TempDir Path temp;

  /**
   * With Browser saved and its data folder unusable, the first Basic render of a restored Markdown
   * tab shows its image once the tab is selected. The pane is printed at most every 250 ms: on
   * win32 a print on every check kept the message queue from emptying, and {@code readAndDispatch}
   * runs the {@code asyncExec} that delivers the decoded image only on an empty queue.
   */
  @Test
  void aRestoredTabWithBrowserUnavailableShowsItsImageInTheFirstBasicRender() throws Exception {
    Path settings = Files.createDirectories(temp.resolve("settings"));
    ImageData red = new ImageData(SIDE, SIDE, 24, new PaletteData(0xff0000, 0xff00, 0xff));
    for (int y = 0; y < SIDE; y++) {
      for (int x = 0; x < SIDE; x++) {
        red.setPixel(x, y, 0xff0000);
      }
    }
    ImageLoader loader = new ImageLoader();
    loader.data = new ImageData[] {red};
    loader.save(temp.resolve("probe.png").toString(), SWT.IMAGE_PNG);
    Path md =
        Files.writeString(
            temp.resolve("probe.md"), "# Probe\n\n![probe](probe.png)\n", StandardCharsets.UTF_8);
    Path other = Files.writeString(temp.resolve("other.txt"), "mock\n", StandardCharsets.UTF_8);
    new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings))
        .save(
            new Session(
                List.of(
                    new Session.Window(
                        WindowState.UNKNOWN,
                        List.of(
                            new Session.Tab(
                                md.toString(),
                                "",
                                "",
                                "",
                                "",
                                false,
                                4,
                                false,
                                List.of(new Session.View("0,0", 0, "")),
                                0,
                                false,
                                "",
                                "",
                                List.of(),
                                false,
                                "preview",
                                ""),
                            tab(other)),
                        1,
                        "",
                        false,
                        "",
                        List.of(),
                        false,
                        "",
                        List.of(),
                        List.of(),
                        Session.Display.DEFAULTS,
                        "")),
                List.of(),
                List.of()));

    final Display display = new Display();
    final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();
    Workers workers =
        new Workers(
            2,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failure.set(error);
              }
            });
    final MainWindow window = new MainWindow(display, Palette.LIGHT);
    ApplicationController controller = null;
    try {
      BrowserPreview.withoutData(display);
      controller =
          new ApplicationController(
              workers,
              new SwtUiDispatcher(display),
              window,
              new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, settings)),
              Preferences.DEFAULTS.withOptions(
                  Preferences.DEFAULTS.options().withPreviewRenderer(PreviewRenderer.BROWSER)),
              SwtThemeService.open(display, ThemeMode.LIGHT),
              new MemoryBudget(1L << 30, 60),
              Keymap.defaults(
                  PlatformTraits.PLATFORM.macKeys(), PlatformTraits.PLATFORM.linuxKeys()),
              false);
      window.attach(controller);
      window.place(new WindowGeometry.Request(0, 0, 1000, 640), null);
      controller.loadGrammars();
      window.open();
      SessionStore store = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
      controller.startSession(store, store.load(), true);
      final ApplicationController started = controller;
      assertTrue(
          EventLoop.runUntil(
              display,
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return started.documents().loading() == 0
                      && window.tabs().getItemCount() == 2
                      && rendered(window.tabs().getItem(0).getControl());
                }
              },
              BOUND),
          "the background tab's render");
      controller.documents().select(0);
      final long[] nextPrint = {System.nanoTime()};
      assertTrue(
          EventLoop.runUntil(
              display,
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  MarkdownPane pane = window.activePreview();
                  if (pane == null || !pane.text().getText().contains("Probe")) {
                    return false;
                  }
                  long now = System.nanoTime();
                  if (now - nextPrint[0] < 0) {
                    return false;
                  }
                  nextPrint[0] = now + PRINT_NANOS;
                  ImageData shown = ControlPrint.of(display, pane.control());
                  return shown != null && count(shown, RED) >= SIDE * SIDE / 2;
                }
              },
              BOUND),
          "the image of the first Basic render");
    } finally {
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
      workers.close();
      display.dispose();
    }
    assertNull(failure.get());
  }

  private static Session.Tab tab(Path path) {
    return new Session.Tab(
        path.toString(),
        "",
        "",
        "",
        "",
        false,
        4,
        false,
        List.of(new Session.View("0,0", 0, "")),
        0,
        false,
        "",
        "",
        List.of(),
        false,
        "",
        "");
  }

  /** Reports whether a control holds a StyledText showing the rendered heading and image. */
  private static boolean rendered(Control control) {
    if (control instanceof StyledText text) {
      String shown = text.getText();
      return shown.contains("Probe") && shown.indexOf(MarkdownImage.PLACEHOLDER) >= 0;
    }
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        if (rendered(child)) {
          return true;
        }
      }
    }
    return false;
  }

  private static int count(ImageData data, RGB color) {
    int n = 0;
    for (int y = 0; y < data.height; y++) {
      for (int x = 0; x < data.width; x++) {
        if (data.palette.getRGB(data.getPixel(x, y)).equals(color)) {
          n++;
        }
      }
    }
    return n;
  }
}
