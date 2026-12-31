package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Window close and quit for a {@link WindowSet}: the close of one window ({@link UnsavedTabsMove}
 * with {@code session.snapshot} on), the quit that asks ({@link QuitPrompts}), the snapshot quit
 * ({@link SnapshotQuit}), the quit itself and its quit and finish listeners. The contracts are on
 * the {@link WindowSet} methods that delegate here. Confined to the UI thread, except {@link
 * #isQuitting} and {@link #addFinishListener}.
 */
final class QuitSequence {
  private static final Logger LOG = LoggerFactory.getLogger(QuitSequence.class);

  /** The longest wait for the next unsaved text to reach its file. */
  static final Duration TEXT_BOUND = Duration.ofSeconds(30);

  /** The wait for the workers when the steps before took {@link Workers#CLOSE_BOUND}. */
  static final Duration CLOSE_MINIMUM = Duration.ofMillis(500);

  private final WindowSet set;
  private final SessionController session;
  private final RecoveryController recovery;
  private final Settings settings;
  private final Workers workers;
  private final UiDispatcher ui;
  private final SnapshotQuit snapshot;
  private final UnsavedTabsMove unsavedTabs;
  private final List<Runnable> quitListeners = new CopyOnWriteArrayList<Runnable>();
  private final List<Runnable> finishListeners = new CopyOnWriteArrayList<Runnable>();
  private final AtomicBoolean finished = new AtomicBoolean();
  private QuitPrompts prompts;
  private Duration closeBound = Workers.CLOSE_BOUND;
  private Duration textBound = TEXT_BOUND;
  private volatile boolean quitting;

  /**
   * Creates the sequence, not started.
   *
   * @param set the windows
   * @param session the session the quit captures and writes
   * @param recovery the recovery files the quit finishes
   * @param copies the copies a snapshot quit waits for
   * @param settings flushed by the quit
   * @param workers closed by the quit
   * @param ui the route onto the UI thread
   */
  QuitSequence(
      WindowSet set,
      SessionController session,
      RecoveryController recovery,
      RunningCopies copies,
      Settings settings,
      Workers workers,
      UiDispatcher ui) {
    this.set = set;
    this.session = session;
    this.recovery = recovery;
    this.settings = settings;
    this.workers = workers;
    this.ui = ui;
    this.snapshot = new SnapshotQuit(set, recovery, copies);
    this.unsavedTabs = new UnsavedTabsMove(set);
  }

  /** Replaces {@link Workers#CLOSE_BOUND} and {@link #TEXT_BOUND}; for tests. */
  void setBounds(Duration close, Duration text) {
    closeBound = close;
    textBound = text;
  }

  /** See {@link WindowSet#isQuitting}. */
  boolean isQuitting() {
    return quitting;
  }

  /** See {@link WindowSet#quitRunning}. */
  boolean quitRunning() {
    return quitting || snapshot.running() || prompts != null;
  }

  /** See {@link WindowSet#addQuitListener}. */
  void addQuitListener(Runnable listener) {
    quitListeners.add(listener);
  }

  private void runQuitListeners() {
    for (Runnable listener : quitListeners) {
      listener.run();
    }
  }

  /** See {@link WindowSet#addFinishListener}. */
  void addFinishListener(Runnable listener) {
    finishListeners.add(listener);
    if (finished.get() && finishListeners.remove(listener)) {
      listener.run();
    }
  }

  private void finish() {
    if (!finished.compareAndSet(false, true)) {
      return;
    }
    for (Runnable listener : finishListeners) {
      if (finishListeners.remove(listener)) {
        listener.run();
      }
    }
  }

  /** See {@link WindowSet#requestClose}. */
  void requestClose(final ApplicationController window) {
    if (quitRunning() || !set.windows().contains(window)) {
      return;
    }
    if (set.windows().size() == 1) {
      requestQuit();
      return;
    }
    if (settings.current().options().sessionSnapshot()) {
      unsavedTabs.move(window);
    }
    window
        .documents()
        .closeAll(
            new Runnable() {
              @Override
              public void run() {
                close(window);
              }
            });
  }

  private void close(final ApplicationController window) {
    if (quitting || !set.windows().contains(window)) {
      return;
    }
    if (set.windows().size() == 1) {
      requestQuit();
      return;
    }
    session.windowClosing(window);
    set.remove(window);
    window.rememberWindow();
    window.stop();
    window.hide();
    session.changed();
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            window.disposeView();
          }
        });
  }

  /** See {@link WindowSet#requestQuit}. */
  void requestQuit() {
    if (quitting || snapshot.running() || prompts != null) {
      return;
    }
    if (session.owner() && settings.current().options().sessionSnapshot()) {
      snapshot.start();
    } else {
      closeAndQuit();
    }
  }

  /** See {@link WindowSet#closeAndQuit}. */
  void closeAndQuit() {
    if (quitting) {
      return;
    }
    prompts =
        new QuitPrompts(
            set,
            session,
            new Runnable() {
              @Override
              public void run() {
                prompts = null;
              }
            });
    prompts.start();
  }

  /** See {@link WindowSet#quit(List)}. */
  void quit(List<DocumentController.Buffer> kept) {
    if (quitting) {
      return;
    }
    quitting = true;
    LOG.info("Quitting with {} windows open", set.windows().size());
    set.quitStarted();
    ApplicationController last = set.target();
    final SessionController.Capture capture = session.close(snapshot.written());
    final List<DocumentController.Buffer> unsaved = new ArrayList<DocumentController.Buffer>(kept);
    if (!snapshot.written()) {
      unsaved.addAll(set.dirtyBuffers());
    }
    recovery.quitting(unsaved);
    if (!snapshot.written()) {
      recovery.dropSnapshots();
    }
    // A save that did not answer has used the bound.
    final Duration bound = kept.isEmpty() ? closeBound : Duration.ZERO;
    final List<ApplicationController> closing = new ArrayList<ApplicationController>(set.windows());
    for (ApplicationController window : closing) {
      window.stop();
    }
    if (last != null) {
      last.rememberWindow();
    }
    set.removeAll();
    for (ApplicationController window : closing) {
      window.hide();
    }
    Runnable end =
        new Runnable() {
          @Override
          public void run() {
            long deadline = System.nanoTime() + bound.toNanos();
            settings.flush();
            if (capture != null) {
              session.write(capture);
            }
            finishRecovery(unsaved.isEmpty() ? closeBound : textBound);
            runQuitListeners();
            Duration left =
                Duration.ofNanos(Math.max(CLOSE_MINIMUM.toNanos(), deadline - System.nanoTime()));
            if (!workers.close(left)) {
              LOG.warn(
                  "Worker threads still running at the exit: {}",
                  LogText.oneLine(workers.liveThreadNames()));
            }
            finish();
            ui.asyncExec(
                new Runnable() {
                  @Override
                  public void run() {
                    disposeViews(closing);
                  }
                });
          }
        };
    if (!workers.tryStart(Workers.Kind.LIFECYCLE, end)) {
      runQuitListeners();
      finish();
      disposeViews(closing);
    }
  }

  /**
   * Finishes recovery, up to a bound without a task or file done: a settings folder on a network
   * share that hangs can hold the queue for ever.
   */
  @WorkerThread
  private void finishRecovery(Duration bound) {
    if (!workers.runWithin(Workers.Kind.LIFECYCLE, recovery::finish, bound, recovery::steps)) {
      LOG.warn("Recovery files not finished after {} ms", bound.toMillis());
    }
  }

  private static void disposeViews(List<ApplicationController> closing) {
    for (ApplicationController window : closing) {
      window.disposeView();
    }
  }
}
