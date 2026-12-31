package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Which writes wait for each other, and that no lock outlives its writes. */
class WriteLocksTest {
  @TempDir Path temp;

  private final WriteLocks locks = new WriteLocks();
  private final CountDownLatch second = new CountDownLatch(1);

  /** Takes a target on another thread, which then ends the hold and counts {@link #second}. */
  private Thread take(final Path target) {
    Thread thread =
        new Thread(
            new Runnable() {
              @Override
              public void run() {
                try (WriteLocks.Held held = locks.take(target)) {
                  second.countDown();
                }
              }
            });
    thread.start();
    return thread;
  }

  /** Holds the first target; a write of the second waits until the hold ends. */
  private void waits(Path first, Path other) throws Exception {
    Thread thread;
    try (WriteLocks.Held held = locks.take(first)) {
      thread = take(other);
      while (locks.waiting() == 0 && second.getCount() > 0) {
        Thread.onSpinWait();
      }
      assertEquals(1, second.getCount());
    }
    thread.join(TimeUnit.SECONDS.toMillis(60));
    assertFalse(thread.isAlive());
    assertEquals(0, locks.size());
  }

  @Test
  void writesOfOneFileWait() throws Exception {
    Path file = Files.writeString(temp.resolve("a.txt"), "a");
    waits(file, temp.resolve("folder").resolve("..").resolve("a.txt"));
  }

  @Test
  void writesOfAFileNotOnDiskYetWait() throws Exception {
    waits(temp.resolve("new.txt"), temp.resolve("new.txt"));
  }

  @Test
  void aHardLinkIsTheSameFile() throws Exception {
    Path file = Files.writeString(temp.resolve("a.txt"), "a");
    assumeTrue(Files.readAttributes(file, BasicFileAttributes.class).fileKey() != null);
    Path link = temp.resolve("link.txt");
    try {
      Files.createLink(link, file);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no hard links here");
    }
    waits(file, link);
  }

  @Test
  void aHeldFileHoldsBackNoOther() throws Exception {
    try (WriteLocks.Held held = locks.take(temp.resolve("a.txt"))) {
      take(temp.resolve("b.txt"));
      assertTrue(second.await(60, TimeUnit.SECONDS));
    }
  }
}
