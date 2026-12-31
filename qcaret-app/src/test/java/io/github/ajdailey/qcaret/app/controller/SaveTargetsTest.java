package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A file that changes on disk while its save dialog is open. */
class SaveTargetsTest {
  @TempDir Path temp;

  private Harness harness;
  private Path dir;
  private Path file;

  @BeforeEach
  void create() throws Exception {
    harness = new Harness(temp);
    harness.application.loadGrammars();
    dir = Files.createDirectory(temp.resolve("work")).toRealPath();
    file = Files.writeString(dir.resolve("a.md"), "old\n");
    harness.open(file);
  }

  @AfterEach
  void close() throws InterruptedException {
    harness.close();
  }

  private String text() {
    return harness.application.documents().activeDocument().text().toString();
  }

  private Consumer<Path> dialog(final CommandId command) throws InterruptedException {
    // Export as HTML waits for the Markdown grammar.
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return new CommandStates(harness.application).enabled(command);
          }
        },
        command.toString());
    harness.view.saveChooser = null;
    harness.application.execute(command);
    assertNotNull(harness.view.saveChooser);
    return harness.view.saveChooser;
  }

  private void reload(final String content) throws Exception {
    Files.writeString(file, content);
    harness.application.execute(CommandId.RELOAD);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return text().equals(content);
          }
        },
        "the reload");
    harness.awaitIdle("reload");
  }

  /** Regression: the reloaded text was saved without a word. */
  @Test
  void aSaveOfTextReloadedMeanwhileSaysSo() throws Exception {
    String notice = UiText.SAVE_RELOADED.format("a.md");
    int length = 0;
    for (CommandId command :
        List.of(CommandId.SAVE_COPY_AS, CommandId.EXPORT_HTML, CommandId.SAVE_AS)) {
      harness.view.notices.clear();
      Consumer<Path> chosen = dialog(command);
      final String content = "new " + "x".repeat(++length) + "\n";
      reload(content);
      final Path target = dir.resolve(command + ".txt");
      chosen.accept(target);
      harness.await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return Files.exists(target);
            }
          },
          "the save");
      harness.awaitIdle("save");
      assertTrue(harness.view.notices.contains(notice), command.toString());
      assertTrue(Files.readString(target).contains(content.strip()));
    }
  }

  @Test
  void aCancelAndASaveWithoutAReloadSayNothing() throws Exception {
    Consumer<Path> canceled = dialog(CommandId.SAVE_COPY_AS);
    reload("new\n");
    canceled.accept(null);
    dialog(CommandId.SAVE_AS).accept(dir.resolve("b.md"));
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return Files.exists(dir.resolve("b.md"));
          }
        },
        "the save");
    harness.awaitIdle("save");
    assertFalse(harness.view.notices.contains(UiText.SAVE_RELOADED.format("a.md")));
  }

  @Test
  void aSaveOverTheFileChangedMeanwhileAsksAndKeepsTheTextUnsaved() throws Exception {
    harness.application.documents().activeEditor().type("mine ");
    Consumer<Path> chosen = dialog(CommandId.SAVE_AS);
    Files.writeString(file, "changed elsewhere\n");
    chosen.accept(file);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return harness.view.changeAnswer != null;
          }
        },
        "the question");
    assertEquals("changed elsewhere\n", Files.readString(file));
    assertTrue(harness.application.documents().activeDocument().isDirty());
    assertTrue(text().startsWith("mine "));
  }
}
