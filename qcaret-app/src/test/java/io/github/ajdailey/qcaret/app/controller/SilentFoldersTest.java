package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** The nearest folder above a file that has a recorded one decides. */
class SilentFoldersTest {
  private static final boolean WINDOWS = File.separatorChar == '\\';

  private final SilentFolders folders = new SilentFolders();

  private static Path share(String name) {
    return Path.of(WINDOWS ? "\\\\server\\share\\" : "/mnt/share/", name);
  }

  private static Path home(String name) {
    return Path.of(WINDOWS ? "C:\\home\\mock" : "/home/mock", name);
  }

  @Test
  void aShareWithAFolderForEachFileIsSilentAsAWhole() {
    folders.late(share("one/a.txt"));
    assertTrue(folders.silent(share("one/b.txt")));
    assertTrue(folders.silent(share("two/b.txt")));
    assertFalse(folders.silent(home("b.txt")), "a share says nothing about another place");
  }

  /** A drive or a share is a root on Windows, and each is a place of its own. */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void onWindowsADriveIsSilentAloneAndTheSystemDriveOnlyUntilAFileAnswers() {
    folders.late(Path.of("Z:\\one\\a.txt"));
    assertTrue(folders.silent(Path.of("Z:\\two\\b.txt")));
    assertFalse(folders.silent(Path.of("C:\\two\\b.txt")));
    assertFalse(folders.silent(Path.of("\\\\server\\share\\two\\b.txt")));
    folders.late(Path.of("C:\\mounted\\a.txt"));
    folders.answered(Path.of("C:\\Users\\mock\\a.txt"));
    assertFalse(folders.silent(Path.of("C:\\work\\b.txt")));
    assertTrue(folders.silent(Path.of("C:\\mounted\\b.txt")));
  }

  @Test
  void anAnswerNearerThanTheSilenceDecides() {
    folders.answered(home("a.txt"));
    folders.late(home("share/one/a.txt"));
    assertTrue(folders.silent(home("share/two/b.txt")));
    assertFalse(folders.silent(home("b.txt")));
    assertFalse(folders.silent(home("other/b.txt")));
    folders.answered(home("share/two/b.txt"));
    assertFalse(folders.silent(home("share/three/c.txt")));
    assertTrue(folders.silent(home("share/one/b.txt")));
  }
}
