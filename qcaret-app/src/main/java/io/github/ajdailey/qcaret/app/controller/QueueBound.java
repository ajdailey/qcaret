package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import java.util.concurrent.TimeUnit;

/**
 * Bounds a wait for a file the recovery queue writes. The wait expires once the queue has got
 * nothing done for {@link QuitSequence#TEXT_BOUND}, counted from its last step. The queue ends each
 * of a finite number of tasks and files at most once, so the wait has an end. Confined to the UI
 * thread.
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
              long since = System.nanoTime() - recovery.lastStep();
              arm(QuitSequence.TEXT_BOUND.toMillis() - TimeUnit.NANOSECONDS.toMillis(since));
            }
          }
        };
  }

  /** Starts the wait. */
  void start() {
    arm(QuitSequence.TEXT_BOUND.toMillis());
  }

  private void arm(long millis) {
    steps = recovery.steps();
    ui.timerExec((int) Math.max(1, millis), timer);
  }

  /** Ends the wait. */
  void cancel() {
    ui.cancelTimer(timer);
  }
}
