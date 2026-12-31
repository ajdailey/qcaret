package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.config.ErrorExitMarker;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionCopy;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ErrorExitStartTest {
  @TempDir Path temp;

  private ErrorExitMarker marker() {
    return new ErrorExitMarker(new SettingsLocation(SettingsMode.EXPLICIT, temp));
  }

  private ErrorExitStart begin(boolean restore) {
    return begin(restore, true);
  }

  private ErrorExitStart begin(boolean restore, boolean opensWindows) {
    Session saved = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp)).load();
    return ErrorExitStart.begin(marker(), restore, opensWindows, temp, saved, 42);
  }

  @Test
  void withoutTheMarkerNothingChanges() {
    assertEquals(new ErrorExitStart(false, false, null, SessionCopy.Result.NONE), begin(true));
    assertEquals(new ErrorExitStart(false, false, null, SessionCopy.Result.NONE), begin(false));
    assertEquals(ErrorExitMarker.State.ABSENT, marker().read());
  }

  @Test
  void aRestoringStartSkipsShowsTheNoticeAndDeletesTheMarker() {
    marker().write();
    assertEquals(new ErrorExitStart(true, true, null, SessionCopy.Result.NONE), begin(true));
    assertEquals(ErrorExitMarker.State.ABSENT, marker().read());
    assertEquals(new ErrorExitStart(false, false, null, SessionCopy.Result.NONE), begin(true));
  }

  @Test
  void aStartWithoutTheSessionShowsTheNoticeOnceAndARestoringStartStillSkips() {
    marker().write();
    assertEquals(new ErrorExitStart(false, true, null, SessionCopy.Result.NONE), begin(false));
    assertEquals(ErrorExitMarker.State.SHOWN, marker().read());
    assertEquals(new ErrorExitStart(false, false, null, SessionCopy.Result.NONE), begin(false));
    assertEquals(new ErrorExitStart(true, false, null, SessionCopy.Result.NONE), begin(true));
    assertEquals(ErrorExitMarker.State.ABSENT, marker().read());
  }

  @Test
  void aPendingNoticeNamesTheRecordedCrashFile() {
    String name = CrashLog.fileName(Instant.EPOCH, 7);
    marker().write(name);
    assertEquals(
        new ErrorExitStart(
            false, true, temp.resolve(FileLog.FOLDER).resolve(name), SessionCopy.Result.NONE),
        begin(false));
  }

  @Test
  void aMarkerNamingAnotherFileNamesNone() {
    marker().write("../qcaret.conf");
    assertEquals(new ErrorExitStart(false, true, null, SessionCopy.Result.NONE), begin(false));
  }

  @Test
  void aSkippingStartMovesTheSnapshotsToRecovery() throws Exception {
    Path snapshot = Files.createDirectory(temp.resolve(RecoveryStore.SNAPSHOT));
    Files.writeString(snapshot.resolve("b1.qcr"), "mock");
    marker().write();
    begin(false);
    assertTrue(Files.exists(snapshot.resolve("b1.qcr")));
    begin(true);
    assertFalse(Files.exists(snapshot.resolve("b1.qcr")));
    assertTrue(
        Files.exists(
            temp.resolve(RecoveryStore.DIRECTORY).resolve("snapshot-42").resolve("b1.qcr")));
  }

  @Test
  void aSessionThatCannotBeCopiedStaysWithItsSnapshotsForTheNextStart() throws Exception {
    Files.writeString(
        temp.resolve(SessionStore.FILE),
        "window.0.active=0\nwindow.0.tab.0.tabWidth=4\nwindow.0.tab.0.path=/mock/a.txt\n");
    Files.writeString(temp.resolve(FileLog.FOLDER), "mock file in the folder's place");
    Path snapshot = Files.createDirectory(temp.resolve(RecoveryStore.SNAPSHOT));
    Files.writeString(snapshot.resolve("b1.qcr"), "mock");
    marker().write();
    ErrorExitStart start = begin(true);
    assertTrue(start.skipped());
    assertTrue(start.session().failed());
    assertTrue(Files.exists(snapshot.resolve("b1.qcr")));
    assertEquals(ErrorExitMarker.State.ABSENT, marker().read());

    // With session.restore off the next start would replace the session too.
    marker().write();
    assertFalse(begin(true, false).session().failed());
    assertFalse(Files.exists(snapshot.resolve("b1.qcr")));
  }
}
