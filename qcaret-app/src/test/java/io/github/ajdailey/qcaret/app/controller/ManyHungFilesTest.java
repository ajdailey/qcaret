package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.session.Session;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A session with more files on a hung drive than {@link OpenTurns} starts side by side. */
class ManyHungFilesTest {
  @TempDir Path given;

  /** The folder's real path: on macOS and Windows the temporary folder has another name too. */
  private Path temp;

  private final HungDrive drive = new HungDrive("h");
  private final List<HungRun> runs = new ArrayList<HungRun>();

  @BeforeEach
  void create() throws Exception {
    temp = given.toRealPath();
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

  private HungRun start(HungDrive on) {
    HungRun run = new HungRun(temp, true, on);
    runs.add(run);
    return run;
  }

  private static void awaitCount(final HungRun run, final int count) throws InterruptedException {
    boolean reached =
        run.windows.ui.runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return run.documents().count() == count;
              }
            },
            Harness.BOUND);
    assertTrue(reached, count + " tabs, not " + run.documents().labels());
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
    open(first, "a.txt");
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

  /** A file named by its real path is no part of a hung folder named through a link. */
  @Test
  void aLocalFileOpensThoughTheHungFilesAreNamedThroughALink() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    Path share = Files.createDirectories(temp.resolve("real").resolve("share"));
    Path link = temp.resolve("names").resolve("link");
    Files.createDirectories(link.getParent());
    try {
      Files.createSymbolicLink(link, share);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links here");
    }
    List<Path> files = new ArrayList<Path>();
    Path first = Files.writeString(temp.resolve("a.txt"), "a\n");
    files.add(first);
    for (int i = 0; i < OpenTurns.MAX_BACKGROUND + 5; i++) {
      Files.writeString(share.resolve("h" + i + ".txt"), i + "\n");
      files.add(link.resolve("h" + i + ".txt"));
    }
    Path local = Files.writeString(share.resolve("local.txt"), "local\n");
    files.add(local);
    HungRun saves = start(new HungDrive());
    saves.awaitRestore();
    saves.documents().open(files);
    awaitCount(saves, files.size());
    saves.documents().select(0);
    saves.windows.first().requestQuit();
    saves.awaitQuit();
    HungRun run = start(drive);
    expireAll(run, files.size());
    awaitCount(run, 2);
    assertEquals(List.of(first.toString(), local.toString()), run.documents().labels());
    assertEquals(OpenTurns.MAX_BACKGROUND, drive.blocked());
    assertEquals(files.size(), run.documents().sessionTabs(true).size());
  }

  /** A share with a folder for each file counts as one place that does not answer. */
  @Test
  void aShareWithAFolderForEachFileKeepsTheLimit() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    List<Path> files = new ArrayList<Path>();
    files.add(Files.writeString(temp.resolve("a.txt"), "a\n").toRealPath());
    for (int i = 0; i < OpenTurns.MAX_BACKGROUND + 5; i++) {
      Path folder = Files.createDirectories(temp.resolve("share").resolve("d" + i));
      files.add(Files.writeString(folder.resolve("h" + i + ".txt"), i + "\n").toRealPath());
    }
    HungRun first = start(new HungDrive());
    first.awaitRestore();
    first.documents().open(files);
    awaitCount(first, files.size());
    first.documents().select(0);
    first.windows.first().requestQuit();
    first.awaitQuit();
    HungRun run = start(drive);
    expireAll(run, files.size());
    assertEquals(OpenTurns.MAX_BACKGROUND, drive.blocked());
    assertTrue(run.windows.views.get(0).notices.contains(UiText.SESSION_NOT_TRIED.format(5)));
    assertEquals(files.size(), run.documents().sessionTabs(true).size());
  }

  /** Runs out the patience of each hung file until the restore ends. */
  private void expireAll(final HungRun run, int most) throws InterruptedException {
    for (int i = 0; i < most && run.windows.set.session().restoring(); i++) {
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
  }

  @Test
  void openingThreeHundredHungFilesAtOnceHoldsABoundedNumberOfThreads() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    List<Path> files = new ArrayList<Path>();
    for (int i = 0; i < 300; i++) {
      files.add(Files.writeString(temp.resolve("h" + i + ".txt"), i + "\n"));
    }
    HungRun run = start(drive);
    run.awaitRestore();
    run.documents().open(files);
    run.awaitBlocked(drive, OpenTurns.MAX_WAITING);
    assertEquals(OpenTurns.MAX_WAITING, drive.blocked());
    final OpenTurns turns = run.windows.set.turns();
    for (int i = OpenTurns.MAX_WAITING; i <= OpenTurns.MAX_ALL; i++) {
      run.expire();
      run.awaitBlocked(drive, Math.min(i + 1, OpenTurns.MAX_ALL));
    }
    assertEquals(OpenTurns.MAX_ALL, turns.waiting());
    assertEquals(OpenTurns.MAX_ALL, drive.blocked());
    int refused = 0;
    for (String notice : run.windows.views.get(0).notices) {
      refused += notice.contains(UiText.OPEN_TOO_MANY_SILENT.text()) ? 1 : 0;
    }
    assertEquals(100, refused);
  }

  @Test
  void openingThreeHundredFilesAtOnceKeepsEachAndTheirOrder() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    List<Path> files = new ArrayList<Path>();
    List<String> names = new ArrayList<String>();
    for (int i = 0; i < 300; i++) {
      files.add(Files.writeString(temp.resolve("f" + i + ".txt"), i + "\n").toRealPath());
      names.add(files.get(i).toString());
    }
    HungRun run = start(new HungDrive());
    run.awaitRestore();
    run.documents().open(files);
    awaitCount(run, 300);
    assertEquals(names, run.documents().labels());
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
    assertTrue(
        run.windows
            .views
            .get(0)
            .notices
            .contains(UiText.OPEN_FAILED.format("b.txt", UiText.OPEN_TOO_MANY_SILENT.text())));
  }
}
