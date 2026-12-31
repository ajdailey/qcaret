package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.core.workspace.HomeFolder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Where a file dialog starts, with a folder that does not answer. */
class StartFolderTest {
  @TempDir Path temp;

  private final HeldReads held = new HeldReads();
  private final List<Path> opened = new ArrayList<Path>();
  private final List<String> notices = new ArrayList<String>();
  private boolean covered;
  private int dropped;
  private Harness harness;

  @BeforeEach
  void create() {
    harness = new Harness(temp);
  }

  @AfterEach
  void close() throws InterruptedException {
    held.release();
    harness.close();
  }

  private void hang() {
    harness.application.startFolder().setBeforeLook(held);
  }

  private void ask(Path folder, boolean forTab) {
    harness.application.withStartFolder(
        folder,
        forTab,
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return covered;
          }
        },
        notices::add,
        new Consumer<Path>() {
          @Override
          public void accept(Path start) {
            opened.add(start);
          }
        },
        new Runnable() {
          @Override
          public void run() {
            dropped++;
          }
        });
  }

  private void awaitOpened(final int count) throws InterruptedException {
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return opened.size() == count;
          }
        },
        count + " dialogs");
  }

  /** The dispatcher runs the 1 s timer at once, so the look itself is what the dialog waits for. */
  private void awaitHeld() throws InterruptedException {
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return held.holding();
          }
        },
        "the look hangs");
  }

  private String silent(Path folder) {
    return UiText.NOTICE_FOLDER_SILENT.format(folder);
  }

  @Test
  void aSilentFolderGivesTheHomeFolderAndANoticeAndNoSecondLook() throws Exception {
    hang();
    ask(temp, false);
    assertEquals(List.of(), opened);
    awaitOpened(1);
    awaitHeld();
    assertEquals(List.of(HomeFolder.find()), opened);
    assertEquals(List.of(silent(temp)), notices, "in the window that asks");
    assertFalse(harness.view.notices.contains(silent(temp)));
    int threads = harness.workers.liveThreads();
    ask(temp, false);
    assertEquals(2, opened.size());
    assertEquals(threads, harness.workers.liveThreads());
    assertEquals(0, harness.view.active.get());
    held.release();
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return harness.workers.liveThreads() < threads;
          }
        },
        "the look ended");
    harness.ui.runPending();
    assertEquals(2, opened.size(), "a late answer opens no dialog");
    assertEquals(0, dropped);
  }

  @Test
  void aSecondDialogMeanwhileIsDroppedAndNoFolderOpensAtOnce() throws Exception {
    hang();
    ask(temp, false);
    ask(temp.resolve("other"), false);
    assertEquals(1, dropped);
    awaitOpened(1);
    ask(null, false);
    assertEquals(2, opened.size());
    assertEquals(null, opened.get(1));
  }

  @Test
  void aDialogOpenedMeanwhileDropsThisOneWithoutANotice() throws Exception {
    hang();
    ask(temp, false);
    covered = true;
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return dropped == 1;
          }
        },
        "the dialog dropped");
    assertEquals(List.of(), opened);
    assertEquals(List.of(), notices);
    covered = false;
    ask(null, false);
    assertEquals(1, opened.size());
  }

  @Test
  void aDialogForATabTheUserLeftDoesNotOpen() throws Exception {
    harness.open(Files.writeString(temp.resolve("a.txt"), "a\n"));
    harness.open(Files.writeString(temp.resolve("b.txt"), "b\n"));
    hang();
    ask(temp, true);
    harness.application.documents().select(0);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return dropped == 1;
          }
        },
        "the dialog dropped");
    assertEquals(List.of(), opened);
    assertEquals(0, harness.view.active.get());
  }

  /** The folder a dialog of another window ended in counts, and is looked at like any other. */
  @Test
  void theLastDialogsFolderIsLookedAtForADialogWithoutOne() throws Exception {
    Path last = Files.createDirectories(temp.resolve("last"));
    harness.application.windowSet().setDialogFolder(last);
    harness.application.dialogChose(null);
    hang();
    ask(null, false);
    assertEquals(List.of(), opened);
    awaitOpened(1);
    assertEquals(List.of(HomeFolder.find()), opened);
    assertEquals(List.of(silent(last)), notices);
  }

  @Test
  void aFolderThatAnswersIsUsedAlsoWhenItDoesNotExist() throws Exception {
    // Holds the timer back: the folder answers first.
    final StartFolder folders =
        new StartFolder(
            harness.workers,
            new HeldTimers(harness.ui),
            temp.resolve("home"),
            new Consumer<Path>() {
              @Override
              public void accept(Path folder) {}
            });
    for (final Path folder : List.of(temp, temp.resolve("missing"))) {
      opened.clear();
      assertTrue(
          folders.ask(
              folder,
              new Consumer<Path>() {
                @Override
                public void accept(Path start) {
                  opened.add(start);
                }
              },
              new Consumer<Path>() {
                @Override
                public void accept(Path silent) {
                  throw new AssertionError(silent);
                }
              }));
      awaitOpened(1);
      assertEquals(List.of(folder), opened);
    }
    assertFalse(harness.view.notices.contains(silent(temp)));
  }
}
