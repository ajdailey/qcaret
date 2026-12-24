package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewContent;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewInput;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewView;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.browser.ProgressAdapter;
import org.eclipse.swt.browser.ProgressEvent;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A Browser preview closed before its browser's first page loaded, with the platform's real
 * browser: each product path that disposes the pane (a render without HTML, as a switch to Basic
 * gives; a browser failure; closing the tab; closing the window) leaves the browser alive in {@link
 * BrowserRetirement}'s hidden shell until its first {@code completed} event, then disposes it. A
 * browser whose page never loads is disposed at the bound, and {@link
 * BrowserPreview#awaitClosedBrowsers}, which quit runs before the Display dispose, returns then.
 * Each closing action runs in the event that created the pane, so no {@code completed} event can
 * come first. Skips, with the reason, where {@link BrowserHosts#assumeBrowser} finds no browser.
 */
@Tag("swt")
class BrowserRetirementTest {
  /** Covers the WebView2 start of a browser control on a CI runner. */
  private static final Duration BOUND = Duration.ofSeconds(90);

  /** The retirement bound for a page that never loads. */
  private static final int SHORT_BOUND_MILLIS = 1_000;

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  /** Whether the held browser's first page loaded, and whether that came before its dispose. */
  private final boolean[] loaded = new boolean[1];

  private final boolean[] loadedBeforeDispose = new boolean[1];
  private final boolean[] disposed = new boolean[1];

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
    window.setPreviewBrowserDispatcher(new UnboundDispatcher(new SwtUiDispatcher(display)));
    window.attach(controller);
    window.place(new WindowGeometry.Request(null, null, 900, 600), null);
    window.open();
    BrowserHosts.assumeBrowser(window.shell());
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
      if (!window.shell().isDisposed()) {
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
      BrowserPreview.awaitClosedBrowsers(display);
    } finally {
      workers.close();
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

  /**
   * Opens a Markdown file in Preview with the Browser renderer and returns its pane in the event
   * that created it, before the browser's first page loaded. Records the browser's first {@code
   * completed} event and its dispose.
   */
  private BrowserPane pendingPane() throws Exception {
    Path file =
        Files.writeString(temp.resolve("guide.md"), "# Mock guide\n", StandardCharsets.UTF_8);
    controller.documents().open(List.of(file));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return controller.documents().activeMarkdown();
          }
        },
        "Markdown tab");
    controller.execute(CommandId.PREVIEW_BROWSER);
    controller.execute(CommandId.MARKDOWN_PREVIEW);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            PreviewSlot slot = slot();
            return slot != null && slot.browserPane() != null;
          }
        },
        "Browser pane created");
    BrowserPane pane = slot().browserPane();
    assertFalse(pane.created(), "the first page is still loading");
    record(pane.browser());
    return pane;
  }

  private void record(Browser browser) {
    browser.addProgressListener(
        new ProgressAdapter() {
          @Override
          public void completed(ProgressEvent event) {
            loaded[0] = true;
          }
        });
    browser.addListener(
        SWT.Dispose,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            loadedBeforeDispose[0] = loaded[0];
            disposed[0] = true;
          }
        });
  }

  /** Asserts the closed browser is held, then that it is disposed after its first page loaded. */
  private void assertHeldUntilLoaded(Browser browser) {
    assertFalse(browser.isDisposed(), "the browser outlives its pane");
    assertTrue(BrowserRetirement.of(display).held().contains(browser));
    assertNotSame(window.shell(), browser.getShell());
    assertFalse(browser.getShell().isVisible());
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return disposed[0];
          }
        },
        "the held browser disposed");
    assertTrue(loadedBeforeDispose[0], "disposed only after its first page loaded");
    assertTrue(BrowserRetirement.of(display).held().isEmpty());
  }

  /** The path of a switch to Basic and of any render without HTML: {@code closeBrowser}. */
  @Test
  void aRenderWithoutHtmlHoldsTheBrowserUntilItsFirstPage() throws Exception {
    BrowserPane pane = pendingPane();
    Browser browser = pane.browser();
    MarkdownPreviewContent shown = pane.content();
    slot()
        .showRendered(
            new MarkdownPreviewContent(
                shown.rendered(), shown.codeTokens(), shown.spans(), shown.images(), null));
    assertNull(slot().browserPane());
    assertTrue(pane.control().isDisposed());
    assertHeldUntilLoaded(browser);
  }

  @Test
  void aBrowserFailureHoldsTheBrowserUntilItsFirstPage() throws Exception {
    BrowserPane pane = pendingPane();
    Browser browser = pane.browser();
    window.failBrowserPreview("Mock browser failure");
    assertNull(slot().browserPane());
    assertTrue(pane.control().isDisposed());
    assertHeldUntilLoaded(browser);
  }

  /**
   * Close removes the tab's item and hands its frame to {@code DeferredDisposal}; the test runs
   * that dispose in the same event, so the first page cannot load before it.
   */
  @Test
  void closingTheTabHoldsTheBrowserUntilItsFirstPage() throws Exception {
    BrowserPane pane = pendingPane();
    Browser browser = pane.browser();
    EditorTab tab = (EditorTab) window.tabs().getSelection().getData();
    controller.execute(CommandId.CLOSE);
    assertTrue(tab.item.isDisposed(), "the tab closed in the same event");
    tab.frame.dispose();
    assertTrue(pane.control().isDisposed());
    assertHeldUntilLoaded(browser);
  }

  @Test
  void closingTheWindowHoldsTheBrowserUntilItsFirstPage() throws Exception {
    BrowserPane pane = pendingPane();
    Browser browser = pane.browser();
    window.dispose();
    assertTrue(window.shell().isDisposed());
    assertHeldUntilLoaded(browser);
  }

  /**
   * A browser whose page never loads: the window closes at once and the wait quit runs ends at the
   * bound. The factory waits for the browser's own first page before the pane listens, so the pane
   * sees no {@code completed} event and WebView2 has its controller when the bound disposes it.
   */
  @Test
  void closeAndQuitFinishAtTheBoundWhenThePageNeverLoads() {
    Shell shell = new Shell(display);
    shell.setLayout(new FillLayout());
    BrowserPane pane =
        new BrowserPane(
            shell,
            new IdleInput(),
            new BrowserFactory() {
              @Override
              public Browser create(Composite parent) {
                Browser browser = BrowserFactory.BROWSER.create(parent);
                BrowserHosts.awaitCreated(browser);
                return browser;
              }
            },
            new UnboundDispatcher(new SwtUiDispatcher(display)),
            new Runnable() {
              @Override
              public void run() {
                // No failure expected.
              }
            });
    assertFalse(pane.created());
    Browser browser = pane.browser();
    record(browser);
    BrowserRetirement.of(display).setBound(SHORT_BOUND_MILLIS);
    shell.dispose();
    assertFalse(browser.isDisposed());
    assertTrue(BrowserRetirement.of(display).held().contains(browser));
    BrowserPreview.awaitClosedBrowsers(display);
    assertTrue(disposed[0], "the bound disposed the browser");
    assertFalse(loaded[0], "no page loaded");
    assertTrue(BrowserRetirement.of(display).held().isEmpty());
  }

  /** A preview input that receives nothing. */
  private static final class IdleInput implements MarkdownPreviewInput {
    @Override
    public void attach(MarkdownPreviewView view) {
      // Not attached.
    }

    @Override
    public void renderRequested() {
      // No notice.
    }

    @Override
    public void previewScrolled(int line) {
      // The browser reports no scroll.
    }

    @Override
    public void clicked(int offset) {
      // Basic only.
    }

    @Override
    public void linkFollowed(String location) {
      // No page.
    }

    @Override
    public void browserFailed() {
      // No call fails.
    }

    @Override
    public void paneWidened() {
      // No images.
    }
  }
}
