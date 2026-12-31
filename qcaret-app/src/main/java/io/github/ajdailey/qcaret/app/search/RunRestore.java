package io.github.ajdailey.qcaret.app.search;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.search.ReplaceRun.Reason;
import io.github.ajdailey.qcaret.app.search.ReplaceRun.Row;
import io.github.ajdailey.qcaret.app.search.ReplaceRun.Status;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.search.ReplaceBackups;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.Consumer;

/**
 * The restore half of {@link ReplaceRun#restore}: writes a run's backups back one after another and
 * queues one row per backed-up file, then posts the run's finish.
 */
final class RunRestore {
  private RunRestore() {}

  /** Restores a backup, or returns null when another write holds the file. */
  @WorkerThread
  private static ReplaceBackups.Restored restore(
      ReplaceRun run, Path directory, ReplaceBackups.Entry entry) {
    try (ReplaceRun.FileLocks.Held held = run.locks().take(entry.file())) {
      return held == null ? null : ReplaceBackups.restore(directory, entry, run.token());
    }
  }

  /** Adds a failed row for backups that cannot be read. */
  private static void unread(ReplaceRun run, Path directory, IOException failure) {
    run.queue(
        -1,
        new Row(
            String.valueOf(directory.getFileName()),
            directory,
            Status.FAILED,
            null,
            0,
            ReplaceRun.reason(failure)));
  }

  /** Restores every backup of {@code directory} into {@code run}'s rows. */
  @WorkerThread
  static void restoreAll(final ReplaceRun run, final Path directory) {
    CancellationToken token = run.token();
    try {
      List<ReplaceBackups.Entry> entries;
      try {
        entries =
            ReplaceBackups.entries(
                directory,
                new Consumer<IOException>() {
                  @Override
                  public void accept(IOException failure) {
                    unread(run, directory, failure);
                  }
                });
      } catch (IOException e) {
        unread(run, directory, e);
        return;
      }
      for (ReplaceBackups.Entry entry : entries) {
        Path file = entry.file();
        String name = String.valueOf(file.getFileName());
        if (token.isCanceled()) {
          run.queue(-1, new Row(name, file, Status.NOT_ATTEMPTED, null, 0, null));
          continue;
        }
        ReplaceBackups.Restored restored = restore(run, directory, entry);
        if (restored == null) {
          run.queue(
              -1, new Row(name, file, Status.FAILED, null, 0, UiText.REPLACE_FILE_BUSY.text()));
          continue;
        }
        Row row =
            switch (restored.result()) {
              case RESTORED -> new Row(name, file, Status.CHANGED, null, 0, null);
              case UNCHANGED -> new Row(name, file, Status.SKIPPED, Reason.UNCHANGED, 0, null);
              case CHANGED_SINCE ->
                  new Row(name, file, Status.SKIPPED, Reason.CHANGED_SINCE, 0, null);
              case MISSING -> new Row(name, file, Status.SKIPPED, Reason.MISSING, 0, null);
              case FAILED ->
                  new Row(name, file, Status.FAILED, null, 0, ReplaceRun.reason(restored.error()));
            };
        run.queue(-1, row);
      }
    } catch (CancellationException e) {
      // Stopped inside a write; the file is unchanged.
    } finally {
      run.postFinish();
    }
  }
}
