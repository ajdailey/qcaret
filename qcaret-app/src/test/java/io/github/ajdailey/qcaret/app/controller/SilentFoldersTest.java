package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

/** The nearest folder above a file that has a recorded one decides. */
class SilentFoldersTest {
  private final SilentFolders folders = new SilentFolders();

  private static Path path(String name) {
    return Path.of("/" + name);
  }

  @Test
  void aShareWithAFolderForEachFileIsSilentAsAWhole() {
    folders.late(path("mnt/share/one/a.txt"));
    assertTrue(folders.silent(path("mnt/share/one/b.txt")));
    assertTrue(folders.silent(path("mnt/share/two/b.txt")));
    assertFalse(folders.silent(path("home/mock/b.txt")), "the root counts for nothing");
  }

  @Test
  void anAnswerNearerThanTheSilenceDecides() {
    folders.answered(path("home/mock/a.txt"));
    folders.late(path("home/mock/share/one/a.txt"));
    assertTrue(folders.silent(path("home/mock/share/two/b.txt")));
    assertFalse(folders.silent(path("home/mock/b.txt")));
    assertFalse(folders.silent(path("home/mock/other/b.txt")));
    folders.answered(path("home/mock/share/two/b.txt"));
    assertFalse(folders.silent(path("home/mock/share/three/c.txt")));
    assertTrue(folders.silent(path("home/mock/share/one/b.txt")));
  }
}
