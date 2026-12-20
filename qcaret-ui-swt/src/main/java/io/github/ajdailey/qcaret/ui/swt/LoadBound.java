package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;

/**
 * A bound on one browser load, run by {@link UiDispatcher#timerExec}: {@link #arm} starts or
 * restarts it, {@link #met} disarms it, and expiry while armed runs the expiry action once. Call on
 * the UI thread.
 */
final class LoadBound implements Runnable {
  /**
   * Time from a load request to the page's navigation, which on win32 includes the WebView2 start
   * of a new browser control.
   */
  static final int START_BOUND_MILLIS = 60_000;

  /** Time from the page's navigation to the loaded page. */
  static final int LOAD_BOUND_MILLIS = 15_000;

  private final UiDispatcher ui;
  private final int millis;
  private final Runnable expired;
  private boolean armed;

  LoadBound(UiDispatcher ui, int millis, Runnable expired) {
    this.ui = ui;
    this.millis = millis;
    this.expired = expired;
  }

  /** Arms the bound; the timer restarts when it is already scheduled. */
  void arm() {
    armed = true;
    ui.timerExec(millis, this);
  }

  /** Disarms the bound; a timer still scheduled then does nothing. */
  void met() {
    armed = false;
  }

  boolean armed() {
    return armed;
  }

  @Override
  public void run() {
    if (armed) {
      armed = false;
      expired.run();
    }
  }
}
