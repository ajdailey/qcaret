package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.search.ReplaceRun;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import java.nio.file.Path;
import java.time.Duration;

/**
 * Lets a replace or restore run hold each file it writes in the {@link WriteLocks} the saves use. A
 * file whose save hangs is given up after a wait, so it does not hold the run.
 */
final class ReplaceLocks implements ReplaceRun.FileLocks {
  /** The wait for a write that holds a file. */
  static final Duration BOUND = Duration.ofSeconds(5);

  private final WriteLocks locks;

  ReplaceLocks(WriteLocks locks) {
    this.locks = locks;
  }

  @Override
  @WorkerThread
  public Held take(Path file) {
    return locks.take(file, BOUND);
  }
}
