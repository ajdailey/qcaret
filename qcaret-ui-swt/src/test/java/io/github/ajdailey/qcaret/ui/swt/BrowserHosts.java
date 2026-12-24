package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.Duration;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.SWTException;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.browser.ProgressAdapter;
import org.eclipse.swt.browser.ProgressEvent;
import org.eclipse.swt.widgets.Shell;

/**
 * Skips a test where the Browser preview cannot run: the product's factory creates a browser in a
 * shell, a failure is recorded as {@code PreviewSlot} records it, and {@link
 * BrowserPreview#unavailable} gives the reason, as the View menu shows it.
 */
public final class BrowserHosts {
  /** Covers the WebView2 start of the first browser control on a CI runner. */
  private static final Duration BOUND = Duration.ofSeconds(90);

  private BrowserHosts() {}

  /**
   * Skips the test, with the reason, unless a browser can be created on the shell's Display.
   *
   * @param shell receives a browser, disposed once {@link #awaitCreated} returns
   */
  static void assumeBrowser(Shell shell) {
    if (BrowserPreview.unavailable(shell.getDisplay()) == null) {
      try {
        Browser browser = BrowserFactory.BROWSER.create(shell);
        awaitCreated(browser);
        browser.dispose();
      } catch (SWTException | SWTError e) {
        BrowserPreview.failed(shell.getDisplay(), e.getMessage());
      }
    }
    String reason = BrowserPreview.unavailable(shell.getDisplay());
    assumeTrue(reason == null, reason);
  }

  /**
   * Loads an empty page and dispatches events until its {@code completed} event. A test disposes a
   * browser, or its Display, only after this: WebView2 creates its controller after the {@code
   * Browser} constructor returns, and one dispose before then held {@code DestroyWindow} for over
   * two minutes on a Windows CI runner.
   *
   * @param browser a browser whose location listeners let {@code about:blank} load
   * @throws SWTException when the browser fails
   * @throws SWTError when the browser fails
   */
  public static void awaitCreated(Browser browser) {
    final boolean[] done = new boolean[1];
    browser.addProgressListener(
        new ProgressAdapter() {
          @Override
          public void completed(ProgressEvent event) {
            done[0] = true;
          }
        });
    browser.setText("<html><body></body></html>", false);
    assertTrue(
        EventLoop.runUntil(
            browser.getDisplay(),
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return done[0];
              }
            },
            BOUND),
        "the browser's first page loaded");
  }
}
