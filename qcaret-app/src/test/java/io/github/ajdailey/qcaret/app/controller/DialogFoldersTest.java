package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.github.ajdailey.qcaret.app.view.StartFolders.Kind;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The order of the folders a dialog can start in. */
class DialogFoldersTest {
  @TempDir Path temp;

  private Harness harness;
  private DialogFolders folders;

  @BeforeEach
  void create() {
    harness = new Harness(temp);
    folders = harness.application.windowSet().dialogFolders();
  }

  @AfterEach
  void close() throws InterruptedException {
    harness.close();
  }

  @Test
  void ownThenTheSameKindThenTheShownFilesThenTheLastOpenFolder() {
    Path own = temp.resolve("own");
    Path shown = temp.resolve("shown");
    Path opened = temp.resolve("opened");
    Path saved = temp.resolve("saved");
    Path folder = temp.resolve("folder");
    for (Kind kind : Kind.values()) {
      assertNull(folders.start(kind, null, null));
      assertEquals(shown, folders.start(kind, null, shown));
    }
    folders.chose(Kind.OPEN, opened);
    assertEquals(opened, folders.start(Kind.OPEN, null, shown));
    assertEquals(shown, folders.start(Kind.SAVE, null, shown));
    assertEquals(opened, folders.start(Kind.SAVE, null, null));
    assertEquals(opened, folders.start(Kind.FOLDER, null, null));
    folders.chose(Kind.SAVE, saved);
    folders.chose(Kind.FOLDER, folder);
    assertEquals(saved, folders.start(Kind.SAVE, null, shown));
    assertEquals(folder, folders.start(Kind.FOLDER, null, shown));
    assertEquals(opened, folders.start(Kind.OPEN, null, shown));
    assertEquals(own, folders.start(Kind.SAVE, own, shown));
    assertEquals(
        saved.toString(),
        harness.application.windowSet().settings().current().state().saveDirectory());
  }
}
