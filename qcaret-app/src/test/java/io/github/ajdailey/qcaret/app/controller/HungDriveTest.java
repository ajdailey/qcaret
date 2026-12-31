package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.recovery.RecoveryTexts;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionRewrite;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.view.UnsavedChoice;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import io.github.ajdailey.qcaret.core.document.Selection;
import io.github.ajdailey.qcaret.core.document.SelectionSet;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Restore, save and quit with files on a drive that hangs ({@link HungDrive}). The first run saves
 * three tabs: a.txt, h.txt on the drive and u.txt, whose unsaved text "mine u" exists only as a
 * snapshot. The runs after it restore them; the tests fire the patience themselves, so u.txt waits
 * behind h.txt until they do.
 */
class HungDriveTest {
  @TempDir Path temp;

  private Path settings;
  private Path a;
  private Path h;
  private Path u;
  private final List<Windows> open = new ArrayList<Windows>();
  private final HungDrive drive = new HungDrive("h");

  @BeforeEach
  void create() throws Exception {
    settings = Files.createDirectories(temp.resolve("settings"));
    a = file("a.txt", "a\n");
    h = file("h.txt", "h\nh\nh\n");
    u = file("u.txt", "u\n");
  }

  @AfterEach
  void close() throws InterruptedException {
    drive.back();
    for (Windows windows : open) {
      if (!windows.views.get(0).disposed) {
        windows.close();
      }
    }
  }

  private Path file(String name, String text) throws IOException {
    return Files.writeString(temp.resolve(name), text).toRealPath();
  }

  private SessionStore store() {
    return new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
  }

  private Session saved() {
    return store().load();
  }

  /** Starts over the saved session; the restore stops at the first file that hangs. */
  private Windows start(boolean snapshot, HungDrive on) {
    Windows windows = new Windows(temp, true);
    open.add(windows);
    Settings running = windows.first().settings();
    running.set(
        running
            .current()
            .withOptions(RecoveryControllerTest.options(running.current(), 30, snapshot)));
    windows.set.turns().setResolver(on);
    windows.set.turns().setPatience(OpenTurns.PATIENCE, OpenTurns.PATIENCE);
    windows.set.quitSequence().setBounds(Duration.ofMillis(100), Duration.ofSeconds(30));
    SessionStore store = store();
    windows.first().startSession(store, store.load(), true);
    return windows;
  }

