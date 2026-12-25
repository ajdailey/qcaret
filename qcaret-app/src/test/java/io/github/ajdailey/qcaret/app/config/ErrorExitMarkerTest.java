package io.github.ajdailey.qcaret.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.LinkFixtures;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ErrorExitMarkerTest {
  @TempDir Path temp;

  @Test
  void writeCreatesAPerUserDirectoryThenMarkShownAndClear() {
    Path dir = temp.resolve("per-user");
    ErrorExitMarker marker = new ErrorExitMarker(new SettingsLocation(SettingsMode.PER_USER, dir));
    assertEquals(ErrorExitMarker.State.ABSENT, marker.read());
    assertTrue(marker.write());
    assertTrue(Files.isRegularFile(dir.resolve(ErrorExitMarker.FILE)));
    assertEquals(ErrorExitMarker.State.PENDING, marker.read());
    assertTrue(marker.markShown());
    assertEquals(ErrorExitMarker.State.SHOWN, marker.read());
    assertTrue(marker.write());
    assertEquals(ErrorExitMarker.State.PENDING, marker.read());
    marker.clear();
    assertEquals(ErrorExitMarker.State.ABSENT, marker.read());
    marker.clear();
  }

  @Test
  void aPendingMarkerHoldsTheCrashFileUntilShown() {
    ErrorExitMarker marker = new ErrorExitMarker(new SettingsLocation(SettingsMode.EXPLICIT, temp));
    assertNull(marker.crashFile());
    assertTrue(marker.write("crash-mock.log"));
    assertEquals(ErrorExitMarker.State.PENDING, marker.read());
    assertEquals("crash-mock.log", marker.crashFile());
    assertTrue(marker.markShown());
    assertNull(marker.crashFile());
    assertTrue(marker.write());
    assertNull(marker.crashFile());
  }

  @Test
  void otherContentReadsAsPending() throws Exception {
    Files.writeString(
        temp.resolve(ErrorExitMarker.FILE), "noticeShownLater\n", StandardCharsets.US_ASCII);
    ErrorExitMarker marker = new ErrorExitMarker(new SettingsLocation(SettingsMode.EXPLICIT, temp));
    assertEquals(ErrorExitMarker.State.PENDING, marker.read());
  }

  @Test
  void aFailedWriteReturnsFalse() throws Exception {
    Path notDirectory = Files.createFile(temp.resolve("file"));
    ErrorExitMarker marker =
        new ErrorExitMarker(new SettingsLocation(SettingsMode.EXPLICIT, notDirectory));
    assertFalse(marker.write());
    assertEquals(ErrorExitMarker.State.ABSENT, marker.read());
  }

  /** A marker linked into a folder other accounts can write is not written through. */
  @Test
  void aWriteDoesNotGoThroughALinkIntoAFolderOthersCanWrite() throws Exception {
    Path target = LinkFixtures.sharedFolder(temp.resolve("shared")).resolve("victim.txt");
    Files.writeString(target, "mock-private\n", StandardCharsets.US_ASCII);
    LinkFixtures.link(temp.resolve(ErrorExitMarker.FILE), target);
    ErrorExitMarker marker = new ErrorExitMarker(new SettingsLocation(SettingsMode.EXPLICIT, temp));
    assertFalse(marker.write());
    assertEquals("mock-private\n", Files.readString(target, StandardCharsets.US_ASCII));
  }
}
