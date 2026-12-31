package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.view.ChangeChoice;
import io.github.ajdailey.qcaret.app.view.UnsavedChoice;
import io.github.ajdailey.qcaret.core.document.Document;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Saves of a document whose file did not exist when it was opened or was deleted since, after
 * another program created the file. The file is written and the save started without running the UI
 * queue between them, so no file check reports the file first.
 */
class AppearedFileSaveTest {
  @TempDir Path temp;

  private Path folder;
  private Harness harness;
  private DocumentController documents;
  private FakeView view;

  @BeforeEach
  void create() throws Exception {
    folder = temp.toRealPath();
    Files.createDirectory(folder.resolve("settings"));
    harness = new Harness(folder);
    documents = harness.application.documents();
    view = harness.view;
  }

  @AfterEach
  void close() throws Exception {
    harness.close();
  }

  /** Opens a file and types into it. */
  private Document dirty(Path file) throws Exception {
    harness.open(file);
    documents.activeEditor().type("mine ");
    return documents.activeDocument();
  }

  private void awaitPrompt(final String prompt) throws Exception {
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return view.changePrompts.contains(prompt);
          }
        },
        "the prompt " + prompt);
  }

  /** Creates the file as another program does, saves, and waits for the conflict prompt. */
  private void saveOver(Path file) throws Exception {
    Files.writeString(file, "theirs\n");
    documents.save();
    awaitPrompt("save " + file.getFileName());
    assertEquals("theirs\n", Files.readString(file));
  }

  @Test
  void aNewNameIsCreatedWithoutAPrompt() throws Exception {
    Path file = folder.resolve("new.txt");
    Document document = dirty(file);
    documents.save();
    harness.awaitIdle("save");
    documents.activeEditor().type("again ");
    documents.save();
    harness.awaitIdle("second save");
    assertEquals("mine again ", Files.readString(file));
    assertFalse(document.isDirty());
    assertEquals(List.of(), view.changePrompts);
  }

  @Test
  void overwriteWritesTheFile() throws Exception {
    Path file = folder.resolve("new.txt");
    Document document = dirty(file);
    saveOver(file);
    view.changeAnswer.accept(ChangeChoice.OVERWRITE);
    harness.awaitIdle("overwrite");
    assertEquals("mine ", Files.readString(file));
    assertFalse(document.isDirty());
  }

  @Test
  void reloadReadsTheFile() throws Exception {
    Path file = folder.resolve("new.txt");
    Document document = dirty(file);
    saveOver(file);
    view.changeAnswer.accept(ChangeChoice.RELOAD);
    harness.awaitIdle("reload");
    assertEquals("theirs\n", document.text().toString());
    assertFalse(document.isDirty());
    assertEquals("theirs\n", Files.readString(file));
  }

  @Test
  void aCanceledConflictKeepsBothAndTheNextSaveAsksAgain() throws Exception {
    Path file = folder.resolve("new.txt");
    Document document = dirty(file);
    saveOver(file);
    view.changeAnswer.accept(ChangeChoice.CANCEL);
    assertTrue(document.isDirty());
    view.changePrompts.clear();
    saveOver(file);
    view.changeAnswer.accept(ChangeChoice.CANCEL);
  }

  @Test
  void aSaveAfterKeepMineAsks() throws Exception {
    Path file = folder.resolve("new.txt");
    dirty(file);
    Files.writeString(file, "theirs\n");
    documents.checkFiles();
    awaitPrompt("new.txt");
    view.changeAnswer.accept(ChangeChoice.KEEP);
    saveOver(file);
    view.changeAnswer.accept(ChangeChoice.OVERWRITE);
    harness.awaitIdle("overwrite");
    assertEquals("mine ", Files.readString(file));
  }

  @Test
  void aMissingFileCreatedAgainAsks() throws Exception {
    Path file = Files.writeString(folder.resolve("a.txt"), "one\n");
    final Document document = dirty(file);
    Files.delete(file);
    documents.checkFiles();
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return view.selected.title.contains("missing");
          }
        },
        "marked missing");
    saveOver(file);
    assertTrue(document.isDirty());
    view.changeAnswer.accept(ChangeChoice.OVERWRITE);
    harness.awaitIdle("overwrite");
    assertEquals("mine one\n", Files.readString(file));
    assertFalse(view.selected.title.contains("missing"), view.selected.title);
  }

  @Test
  void saveAllWritesTheOtherFilesAndAsksForTheOneThatAppeared() throws Exception {
    Path file = folder.resolve("new.txt");
    Path other = Files.writeString(folder.resolve("other.txt"), "one\n");
    dirty(file);
    Document written = dirty(other);
    Files.writeString(file, "theirs\n");
    documents.saveAll();
    awaitPrompt("save new.txt");
    view.changeAnswer.accept(ChangeChoice.CANCEL);
    harness.awaitIdle("save all");
    assertEquals("theirs\n", Files.readString(file));
    assertEquals("mine one\n", Files.readString(other));
    assertFalse(written.isDirty());
  }

  @Test
  void aCloseKeepsTheTabUntilTheConflictIsAnswered() throws Exception {
    Path file = folder.resolve("new.txt");
    Document document = dirty(file);
    documents.closeActive();
    assertNotNull(view.unsaved, "the close asks");
    Files.writeString(file, "theirs\n");
    view.unsaved.accept(UnsavedChoice.SAVE);
    awaitPrompt("save new.txt");
    assertEquals("theirs\n", Files.readString(file));
    assertEquals(document, documents.activeDocument());
    view.changeAnswer.accept(ChangeChoice.OVERWRITE);
    harness.awaitIdle("overwrite");
    assertEquals("mine ", Files.readString(file));
    assertFalse(file.equals(documents.activePath()), "the tab stayed");
  }

  @Test
  void aDanglingLinksTargetThatAppearedAsks() throws Exception {
    Path target = Files.createDirectory(folder.resolve("real")).resolve("gone.txt");
    Path link = folder.resolve("link.txt");
    try {
      Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    dirty(link);
    Files.writeString(target, "theirs\n");
    documents.save();
    awaitPrompt("save link.txt");
    assertEquals("theirs\n", Files.readString(target));
    view.changeAnswer.accept(ChangeChoice.OVERWRITE);
    harness.awaitIdle("overwrite");
    assertEquals("mine ", Files.readString(target));
    assertTrue(Files.isSymbolicLink(link));
  }

  /** The file dialog has asked about the target, so Save As to another path does not. */
  @Test
  void saveAsToAnotherFileReplacesItWithoutAPrompt() throws Exception {
    dirty(folder.resolve("new.txt"));
    Path other = Files.writeString(folder.resolve("other.txt"), "one\n");
    documents.saveAs();
    view.saveChooser.accept(other);
    harness.awaitIdle("save as");
    assertEquals("mine ", Files.readString(other));
    assertEquals(List.of(), view.changePrompts);
  }
}
