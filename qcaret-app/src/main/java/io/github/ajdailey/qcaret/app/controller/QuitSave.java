package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.document.Document;
import java.util.function.Consumer;

/**
 * One Save answer of a quit. A target that does not answer for {@link OpenTurns#PATIENCE}, with no
 * write done meanwhile, ends the wait: the text goes to a recovery file, and only then the quit
 * goes on without the save. Time in a file chooser or a prompt does not count. Confined to the UI
 * thread.
 */
final class QuitSave {
  /** How the save ended; exactly one call. */
  interface Ended {
    /** The file is written, or the document closed. */
    void saved();

    /** No file was written: a failure, or a canceled chooser or prompt. */
    void stopped();

    /** The target does not answer; the text at a revision is in its recovery file. */
    void kept(long revision);

    /** The target does not answer and the text did not reach a recovery file. */
    void notKept();
  }

  private final UiDispatcher ui;
  private final RecoveryController recovery;
  private final OpenTurns.Patience patience;
  private final DocumentController documents;
  private final Document document;
  private final Ended ended;
  private final Runnable timer =
      new Runnable() {
        @Override
        public void run() {
          // A result already posted runs first.
          ui.asyncExec(expired);
        }
      };
  private final Runnable expired =
      new Runnable() {
        @Override
        public void run() {
          expire();
        }
      };
  private final QueueBound text;
  private CancellationToken access;
  private long steps;
  private boolean over;

  QuitSave(
      UiDispatcher ui,
      RecoveryController recovery,
      OpenTurns.Patience patience,
      DocumentController documents,
      Document document,
      final Ended ended) {
    this.ui = ui;
    this.recovery = recovery;
    this.patience = patience;
    this.documents = documents;
    this.document = document;
    this.ended = ended;
    this.text =
        new QueueBound(
            ui,
            recovery,
            new Runnable() {
              @Override
              public void run() {
                if (end()) {
                  ended.notKept();
                }
              }
            });
  }

  /** Saves the document. */
  void start() {
    documents.saveForQuit(
        document,
        this::accessing,
        new Runnable() {
          @Override
          public void run() {
            if (end()) {
              ended.saved();
            }
          }
        },
        new Runnable() {
          @Override
          public void run() {
            if (end()) {
              ended.stopped();
            }
          }
        });
  }

  private void accessing(CancellationToken token) {
    ui.cancelTimer(timer);
    access = token;
    if (!over && token != null) {
      steps = token.steps();
      ui.timerExec(patience.millis(), timer);
    }
  }

  private boolean end() {
    if (over) {
      return false;
    }
    over = true;
    ui.cancelTimer(timer);
    text.cancel();
    return true;
  }

  private void expire() {
    if (over || access == null) {
      return;
    }
    if (access.steps() != steps) {
      accessing(access);
      return;
    }
    patience.unanswered();
    final DocumentController.Buffer buffer = documents.dirtyBuffer(document);
    if (buffer == null) {
      // The document closed meanwhile.
      if (end()) {
        ended.saved();
      }
      return;
    }
    text.start();
    recovery.keep(
        buffer,
        new Consumer<Boolean>() {
          @Override
          public void accept(Boolean ok) {
            if (!end()) {
              return;
            }
            if (ok) {
              ended.kept(buffer.snapshot().revision());
            } else {
              ended.notKept();
            }
          }
        });
  }
}
