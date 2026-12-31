package io.github.ajdailey.qcaret.app.cli;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** {@link HeadingFiles}: {@code file.md#heading} on the command line. */
class HeadingFilesTest {
  @TempDir Path temp;

  private FileRequest parse(String... args) throws CommandLineException {
    FileRequest file = new CommandLineParser(temp).parse(args).request().files().get(0);
    assertTrue(HeadingFiles.mayName(file));
    return HeadingFiles.resolve(file);
  }

  @Test
  void theHeadingIsSplitOffAndKeepsTheOptions() throws Exception {
    Files.writeString(temp.resolve("guide.md"), "# Mock\n", StandardCharsets.UTF_8);
    assertEquals(
        new FileRequest(temp.resolve("guide.md"), 0, 0, true, "UTF-8", "markdown-preview"),
        parse("-r", "-e", "UTF-8", "guide.md#markdown%2Dpreview"));
  }

  @Test
  void anExistingFileNamedWithTheHashWins() throws Exception {
    Files.writeString(temp.resolve("n.md"), "# Mock\n", StandardCharsets.UTF_8);
    Files.writeString(temp.resolve("n.md#1"), "x", StandardCharsets.UTF_8);
    assertEquals(new FileRequest(temp.resolve("n.md#1")), parse("n.md#1"));
  }

  @Test
  void aMissingFileKeepsItsWholeName() throws Exception {
    assertEquals(new FileRequest(temp.resolve("new.md#part")), parse("new.md#part"));
  }

  @Test
  void aNameWithoutAHeadingIsNotChecked() {
    assertFalse(HeadingFiles.mayName(new FileRequest(temp.resolve("n.md"))));
    assertFalse(
        HeadingFiles.mayName(new FileRequest(temp.resolve("n.md#1"), 0, 0, false, null, "x")));
  }
}
