package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.recovery.RecoveryTexts;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.view.UnsavedChoice;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Snapshots no restored tab opened: past the session's tab limit, damaged, or too large. A quit
 * keeps them and the next start offers them until the user restores or discards them.
 */
class SnapshotKeepTest {
  @TempDir Path temp;

  private Path settings;
  private final List<Windows> open = new ArrayList<Windows>();

  @BeforeEach
  void create() throws IOException {
    settings = Files.createDirectories(temp.resolve("settings"));
  }

  @AfterEach
  void close() throws InterruptedException {
    for (Windows windows : open) {
      if (!windows.views.get(0).disposed) {
        windows.close();
      }
    }
  }

  private Windows start() throws InterruptedException {
    final Windows windows = new Windows(temp, true);
    open.add(windows);
    Settings running = windows.first().settings();
    running.set(
        running.current().withOptions(RecoveryControllerTest.options(running.current(), 30, true)));
    SessionStore store = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
    windows.first().startSession(store, store.load(), true);
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !windows.set.session().restoring() && windows.set.recovery().idle();
          }
        },
        "the restore");
    windows.settle("restore");
    return windows;
  }

  private static void quit(final Windows windows) throws InterruptedException {
    windows.set.requestQuit();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.views.get(0).disposed;
          }
        },
        "the quit");
    windows.workers.close();
    assertTrue(windows.failures.isEmpty(), windows.failures.toString());
  }

  private static void write(Windows windows, String text) {
    windows.first().documents().newDocument();
    windows.first().documents().activeEditor().type(text);
  }

  /** Returns the snapshot files and the recovery files of every instance. */
  private List<Path> files() throws IOException {
    List<Path> files = list(settings.resolve(RecoveryStore.SNAPSHOT));
    for (Path instance : list(settings.resolve(RecoveryStore.DIRECTORY))) {
      files.addAll(list(instance));
    }
    return files;
  }

  private static List<Path> list(Path directory) throws IOException {
    List<Path> list = new ArrayList<Path>();
    if (Files.isDirectory(directory)) {
      try (DirectoryStream<Path> entries = Files.newDirectoryStream(directory)) {
        for (Path entry : entries) {
          list.add(entry);
        }
      }
    }
    return list;
  }

  /** Counts the files holding a text. */
  private int kept(String text) throws IOException {
    int count = 0;
    for (Path file : files()) {
      if (file.toString().endsWith(RecoveryFile.SUFFIX)
          && RecoveryTexts.of(RecoveryFile.load(file, LoadReservation.UNMETERED)).equals(text)) {
        count++;
      }
    }
    return count;
  }

  private static boolean opened(Windows windows, String text) {
    for (Document document : windows.first().documents().openDocuments()) {
      if (document.text().toString().equals(text)) {
        return true;
      }
    }
    return false;
  }

  @Test
  void anUnsavedTabPastTheTabLimitIsOfferedAtTheNextStart() throws Exception {
    Windows first = start();
    for (int i = 0; i < SessionStore.MAX_TABS; i++) {
      write(first, "draft " + i);
    }
    write(first, "past the limit");
    quit(first);
    assertEquals(1, kept("past the limit"));

    Windows second = start();
    quit(second);
    assertEquals(1, kept("past the limit"), "the second quit deleted it");

    Windows third = start();
    assertNotNull(third.views.get(0).recovery);
    third.views.get(0).recovery.restore(new int[] {0});
    third.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return opened(third, "past the limit");
          }
        },
        "the buffer");
  }

  @Test
  void aBufferTooLargeForTheMemoryIsOfferedAtTheNextStart() throws Exception {
    Windows first = start();
    write(first, "mock draft");
    quit(first);

    Windows second = new Windows(temp, true);
    open.add(second);
    long all = second.budget.available();
    assertTrue(second.budget.reserve(all));
    Settings running = second.first().settings();
    running.set(
        running.current().withOptions(RecoveryControllerTest.options(running.current(), 30, true)));
    SessionStore store = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
    second.first().startSession(store, store.load(), true);
    second.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !second.set.session().restoring() && second.set.recovery().idle();
          }
        },
        "the restore");
    second.budget.release(all);
    quit(second);
    assertEquals(1, kept("mock draft"), "the quit deleted it");

    Windows third = start();
    assertNotNull(third.views.get(0).recovery);
    third.views.get(0).recovery.discard(new int[] {0});
    quit(third);
    assertEquals(0, kept("mock draft"));
    assertNull(start().views.get(0).recovery);
  }

  private Path snapshot() throws IOException {
    return list(settings.resolve(RecoveryStore.SNAPSHOT)).get(0);
  }

  @Test
  void aDamagedBufferIsListedUntilTheUserDiscardsIt() throws Exception {
    Windows first = start();
    write(first, "mock draft");
    quit(first);
    Path file = snapshot();
    byte[] bytes = Files.readAllBytes(file);
    bytes[bytes.length - 1] ^= 1;
    Files.write(file, bytes);

    for (int i = 0; i < 2; i++) {
      Windows next = start();
      assertNotNull(next.views.get(0).recovery);
      assertEquals(1, next.views.get(0).recovery.rows().size());
      next.views.get(0).recovery.later();
      quit(next);
    }
    Windows last = start();
    last.views.get(0).recovery.discard(new int[] {0});
    quit(last);
    assertNull(start().views.get(0).recovery);
  }

  @Test
  void theBuffersOfAMalformedSessionAreOffered() throws Exception {
    Windows first = start();
    write(first, "mock draft");
    quit(first);
    Files.writeString(settings.resolve(SessionStore.FILE), "version=99\n");
    Windows next = start();
    assertNotNull(next.views.get(0).recovery);
    quit(next);
    assertEquals(1, kept("mock draft"));
  }

  /** keepDays counts from the first offer: a start after a long pause deletes nothing unseen. */
  @Test
  void anOldBufferIsOfferedBeforeItCanExpire() throws Exception {
    Windows first = start();
    write(first, "mock draft");
    quit(first);
    Files.setLastModifiedTime(snapshot(), FileTime.fromMillis(0));
    assertEquals(1, RecoveryStore.moveSnapshotsToRecovery(settings, "snapshot-mock", Set.of()));
    Files.delete(settings.resolve(SessionStore.FILE));
    Windows next = start();
    assertNotNull(next.views.get(0).recovery);
    assertEquals(1, next.views.get(0).recovery.rows().size());
  }

  /** A snapshot of a quit that did not go through holds text the user can discard afterwards. */
  @Test
  void aQuitThatStopsLeavesNoSnapshotToOffer() throws Exception {
    final Windows windows = start();
    write(windows, "mock draft");
    final int[] ended = new int[1];
    windows
        .set
        .recovery()
        .writeSnapshot(
            windows.set.dirtyBuffers(),
            new Consumer<Boolean>() {
              @Override
              public void accept(Boolean ok) {
                ended[0]++;
              }
            });
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return ended[0] == 1;
          }
        },
        "the snapshot");
    assertEquals(1, kept("mock draft"));
    windows.set.closeAndQuit();
    windows.views.get(0).unsaved.accept(UnsavedChoice.DISCARD);
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.views.get(0).disposed;
          }
        },
        "the quit");
    assertEquals(0, kept("mock draft"));
    assertNull(start().views.get(0).recovery);
  }

  /** Leaves a recovery file as a crash does, a long time ago. */
  private Path crashedLongAgo() throws Exception {
    Windows first = start();
    write(first, "mock draft");
    first.close();
    Path file = null;
    for (Path entry : files()) {
      if (entry.toString().endsWith(RecoveryFile.SUFFIX)) {
        file = entry;
      }
    }
    Files.setLastModifiedTime(file, FileTime.fromMillis(0));
    return file;
  }

  @Test
  void aRecoveryFileNoStartOfferedIsNotDeletedByItsAge() throws Exception {
    crashedLongAgo();
    Windows next = start();
    assertNotNull(next.views.get(0).recovery);
    assertEquals(1, kept("mock draft"));
  }

  /** The claim precedes the dialog: a start that ends between them has offered nothing. */
  @Test
  void aStartThatEndsBeforeTheDialogHasNotOfferedTheFile() throws Exception {
    Path file = crashedLongAgo();
    RecoveryStore ended = new RecoveryStore(settings, "ended");
    ended.open();
    for (RecoveryStore.Claim claim : ended.claimDead(Long.MAX_VALUE)) {
      claim.close();
    }
    ended.close(false);
    assertTrue(Files.exists(file));
    assertEquals(1, list(file.getParent()).size() - 1, "the file and the lock");
    Windows next = start();
    assertNotNull(next.views.get(0).recovery);
    next.await(next.set.recovery()::idle, "the offer's record");
    next.views.get(0).recovery.later();
    quit(next);
    assertTrue(Files.exists(file));
    assertEquals(3, list(file.getParent()).size(), "the file, the lock and the offer");
  }
}
