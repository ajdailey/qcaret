package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * A dispatcher that holds its timers back; everything else goes to another one.
 *
 * @param ui the other one
 * @param timers receives each timer's task, in order
 * @param ran counts the posted tasks that ran
 */
record HeldTimers(UiDispatcher ui, List<Runnable> timers, AtomicInteger ran)
    implements UiDispatcher {
  @Override
  public void asyncExec(final Runnable task) {
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            task.run();
            ran.incrementAndGet();
          }
        });
  }

  @Override
  public void timerExec(int delayMillis, Runnable task) {
    timers.add(task);
  }

  @Override
  public void cancelTimer(Runnable task) {
    timers.remove(task);
  }

  @Override
  public boolean isUiThread() {
    return ui.isUiThread();
  }
}
