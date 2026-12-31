package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;

/** A dispatcher whose timers never fire; everything else goes to another one. */
record HeldTimers(UiDispatcher ui) implements UiDispatcher {
  @Override
  public void asyncExec(Runnable task) {
    ui.asyncExec(task);
  }

  @Override
  public void timerExec(int delayMillis, Runnable task) {}

  @Override
  public void cancelTimer(Runnable task) {}

  @Override
  public boolean isUiThread() {
    return ui.isUiThread();
  }
}
