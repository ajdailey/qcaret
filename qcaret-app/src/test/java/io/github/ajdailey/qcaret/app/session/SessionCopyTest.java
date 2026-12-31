package io.github.ajdailey.qcaret.app.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SessionCopyTest {
  @TempDir Path temp;

  @Test
  void aSecondErrorKeepsTheFirstOnesCopy() throws Exception {
    Path session = temp.resolve(SessionStore.FILE);
    Files.writeString(session, "mock=one");
    Path first = SessionCopy.keep(temp, Instant.parse("2026-12-19T14:25:01.123Z"), 42);
    assertEquals(temp.resolve("logs").resolve("session-20261219T142501123Z-42.conf"), first);
    Files.writeString(session, "mock=two");
    Path second = SessionCopy.keep(temp, Instant.parse("2026-12-19T14:26:01.123Z"), 43);
    assertEquals("mock=one", Files.readString(first));
    assertEquals("mock=two", Files.readString(second));
    assertEquals("mock=two", Files.readString(session));
  }

  @Test
  void noSessionMakesNoCopy() throws Exception {
    assertNull(SessionCopy.keep(temp, Instant.EPOCH, 7));
    assertFalse(Files.exists(temp.resolve("logs")));
    SessionCopy.deleteAll(temp);
  }

  @Test
  void theNewestCopiesStayAndDeleteAllLeavesOtherFiles() throws Exception {
    Files.writeString(temp.resolve(SessionStore.FILE), "mock=one");
    Path crash =
        Files.writeString(
            Files.createDirectory(temp.resolve("logs")).resolve("crash-19700101T000000000Z-7.log"),
            "mock");
    Path first = SessionCopy.keep(temp, Instant.EPOCH, 7);
    Path last = first;
    for (int i = 1; i <= SessionCopy.KEEP; i++) {
      last = SessionCopy.keep(temp, Instant.ofEpochSecond(i), 7);
    }
    assertFalse(Files.exists(first));
    assertTrue(Files.exists(last));
    SessionCopy.deleteAll(temp);
    assertFalse(Files.exists(last));
    assertTrue(Files.exists(crash));
    assertTrue(Files.exists(temp.resolve(SessionStore.FILE)));
  }
}
