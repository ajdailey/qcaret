package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.core.io.SafePaths;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;

/** Resolves paths as {@link SafePaths#userFile} does, but holds the files of a drive that hangs. */
final class HungDrive implements OpenTurns.Resolver {
  private final Set<String> names;
  private final CountDownLatch back = new CountDownLatch(1);
  private final AtomicInteger blocked = new AtomicInteger();

  /** Creates the drive; every file whose name starts with one of the names is on it. */
  HungDrive(String... names) {
    this.names = Set.of(names);
  }

  @Override
  public Path resolve(Path path) throws IOException {
    String file = String.valueOf(path.getFileName());
    for (String name : names) {
      if (file.startsWith(name)) {
        blocked.incrementAndGet();
        try {
          back.await();
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
          throw new IOException("interrupted", e);
        } finally {
          blocked.decrementAndGet();
        }
      }
    }
    return SafePaths.userFile(path);
  }

  /** The drive answers again. */
  void back() {
    back.countDown();
  }

  /** Counts the threads held now. */
  int blocked() {
    return blocked.get();
  }
}
