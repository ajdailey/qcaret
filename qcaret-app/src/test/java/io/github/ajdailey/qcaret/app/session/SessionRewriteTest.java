package io.github.ajdailey.qcaret.app.session;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Clear History on a session file that does not parse. */
class SessionRewriteTest {
  @TempDir Path temp;
  private Path file;
  private Path invalid;

  @BeforeEach
  void paths() {
    file = temp.resolve(SessionStore.FILE);
    invalid = temp.resolve(SessionStore.FILE + ".invalid");
  }

  private SessionRewrite.Result clear() {
    return SessionRewrite.withoutSearches(
        new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp)), false);
  }

  private void assertCleared(String kept, String malformed) throws IOException {
    Files.writeString(file, malformed, StandardCharsets.ISO_8859_1);
    Files.writeString(invalid, malformed, StandardCharsets.ISO_8859_1);
    assertEquals(SessionRewrite.Result.REMOVED, clear());
    assertEquals(kept, Files.readString(file, StandardCharsets.ISO_8859_1));
    assertEquals(kept, Files.readString(invalid, StandardCharsets.ISO_8859_1));
  }

  @Test
  void aMalformedFileAndItsCopyLoseOnlyTheirSearches() throws Exception {
    String tab = "version=1\r\nwindow.0.tab.0.path=/mock/\u00e9.search.txt\\uZZZZ\r\n";
    String rest = "window.10.active=0\nrecent.0=/mock/a.txt\nfile.0.path=/mock/a.txt\n";
    assertCleared(
        tab + rest, tab + "window.0.search.0.text=needle\nwindow.10.search.1.mask=*.x\n" + rest);
  }

  @Test
  void aSearchBrokenAcrossLinesOrJoinedToAnEntryGoes() throws Exception {
    assertCleared(
        "version=2\nrecent.0=/mock/a.txt\n",
        "version=2\nwindow.0.active=0\\\nwindow.0.search.0.text=nee\\\n  dle\nneedle\n"
            + "window.0.results=truewindow.0.search.0.text=needle\nrecent.0=/mock/a.txt\n");
  }

  @Test
  void aCopyIsClearedBesideAValidSession() throws Exception {
    Files.writeString(file, "version=1\nrecent.0=/mock/a.txt\n");
    Files.writeString(invalid, "version=2\nwindow.0.search.0.text=needle\n");
    assertEquals(SessionRewrite.Result.REMOVED, clear());
    assertEquals("version=2\n", Files.readString(invalid));
    assertEquals("version=1\nrecent.0=/mock/a.txt\n", Files.readString(file));
  }

  @Test
  void aFileThatCannotBeClearedIsReportedAndKept() throws Exception {
    byte[] utf16 = "\ufeffwindow.0.search.0.text=needle\n".getBytes(StandardCharsets.UTF_16LE);
    Files.write(invalid, utf16);
    assertEquals(SessionRewrite.Result.FAILED, clear());
    assertEquals(utf16.length, Files.size(invalid));

    Files.write(invalid, new byte[SessionStore.MAX_BYTES + 1]);
    assertEquals(SessionRewrite.Result.FAILED, clear());
    assertEquals(SessionStore.MAX_BYTES + 1, Files.size(invalid));
    assertFalse(Files.exists(file));
  }
}
