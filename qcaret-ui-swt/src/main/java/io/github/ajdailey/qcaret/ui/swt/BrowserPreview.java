package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.ui.swt.platform.BrowserBehavior;
import org.eclipse.swt.widgets.Display;

/**
 * Whether the Browser Markdown preview renderer can run: the one check every window asks. It cannot
 * where the platform allows no browser ({@link BrowserBehavior#unavailable}), on a Display marked
 * {@link #withoutData}, nor on a Display where a preview's browser control failed to create or
 * failed a call; either mark holds until the Display ends.
 */
public final class BrowserPreview {
  private static final String FAILURE = "qcaret.browserPreviewFailure";
  private static final String NO_DATA = "qcaret.browserPreviewNoData";

  private BrowserPreview() {}

  /**
   * Reports why the Browser renderer cannot run.
   *
   * @param display the Display
   * @return the reason, or null when it can run
   */
  static String unavailable(Display display) {
    String platform = BrowserBehavior.PLATFORM.unavailable();
    if (platform != null) {
      return platform;
    }
    if (display.getData(NO_DATA) != null) {
      return UiText.MARKDOWN_BROWSER_DATA.text();
    }
    Object failure = display.getData(FAILURE);
    return failure == null ? null : UiText.MARKDOWN_BROWSER_FAILED.format(failure);
  }

  /**
   * Records that the embedded browser's data folder could not be prepared; {@link #unavailable}
   * reports it from now on. Call before the first window.
   *
   * @param display the Display
   */
  public static void withoutData(Display display) {
    display.setData(NO_DATA, Boolean.TRUE);
  }

  /**
   * Dispatches events until every closed browser still loading its first page is disposed ({@link
   * BrowserRetirement}): after its first {@code completed} event, or at most {@link
   * BrowserRetirement#BOUND_MILLIS} after it closed. Call on the Display's thread before disposing
   * the Display.
   *
   * @param display the Display
   */
  public static void awaitClosedBrowsers(Display display) {
    BrowserRetirement.drain(display);
  }

  /**
   * Records a browser failure; {@link #unavailable} reports it from now on.
   *
   * @param display the Display
   * @param reason the error's message
   */
  static void failed(Display display, String reason) {
    display.setData(FAILURE, reason == null ? "" : reason);
  }
}
