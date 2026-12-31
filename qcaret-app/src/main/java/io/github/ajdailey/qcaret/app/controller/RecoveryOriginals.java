package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.io.FileBaseline;
import io.github.ajdailey.qcaret.core.io.FileStamp;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.watch.FileCheck;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the files recovered buffers came from, each through {@link FileAnswers}. DO NOT read one in
 * the recovery queue: a file on a drive that does not answer would hold the queue's lock, and no
 * unsaved text would be written until the drive answers. An unanswered file is unknown, not
 * missing.
 */
final class RecoveryOriginals {
  private static final Logger LOG = LoggerFactory.getLogger(RecoveryOriginals.class);

  /** File key of a recorded base's stamp; equal to no file system's key. */
  static final Object RECORDED_KEY =
      new Object() {
        @Override
        public String toString() {
          return "recorded";
        }
      };

  private final UiDispatcher ui;
  private final FileAnswers answers;

  /** Stops the comparisons for the dialog. */
  private final CancellationToken comparing = new CancellationToken();

  /** Requests whose {@code done} has not run. */
  private final AtomicInteger running = new AtomicInteger();

  RecoveryOriginals(UiDispatcher ui, FileAnswers answers) {
    this.ui = ui;
    this.answers = answers;
  }

  /** Reports whether every request is done; for tests. */
  boolean idle() {
    return running.get() == 0;
  }

  /** Stops the comparisons that still read: the dialog needs them no more. */
  void cancelComparisons() {
    comparing.cancel();
  }

  /**
   * Compares each row's file with the base its recovery file recorded. Callable from any thread.
   *
   * @param rows the rows; a file that does not answer in time leaves {@link
   *     RecoveryStore.Original#UNKNOWN}
   * @param late runs on the UI thread after an answer that came after {@code done} set a row
   * @param done runs on the UI thread once every file answered or was given up
   */
  void compare(final List<RecoveryOffer.Row> rows, final Runnable late, final Runnable done) {
    post(
        new Runnable() {
          @Override
          public void run() {
            compareNow(rows, late, done);
          }
        });
  }

  private void compareNow(List<RecoveryOffer.Row> rows, final Runnable late, final Runnable done) {
    OpenTurns.Patience patience = answers.patience();
    // One more than the reads, so none ends the request before all have started.
    final int[] open = {1};
    final Runnable ended =
        new Runnable() {
          @Override
          public void run() {
            open[0]--;
            if (open[0] == 0) {
              end(done);
            }
          }
        };
    for (final RecoveryOffer.Row row : rows) {
      if (row.original != RecoveryStore.Original.UNKNOWN) {
        continue;
      }
      open[0]++;
      final AtomicReference<RecoveryStore.Original> found =
          new AtomicReference<RecoveryStore.Original>(RecoveryStore.Original.UNKNOWN);
      answers.ask(
          patience,
          comparison(row.entry.header(), found),
          new FileAnswers.Answer() {
            @Override
            public void answered(boolean wasLate) {
              row.original = found.get();
              (wasLate ? late : ended).run();
            }

            @Override
            public void unanswered(boolean tried) {
              ended.run();
            }
          });
    }
    ended.run();
  }

  private Runnable comparison(
      final RecoveryFile.Header header, final AtomicReference<RecoveryStore.Original> found) {
    final CancellationToken token = comparing;
    return new Runnable() {
      @Override
      @WorkerThread
      public void run() {
        found.set(RecoveryStore.original(header, token));
      }
    };
  }

  /**
   * Gives a buffer its file's real path and baseline. A file that does not answer in time leaves
   * the path as given and the recorded base, so a save asks first. Callable from any thread.
   *
   * @param read the buffer as {@link RecoveryController#load} read it
   * @param done receives the buffer on the UI thread, always once
   */
  void resolve(
      final RecoveryController.Result read, final Consumer<RecoveryController.Result> done) {
    post(
        new Runnable() {
          @Override
          public void run() {
            resolveNow(read, done);
          }
        });
  }

  private void resolveNow(
      final RecoveryController.Result read, final Consumer<RecoveryController.Result> done) {
    final DocumentController.Recovered buffer = read.recovered();
    if (buffer == null || buffer.given() == null) {
      end(deliver(done, read));
      return;
    }
    final AtomicReference<RecoveryController.Result> found =
        new AtomicReference<RecoveryController.Result>(read);
    answers.ask(
        lookup(buffer, found),
        new FileAnswers.Answer() {
          @Override
          public void answered(boolean late) {
            if (!late) {
              end(deliver(done, found.get()));
            }
          }

          @Override
          public void unanswered(boolean tried) {
            LOG.warn("A recovered buffer's file does not answer; a save asks first");
            end(deliver(done, read));
          }
        });
  }

  private static Runnable lookup(
      final DocumentController.Recovered buffer,
      final AtomicReference<RecoveryController.Result> found) {
    return new Runnable() {
      @Override
      @WorkerThread
      public void run() {
        if (PathFormText.refusal(buffer.given().toString()) != null) {
          // A device: not read, and the recorded base stands.
          return;
        }
        Path real = SaveAndReload.realFile(buffer.given());
        found.set(
            new RecoveryController.Result(
                buffer.withFile(real, baseline(buffer.header(), real)), null));
      }
    };
  }

  private static Runnable deliver(
      final Consumer<RecoveryController.Result> done, final RecoveryController.Result result) {
    return new Runnable() {
      @Override
      public void run() {
        done.accept(result);
      }
    };
  }

  private void post(Runnable request) {
    running.incrementAndGet();
    ui.asyncExec(request);
  }

  private void end(Runnable done) {
    running.decrementAndGet();
    done.run();
  }

  /**
   * Returns the baseline a recovered buffer starts from: the file as it stands when it still holds
   * the buffer's base, null when it is missing, else {@link #recorded}.
   */
  @WorkerThread
  static FileBaseline baseline(RecoveryFile.Header header, Path real) {
    try {
      FileBaseline now = FileCheck.read(real, new CancellationToken());
      if (now == null || now.digest().equals(header.baseSha256())) {
        return now;
      }
    } catch (IOException e) {
      LOG.warn("Cannot read a recovered buffer's file: {}", LogText.oneLine(e.getMessage()));
    }
    return recorded(header);
  }

  /**
   * Returns the base a recovery file recorded, which shows the change and makes a save ask. Its
   * stamp carries {@link #RECORDED_KEY}, so it equals no file's stamp: a file that cannot be read
   * keeps its size and time, and Windows gives no file key. Reads no file.
   */
  static FileBaseline recorded(RecoveryFile.Header header) {
    FileTime modified = FileTime.fromMillis(0);
    try {
      modified = FileTime.from(Instant.parse(header.baseModified()));
    } catch (DateTimeParseException e) {
      LOG.debug("A recovery file names no base time");
    }
    return new FileBaseline(
        new FileStamp(header.baseSize(), modified, RECORDED_KEY),
        header.baseSha256(),
        System.currentTimeMillis());
  }
}
