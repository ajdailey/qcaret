package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;

/**
 * Bounds a wait for a file the recovery queue writes. The wait expires once the queue has got
 * nothing done for {@link QuitSequence#TEXT_BOUND}. The queue ends each of a finite number of tasks
 * and files at most once, so the wait has an end. Confined to the UI thread.
 */
final class QueueBound {
  private final UiDispatcher ui;
  private final RecoveryController recovery;
  private final Runnable timer;
  private long steps;

  /**
   * Creates the bound, not started.
   *
   * @param ui runs the timer
   * @param recovery the queue
   * @param expired runs once when the wait expires
   */
  QueueBound(UiDispatcher ui, final RecoveryController recovery, final Runnable expired) {
    this.ui = ui;
    this.recovery = recovery;
    this.timer =
        new Runnable() {
          @Override
          public void run() {
            if (recovery.steps() == steps) {
              expired.run();
            } else {
              start();
            }
          }
        };
  }

  /** Starts the wait. */
  void start() {
    steps = recovery.steps();
    ui.timerExec((int) QuitSequence.TEXT_BOUND.toMillis(), timer);
  }

  /** Ends the wait. */
  void cancel() {
    ui.cancelTimer(timer);
  }
}
