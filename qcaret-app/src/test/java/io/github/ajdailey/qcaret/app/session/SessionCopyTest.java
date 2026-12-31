package io.github.ajdailey.qcaret.app.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import java.io.File;
import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Instant;
import java.util.Iterator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class SessionCopyTest {
  @TempDir Path temp;

  /** Writes a session file whose window has one tab, or none without a name, and returns it. */
  private String session(String name) throws IOException {
    String tab =
        name == null ? "" : "window.0.tab.0.tabWidth=4\nwindow.0.tab.0.path=/mock/" + name + "\n";
    String content = "version=1\nwindow.0.active=0\n" + tab;
    Files.writeString(temp.resolve(SessionStore.FILE), content);
    return content;
  }

  private SessionCopy.Result keep(Instant time, long pid) {
    Session saved = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp)).load();
    return SessionCopy.keep(temp, saved, time, pid);
  }

  @Test
  void aSecondErrorKeepsTheFirstOnesCopy() throws Exception {
    String one = session("one.txt");
    Path first = keep(Instant.parse("2026-12-19T14:25:01.123Z"), 42).copy();
    assertEquals(
        temp.toRealPath().resolve("logs").resolve("session-20261219T142501123Z-42.conf"), first);
    String two = session("two.txt");
    Path second = keep(Instant.parse("2026-12-19T14:26:01.123Z"), 43).copy();
    assertEquals(one, Files.readString(first));
    assertEquals(two, Files.readString(second));
    assertEquals(two, Files.readString(temp.resolve(SessionStore.FILE)));
  }

  @Test
  void aSessionWithoutTabsMakesNoCopy() throws Exception {
    assertEquals(SessionCopy.Result.NONE, keep(Instant.EPOCH, 7));
    session(null);
    assertEquals(SessionCopy.Result.NONE, keep(Instant.EPOCH, 7));
    assertFalse(Files.exists(temp.resolve("logs")));
    SessionCopy.deleteAll(temp);
  }

  @Test
  void aFolderThatCannotTakeTheCopyIsReportedAndHoldsNothingToDelete() throws Exception {
    session("one.txt");
    Path logs = Files.writeString(temp.resolve("logs"), "mock file in the folder's place");
    SessionCopy.Result result = keep(Instant.EPOCH, 7);
    assertTrue(result.failed());
    assertNull(result.copy());
    SessionCopy.deleteAll(temp);
    assertTrue(Files.exists(logs));
  }

  @Test
  void aSessionThatGrewPastTheLimitIsNotCopied() throws Exception {
    session("one.txt");
    Session saved = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp)).load();
    Files.write(temp.resolve(SessionStore.FILE), new byte[SessionStore.MAX_BYTES + 1]);
    assertTrue(SessionCopy.keep(temp, saved, Instant.EPOCH, 7).failed());
    assertFalse(Files.exists(temp.resolve("logs")));
  }

  @Test
  void theNewestCopiesStayAndDeleteAllLeavesOtherFiles() throws Exception {
    session("one.txt");
    Path crash =
        Files.writeString(
            Files.createDirectory(temp.resolve("logs")).resolve("crash-19700101T000000000Z-7.log"),
            "mock");
    Path first = keep(Instant.ofEpochSecond(100), 7).copy();
    Path last = first;
    for (int i = 1; i <= SessionCopy.KEEP; i++) {
      last = keep(Instant.ofEpochSecond(100 + i), 7).copy();
    }
    assertFalse(Files.exists(first));
    assertTrue(Files.exists(last));
    SessionCopy.deleteAll(temp);
    assertFalse(Files.exists(last));
    assertTrue(Files.exists(crash));
    assertTrue(Files.exists(temp.resolve(SessionStore.FILE)));
  }

  /** Regression: with the clock set back, the copy just made sorted first and was deleted. */
  @Test
  void theCopyJustMadeStaysBesideTenLaterOnes() throws Exception {
    session("one.txt");
    for (int i = 0; i < SessionCopy.KEEP; i++) {
      keep(Instant.ofEpochSecond(100 + i), 7);
    }
    Path made = keep(Instant.EPOCH, 7).copy();
    assertTrue(Files.exists(made));
    try (DirectoryStream<Path> files = Files.newDirectoryStream(made.getParent())) {
      assertEquals(SessionCopy.KEEP - 1, SessionCopy.copies(files, made).size());
    }
  }

  /** Another account can put the link into a settings folder it can write. */
  @Test
  void aLinkedLogsFolderTakesTheCopyAndLosesNone() throws Exception {
    assumeTrue(File.separatorChar == '/', "symbolic links need privileges on Windows");
    session("one.txt");
    Path target = Files.createDirectory(temp.resolve("target"));
    Files.setPosixFilePermissions(target, PosixFilePermissions.fromString("rwx------"));
    Files.createSymbolicLink(temp.resolve("logs"), target);
    Path first = keep(Instant.ofEpochSecond(100), 7).copy();
    for (int i = 1; i <= SessionCopy.KEEP; i++) {
      assertTrue(Files.exists(keep(Instant.ofEpochSecond(100 + i), 7).copy()));
    }
    assertTrue(Files.exists(first));
  }

  @Test
  void aFolderReadThatFailsMidwayThrowsItsCause() {
    final IOException cause = new IOException("mock read failure");
    final Iterable<Path> entries =
        new Iterable<Path>() {
          @Override
          public Iterator<Path> iterator() {
            throw new DirectoryIteratorException(cause);
          }
        };
    IOException thrown =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                SessionCopy.copies(entries, null);
              }
            });
    assertSame(cause, thrown);
  }
}
