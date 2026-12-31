package io.github.ajdailey.qcaret.core.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class CheckSlotsTest {
  private static final Path HUNG = Path.of("mock").resolve("hung");
  private static final Path LOCAL = Path.of("mock").resolve("local");

  private final Workers workers =
      new Workers(
          1,
          new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
              // One test's check throws.
            }
          });
  private final CheckSlots slots = new CheckSlots(workers);
  private final CountDownLatch release = new CountDownLatch(1);
  private final Semaphore started = new Semaphore(0);

  @AfterEach
  void close() {
    release.countDown();
    workers.close();
  }

  private Runnable hung() {
    return new Runnable() {
      @Override
      public void run() {
        started.release();
        try {
          release.await(120, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }
    };
  }

  private static Runnable counted(final CountDownLatch done) {
    return new Runnable() {
      @Override
      public void run() {
        done.countDown();
      }
    };
  }

  @Test
  void hungFilesHoldAtMostTheirFoldersSlotsAndDelayNoOtherFolder() throws Exception {
    for (int i = 0; i < 100; i++) {
      slots.submit(HUNG.resolve("f" + i), hung());
    }
    assertTrue(started.tryAcquire(CheckSlots.MAX_PER_FOLDER, 60, TimeUnit.SECONDS));
    CountDownLatch done = new CountDownLatch(1);
    slots.submit(LOCAL.resolve("a.txt"), counted(done));
    assertTrue(done.await(60, TimeUnit.SECONDS));
    assertEquals(0, started.availablePermits());
    release.countDown();
    assertTrue(started.tryAcquire(100 - CheckSlots.MAX_PER_FOLDER, 60, TimeUnit.SECONDS));
  }

  @Test
  void hungFilesOfManyFoldersLeaveSlotsForTheOthers() throws Exception {
    int folders = CheckSlots.MAX - CheckSlots.MAX_FURTHER - 1;
    for (int i = 0; i < folders * CheckSlots.MAX_PER_FOLDER; i++) {
      slots.submit(HUNG.resolve("d" + i / CheckSlots.MAX_PER_FOLDER).resolve("f" + i), hung());
    }
    assertTrue(started.tryAcquire(CheckSlots.MAX - 1, 60, TimeUnit.SECONDS));
    CountDownLatch done = new CountDownLatch(2);
    slots.submit(LOCAL.resolve("a.txt"), counted(done));
    slots.submit(LOCAL.resolve("b.txt"), counted(done));
    assertTrue(done.await(60, TimeUnit.SECONDS));
    release.countDown();
    int left = folders * CheckSlots.MAX_PER_FOLDER - CheckSlots.MAX + 1;
    assertTrue(started.tryAcquire(left, 60, TimeUnit.SECONDS));
  }

  @Test
  void aFolderWithAFreeSlotGoesOnPastAHungFile() throws Exception {
    slots.submit(LOCAL.resolve("link.txt"), hung());
    CountDownLatch done = new CountDownLatch(20);
    for (int i = 0; i < 20; i++) {
      slots.submit(LOCAL.resolve("f" + i), counted(done));
    }
    assertTrue(done.await(60, TimeUnit.SECONDS));
  }

  @Test
  void theSlotsOfAllFoldersAreBounded() throws Exception {
    for (int i = 0; i < 2 * CheckSlots.MAX; i++) {
      slots.submit(Path.of("mock" + i).resolve("f"), hung());
    }
    assertTrue(started.tryAcquire(CheckSlots.MAX, 60, TimeUnit.SECONDS));
    assertEquals(CheckSlots.MAX, slots.running());
    release.countDown();
    assertTrue(started.tryAcquire(CheckSlots.MAX, 60, TimeUnit.SECONDS));
  }

  @Test
  void aCheckThatThrowsFreesItsSlot() throws Exception {
    final CountDownLatch thrown = new CountDownLatch(2 * CheckSlots.MAX_PER_FOLDER);
    for (int i = 0; i < 2 * CheckSlots.MAX_PER_FOLDER; i++) {
      slots.submit(
          LOCAL.resolve("f" + i),
          new Runnable() {
            @Override
            public void run() {
              thrown.countDown();
              throw new IllegalStateException("mock failure");
            }
          });
    }
    CountDownLatch done = new CountDownLatch(1);
    slots.submit(LOCAL.resolve("last"), counted(done));
    assertTrue(done.await(60, TimeUnit.SECONDS));
    // The last check shares the slots, so it can end before a check submitted earlier.
    assertTrue(thrown.await(60, TimeUnit.SECONDS));
    assertTrue(workers.close(Duration.ofSeconds(60)));
    assertEquals(0, slots.running());
  }
}