  private static void await(final Windows windows, final int blocked, final HungDrive on)
      throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return on.blocked() == blocked;
          }
        },
        blocked + " hung files");
    windows.ui.runPending();
  }

  /** Runs out the patience of every file that has not answered. */
  private static void expire(Windows windows) {
    windows.ui.runLongTimers();
    windows.ui.runPending();
  }

  private static void awaitRestore(final Windows windows) throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !windows.set.session().restoring();
          }
        },
        "the restore");
    windows.settle("restore");
  }

  private static void awaitCount(Windows windows, int count) throws InterruptedException {
    awaitCount(windows, count, true);
  }

  private static void awaitCount(final Windows windows, final int count, boolean settles)
      throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            int tabs = 0;
            for (ApplicationController window : windows.set.windows()) {
              tabs += window.documents().count();
            }
            return tabs == count;
          }
        },
        count + " tabs");
    if (settles) {
      windows.settle("open");
    }
  }

  private static void awaitQuit(final Windows windows) throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.views.get(0).disposed;
          }
        },
        "the quit");
    assertTrue(windows.failures.isEmpty(), windows.failures.toString());
  }

  /** Saves the session a.txt, h.txt with two bookmarks, u.txt with unsaved text; a.txt shown. */
  private void firstRun() throws Exception {
    Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    ApplicationController window = windows.first();
    windows.open(window, a);
    windows.open(window, h);
    DocumentController documents = window.documents();
    documents.bookmarksOf(documents.activeDocument()).toggle(1);
    documents.bookmarksOf(documents.activeDocument()).setComment(1, "mock comment");
    windows.open(window, u);
    documents.activeEditor().type("mine ");
    documents.select(0);
    window.requestQuit();
    awaitQuit(windows);
    assertEquals(List.of("mine u\n"), snapshots());
  }

  /** Saves two windows, a.txt and u.txt, c.txt and h.txt, each with its second tab shown. */
  private void twoWindows() throws Exception {
    Windows first = start(true, new HungDrive());
    awaitRestore(first);
    first.open(first.first(), a);
    first.open(first.first(), u);
    first.first().documents().select(1);
    ApplicationController second = first.second();
    first.open(second, file("c.txt", "c\n"));
    first.open(second, h);
    second.documents().select(1);
    first.first().requestQuit();
    awaitQuit(first);
  }

  private static List<String> texts(Path directory) throws IOException {
    List<String> texts = new ArrayList<String>();
    if (Files.isDirectory(directory)) {
      try (DirectoryStream<Path> files =
          Files.newDirectoryStream(directory, "*" + RecoveryFile.SUFFIX)) {
        for (Path file : files) {
          texts.add(RecoveryTexts.of(RecoveryFile.load(file, LoadReservation.UNMETERED)));
        }
      }
    }
    texts.sort(null);
    return texts;
  }

  private List<String> snapshots() throws IOException {
    return texts(settings.resolve(RecoveryStore.SNAPSHOT));
  }

  private List<String> recoveryTexts() throws IOException {
    List<String> texts = new ArrayList<String>();
    try (DirectoryStream<Path> instances =
        Files.newDirectoryStream(settings.resolve(RecoveryStore.DIRECTORY))) {
      for (Path instance : instances) {
        texts.addAll(texts(instance));
      }
    }
    texts.sort(null);
    return texts;
  }

  /** The tabs' paths, a tab that names a buffer marked with "*". */
  private static List<String> names(Session.Window window) {
    List<String> names = new ArrayList<String>();
    for (Session.Tab tab : window.tabs()) {
      Path path = tab.path().isEmpty() ? Path.of(tab.title()) : Path.of(tab.path());
      names.add(path.getFileName() + (tab.buffer().isEmpty() ? "" : "*"));
    }
    return names;
  }

  /** Starts with the drive back and returns the text of every document. */
  private List<String> textsAfterNextStart() throws Exception {
    Windows next = start(true, new HungDrive());
    awaitRestore(next);
    List<String> texts = new ArrayList<String>();
    for (ApplicationController window : next.set.windows()) {
      for (Document document : window.documents().openDocuments()) {
        texts.add(document.text().toString());
      }
    }
    texts.sort(null);
    return texts;
  }

  private static void write(ApplicationController window, String text) {
    window.documents().newDocument();
    window.documents().activeEditor().type(text);
  }

  // The restore.

  @Test
  void theRestoreGoesOnPastAHungFileWhichTakesItsPlaceWithoutTheFocus() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    DocumentController documents = windows.first().documents();
    assertEquals(1, documents.count());
    assertTrue(windows.set.session().restoring());
    expire(windows);
    awaitRestore(windows);
    assertEquals(List.of(a.toString(), u.toString()), documents.labels());
    assertEquals(0, documents.activeIndex());
    String notice = UiText.OPEN_WAITING.format("h.txt");
    assertEquals(notice, windows.views.get(0).resting);
    documents.select(1);

    drive.back();
    awaitCount(windows, 3);
    assertEquals(List.of(a.toString(), h.toString(), u.toString()), documents.labels());
    assertEquals(2, documents.activeIndex());
    Document late = documents.openDocuments().get(1);
    assertEquals("mock comment", documents.bookmarksOf(late).comment(1));
    assertEquals(0, windows.set.turns().waiting());
    assertEquals("", windows.views.get(0).resting);
  }

  @Test
  void aTabTheUserChoseDuringTheRestoreStaysShown() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    write(windows.first(), "chosen");
    expire(windows);
    awaitRestore(windows);
    assertEquals("chosen", windows.first().documents().activeDocument().text().toString());
  }

  @Test
  void aRestoredFileThatFailsUncheckedEndsItsEntryAndItsTurn() throws Exception {
    firstRun();
    final CountDownLatch thrown = new CountDownLatch(1);
    Windows windows = start(true, new HungDrive());
    windows.close();
    open.remove(windows);
    Windows failing = new Windows(temp, true);
    failing
        .set
        .turns()
        .setResolver(
            new OpenTurns.Resolver() {
              @Override
              public Path resolve(Path path) throws IOException {
                if (path.equals(h)) {
                  thrown.countDown();
                  throw new IllegalStateException("mock unchecked failure");
                }
                return path.toRealPath();
              }
            });
    SessionStore store = store();
    failing.first().startSession(store, store.load(), true);
    awaitRestore(failing);
    assertEquals(0, thrown.getCount());
    assertEquals(1, failing.failures.size());
    failing.failures.clear();
    open.add(failing);
    assertTrue(
        failing.views.get(0).notices.contains(UiText.SESSION_SKIPPED.format("h.txt")),
        failing.views.get(0).notices.toString());
    assertEquals(List.of(), failing.first().documents().unrestored().waiting());
    assertEquals(0, failing.set.turns().waiting());
    assertEquals(1, count(failing.set.session().capture(false).session(), "h.txt"));
  }

  /** Each window's end selects in that window only, and not over a tab the user chose there. */
  @Test
  void theEndOfOneWindowsRestoreLeavesTheOthersTabsAlone() throws Exception {
    twoWindows();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    windows.first().documents().select(0);
    expire(windows);
    awaitRestore(windows);
    assertEquals(0, windows.first().documents().activeIndex());
    drive.back();
    awaitCount(windows, 4);
    assertEquals(0, windows.first().documents().activeIndex());
    assertEquals(0, windows.controllers.get(1).documents().activeIndex());
  }

  @Test
  void theActiveTabOfARestoredWindowIsSavedRightWhileAnotherWindowRestores() throws Exception {
    twoWindows();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    assertEquals(2, windows.set.windows().size());
    assertEquals(1, windows.first().documents().activeIndex());
    Session captured = windows.set.session().capture(false).session();
    assertEquals(1, captured.windows().get(0).active());
    assertEquals(1, captured.windows().get(1).active());
    assertEquals(List.of("c.txt", "h.txt"), names(captured.windows().get(1)));
  }

  // The saved session and the unsaved text.

  @Test
  void aSaveDuringTheRestoreKeepsEveryWaitingTabAsItWas() throws Exception {
    firstRun();
    final Session before = saved();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    write(windows.first(), "draft");
    Session captured = windows.set.session().capture(false).session();
    assertEquals(
        before.windows().get(0).tabs().subList(1, 3),
        captured.windows().get(0).tabs().subList(1, 3));
    assertEquals(before.recent(), captured.recent());
    expire(windows);
    awaitRestore(windows);
    captured = windows.set.session().capture(false).session();
    assertEquals(before.windows().get(0).tabs().get(1), captured.windows().get(0).tabs().get(1));
    assertEquals(List.of("a.txt", "h.txt", "u.txt"), names(captured.windows().get(0)));
  }

  @Test
  void aKillDuringTheRestoreLosesNoText() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    write(windows.first(), "draft");
    // The interval writes the draft and the timed save the session; then the process ends.
    windows.set.session().changed();
    expire(windows);
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            try {
              return recoveryTexts().contains("draft");
            } catch (IOException e) {
              return false;
            }
          }
        },
        "the recovery file");
    Session killed = saved();
    assertTrue(names(killed.windows().get(0)).contains("h.txt"));
    boolean snapshot = names(killed.windows().get(0)).contains("u.txt*") && !snapshots().isEmpty();
    assertTrue(snapshot || recoveryTexts().contains("mine u\n"));
  }

  @Test
  void aQuitWithoutAskingKeepsTheWaitingBufferThroughStartsWithTheDriveHung() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    for (int i = 0; i < 3; i++) {
      // The new buffers take no id of a waiting one.
      write(windows.first(), "draft " + i);
    }
    windows.first().requestQuit();
    awaitQuit(windows);
    assertEquals(List.of("draft 0", "draft 1", "draft 2", "mine u\n"), snapshots());
    List<String> tabs = names(saved().windows().get(0));
    assertEquals(List.of("a.txt", "h.txt", "u.txt*"), tabs.subList(0, 3));
    assertEquals(6, tabs.size());

    HungDrive still = new HungDrive("h");
    Windows again = start(true, still);
    await(again, 1, still);
    again.first().requestQuit();
    awaitQuit(again);
    assertEquals(List.of("draft 0", "draft 1", "draft 2", "mine u\n"), snapshots());
    assertEquals(6, saved().windows().get(0).tabs().size());

    assertEquals(
        List.of("a\n", "draft 0", "draft 1", "draft 2", "h\nh\nh\n", "mine u\n"),
        textsAfterNextStart());
  }

  @Test
  void aQuitThatAsksKeepsTheWaitingBuffer() throws Exception {
    firstRun();
    Windows windows = start(false, drive);
    await(windows, 1, drive);
    write(windows.first(), "draft");
    windows.first().requestQuit();
    windows.views.get(0).unsaved.accept(UnsavedChoice.DISCARD);
    awaitQuit(windows);
    assertEquals(List.of("a.txt", "h.txt", "u.txt*"), names(saved().windows().get(0)));
    assertEquals(List.of("a\n", "h\nh\nh\n", "mine u\n"), textsAfterNextStart());
  }

  @Test
  void theQuitOfAnInternalErrorKeepsTheWaitingBufferAndTheUnsavedTab() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    write(windows.first(), "draft");
    windows.set.quit();
    awaitQuit(windows);
    assertEquals(List.of("mine u\n"), snapshots());
    assertEquals(List.of("draft"), recoveryTexts());
    assertEquals(List.of("a.txt", "h.txt", "u.txt*"), names(saved().windows().get(0)));
    // The start after it, as a start with session.restore off does, moves the snapshots.
    assertEquals(1, RecoveryStore.moveSnapshotsToRecovery(settings, "snapshot-mock", Set.of()));
    assertEquals(List.of("draft", "mine u\n"), recoveryTexts());
  }

  @Test
  void aWindowClosedWithAWaitingBufferHandsItsTextOn() throws Exception {
    Windows first = start(true, new HungDrive());
    awaitRestore(first);
    first.open(first.first(), a);
    ApplicationController second = first.second();
    first.open(second, h);
    first.open(second, u);
    second.documents().activeEditor().type("mine ");
    first.first().requestQuit();
    awaitQuit(first);

    Windows windows = start(true, drive);
    await(windows, 1, drive);
    ApplicationController closing = windows.controllers.get(1);
    write(closing, "draft");
    closing.closeWindow();
    windows.ui.runPending();
    assertEquals(List.of(windows.first()), windows.set.windows());
    assertNull(windows.view(closing).unsavedName);
    Session captured = windows.set.session().capture(false).session();
    assertTrue(names(captured.windows().get(0)).containsAll(List.of("h.txt", "u.txt*")));
    drive.back();
    awaitRestore(windows);
    awaitCount(windows, 4);
    List<String> texts = new ArrayList<String>();
    for (Document document : windows.first().documents().openDocuments()) {
      texts.add(document.text().toString());
    }
    assertTrue(texts.containsAll(List.of("draft", "mine u\n", "h\nh\nh\n")), texts.toString());
  }

  @Test
  void clearHistoryDuringTheRestoreKeepsTheWaitingTabsAndTheirText() throws Exception {
    firstRun();
    final Windows windows = start(true, drive);
    await(windows, 1, drive);
    final List<SessionRewrite.Result> results = new ArrayList<SessionRewrite.Result>();
    windows.set.forgetHistory(
        new Consumer<SessionRewrite.Result>() {
          @Override
          public void accept(SessionRewrite.Result result) {
            results.add(result);
          }
        });
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !results.isEmpty();
          }
        },
        "the history");
    assertEquals(List.of(SessionRewrite.Result.REMOVED), results);
    assertEquals(List.of("a.txt", "h.txt", "u.txt*"), names(saved().windows().get(0)));
    assertEquals(List.of("mine u\n"), snapshots());
  }

  @Test
  void aBufferWhoseFileHasUnsavedChangesInATabStaysInTheSession() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    final ApplicationController window = windows.first();
    window.documents().open(List.of(u));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return u.equals(window.documents().activePath());
          }
        },
        "the open");
    window.documents().activeEditor().type("newer ");
    expire(windows);
    awaitRestore(windows);
    assertTrue(
        windows.views.get(0).notices.contains(UiText.RECOVERY_TAB_DIRTY.format(u)),
        windows.views.get(0).notices.toString());
    window.requestQuit();
    awaitQuit(windows);
    assertEquals(List.of("mine u\n", "newer u\n"), snapshots());
    assertTrue(names(saved().windows().get(0)).containsAll(List.of("u.txt*", "h.txt")));
  }

  @Test
  void aLateBufferOpensAtItsPlaceWithoutTheFocus() throws Exception {
    firstRun();
    HungDrive healthy = new HungDrive();
    Windows windows = start(true, healthy);
    final CountDownLatch held = new CountDownLatch(1);
    windows
        .set
        .recovery()
        .submit(
            new Runnable() {
              @Override
              public void run() {
                try {
                  held.await();
                } catch (InterruptedException e) {
                  Thread.currentThread().interrupt();
                }
              }
            });
    awaitCount(windows, 2);
    assertTrue(windows.set.session().restoring());
    expire(windows);
    assertFalse(windows.set.session().restoring());
    Session captured = windows.set.session().capture(false).session();
    assertEquals(List.of("a.txt", "h.txt", "u.txt*"), names(captured.windows().get(0)));
    held.countDown();
    awaitCount(windows, 3);
    DocumentController documents = windows.first().documents();
    assertEquals(u.toString(), documents.labels().get(2));
    assertEquals(0, documents.activeIndex());
  }

  // Esc.

  @Test
  void escGivesUpTheLateFileButNeverAnUnsavedBuffer() throws Exception {
    firstRun();
    final Windows windows = start(true, drive);
    await(windows, 1, drive);
    DocumentController documents = windows.first().documents();
    assertFalse(documents.stopWaiting());
    expire(windows);
    awaitRestore(windows);
    documents.activeEditor().cancel();
    windows.ui.runPending();
    String notice = UiText.OPEN_WAITING_STOPPED.format("h.txt");
    assertTrue(windows.views.get(0).notices.contains(notice));
    Session captured = windows.set.session().capture(false).session();
    assertEquals(List.of("a.txt", "u.txt"), names(captured.windows().get(0)));
    drive.back();
    await(windows, 0, drive);
    windows.settle("the late answer");
    assertEquals(List.of(a.toString(), u.toString()), documents.labels());
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.set.turns().waiting() == 0;
          }
        },
        "the turn");
    assertEquals(2, documents.count());
    assertTrue(documents.openDocuments().get(1).isDirty());
  }

  @Test
  void escKeepsAWaitingBufferInTheSession() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    windows.views.get(0).loadCancel.run();
    windows.ui.runPending();
    awaitRestore(windows);
    assertEquals(List.of(a.toString(), u.toString()), windows.first().documents().labels());
    windows.first().requestQuit();
    awaitQuit(windows);
    assertEquals(List.of("mine u\n"), snapshots());
    assertEquals(List.of("a.txt", "u.txt*"), names(saved().windows().get(0)));
  }

  @Test
  void escInAWindowWithoutATabTakesTheKeyOnlyWhileAFileIsLate() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    ApplicationController second = windows.second();
    assertFalse(second.stopWaitingWithoutTab());
    second.documents().open(List.of(h));
    await(windows, 1, drive);
    assertFalse(second.stopWaitingWithoutTab());
    expire(windows);
    assertFalse(windows.first().stopWaitingWithoutTab());
    assertTrue(second.stopWaitingWithoutTab());
    assertFalse(second.stopWaitingWithoutTab());
  }

  @Test
  void escWithSeveralCaretsLeavesTheWait() throws Exception {
    firstRun();
    Windows windows = start(true, drive);
    await(windows, 1, drive);
    expire(windows);
    awaitRestore(windows);
    EditorController editor = windows.first().documents().activeEditor();
    editor.selections().set(SelectionSet.of(List.of(Selection.of(0, 0), Selection.of(1, 1)), 0));
    editor.cancel();
    assertEquals(1, editor.selections().selections().size());
    assertFalse(windows.first().documents().unrestored().waiting().isEmpty());
    editor.cancel();
    windows.ui.runPending();
    assertTrue(windows.first().documents().unrestored().waiting().isEmpty());
  }

  // A drive that fails, and files the user opened.

  /** A drive whose accesses to h.txt fail after an answer, as an unmounted share does. */
  private OpenTurns.Resolver failing(final String reason) {
    return new OpenTurns.Resolver() {
      @Override
      public Path resolve(Path path) throws IOException {
        if (path.getFileName().toString().startsWith("h")) {
          throw new IOException(reason);
        }
        return path.toRealPath();
      }
    };
  }

  private Windows startFailing(OpenTurns.Resolver on) throws Exception {
    Windows windows = new Windows(temp, true);
    open.add(windows);
    windows.set.turns().setResolver(on);
    SessionStore store = store();
    windows.first().startSession(store, store.load(), true);
    awaitRestore(windows);
    return windows;
  }

  @Test
  void aFileWhoseDriveFailsKeepsItsEntryUntilItOpens() throws Exception {
    firstRun();
    final Session.Tab before = saved().windows().get(0).tabs().get(1);
    for (int i = 0; i < 2; i++) {
      Windows windows = startFailing(failing("mock drive failure"));
      assertTrue(
          windows.views.get(0).notices.contains(UiText.SESSION_SKIPPED.format("h.txt")),
          windows.views.get(0).notices.toString());
      assertFalse(windows.first().documents().filesToOpen());
      windows.close();
      assertEquals(before, saved().windows().get(0).tabs().get(1));
    }
    Windows back = start(true, new HungDrive());
    awaitRestore(back);
    DocumentController documents = back.first().documents();
    Document opened = documents.openDocuments().get(1);
    assertEquals("mock comment", documents.bookmarksOf(opened).comment(1));
  }

  @Test
  void aFileThatIsGoneLeavesTheSessionAndOneWhoseFolderIsGoneStays() throws Exception {
    Path folder = Files.createDirectory(temp.resolve("folder"));
    Path gone = Files.writeString(folder.resolve("gone.txt"), "gone\n").toRealPath();
    Path other = Files.writeString(folder.resolve("other.txt"), "other\n");
    Windows first = start(true, new HungDrive());
    awaitRestore(first);
    first.open(first.first(), a);
    first.open(first.first(), gone);
    first.close();
    Files.delete(gone);
    Files.move(folder, temp.resolve("unmounted"));
    Windows second = start(true, new HungDrive());
    awaitRestore(second);
    second.close();
    assertEquals(List.of("a.txt", "gone.txt"), names(saved().windows().get(0)));
    Files.move(temp.resolve("unmounted"), folder);
    // An unmounted drive leaves its mount folder empty.
    Files.delete(other);
    Windows third = start(true, new HungDrive());
    awaitRestore(third);
    third.close();
    assertEquals(List.of("a.txt", "gone.txt"), names(saved().windows().get(0)));
    Files.writeString(other, "other\n");
    Windows fourth = start(true, new HungDrive());
    awaitRestore(fourth);
    fourth.close();
    assertEquals(List.of("a.txt"), names(saved().windows().get(0)));
  }

  @Test
  void aKeptFileOpenedByTheUserTakesItsEntryAndACloseEndsIt() throws Exception {
    firstRun();
    Windows windows = startFailing(failing("mock drive failure"));
    windows.set.turns().setResolver(new HungDrive());
    DocumentController documents = windows.first().documents();
    windows.open(windows.first(), h);
    Document opened = documents.activeDocument();
    assertEquals("mock comment", documents.bookmarksOf(opened).comment(1));
    Session captured = windows.set.session().capture(false).session();
    assertEquals(1, count(captured, "h.txt"));
    documents.closeActive();
    captured = windows.set.session().capture(false).session();
    assertEquals(0, count(captured, "h.txt"));
  }

  @Test
  void aPathThatIsNowAFolderLeavesTheSession() throws Exception {
    firstRun();
    Files.delete(h);
    Files.createDirectory(h);
    Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    assertEquals(0, count(windows.set.session().capture(false).session(), "h.txt"));
  }

  /** Every way to open a file ends in the same open; each takes the kept entry over once. */
  @Test
  void everyOpenOfAKeptFileTakesItsMarks() throws Exception {
    for (int way = 0; way < 4; way++) {
      firstRun();
      Windows windows = startFailing(failing("mock drive failure"));
      windows.set.turns().setResolver(new HungDrive());
      ApplicationController window = windows.first();
      int tabs = window.documents().count();
      switch (way) {
        case 0 ->
            window
                .documents()
                .open(
                    h,
                    new Consumer<EditorController>() {
                      @Override
                      public void accept(EditorController editor) {
                        // Quick Open and a search result open this way.
                      }
                    });
        case 1 -> window.openDropped(List.of(h));
        case 2 ->
            window.open(
                StartupRequest.handoff(
                    List.of(new FileRequest(h)), false, null, null, null, null, null, null),
                false);
        default -> {
          window = windows.second();
          tabs = window.documents().count();
          window.documents().open(List.of(h));
        }
      }
      final DocumentController documents = window.documents();
      final int before = tabs;
      windows.await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return documents.count() == before + 1;
            }
          },
          "way " + way);
      windows.settle("open");
      Document opened = documents.openDocuments().get(documents.labels().indexOf(h.toString()));
      assertEquals("mock comment", documents.bookmarksOf(opened).comment(1), "way " + way);
      Session captured = windows.set.session().capture(false).session();
      assertEquals(1, count(captured, "h.txt"), "way " + way);
      forgetRun(windows);
    }
  }

  /** Ends a run and removes what it saved, so the next one starts fresh. */
  private void forgetRun(Windows windows) throws Exception {
    for (ApplicationController window :
        new ArrayList<ApplicationController>(windows.set.windows())) {
      window.documents().closeForQuit();
    }
    windows.close();
    Files.delete(settings.resolve(SessionStore.FILE));
  }

  @Test
  void keptEntriesDoNotMultiplyWhenTheUserOpensTheFileInEveryRun() throws Exception {
    firstRun();
    for (int run = 0; run < 3; run++) {
      HungDrive hung = new HungDrive("h");
      Windows windows = start(true, hung);
      await(windows, 1, hung);
      expire(windows);
      awaitRestore(windows);
      windows.first().documents().open(List.of(h));
      windows.first().documents().open(List.of(h));
      await(windows, 3, hung);
      assertEquals(1, count(windows.set.session().capture(false).session(), "h.txt"));
      windows.first().requestQuit();
      awaitQuit(windows);
      hung.back();
      assertEquals(1, count(saved(), "h.txt"), "run " + run);
    }
    assertEquals("mock comment", saved().windows().get(0).tabs().get(1).comments().get(0).text());
  }

  /** An entry whose marks do not apply stays, and closing the tab does not drop it. */
  @Test
  void aTakeoverThatFailsSaysSoAndKeepsTheEntry() throws Exception {
    Session.Tab broken =
        new Session.Tab(
            h.toString(),
            "",
            "",
            "",
            "",
            false,
            4,
            false,
            List.of(new Session.View("0,0", 0, "")),
            0,
            false,
            "",
            "",
            List.of(new Session.Comment(-7, "mock comment")),
            false);
    final Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    windows.first().documents().unrestored().entry(broken).keep();
    assertThrows(
        RuntimeException.class,
        new Executable() {
          @Override
          public void execute() throws InterruptedException {
            windows.open(windows.first(), h);
          }
        });
    windows.settle("the open");
    assertTrue(
        windows.views.get(0).notices.contains(UiText.OPEN_MARKS_NOT_ADDED.format("h.txt")),
        windows.views.get(0).notices.toString());
    windows.first().documents().closeActive();
    assertEquals(1, count(windows.set.session().capture(false).session(), "h.txt"));
  }

  @Test
  void aClosedWindowHandsItsKeptEntryOn() throws Exception {
    twoWindows();
    Windows windows = startFailing(failing("mock drive failure"));
    windows.controllers.get(1).closeWindow();
    windows.ui.runPending();
    Session captured = windows.set.session().capture(false).session();
    assertEquals(1, captured.windows().size());
    assertEquals(1, count(captured, "h.txt"));
  }

  // Forget Unreachable Files.

  @Test
  void forgetRemovesTheUnreachableFilesOfEveryWindowAfterAQuestion() throws Exception {
    twoWindows();
    Windows windows = startFailing(failing("mock drive failure"));
    ApplicationController first = windows.first();
    CommandStates states = new CommandStates(first);
    assertTrue(states.enabled(CommandId.FORGET_UNREACHABLE));
    first.documents().activeEditor().cancel();
    assertTrue(states.enabled(CommandId.FORGET_UNREACHABLE), "Esc does not remove them");
    first.execute(CommandId.FORGET_UNREACHABLE);
    FakeView view = windows.view(first);
    assertEquals(UiText.FORGET_MESSAGE.format(h), view.confirmed);
    assertEquals(1, count(windows.set.session().capture(false).session(), "h.txt"));
    view.confirmAccepted.run();
    assertFalse(states.enabled(CommandId.FORGET_UNREACHABLE));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return count(saved(), "h.txt") == 0;
          }
        },
        "the session file");
  }

  @Test
  void forgetNamesTenFilesAndTheCountOfTheOthersAndNoUnsavedBuffer() throws Exception {
    Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    ApplicationController window = windows.first();
    windows.open(window, a);
    Session.Tab tab = window.documents().sessionTabs(false).get(0);
    UnrestoredTabs entries = window.documents().unrestored();
    entries.entry(tab.withBuffer("b9")).keep();
    CommandStates states = new CommandStates(window);
    assertFalse(states.enabled(CommandId.FORGET_UNREACHABLE));
    for (int i = 0; i < 12; i++) {
      entries.entry(tab.withBuffer("")).keep();
    }
    window.execute(CommandId.FORGET_UNREACHABLE);
    String asked = windows.views.get(0).confirmed;
    assertTrue(asked.contains(UiText.FORGET_MORE.format(2)), asked);
    windows.views.get(0).confirmAccepted.run();
    assertEquals(
        List.of("a.txt", "a.txt*"),
        names(windows.set.session().capture(false).session().windows().get(0)));
  }

  @Test
  void aDroppedFolderThatHangsIsNoFileOfTheSession() throws Exception {
    Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    final CountDownLatch back = new CountDownLatch(1);
    windows
        .first()
        .droppedFiles()
        .setBeforeCheck(
            new Runnable() {
              @Override
              public void run() {
                awaitUninterruptibly(back);
              }
            });
    Path folder = Files.createDirectory(temp.resolve("hfolder")).toRealPath();
    windows.first().openDropped(List.of(folder));
    windows.ui.runPending();
    assertEquals(0, count(windows.set.session().capture(false).session(), "hfolder"));
    assertFalse(windows.first().documents().filesToOpen());
    back.countDown();
    windows.settle("the drop");
    assertEquals(0, count(windows.set.session().capture(false).session(), "hfolder"));
  }

  private static int count(Session session, String name) {
    int count = 0;
    for (Session.Window window : session.windows()) {
      for (String tab : names(window)) {
        count += tab.equals(name) ? 1 : 0;
      }
    }
    return count;
  }

  @Test
  void aFileTheUserOpenedIsSavedWhileItIsWaitedFor() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    windows.open(windows.first(), a);
    windows.first().documents().open(List.of(h));
    await(windows, 1, drive);
    assertEquals(
        List.of("a.txt", "h.txt"),
        names(windows.set.session().capture(false).session().windows().get(0)));
    expire(windows);
    windows.first().requestQuit();
    awaitQuit(windows);
    assertEquals(List.of("a.txt", "h.txt"), names(saved().windows().get(0)));
    Windows next = start(true, new HungDrive());
    awaitRestore(next);
    assertEquals(List.of(a.toString(), h.toString()), next.first().documents().labels());
  }

  @Test
  void aFileTheUserOpenedLeavesTheSessionWithItsTabWithEscAndWithAFailureInTime() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    windows.open(windows.first(), a);
    DocumentController documents = windows.first().documents();
    documents.open(List.of(h));
    await(windows, 1, drive);
    expire(windows);
    assertEquals(1, count(windows.set.session().capture(false).session(), "h.txt"));
    documents.activeEditor().cancel();
    windows.ui.runPending();
    assertEquals(0, count(windows.set.session().capture(false).session(), "h.txt"));
    windows.set.turns().setResolver(failing("mock drive failure"));
    documents.open(List.of(h));
    windows.settle("the failure");
    assertEquals(1, windows.views.get(0).infos.size());
    assertEquals(0, count(windows.set.session().capture(false).session(), "h.txt"));
    windows.set.turns().setResolver(new HungDrive());
    windows.open(windows.first(), h);
    assertEquals(1, count(windows.set.session().capture(false).session(), "h.txt"));
    documents.closeActive();
    assertEquals(0, count(windows.set.session().capture(false).session(), "h.txt"));
  }

  @Test
  void theWaitingNoticeRestsUntilTheLastFileAnswers() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    final FakeView view = windows.views.get(0);
    Path second = file("h2.txt", "h2\n");
    HungDrive other = new HungDrive("h");
    windows.first().documents().open(List.of(h));
    await(windows, 1, drive);
    windows.set.turns().setResolver(other);
    windows.first().documents().open(List.of(second));
    await(windows, 1, other);
    expire(windows);
    assertEquals(UiText.OPEN_WAITING_MORE.format("h.txt", 1), view.resting);
    view.showNotice("mock notice");
    assertEquals("mock notice", view.noticeQueue.showing());
    drive.back();
    awaitResting(windows, UiText.OPEN_WAITING.format("h2.txt"));
    other.back();
    awaitResting(windows, "");
  }

  private static void awaitResting(final Windows windows, final String text)
      throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.views.get(0).resting.equals(text);
          }
        },
        "the notice " + text);
  }

  // The same file again.

  /** The user's open lands first; the entry stays until its own open answers, in time or late. */
  @Test
  void aFileOpenedAgainTakesTheStateOfItsWaitingTab() throws Exception {
    aFileOpenedAgain(false);
  }

  @Test
  void aFileOpenedAgainTakesTheStateOfItsLateTab() throws Exception {
    aFileOpenedAgain(true);
  }

  /** The entry's own open fails after the user's landed: its state is not lost with it. */
  @Test
  void aFileOpenedAgainTakesTheStateOfATabWhoseOwnOpenFails() throws Exception {
    firstRun();
    Windows windows = start(true, new HungDrive());
    windows.close();
    open.remove(windows);
    final CountDownLatch back = new CountDownLatch(1);
    final Windows failing = new Windows(temp, true);
    open.add(failing);
    failing.set.turns().setPatience(OpenTurns.PATIENCE, OpenTurns.PATIENCE);
    failing
        .set
        .turns()
        .setResolver(
            new OpenTurns.Resolver() {
              @Override
              public Path resolve(Path path) throws IOException {
                if (path.equals(h)) {
                  try {
                    back.await();
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  throw new IOException("mock failure");
                }
                return path.toRealPath();
              }
            });
    SessionStore store = store();
    failing.first().startSession(store, store.load(), true);
    final DocumentController documents = failing.first().documents();
    awaitCount(failing, 1, false);
    failing.set.turns().setResolver(new HungDrive());
    documents.open(List.of(h));
    awaitCount(failing, 2, false);
    back.countDown();
    awaitRestore(failing);
    int at = documents.labels().indexOf(h.toString());
    Document opened = documents.openDocuments().get(at);
    assertEquals("mock comment", documents.bookmarksOf(opened).comment(1));
    assertEquals(List.of(), documents.unrestored().waiting());
  }

  private void aFileOpenedAgain(boolean late) throws Exception {
    firstRun();
    final Windows windows = start(true, drive);
    await(windows, 1, drive);
    if (late) {
      expire(windows);
      awaitRestore(windows);
    }
    windows.set.turns().setResolver(new HungDrive());
    final DocumentController documents = windows.first().documents();
    documents.open(List.of(h));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return h.equals(documents.activePath());
          }
        },
        "the user's open");
    Document opened = documents.activeDocument();
    Session captured = windows.set.session().capture(false).session();
    assertEquals(1, names(captured.windows().get(0)).indexOf("h.txt"));
    assertFalse(documents.unrestored().waiting().isEmpty());

    drive.back();
    awaitRestore(windows);
    awaitCount(windows, 3);
    await(windows, 0, drive);
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.unrestored().waiting().isEmpty();
          }
        },
        "the entry");
    assertEquals("mock comment", documents.bookmarksOf(opened).comment(1));
    assertEquals(3, documents.count());
  }

  @Test
  void aFileOpenedTwiceWhileItHangsMakesOneTabOverAllWindows() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    ApplicationController second = windows.second();
    windows.first().documents().open(List.of(h));
    windows.first().documents().open(List.of(h));
    second.documents().open(List.of(h));
    await(windows, 3, drive);
    drive.back();
    windows.settle("open");
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.set.turns().waiting() == 0 && drive.blocked() == 0;
          }
        },
        "the answers");
    windows.settle("open");
    int tabs = 0;
    for (ApplicationController window : windows.set.windows()) {
      for (String label : window.documents().labels()) {
        tabs += label.equals(h.toString()) ? 1 : 0;
      }
    }
    assertEquals(1, tabs);
  }

  @Test
  void aLateFileShowsNothingInTheOtherWindowThatHasIt() throws Exception {
    final Windows windows = start(true, drive);
    awaitRestore(windows);
    windows.open(windows.first(), a);
    ApplicationController second = windows.second();
    windows.first().documents().open(List.of(h));
    await(windows, 1, drive);
    expire(windows);
    windows.set.turns().setResolver(new HungDrive());
    windows.open(second, h);
    windows.open(second, u);
    int shown = second.documents().activeIndex();
    int raised = windows.view(second).raised;
    drive.back();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.set.turns().waiting() == 0;
          }
        },
        "the answer");
    windows.settle("open");
    assertEquals(1, windows.first().documents().count());
    assertEquals(shown, second.documents().activeIndex());
    assertEquals(raised, windows.view(second).raised);
  }

  // Opens, the last tab, closes and the quit.

  @Test
  void aLateSingleFileShowsUnlessAnotherTabWasChosen() throws Exception {
    for (boolean chooses : new boolean[] {false, true}) {
      HungDrive hung = new HungDrive("h");
      Windows windows = start(true, hung);
      awaitRestore(windows);
      windows.open(windows.first(), a);
      windows.first().documents().open(List.of(h));
      await(windows, 1, hung);
      expire(windows);
      if (chooses) {
        windows.first().documents().newDocument();
      }
      int shown = windows.first().documents().activeIndex();
      hung.back();
      awaitCount(windows, chooses ? 3 : 2);
      DocumentController documents = windows.first().documents();
      assertEquals(chooses, documents.activeIndex() == shown);
      assertEquals(!chooses, h.equals(documents.activePath()));
      windows.first().documents().closeAll(null);
      windows.close();
    }
  }

  /** Regression: the title stayed plain for the whole run. */
  @Test
  void aHungCommandLineFileEndsTheTitlesHold() throws Exception {
    Windows before = start(true, new HungDrive());
    awaitRestore(before);
    before.open(before.first(), a);
    before.close();
    final Windows windows = new Windows(temp, true);
    open.add(windows);
    windows.set.turns().setResolver(drive);
    SessionStore store = store();
    windows
        .first()
        .startSession(
            store,
            store.load(),
            true,
            StartupRequest.handoff(
                List.of(new FileRequest(h)), false, null, null, null, null, null, null));
    await(windows, 1, drive);
    WindowTitle title = windows.first().windowTitle();
    assertEquals(UiText.WINDOW_TITLE.text(), title.show(windows.first().documents()));
    expire(windows);
    assertEquals(
        UiText.WINDOW_TITLE_FILE.format("a.txt", a), title.show(windows.first().documents()));
  }

  /** The check for a heading and the open share one patience. */
  @Test
  void aLaunchWithAHungFileWaitsOnceAndKeepsItsTabOrder() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    windows.set.turns().setPatience(OpenTurns.PATIENCE, OpenTurns.PATIENCE.plusSeconds(1));
    final CountDownLatch back = new CountDownLatch(1);
    windows
        .set
        .answers()
        .setBeforeRead(
            new Runnable() {
              @Override
              public void run() {
                awaitUninterruptibly(back);
              }
            });
    windows
        .first()
        .open(
            StartupRequest.handoff(
                List.of(new FileRequest(temp.resolve("h.txt#part")), new FileRequest(a)),
                false,
                null,
                null,
                null,
                null,
                null,
                null),
            false);
    windows.ui.runPending();
    assertTrue(windows.ui.longTimerDelays().contains(5000));
    expire(windows);
    await(windows, 1, drive);
    assertTrue(windows.ui.longTimerDelays().contains(6000));
    assertFalse(windows.ui.longTimerDelays().contains(5000));
    back.countDown();
    drive.back();
    windows.settle("open");
  }

  @Test
  void theLastTabsCloseKeepsAWindowWithAFileStillToOpen() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    LastTabTest.closeWindowWithLastTab(windows.first().settings());
    windows.open(windows.first(), a);
    windows.first().documents().open(List.of(h));
    await(windows, 1, drive);
    windows.first().documents().closeActive();
    windows.ui.runPending();
    assertFalse(windows.set.isQuitting());
    drive.back();
    awaitCount(windows, 1);
    assertEquals(h, windows.first().documents().activePath());
  }

  @Test
  void aLateAnswerAfterTheWindowClosedReleasesItsReservation() throws Exception {
    Windows windows = start(true, drive);
    awaitRestore(windows);
    ApplicationController second = windows.second();
    second.documents().open(List.of(h));
    await(windows, 1, drive);
    second.closeWindow();
    windows.ui.runPending();
    assertEquals(1, windows.set.windows().size());
    drive.back();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return drive.blocked() == 0 && windows.set.turns().waiting() == 0;
          }
        },
        "the late answer");
    assertEquals(0, windows.budget.reserved());
  }

  @Test
  void aQuitEndsThoughTheRecoveryQueueBlocks() throws Exception {
    firstRun();
    Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    final CountDownLatch held = new CountDownLatch(1);
    windows
        .set
        .recovery()
        .submit(
            new Runnable() {
              @Override
              public void run() {
                awaitUninterruptibly(held);
              }
            });
    windows.set.quitSequence().setBounds(Duration.ofMillis(100), Duration.ofMillis(100));
    windows.set.quit();
    awaitQuit(windows);
    held.countDown();
    assertNotNull(saved());
  }

  @Test
  void aSnapshotThatIsNotWrittenInTimeAsksAboutTheUnsavedText() throws Exception {
    Windows windows = start(true, new HungDrive());
    awaitRestore(windows);
    write(windows.first(), "draft");
    // A task that ends after the hold would count as progress.
    windows.await(windows.set.recovery()::idle, "the queue");
    final CountDownLatch held = new CountDownLatch(1);
    windows
        .set
        .recovery()
        .submit(
            new Runnable() {
              @Override
              public void run() {
                awaitUninterruptibly(held);
              }
            });
    windows.first().requestQuit();
    windows.ui.runPending();
    assertNull(windows.views.get(0).unsaved);
    expire(windows);
    assertNotNull(windows.views.get(0).unsaved);
    windows.views.get(0).unsaved.accept(UnsavedChoice.CANCEL);
    assertFalse(windows.set.quitRunning());
    held.countDown();
  }

  /** Waits as a system call that hangs does: an interrupt does not end it. */
  private static void awaitUninterruptibly(CountDownLatch latch) {
    boolean interrupted = false;
    while (true) {
      try {
        latch.await();
        break;
      } catch (InterruptedException e) {
        interrupted = true;
      }
    }
    if (interrupted) {
      Thread.currentThread().interrupt();
    }
  }

  // A save that hangs.

  /** Opens a.txt with unsaved text whose encoder hangs. */
  private GatedCharset unsavedOnAHungDrive(Windows windows) throws Exception {
    windows.open(windows.first(), a);
    DocumentController documents = windows.first().documents();
    documents.activeEditor().type("mine ");
    GatedCharset gate = new GatedCharset();
    documents.saveWithEncoding(gate);
    gate.armEncoder();
    return gate;
  }

  @Test
  void aSaveThatHangsAtAQuitLeavesTheTextInARecoveryFile() throws Exception {
    Windows windows = start(false, new HungDrive());
    awaitRestore(windows);
    final GatedCharset gate = unsavedOnAHungDrive(windows);
    windows.first().requestQuit();
    windows.views.get(0).unsaved.accept(UnsavedChoice.SAVE);
    windows.await(gate::held, "the save");
    assertFalse(windows.set.isQuitting());
    expire(windows);
    awaitQuit(windows);
    gate.release();
    assertEquals(List.of("mine a\n"), recoveryTexts());
    assertEquals("a\n", Files.readString(a));
    assertEquals(List.of("a.txt"), names(saved().windows().get(0)));
  }

  @Test
  void aQuitWithoutASnapshotOrRecoveryFileForAHungSaveStops() throws Exception {
    Windows windows = start(false, new HungDrive());
    awaitRestore(windows);
    final GatedCharset gate = unsavedOnAHungDrive(windows);
    windows.first().requestQuit();
    windows.views.get(0).unsaved.accept(UnsavedChoice.SAVE);
    windows.await(gate::held, "the save");
    // A task that ends after the hold would count as progress.
    windows.await(windows.set.recovery()::idle, "the queue");
    final CountDownLatch held = new CountDownLatch(1);
    windows
        .set
        .recovery()
        .submit(
            new Runnable() {
              @Override
              public void run() {
                awaitUninterruptibly(held);
              }
            });
    expire(windows);
    expire(windows);
    assertFalse(windows.set.quitRunning());
    assertTrue(windows.views.get(0).notices.contains(UiText.RECOVERY_WRITE_FAILED.text()));
    assertTrue(windows.first().documents().activeDocument().isDirty());
    held.countDown();
    gate.release();
    windows.settle("the save");
  }

  @Test
  void aSaveAsToAnotherFileDoesNotWaitForAHungSave() throws Exception {
    Windows windows = start(false, new HungDrive());
    awaitRestore(windows);
    final GatedCharset gate = unsavedOnAHungDrive(windows);
    DocumentController documents = windows.first().documents();
    documents.save();
    windows.await(gate::held, "the save");
    documents.activeEditor().cancel();
    documents.saveAs();
    final Path other = temp.resolve("other.txt");
    windows.views.get(0).saveChooser.accept(other);
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !documents.activeDocument().isDirty();
          }
        },
        "the other file");
    assertEquals("mine a\n", Files.readString(other));
    gate.release();
    windows.settle("the first save");
    assertEquals(other.toRealPath(), documents.activePath());
    assertEquals("a\n", Files.readString(a));
    assertFalse(documents.activeDocument().isDirty());
  }

  @Test
  void quitAtTheUnfinishedCopiesPromptEndsAQuitWhoseCopyHangs() throws Exception {
    Windows windows = start(false, new HungDrive());
    awaitRestore(windows);
    final GatedCharset gate = unsavedOnAHungDrive(windows);
    DocumentController documents = windows.first().documents();
    documents.saveCopyAs();
    windows.views.get(0).saveChooser.accept(temp.resolve("copy.txt"));
    windows.await(gate::held, "the copy");
    windows.first().requestQuit();
    windows.views.get(0).unsaved.accept(UnsavedChoice.DISCARD);
    windows.ui.runPending();
    assertFalse(windows.set.isQuitting());
    expire(windows);
    windows.views.get(0).unfinishedQuit.run();
    awaitQuit(windows);
    gate.release();
  }
}
