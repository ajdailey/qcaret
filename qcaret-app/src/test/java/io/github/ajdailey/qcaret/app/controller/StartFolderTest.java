package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.StartFolders;
import io.github.ajdailey.qcaret.core.util.os.DialogMemory;
import io.github.ajdailey.qcaret.core.workspace.HomeFolder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Where a file dialog starts, with a start or remembered folder that does not answer. */
class StartFolderTest {
  @TempDir Path temp;

  private final HeldReads held = new HeldReads();
  private final List<Path> opened = new ArrayList<Path>();
  private final List<String> notices = new ArrayList<String>();
  private final AtomicInteger looks = new AtomicInteger();
  private final List<Runnable> timers = new ArrayList<Runnable>();
  private final AtomicInteger answers = new AtomicInteger();
  private final AtomicInteger forgotten = new AtomicInteger();
  private Path remembered;
  private volatile boolean forgetHangs;
  private final DialogMemory memory =
      new DialogMemory() {
        @Override
        public Path remembered() {
          return remembered;
        }

        @Override
        public void forget() {
          forgotten.incrementAndGet();
          if (forgetHangs) {
            held.run();
          }
        }
      };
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
    harness
        .application
        .startFolder()
        .setBeforeLook(
            new Runnable() {
              @Override
              public void run() {
                looks.incrementAndGet();
                held.run();
              }
            });
  }

  private void ask(Path folder, StartFolders.Kind kind) {
    harness.application.withStartFolder(
        folder,
        kind,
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
    ask(temp, StartFolders.Kind.OPEN);
    assertEquals(List.of(), opened);
    awaitOpened(1);
    awaitHeld();
    assertEquals(List.of(HomeFolder.find()), opened);
    assertEquals(List.of(silent(temp)), notices, "in the window that asks");
    assertFalse(harness.view.notices.contains(silent(temp)));
    ask(temp, StartFolders.Kind.OPEN);
    awaitOpened(2);
    assertEquals(1, looks.get());
    assertEquals(0, harness.view.active.get());
    assertEquals(0, dropped);
  }

  @Test
  void aSecondDialogMeanwhileIsDroppedAndNoFolderGivesTheHomeFolder() throws Exception {
    hang();
    ask(temp, StartFolders.Kind.OPEN);
    ask(temp.resolve("other"), StartFolders.Kind.OPEN);
    assertEquals(1, dropped);
    assertEquals(List.of(), notices, "the first one still comes");
    ask(temp, StartFolders.Kind.SAVE);
    assertEquals(2, dropped);
    assertEquals(List.of(UiText.NOTICE_SAVE_DROPPED.text()), notices);
    awaitOpened(1);
    ask(null, StartFolders.Kind.OPEN);
    awaitOpened(2);
    assertEquals(HomeFolder.find(), opened.get(1));
  }

  @Test
  void aDialogOpenedMeanwhileDropsThisOneWithANotice() throws Exception {
    hang();
    ask(temp, StartFolders.Kind.OPEN);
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
    assertEquals(List.of(UiText.NOTICE_OPEN_DROPPED.text()), notices);
    covered = false;
    ask(null, StartFolders.Kind.OPEN);
    awaitOpened(1);
  }

  @Test
  void aDialogForATabTheUserLeftDoesNotOpen() throws Exception {
    harness.open(Files.writeString(temp.resolve("a.txt"), "a\n"));
    harness.open(Files.writeString(temp.resolve("b.txt"), "b\n"));
    hang();
    ask(temp, StartFolders.Kind.SAVE);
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
    assertEquals(UiText.NOTICE_SAVE_DROPPED.text(), notices.get(notices.size() - 1));
    assertEquals(0, harness.view.active.get());
  }

  @Test
  void theLastDialogsFolderIsLookedAtForADialogWithoutOne() throws Exception {
    Path last = Files.createDirectories(temp.resolve("last"));
    harness.application.dialogChose(StartFolders.Kind.OPEN, last);
    harness.application.dialogChose(StartFolders.Kind.OPEN, null);
    hang();
    ask(null, StartFolders.Kind.OPEN);
    assertEquals(List.of(), opened);
    awaitOpened(1);
    assertEquals(List.of(HomeFolder.find()), opened);
    assertEquals(List.of(silent(last)), notices);
  }

  /** Regression: the first dialog after a start took the home folder without a notice. */
  @Test
  void theOpenFolderOfAnEarlierRunThatDoesNotAnswerGivesTheNotice() throws Exception {
    Settings settings = harness.application.windowSet().settings();
    Preferences loaded = settings.current();
    settings.set(
        loaded.withState(loaded.state().withOpenDirectory(temp.resolve("last").toString())));
    hang();
    ask(null, StartFolders.Kind.SAVE);
    awaitOpened(1);
    assertEquals(List.of(HomeFolder.find()), opened);
    assertEquals(List.of(silent(temp.resolve("last"))), notices);
  }

  private void awaitCount(final AtomicInteger counter, final int count)
      throws InterruptedException {
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return counter.get() == count;
          }
        },
        "count " + count);
  }

  /** Holds the timers back; a folder named hung does not answer. */
  private StartFolder folders() {
    return new StartFolder(
        harness.workers,
        new HeldTimers(harness.ui, timers, answers),
        temp.resolve("home"),
        new Predicate<Path>() {
          @Override
          public boolean test(Path folder) {
            if (folder.endsWith("hung")) {
              held.run();
            }
            return !folder.endsWith("missing");
          }
        });
  }

  private boolean askWithMemory(StartFolder folders, Path folder) {
    return folders.ask(
        folder,
        memory,
        new Consumer<Path>() {
          @Override
          public void accept(Path start) {
            opened.add(start);
          }
        },
        new Consumer<Path>() {
          @Override
          public void accept(Path silent) {
            notices.add(silent.toString());
          }
        });
  }

  private void fireTimer() {
    timers.remove(0).run();
  }

  @Test
  void aFolderThatAnswersIsUsedAndOneThatIsGoneGivesTheHomeFolder() throws Exception {
    StartFolder folders = folders();
    assertTrue(askWithMemory(folders, temp));
    awaitOpened(1);
    assertTrue(askWithMemory(folders, temp.resolve("missing")));
    awaitOpened(2);
    assertEquals(List.of(temp, temp.resolve("home")), opened);
    assertEquals(List.of(), notices);
    assertEquals(List.of(), timers);
  }

  @Test
  void aRememberedFolderThatAnswersIsKeptAndALateAnswerOpensNoDialog() throws Exception {
    remembered = temp;
    StartFolder folders = folders();
    assertTrue(askWithMemory(folders, null));
    awaitOpened(1);
    assertEquals(temp.resolve("home"), opened.get(0));
    assertTrue(askWithMemory(folders, temp.resolve("hung")));
    awaitCount(answers, 3);
    assertEquals(1, opened.size());
    fireTimer();
    assertEquals(temp.resolve("home"), opened.get(1));
    assertEquals(List.of(temp.resolve("hung").toString()), notices);
    assertEquals(0, forgotten.get());
    held.release();
    awaitCount(answers, 4);
    assertEquals(2, opened.size());
  }

  /** macOS goes to the folder it remembers whatever folder a dialog is given. */
  @Test
  void aRememberedFolderThatDoesNotAnswerIsForgottenBeforeTheDialog() throws Exception {
    remembered = temp.resolve("hung");
    assertTrue(askWithMemory(folders(), temp));
    awaitCount(answers, 1);
    assertEquals(List.of(), opened);
    fireTimer();
    awaitOpened(1);
    assertEquals(List.of(temp), opened);
    assertEquals(1, forgotten.get());
    assertEquals(List.of(), notices);
  }

  /** The system's own call can block: the dialog comes after a second wait. */
  @Test
  void aForgetThatHangsDoesNotKeepTheDialogAwayAndIsNotRepeated() throws Exception {
    remembered = temp.resolve("hung");
    forgetHangs = true;
    StartFolder folders = folders();
    assertTrue(askWithMemory(folders, temp));
    awaitCount(answers, 1);
    fireTimer();
    awaitCount(forgotten, 1);
    assertEquals(List.of(), opened);
    fireTimer();
    assertEquals(List.of(temp), opened);
    assertTrue(askWithMemory(folders, null));
    fireTimer();
    assertEquals(2, opened.size());
    assertEquals(1, forgotten.get());
  }

  /** The system answers for the folder itself from memory after its share died. */
  @Test
  void eachLookAsksForANameNobodyHasAskedFor() {
    Path first = StartFolder.Look.newName(temp);
    Path second = StartFolder.Look.newName(temp);
    assertNotEquals(first, second);
    assertEquals(temp, first.getParent());
    assertTrue(first.getFileName().toString().startsWith(".qcaret-"), first.toString());
  }

  @Test
  void onlyAFolderThatIsThereCounts() throws Exception {
    StartFolder.Look look = new StartFolder.Look();
    assertFalse(look.test(temp.resolve("missing")));
    assertFalse(look.test(Files.writeString(temp.resolve("a.txt"), "a\n")));
  }
}
