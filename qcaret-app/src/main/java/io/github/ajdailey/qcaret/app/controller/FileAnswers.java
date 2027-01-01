package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.Workers;

/**
 * Reads a user's file outside an open, each read on a {@code qcaret-io-} worker of its own in a
 * {@link OpenTurns.Turn}, since a read on a drive that does not answer cannot be ended. Confined to
 * the UI thread apart from the reads.
 */
final class FileAnswers {
  /** Receives the outcome of a read on the UI thread. */
  interface Answer {
    /**
     * The read ended.
     *
     * @param late true when {@link #unanswered} ran before
     */
    void answered(boolean late);

    /**
     * The read did not answer in time, or the workers are closed; an answer can still come.
     *
     * @param tried false when the read never started, since too many files do not answer: nothing
     *     is known of this one, and no answer comes
     */
    void unanswered(boolean tried);
  }

  private final OpenTurns turns;
  private final Workers workers;
  private final UiDispatcher ui;

  /** Shared by the reads that belong to no request. */
  private OpenTurns.Patience single;

  /** Runs on the worker before each read; a test seam, null otherwise. */
  private volatile Runnable beforeRead;

  FileAnswers(OpenTurns turns, Workers workers, UiDispatcher ui) {
    this.turns = turns;
    this.workers = workers;
    this.ui = ui;
    this.single = turns.backgroundPatience();
  }

  /** Creates the patience of one request the user did not make. */
  OpenTurns.Patience patience() {
    return turns.backgroundPatience();
  }

  /** Runs a task on a later UI turn once a read not tried would be; see {@link OpenTurns}. */
  void whenRoom(Runnable task) {
    turns.whenRoom(task);
  }

  /** Runs a task on a later UI turn. */
  void later(Runnable task) {
    ui.asyncExec(task);
  }

  void setBeforeRead(Runnable hook) {
    beforeRead = hook;
  }

  /**
   * Starts a read that belongs to no request. Its patience is the short one while any file is late,
   * so buffers read one after another on one hung drive wait the long one once.
   *
   * @param read the read; runs on the worker
   * @param answer receives the outcome
   */
  void ask(Runnable read, Answer answer) {
    if (turns.waiting() == 0) {
      single = turns.backgroundPatience();
    }
    ask(single, read, answer);
  }

  /**
   * Starts a read on a {@code qcaret-io-} worker.
   *
   * @param patience the patience of the request the read belongs to
   * @param read the read
   * @param answer receives the outcome
   */
  void ask(OpenTurns.Patience patience, Runnable read, Answer answer) {
    ask(Workers.Kind.IO, patience, read, answer);
  }

  /**
   * Starts a read.
   *
   * @param kind names the thread
   * @param patience the patience of the request the read belongs to
   * @param read the read; runs on the worker
   * @param answer receives the outcome
   */
  void ask(
      final Workers.Kind kind,
      OpenTurns.Patience patience,
      final Runnable read,
      final Answer answer) {
    final OpenTurns.Turn[] turn = new OpenTurns.Turn[1];
    turn[0] =
        turns.turn(
            null,
            patience,
            new Runnable() {
              @Override
              public void run() {
                if (!start(kind, turn[0], read, answer)) {
                  turn[0].end();
                  answer.unanswered(true);
                }
              }
            },
            new OpenTurns.Late() {
              @Override
              public void late() {
                answer.unanswered(true);
              }

              @Override
              public void notTried() {
                answer.unanswered(false);
              }
            });
    turn[0].take();
  }

  private boolean start(
      Workers.Kind kind, final OpenTurns.Turn turn, final Runnable read, final Answer answer) {
    final Runnable ended =
        new Runnable() {
          @Override
          public void run() {
            boolean late = turn.late();
            turn.end();
            answer.answered(late);
          }
        };
    return workers.tryStart(
        kind,
        new Runnable() {
          @Override
          public void run() {
            try {
              Runnable hook = beforeRead;
              if (hook != null) {
                hook.run();
              }
              read.run();
            } finally {
              ui.asyncExec(ended);
            }
          }
        });
  }
}
