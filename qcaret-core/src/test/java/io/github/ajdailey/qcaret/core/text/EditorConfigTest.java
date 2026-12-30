package io.github.ajdailey.qcaret.core.text;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class EditorConfigTest {
  @TempDir Path dir;

  private static void write(Path file, String text) throws IOException {
    Files.createDirectories(file.getParent());
    Files.writeString(file, text, StandardCharsets.UTF_8);
  }

  private Path project() throws IOException {
    write(dir.resolve(".editorconfig"), "root = true\n[*]\nindent_style = tab\ntab_width = 8\n");
    return dir;
  }

  @Test
  void nearerFilesAndLaterSectionsWinAndUnsetRemoves() throws IOException {
    Path sub = project().resolve("a").resolve("b");
    write(
        dir.resolve("a").resolve(".editorconfig"),
        "[*.c]\nindent_style = space\nindent_size = 4\n[b/*.c]\nindent_size = 2\n");
    write(sub.resolve(".editorconfig"), "[*]\ntab_width = unset\ncharset = UTF-8\n");
    EditorConfig.Result r = EditorConfig.resolve(sub.resolve("x.c"));
    assertEquals(
        Map.of("indent_style", "space", "indent_size", "2", "tab_width", "2", "charset", "utf-8"),
        r.properties());
    assertEquals(
        List.of(
            sub.resolve(".editorconfig"),
            dir.resolve("a").resolve(".editorconfig"),
            dir.resolve(".editorconfig")),
        r.files());
    assertEquals(List.of(), r.problems());
  }

  @Test
  void theWalkStopsAtRootTrue() throws IOException {
    write(dir.resolve(".editorconfig"), "[*]\nend_of_line = crlf\n");
    write(dir.resolve("p").resolve(".editorconfig"), "root=TRUE\n[*]\nindent_size = 3\n");
    EditorConfig.Result r = EditorConfig.resolve(dir.resolve("p").resolve("x.txt"));
    assertEquals(Map.of("indent_size", "3", "tab_width", "3"), r.properties());
  }

  @Test
  void aMalformedOversizedOrNonUtf8FileContributesNothingNotEvenRoot() throws IOException {
    Path p = project().resolve("p");
    write(p.resolve(".editorconfig"), "root = true\n[*]\nthis line is not a property\n");
    EditorConfig.Result r = EditorConfig.resolve(p.resolve("x.txt"));
    assertEquals(
        Map.of("indent_style", "tab", "indent_size", "8", "tab_width", "8"), r.properties());
    assertEquals(1, r.problems().size());
    assertTrue(r.problems().get(0).contains("Line 3"), r.problems().get(0));

    Files.write(p.resolve(".editorconfig"), new byte[EditorConfig.MAX_BYTES + 1]);
    r = EditorConfig.resolve(p.resolve("x.txt"));
    assertEquals("8", r.properties().get("tab_width"));
    assertEquals(1, r.problems().size());

    Files.writeString(p.resolve(".editorconfig"), "\n".repeat(EditorConfig.MAX_LINES));
    assertEquals(1, EditorConfig.resolve(p.resolve("x.txt")).problems().size());

    Files.write(
        p.resolve(".editorconfig"), new byte[] {'[', '*', ']', '\n', 'a', '=', (byte) 0xff});
    assertEquals(1, EditorConfig.resolve(p.resolve("x.txt")).problems().size());
  }

  @Test
  void anUnreadableFileContributesNothing() throws IOException {
    Path p = project().resolve("p");
    Path config = p.resolve(".editorconfig");
    write(config, "[*]\nindent_size = 3\n");
    try {
      Files.setPosixFilePermissions(config, PosixFilePermissions.fromString("---------"));
    } catch (UnsupportedOperationException e) {
      assumeTrue(false, "no POSIX permissions");
    }
    try {
      assumeTrue(!Files.isReadable(config), "running as a user who reads every file");
      EditorConfig.Result r = EditorConfig.resolve(p.resolve("x.txt"));
      assertEquals("8", r.properties().get("tab_width"));
      assertEquals(1, r.problems().size());
    } finally {
      Files.setPosixFilePermissions(config, PosixFilePermissions.fromString("rw-------"));
    }
  }

  @Test
  void aDirectoryNamedEditorConfigIsSkippedAndALinkIsFollowed() throws IOException {
    Path p = project().resolve("p");
    Files.createDirectories(p.resolve(".editorconfig"));
    EditorConfig.Result r = EditorConfig.resolve(p.resolve("x.txt"));
    assertEquals("8", r.properties().get("tab_width"));
    assertEquals(List.of(), r.problems());

    Path q = dir.resolve("q");
    Path target = dir.resolve("shared.conf");
    write(target, "[*]\nindent_size = 5\n");
    Files.createDirectories(q);
    try {
      Files.createSymbolicLink(q.resolve(".editorconfig"), target);
    } catch (UnsupportedOperationException | FileSystemException e) {
      assumeTrue(false, "no symbolic links");
    }
    assertEquals("5", EditorConfig.resolve(q.resolve("x.txt")).properties().get("indent_size"));
  }

  /**
   * A link is judged before it is followed, so opening a file mounts nothing under {@code /net}.
   */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void aLinkToAnotherComputerIsNotFollowed() throws IOException {
    Path p = project().resolve("p");
    Files.createDirectories(p);
    Path config = p.resolve(".editorconfig");
    Files.createSymbolicLink(config, Path.of("/net/mockhost/mock.editorconfig"));
    EditorConfig.Result r = EditorConfig.resolve(p.resolve("x.txt"));
    assertEquals("8", r.properties().get("tab_width"));
    assertEquals(List.of(config + ": Links to another computer"), r.problems());
  }

  /** {@code /net/.editorconfig} would ask the automounter for a host of that name. */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void theFolderOfHostsIsSkippedForAFileUnderOne() {
    DeviceNames posix = OsTraits.of("Linux").deviceNames();
    String file = "/net/mockhost/docs/x.txt";
    assertTrue(skipped(file, "/net/.editorconfig", posix));
    assertFalse(skipped(file, "/net/mockhost/.editorconfig", posix));
    assertFalse(skipped(file, "/.editorconfig", posix));
    assertFalse(skipped("/home/u/x.txt", "/home/.editorconfig", posix));
  }

  private static boolean skipped(String file, String candidate, DeviceNames names) {
    return EditorConfig.onAnotherComputer(Path.of(file), Path.of(candidate), names);
  }

  /** A section that backtracks for seconds against a long name without its final {@code b}. */
  private static final String BACKTRACKS = "*a*a*a*a*a*a*a*a*a*ab";

  @Test
  void aBacktrackingSectionEndsAtTheReadLimitWithoutMatching() {
    EditorConfigGlob glob = EditorConfigGlob.compile(BACKTRACKS);
    String path = "/" + "a".repeat(40) + ".txt";
    long limit = BoundedChars.lineLimit(path);
    BoundedChars chars = new BoundedChars();
    assertEquals(EditorConfigGlob.Match.LIMIT, glob.match(chars.reset(path, limit)));
    assertTrue(chars.used() <= limit, Long.toString(chars.used()));
    assertFalse(glob.matches(path));
    assertTrue(glob.matches("/x/" + "a".repeat(10) + "b"));
  }

  @Test
  void backtrackingSectionsAreSkippedAndSpendOneBudget() throws IOException {
    write(
        dir.resolve(".editorconfig"),
        "root = true\n[*.txt]\nindent_size = 3\n"
            + ("[" + BACKTRACKS + "]\nindent_size = 9\n").repeat(200)
            + "[*]\ncharset = utf-8\n");
    EditorConfig.Result r = EditorConfig.resolve(dir.resolve("a".repeat(40) + ".txt"));
    assertEquals(Map.of("indent_size", "3", "tab_width", "3"), r.properties());
    assertEquals(1, r.problems().size());
    assertTrue(
        r.problems().get(0).contains("skipped 201 section(s) over the match limit"),
        r.problems().get(0));
  }

  @Test
  void anInvalidSectionIsSkippedAndTheOthersApply() throws IOException {
    write(
        dir.resolve(".editorconfig"),
        "root = true\n[[z-a]]\nindent_size = 9\n[x[9-0]]\nindent_size = 8\n"
            + "[x{1..99999999999999999999}]\nindent_size = 7\n[*]\nindent_size = 3\n");
    EditorConfig.Result r = EditorConfig.resolve(dir.resolve("x.txt"));
    assertEquals(Map.of("indent_size", "3", "tab_width", "3"), r.properties());
    assertEquals(
        List.of(
            dir.resolve(".editorconfig")
                + ": skipped 3 section(s) not a valid pattern, first [[z-a]]"),
        r.problems());
  }

  @Test
  void aBraceGlobInsideBracesCompiles() {
    String[] sections = {"{a}}", "{{a}}", "{{a}b,c}", "{a,b}}{{c}"};
    for (String section : sections) {
      assertTrue(EditorConfigGlob.compile(section).valid(), section);
    }
  }

  @Test
  void aSectionAnchoredByASlashMatchesBelowItsOwnDirectoryOnly() throws IOException {
    write(dir.resolve(".editorconfig"), "root = true\n[/src/*.java]\nindent_size = 2\n");
    assertEquals(
        "2",
        EditorConfig.resolve(dir.resolve("src").resolve("A.java")).properties().get("indent_size"));
    assertEquals(
        Map.of(),
        EditorConfig.resolve(dir.resolve("x").resolve("src").resolve("A.java")).properties());
  }
}
