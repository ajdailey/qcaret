package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.recovery.RecoveryTexts;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Recovered buffers whose original files do not answer. Regression: the recovery queue read the
 * originals, so one on a hung drive stopped every recovery write of the run.
 */
class RecoveryHangTest {
  @TempDir Path temp;

  private final HeldReads held = new HeldReads();
  private final List<Windows> open = new ArrayList<Windows>();
  private Path settings;

  @BeforeEach
  void create() throws IOException {
    settings = Files.createDirectories(temp.resolve("settings"));
  }

  @AfterEach
  void close() throws InterruptedException {
    held.release();
    for (Windows windows : open) {
      if (!windows.views.get(0).disposed) {
        windows.close();
      }
    }
  }

  private Windows start(boolean restore, boolean hung) {
    // Per-user defaults: session.snapshot is on.
    Preferences preferences =
        new ConfigStore(new SettingsLocation(SettingsMode.PER_USER, settings)).defaults();
    Windows windows = new Windows(temp, true, preferences);
    open.add(windows);
    if (hung) {
      windows.set.answers().setBeforeRead(held);
    }
    SessionStore store = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
    windows.first().startSession(store, store.load(), restore);
    return windows;
  }

  /** The texts of the recovery files under every instance directory. */
  private List<String> recovered() throws IOException {
    List<String> texts = new ArrayList<String>();
    Path root = settings.resolve(RecoveryStore.DIRECTORY);
    try (DirectoryStream<Path> directories = Files.newDirectoryStream(root)) {
      for (Path directory : directories) {
        try (DirectoryStream<Path> files = Files.newDirectoryStream(directory, "*.qcr")) {
          for (Path file : files) {
            texts.add(RecoveryTexts.of(RecoveryFile.load(file, LoadReservation.UNMETERED)));
          }
        }
      }
    }
    return texts;
  }

  private void awaitRecovered(Windows windows, final String text) throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            try {
              return recovered().contains(text);
            } catch (IOException e) {
              return false;
            }
          }
        },
        "a recovery file of " + text.strip());
  }

  /** Waits until reads of originals hang and ends their patience, until {@code count} are late. */
  private void giveUp(final Windows windows, final int count) throws InterruptedException {
    final OpenTurns turns = windows.set.turns();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            windows.ui.runLongTimers();
            return held.holding() && turns.waiting() == count;
          }
        },
        count + " reads given up");
  }

  private static void awaitState(final Windows windows, final UiText state)
      throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            FakeView view = windows.views.get(0);
            return view.recovery != null
                && view.recovery.rows().get(0).state().equals(state.text());
          }
        },
        "the state " + state);
  }

  private static void awaitTab(final Windows windows, final String text)
      throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            Document document = windows.first().documents().activeDocument();
            return document != null && document.text().toString().equals(text);
          }
        },
        "a tab with " + text.strip());
  }

  private static void edit(Windows windows, String text) {
    windows.first().documents().activeEditor().type(text);
  }

  /** Ends an instance as a crash does, with one edited buffer of a file. */
  private Path dead() throws Exception {
    Path a = Files.writeString(temp.resolve("a.txt"), "alpha\n").toRealPath();
    Windows windows = start(false, false);
    windows.open(windows.first(), a);
    edit(windows, "mock ");
    windows.close();
    return a;
  }

  private static void saveAsks(final Windows windows) throws InterruptedException {
    windows.first().documents().save();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.views.get(0).changePrompts.contains("save a.txt");
          }
        },
        "the save conflict");
  }

  @Test
  void aHungOriginalStopsNoRecoveryWriteAndItsRowFollowsTheLateAnswer() throws Exception {
    dead();
    Windows windows = start(false, true);
    windows.open(windows.first(), Files.writeString(temp.resolve("b.txt"), "beta\n"));
    edit(windows, "typed ");
    windows.ui.runLongTimers();
    awaitRecovered(windows, "typed beta\n");
    giveUp(windows, 1);
    awaitState(windows, UiText.RECOVERY_UNANSWERED);
    held.release();
    awaitState(windows, UiText.RECOVERY_UNCHANGED);
  }

  @Test
  void aBufferRestoresWhileItsOriginalHangsAndASaveAsks() throws Exception {
    Path a = dead();
    Windows windows = start(false, true);
    giveUp(windows, 1);
    awaitState(windows, UiText.RECOVERY_UNANSWERED);
    windows.views.get(0).recovery.restore(new int[] {0});
    giveUp(windows, 2);
    awaitTab(windows, "mock alpha\n");
    assertTrue(windows.first().documents().activeDocument().isDirty());
    Files.writeString(a, "theirs\n");
    saveAsks(windows);
    assertEquals("theirs\n", Files.readString(a));
  }

  @Test
  void aSnapshotBufferOpensWhileItsOriginalHangsAndGetsARecoveryFile() throws Exception {
    final Path a = Files.writeString(temp.resolve("a.txt"), "alpha\n").toRealPath();
    final Windows first = start(true, false);
    awaitTab(first, "");
    first.open(first.first(), a);
    edit(first, "mock ");
    first.set.requestQuit();
    first.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return first.views.get(0).disposed;
          }
        },
        "the snapshot quit");
    first.workers.close();

    Windows second = start(true, true);
    giveUp(second, 1);
    // The test fires every timer at once, the restore's own wait included, so the tab can be late.
    final DocumentController documents = second.first().documents();
    second.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.labels().contains(a.toString());
          }
        },
        "the buffer");
    documents.select(documents.labels().indexOf(a.toString()));
    awaitTab(second, "mock alpha\n");
    awaitRecovered(second, "mock alpha\n");
    assertEquals(a, second.first().documents().activePath());
    Files.writeString(a, "theirs\n");
    saveAsks(second);
    assertEquals("theirs\n", Files.readString(a));
  }
}
