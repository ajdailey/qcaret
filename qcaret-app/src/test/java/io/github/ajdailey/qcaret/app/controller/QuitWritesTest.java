package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.view.UnsavedChoice;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * What the disk holds after each task of the recovery queue at a quit: once an unsaved text is on
 * disk, some file holds it until the process ends.
 */
class QuitWritesTest {
  @TempDir Path temp;

  private Path a;
  private final HungDrive drive = new HungDrive("h");
  private final List<HungRun> runs = new ArrayList<HungRun>();

  /** The recovery and snapshot texts after each task of the queue. */
  private final List<List<String>> seen = new CopyOnWriteArrayList<List<String>>();

  @BeforeEach
  void create() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    a = Files.writeString(temp.resolve("a.txt"), "a\n").toRealPath();
  }

  @AfterEach
  void close() throws InterruptedException {
    drive.back();
    for (HungRun run : runs) {
      if (!run.windows.views.get(0).disposed) {
        run.windows.close();
      }
    }
  }

  private HungRun start(boolean snapshot, HungDrive on) {
    HungRun run = new HungRun(temp, snapshot, on);
    runs.add(run);
    return run;
  }

  private List<String> onDisk() throws IOException {
    List<String> texts = new ArrayList<String>(HungRun.snapshots(temp));
    texts.addAll(HungRun.recoveryTexts(temp));
    return texts;
  }

  private void watch(HungRun run) {
    run.windows
        .set
        .recovery()
        .setAfterTask(
            new Runnable() {
              @Override
              public void run() {
                try {
                  seen.add(onDisk());
                } catch (IOException e) {
                  seen.add(List.of(e.toString()));
                }
              }
            });
  }

  /** Fails when a text that was on disk after one task is on no disk after a later one. */
  private void assertStays(String text) throws IOException {
    seen.add(onDisk());
    boolean found = false;
    for (List<String> texts : seen) {
      assertTrue(!found || texts.contains(text), seen.toString());
      found |= texts.contains(text);
    }
    assertTrue(found, seen.toString());
  }

  @Test
  void theTextOfAHungSaveStaysOnDiskWhileItsTabCloses() throws Exception {
    HungRun run = start(false, new HungDrive());
    run.awaitRestore();
    run.windows.open(run.windows.first(), a);
    run.documents().activeEditor().type("mine ");
    GatedCharset gate = new GatedCharset();
    run.documents().saveWithEncoding(gate);
    gate.armEncoder();
    watch(run);
    run.windows.first().requestQuit();
    run.windows.views.get(0).unsaved.accept(UnsavedChoice.SAVE);
    run.windows.await(gate::held, "the save");
    run.expire();
    run.awaitQuit();
    gate.release();
    assertStays("mine a\n");
  }

  @Test
  void aSnapshotStaysForABufferWhoseRecoveryFileFails() throws Exception {
    HungRun run = start(true, new HungDrive());
    run.awaitRestore();
    run.write("one");
    run.write("two");
    watch(run);
    run.windows.set.copies().started(temp.resolve("copy.txt"));
    run.windows.first().requestQuit();
    run.windows.await(run.windows.set.recovery()::idle, "the snapshot");
    run.windows.ui.runPending();
    assertEquals(List.of("one", "two"), HungRun.snapshots(temp));
    // A folder in the place of the first buffer's file fails its write.
    String id = run.documents().dirtyBuffers().get(0).id();
    try (DirectoryStream<Path> own =
        Files.newDirectoryStream(temp.resolve("settings").resolve(RecoveryStore.DIRECTORY))) {
      for (Path instance : own) {
        Files.createDirectories(instance.resolve(id + RecoveryFile.SUFFIX).resolve("mock"));
      }
    }
    run.windows.set.quit();
    run.awaitQuit();
    assertStays("one");
    assertStays("two");
  }

  /** Puts a folder in the place of a buffer's recovery file, which fails its writes. */
  private Path block(HungRun run) throws IOException {
    String id = run.documents().dirtyBuffers().get(0).id();
    Path blocked = null;
    try (DirectoryStream<Path> own =
        Files.newDirectoryStream(temp.resolve("settings").resolve(RecoveryStore.DIRECTORY))) {
      for (Path instance : own) {
        blocked = instance.resolve(id + RecoveryFile.SUFFIX);
        Files.createDirectories(blocked.resolve("mock"));
      }
    }
    return blocked;
  }

  private static void unblock(Path blocked) {
    try {
      Files.delete(blocked.resolve("mock"));
      Files.delete(blocked);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** Waits for the queue without the UI thread hearing how its tasks ended. */
  private static void drain(HungRun run) throws InterruptedException {
    final CountDownLatch done = new CountDownLatch(1);
    run.windows
        .set
        .recovery()
        .submit(
            new Runnable() {
              @Override
              public void run() {
                done.countDown();
              }
            });
    assertTrue(done.await(60, TimeUnit.SECONDS));
  }

  @Test
  void anErrorExitWritesATextWhoseWriteFailedBeforeAnyoneHeard() throws Exception {
    HungRun run = start(false, new HungDrive());
    run.awaitRestore();
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
    run.write("draft");
    Path blocked = block(run);
    run.windows.ui.runLongTimers();
    drain(run);
    unblock(blocked);
    run.windows.set.quit();
    run.awaitQuit();
    assertEquals(List.of("draft"), HungRun.recoveryTexts(temp));
  }

  /** The write queued before the quit fails after it; so does the quit's own, up to a count. */
  private void failsDuringTheQuit(final int failures) throws Exception {
    final HungRun run = start(false, new HungDrive());
    run.awaitRestore();
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
    run.write("draft");
    final Path blocked = block(run);
    CountDownLatch held = run.holdRecovery();
    final AtomicInteger tasks = new AtomicInteger();
    run.windows
        .set
        .recovery()
        .setAfterTask(
            new Runnable() {
              @Override
              public void run() {
                // The task that held the queue is the first.
                if (tasks.incrementAndGet() == failures + 1) {
                  unblock(blocked);
                }
              }
            });
    run.windows.ui.runLongTimers();
    run.windows.set.quit();
    held.countDown();
    run.awaitQuit();
    assertEquals(List.of("draft"), HungRun.recoveryTexts(temp));
  }

  @Test
  void anErrorExitWritesATextWhoseQueuedWriteFailsAfterIt() throws Exception {
    failsDuringTheQuit(1);
  }

  @Test
  void anErrorExitTriesItsOwnFailedWriteAgain() throws Exception {
    failsDuringTheQuit(2);
  }

  @Test
  void aLongTextCountsAsProgressWhileItIsWritten() throws Exception {
    HungRun run = start(false, new HungDrive());
    run.awaitRestore();
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
    run.write("x".repeat(5 << 20));
    long before = run.windows.set.recovery().steps();
    run.windows.ui.runLongTimers();
    drain(run);
    assertTrue(run.windows.set.recovery().steps() - before > 5);
  }

  /** The bound of a quit counts from the last task or file the queue got done. */
  @Test
  void aSnapshotBehindASlowQueueIsWaitedForAndOneThatStopsIsNot() throws Exception {
    final HungRun run = start(true, new HungDrive());
    run.awaitRestore();
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
    run.write("draft");
    CountDownLatch first = run.holdRecovery();
    CountDownLatch second = run.holdRecovery();
    run.windows.first().requestQuit();
    final long before = run.windows.set.recovery().steps();
    first.countDown();
    run.windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return run.windows.set.recovery().steps() > before;
          }
        },
        "a task done");
    while (System.nanoTime() - run.windows.set.recovery().lastStep() < 2_000_000) {
      Thread.onSpinWait();
    }
    run.expire();
    assertNull(run.windows.views.get(0).unsaved);
    int rest = Collections.min(run.windows.ui.longTimerDelays());
    assertTrue(rest < QuitSequence.TEXT_BOUND.toMillis(), rest + " ms, from the last step");
    run.expire();
    assertNotNull(run.windows.views.get(0).unsaved);
    run.windows.views.get(0).unsaved.accept(UnsavedChoice.CANCEL);
    second.countDown();
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
  }

  /**
   * Quits without asking while h.txt still restores, and ends the restore while the queue holds the
   * snapshot's write back.
   */
  private HungRun quitDuringTheRestore() throws Exception {
    HungRun first = start(true, new HungDrive());
    first.awaitRestore();
    first.windows.open(
        first.windows.first(), Files.writeString(temp.resolve("h.txt"), "h\n").toRealPath());
    first.windows.first().requestQuit();
    first.awaitQuit();

    HungRun run = start(true, drive);
    run.awaitBlocked(drive, 1);
    run.write("draft");
    watch(run);
    run.windows.set.copies().started(temp.resolve("copy.txt"));
    CountDownLatch held = run.holdRecovery();
    run.windows.first().requestQuit();
    drive.back();
    run.awaitRestore();
    held.countDown();
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
    run.windows.ui.runPending();
    return run;
  }

  @Test
  void theEndOfTheRestoreLeavesTheSnapshotOfARunningQuit() throws Exception {
    HungRun run = quitDuringTheRestore();
    assertNull(run.windows.views.get(0).recovery);
    run.windows.set.copies().ended(temp.resolve("copy.txt"), false);
    run.awaitQuit();
    assertStays("draft");
    assertEquals(List.of("draft"), HungRun.snapshots(temp));
    assertEquals(List.of(), HungRun.recoveryTexts(temp));

    HungRun next = start(true, new HungDrive());
    next.awaitRestore();
    next.windows.await(next.windows.set.recovery()::idle, "the queue");
    next.windows.ui.runPending();
    assertNull(next.windows.views.get(0).recovery);
    assertEquals(1, next.documents().dirtyBuffers().size());
  }

  @Test
  void aFailedCopyLeavesTheTextOfTheTabInNoDialog() throws Exception {
    HungRun run = quitDuringTheRestore();
    run.windows.set.copies().ended(temp.resolve("copy.txt"), true);
    run.windows.await(run.windows.set.recovery()::idle, "the queue");
    run.windows.ui.runPending();
    assertNull(run.windows.views.get(0).recovery);
    assertEquals(List.of(), onDisk());
    assertEquals(1, run.documents().dirtyBuffers().size());
  }
}
