package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.config.WindowState;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A session window's folders on a drive that does not answer. Regression: a save before the answer
 * dropped them from the session file.
 */
class FolderRestoreTest {
  @TempDir Path temp;

  private final HeldReads held = new HeldReads();
  private Windows windows;
  private SessionStore store;
  private Path saved;
  private Path browsed;

  @BeforeEach
  void create() throws Exception {
    saved = Files.createDirectories(temp.resolve("saved").resolve("sub")).toRealPath().getParent();
    browsed = Files.createDirectories(temp.resolve("browsed")).toRealPath();
    Path settings = Files.createDirectories(temp.resolve("settings"));
    store = new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
  }

  @AfterEach
  void close() throws InterruptedException {
    held.release();
    windows.close();
  }

  private void start(String shown) throws InterruptedException {
    store.save(
        new Session(
            List.of(
                new Session.Window(
                    WindowState.UNKNOWN,
                    List.of(),
                    -1,
                    saved.toString(),
                    true,
                    "",
                    List.of(saved.resolve("sub").toString()),
                    false,
                    "",
                    List.of(),
                    List.of(),
                    Session.Display.DEFAULTS,
                    "",
                    new Session.Browse(shown, "", false),
                    false)),
            List.of(),
            List.of()));
    windows = new Windows(temp, true);
    windows.first().workspace().browse().setBeforeRestore(held);
    windows.first().startSession(store, store.load(), true);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return held.holding() && !windows.set.session().restoring();
          }
        },
        "the folders held");
  }

  private void await(BooleanSupplier condition, String what) throws InterruptedException {
    windows.await(condition, what);
  }

  private void awaitRoot(final Path root) throws InterruptedException {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return root.equals(windows.first().workspace().root());
          }
        },
        "the workspace " + root.getFileName());
  }

  /** The window the next save writes. */
  private Session.Window captured() {
    return windows.set.session().capture(false).session().windows().get(0);
  }

  @Test
  void theSessionKeepsTheFoldersUntilTheyAnswer() throws Exception {
    start(browsed.toString());
    Session.Window kept = captured();
    assertEquals(saved.toString(), kept.workspace());
    assertEquals(browsed.toString(), kept.browse().folder());
    assertTrue(kept.browser());
    assertEquals(List.of(saved.resolve("sub").toString()), kept.expanded());
    held.release();
    awaitRoot(saved);
    assertEquals(browsed, windows.first().workspace().listings().browsed());
    assertTrue(windows.first().workspace().shown());
  }

  @Test
  void aWorkspaceChosenMeanwhileStaysAfterTheLateAnswer() throws Exception {
    start("");
    Path chosen = Files.createDirectories(temp.resolve("chosen")).toRealPath();
    windows.first().workspace().set(chosen);
    awaitRoot(chosen);
    assertEquals(chosen.toString(), captured().workspace());
    held.release();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !windows.first().workspace().browse().restoring();
          }
        },
        "the late answer");
    assertEquals(chosen, windows.first().workspace().root());
  }

  @Test
  void aFolderBrowsedMeanwhileStaysAndTheWorkspaceIsKept() throws Exception {
    start("");
    windows.first().workspace().showFolder(browsed);
    assertEquals(saved.toString(), captured().workspace());
    assertEquals(browsed.toString(), captured().browse().folder());
    held.release();
    awaitRoot(saved);
    assertEquals(browsed, windows.first().workspace().listings().browsed());
  }
}
