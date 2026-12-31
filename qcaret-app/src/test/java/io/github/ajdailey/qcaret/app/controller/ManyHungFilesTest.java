package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.session.Session;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A session with more files on a hung drive than {@link OpenTurns} starts side by side. */
class ManyHungFilesTest {
  @TempDir Path temp;

  private final HungDrive drive = new HungDrive("h");
  private final List<HungRun> runs = new ArrayList<HungRun>();

  @AfterEach
  void close() throws InterruptedException {
    drive.back();
    for (HungRun run : runs) {
      if (!run.windows.views.get(0).disposed) {
        run.windows.close();
      }
    }
  }

  private HungRun start(HungDrive on) {
    HungRun run = new HungRun(temp, true, on);
    runs.add(run);
    return run;
  }

  private static void awaitCount(final HungRun run, final int count) throws InterruptedException {
    run.windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return run.documents().count() == count;
          }
        },
        count + " tabs");
    run.windows.settle("the tabs");
  }

  /**
   * Saves a session of hung files, the local file a.txt and an unsaved buffer, and restores it
   * until every tab opened, is late or was not tried.
   */
  private HungRun restore(int hung) throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    List<Path> files = new ArrayList<Path>();
    for (int i = 0; i < hung; i++) {
      files.add(Files.writeString(temp.resolve("h" + i + ".txt"), i + "\n"));
    }
    HungRun first = start(new HungDrive());
    first.awaitRestore();
    first.documents().open(files);
    awaitCount(first, hung);
    first.windows.open(first.windows.first(), Files.writeString(temp.resolve("a.txt"), "a\n"));
    first.write("draft");
    first.windows.first().requestQuit();
    first.awaitQuit();

    final HungRun run = start(drive);
    for (int i = 0; i < hung && run.windows.set.session().restoring(); i++) {
      final int late = run.windows.set.turns().waiting();
      run.windows.await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return drive.blocked() > late || !run.windows.set.session().restoring();
            }
          },
          "file " + late);
      run.expire();
    }
    run.awaitRestore();
    return run;
  }

  private void open(HungRun run, String name) throws Exception {
    Path file = temp.resolve(name);
    if (Files.notExists(file)) {
      Files.writeString(file, "local\n");
    }
    run.windows.open(run.windows.first(), file.toRealPath());
  }

  @Test
  void aRestoreGoesOnPastTheFilesStartedSideBySide() throws Exception {
    int hung = OpenTurns.MAX_WAITING + 6;
    HungRun run = restore(hung);
    awaitCount(run, 2);
    assertEquals(hung, drive.blocked());
    open(run, "b.txt");
    assertEquals(hung + 3, run.documents().sessionTabs(true).size());
    drive.back();
    awaitCount(run, hung + 3);
    assertEquals(0, run.windows.set.turns().waiting());
  }

  @Test
  void aSessionsFilesPastTheLimitStayKeptAndTheUsersOpen() throws Exception {
    int hung = OpenTurns.MAX_BACKGROUND + 20;
    HungRun run = restore(hung);
    awaitCount(run, 1);
    assertEquals(OpenTurns.MAX_BACKGROUND, drive.blocked());
    assertTrue(run.windows.views.get(0).notices.contains(UiText.SESSION_NOT_TRIED.format(21)));
    assertEquals(21, run.documents().unrestored().unreachable().size());
    assertEquals(hung + 2, run.documents().sessionTabs(true).size());
    open(run, "b.txt");
    open(run, "a.txt");
    assertEquals(20, run.documents().unrestored().unreachable().size());
    assertEquals(hung + 3, run.documents().sessionTabs(true).size());
    drive.back();
    awaitCount(run, OpenTurns.MAX_BACKGROUND + 3);
    run.windows.first().requestQuit();
    run.awaitQuit();
    assertEquals(hung + 3, HungRun.saved(temp).windows().get(0).tabs().size());
    assertEquals(List.of("draft"), HungRun.snapshots(temp));
  }

  /**
   * The files of another folder do not wait for those of a hung one, and every tab keeps its place.
   */
  @Test
  void theFilesOfOtherFoldersOpenAheadOfAHungFolders() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    Path share = Files.createDirectories(temp.resolve("share"));
    Path other = Files.createDirectories(temp.resolve("other"));
    List<Path> files = new ArrayList<Path>();
    files.add(Files.writeString(temp.resolve("a.txt"), "a\n").toRealPath());
    for (int i = 0; i < 140; i++) {
      files.add(Files.writeString(share.resolve("h" + i + ".txt"), i + "\n").toRealPath());
    }
    files.add(Files.writeString(temp.resolve("b.txt"), "b\n").toRealPath());
    HungRun first = start(new HungDrive());
    first.awaitRestore();
    first.documents().open(files);
    awaitCount(first, files.size());
    ApplicationController second = first.windows.second();
    first.windows.open(second, Files.writeString(other.resolve("c.txt"), "c\n").toRealPath());
    first.windows.first().requestQuit();
    first.awaitQuit();
    List<String> saved = paths(HungRun.saved(temp).windows().get(0).tabs());
    assertEquals(141, saved.indexOf(files.get(141).toString()));

    final HungRun run = start(drive);
    run.awaitBlocked(drive, 1);
    run.expire();
    run.windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return run.documents().count() == 2
                && run.windows.controllers.size() == 2
                && run.windows.controllers.get(1).documents().count() == 1;
          }
        },
        "the local files");
    assertTrue(run.windows.set.session().restoring());
    assertTrue(drive.blocked() <= 2, "" + drive.blocked());
    for (int i = 0; i < 140 && run.windows.set.session().restoring(); i++) {
      final int late = run.windows.set.turns().waiting();
      run.windows.await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return drive.blocked() > late || !run.windows.set.session().restoring();
            }
          },
          "file " + late);
      run.expire();
    }
    run.awaitRestore();
    assertEquals(OpenTurns.MAX_BACKGROUND, drive.blocked());
    assertTrue(
        run.windows.views.get(0).notices.contains(UiText.SESSION_NOT_TRIED.format(12))
            || run.windows.views.get(1).notices.contains(UiText.SESSION_NOT_TRIED.format(12)));
    assertEquals(files.get(141), run.documents().activePath(), "the saved tab");
    assertEquals(saved, paths(run.documents().sessionTabs(true)));
    drive.back();
    awaitCount(run, OpenTurns.MAX_BACKGROUND + 2);
    assertEquals(saved, paths(run.documents().sessionTabs(true)));
    assertEquals(files.get(141), run.documents().activePath(), "the saved tab");
  }

  private static List<String> paths(List<Session.Tab> tabs) {
    List<String> paths = new ArrayList<String>();
    for (Session.Tab tab : tabs) {
      paths.add(tab.path());
    }
    return paths;
  }

  /** Counts files as late without a worker, up to the limit past which no file is tried. */
  @Test
  void aFileTheUserOpensPastTheLastLimitFailsWithItsReason() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    HungRun run = start(new HungDrive());
    run.awaitRestore();
    OpenTurns turns = run.windows.set.turns();
    for (int i = 0; i < OpenTurns.MAX_ALL; i++) {
      turns
          .turn(
              null,
              turns.patience(),
              new Runnable() {
                @Override
                public void run() {
                  // Never ends.
                }
              },
              new OpenTurns.Late() {
                @Override
                public void late() {
                  // Counted.
                }

                @Override
                public void notTried() {
                  throw new AssertionError("not tried");
                }
              })
          .take();
      run.expire();
    }
    int tabs = run.documents().count();
    run.documents().open(List.of(Files.writeString(temp.resolve("b.txt"), "b\n")));
    run.windows.ui.runPending();
    assertEquals(tabs, run.documents().count());
    assertEquals(
        List.of(
            UiText.OPEN_TITLE.text()
                + ": "
                + UiText.OPEN_FAILED.format("b.txt", UiText.OPEN_TOO_MANY_SILENT.text())),
        run.windows.views.get(0).infos);
  }
}
