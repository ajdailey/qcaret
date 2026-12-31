package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.view.ManualUiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.FileBaseline;
import io.github.ajdailey.qcaret.core.testkit.Poll;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import io.github.ajdailey.qcaret.core.watch.FileCheck;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Checks while one open file does not answer. Regression: the files were checked one after another
 * on one thread, so a hung one stopped the checks of all others.
 */
class ExternalChangesHangTest {
  private static final long POLL_MILLIS = 60_000;
  private static final long QUIET_MILLIS = 1;

  @TempDir Path temp;

  private final ManualUiDispatcher ui = new ManualUiDispatcher();
  private final List<String> found = new ArrayList<String>();
  private final HeldReads held = new HeldReads();
  private final AtomicInteger hungChecks = new AtomicInteger();
  private final AtomicInteger localChecks = new AtomicInteger();
  private Workers workers;
  private ExternalChanges changes;
  private Path hung;
  private Path local;
  private ExternalChanges.Watch hungWatch;

  @BeforeEach
  void create() throws IOException {
    workers =
        new Workers(
            1,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                throw new AssertionError(error);
              }
            });
    hung = Files.writeString(temp.resolve("hung.txt"), "one\n");
    local = Files.writeString(temp.resolve("local.txt"), "one\n");
    changes =
        new ExternalChanges(
            workers,
            ui,
            POLL_MILLIS,
            QUIET_MILLIS,
            OsTraits.current(),
            new ExternalChanges.Listener() {
              @Override
              public void found(ExternalChanges.Watch watch, FileCheck.Result result) {
                // An unchanged file reports a newer stamp or time of check.
                if (result.state() != FileCheck.State.UNCHANGED) {
                  found.add(watch.path().getFileName() + " " + result.state());
                }
                changes.accept(watch, result.current());
              }
            });
    changes.setBeforeCheck(
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {
            if (file.equals(hung)) {
              hungChecks.incrementAndGet();
              held.run();
            } else {
              localChecks.incrementAndGet();
            }
          }
        });
    hungWatch = changes.watch(hung, baseline(hung));
    changes.watch(local, baseline(local));
  }

  @AfterEach
  void close() {
    held.release();
    changes.close();
    workers.close();
  }

  private static FileBaseline baseline(Path file) throws IOException {
    return FileCheck.read(file, new CancellationToken());
  }

  private void await(BooleanSupplier condition, String what) throws InterruptedException {
    assertTrue(ui.runUntil(condition, Harness.BOUND), what);
  }

  private void awaitFound(final String result) throws InterruptedException {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return found.contains(result);
          }
        },
        result + " in " + found);
  }

  private void hang() throws InterruptedException {
    changes.checkAll();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return held.holding();
          }
        },
        "the check hangs");
  }

  @Test
  void theOtherFilesAreCheckedAndTheHungOneOnlyOnce() throws Exception {
    hang();
    for (int i = 0; i < 5; i++) {
      Files.writeString(local, "theirs " + i + "\n");
      changes.checkAll();
      awaitFound("local.txt CHANGED");
      found.clear();
    }
    assertEquals(1, hungChecks.get());
    Files.writeString(hung, "late\n");
    held.release();
    awaitFound("hung.txt CHANGED");
  }

  /** Regression: a pass overtaken by a later one counted though its file was not checked again. */
  @Test
  void noPassCountsWhileAFileItNamesIsNotChecked() throws Exception {
    hang();
    for (int i = 0; i < 4; i++) {
      final int before = localChecks.get();
      changes.checkAll();
      await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return localChecks.get() > before;
            }
          },
          "the other file");
    }
    assertEquals(0, changes.passes());
    held.release();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return changes.passes() >= 2;
          }
        },
        "the check that hung and the one that covers the others");
    assertEquals(2, hungChecks.get());
  }

  /** The baseline moves while the check hangs, as after a save: its answer says nothing. */
  @Test
  void aLateAnswerAgainstAnOlderBaselineIsDropped() throws Exception {
    hang();
    Files.writeString(hung, "saved\n");
    changes.resume(hungWatch, hung, baseline(hung));
    // The pass that hangs and a later one, whose checks run after the late ones.
    final long passes = changes.passes();
    held.release();
    changes.checkAll();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return changes.passes() >= passes + 2;
          }
        },
        "the checks ended");
    ui.runPending();
    assertEquals(List.of(), found);
  }

  @Test
  void aLateAnswerForAClosedTabIsDropped() throws Exception {
    hang();
    Files.writeString(hung, "late\n");
    changes.unwatch(hungWatch);
    held.release();
    Files.writeString(local, "theirs\n");
    changes.checkAll();
    awaitFound("local.txt CHANGED");
    assertEquals(List.of("local.txt CHANGED"), found);
  }

  /**
   * Regression: a check compared with the baseline an earlier result, still on its way to the UI
   * thread, replaced. Its change was dropped, and the user heard of it only from the next poll.
   */
  @Test
  void aChangeCheckedAgainstAReplacedBaselineIsCheckedAgain() throws Exception {
    held.release();
    Files.setLastModifiedTime(local, FileTime.fromMillis(1_000_000_000_000L));
    check();
    Files.writeString(local, "theirs\n");
    check();
    awaitFound("local.txt CHANGED");
  }

  /** Checks both files and waits for the workers alone, so no result reaches the UI thread. */
  private void check() throws InterruptedException {
    final long before = changes.passes();
    changes.checkAll();
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return changes.passes() > before;
              }
            },
            Harness.BOUND));
  }
}
