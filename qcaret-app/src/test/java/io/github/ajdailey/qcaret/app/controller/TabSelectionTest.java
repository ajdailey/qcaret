package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.core.document.Document;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Which tab an open selects ({@link Opening}): a multi-file open and a session restore select at
 * most twice and end on the request's last file or the saved active tab; single actions select
 * their tab.
 */
class TabSelectionTest {
  @TempDir Path temp;

  private final List<Harness> harnesses = new ArrayList<Harness>();

  /**
   * Creates the settings directory, as a validated {@code --settings} directory exists. Left to the
   * recovery worker, it can appear after the quit's session save, which then fails.
   */
  @BeforeEach
  void createSettings() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
  }

  @AfterEach
  void close() throws InterruptedException {
    for (Harness harness : harnesses) {
      if (!harness.view.disposed) {
        harness.close();
      }
    }
  }

  private Harness harness() {
    Harness harness = new Harness(temp);
    harnesses.add(harness);
    return harness;
  }

  private List<Path> files(String prefix, int count) throws Exception {
    List<Path> files = new ArrayList<Path>();
    for (int i = 0; i < count; i++) {
      files.add(
          Files.writeString(temp.resolve(prefix + i + ".txt"), "line " + i + "\n").toRealPath());
    }
    return files;
  }

  /** Opens files as one request and waits until the window holds {@code tabs} tabs, idle. */
  private static void openAll(final Harness harness, List<Path> files, final int tabs)
      throws InterruptedException {
    harness.application.documents().open(files);
    awaitTabs(harness, tabs);
  }

  private static void awaitTabs(final Harness harness, final int tabs) throws InterruptedException {
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return harness.application.documents().count() == tabs;
          }
        },
        tabs + " tabs");
    harness.awaitIdle("open");
  }

  /** Asserts that both the view and the controller show tab {@code index}. */
  private static void assertShows(Harness harness, int index) {
    assertSame(harness.view.tabs.get(index), harness.view.selected);
    assertEquals(index, harness.application.documents().activeIndex());
  }

  /**
   * Asserts that the view and the controller show a file's tab; parallel loads land in any order.
   */
  private static void assertShows(Harness harness, Path file) {
    DocumentController documents = harness.application.documents();
    assertEquals(file.toString(), documents.labels().get(documents.activeIndex()));
    assertShows(harness, documents.activeIndex());
  }

  @Test
  void aBurstOfThreeInAWindowWithATabSelectsOnlyTheLast() throws Exception {
    Harness harness = harness();
    harness.open(files("shown", 1).get(0));
    int before = harness.view.selectionChanges;
    List<Path> burst = files("burst", 3);
    openAll(harness, burst, 4);
    assertShows(harness, burst.get(2));
    assertEquals(before + 1, harness.view.selectionChanges);
  }

  @Test
  void anEmptyWindowSelectsTheFirstLandedThenTheLast() throws Exception {
    Harness harness = harness();
    List<Path> burst = files("burst", 3);
    openAll(harness, burst, 3);
    assertShows(harness, burst.get(2));
    assertTrue(harness.view.selectionChanges <= 2, "changes " + harness.view.selectionChanges);
  }

  @Test
  void aRequestReplacingAPristineUntitledShowsTheFirstLandedThenTheLast() throws Exception {
    final Harness harness = harness();
    final DocumentController documents = harness.application.documents();
    final CommandStates states = new CommandStates(harness.application);
    final List<String> shown = new ArrayList<String>();
    harness.view.selectionChanged =
        new Runnable() {
          @Override
          public void run() {
            FakeView.FakeTab tab = harness.view.selected;
            if (tab == null) {
              assertEquals(null, documents.activeDocument());
              return;
            }
            assertSame(documents.activeDocument(), documents.documentOf(tab.input));
            assertTrue(states.windowTitle().startsWith(tab.title + " - "), states.windowTitle());
            shown.add(tab.title);
          }
        };
    List<Path> request = files("request", 6);
    for (int round = 0; round < 5; round++) {
      documents.closeAll(null);
      harness.awaitIdle("close");
      documents.newDocument();
      shown.clear();
      openAll(harness, request, 6);
      assertShows(harness, request.get(5));
      String last = request.get(5).getFileName().toString();
      assertEquals(last, shown.get(shown.size() - 1), shown.toString());
      assertTrue(
          shown.size() == 1 || shown.size() == 2 && !shown.get(0).equals(last), shown.toString());
    }
  }

  @Test
  void aFailedLastFileSelectsTheLastFileThatOpened() throws Exception {
    Harness harness = harness();
    harness.open(files("shown", 1).get(0));
    List<Path> request = files("burst", 2);
    request.add(Files.createDirectories(temp.resolve("folder")));
    openAll(harness, request, 3);
    assertShows(harness, request.get(1));
    assertEquals(1, harness.view.infos.size());
  }

  @Test
  void tenFilesSelectAtMostTwice() throws Exception {
    Harness harness = harness();
    List<Path> many = files("many", 10);
    openAll(harness, many, 10);
    assertShows(harness, many.get(9));
    assertTrue(harness.view.selectionChanges <= 2, "changes " + harness.view.selectionChanges);
  }

  @Test
  void aCommandLineSelectsItsLastFile() throws Exception {
    Harness harness = harness();
    harness.open(files("shown", 1).get(0));
    int before = harness.view.selectionChanges;
    List<Path> arguments = files("argument", 3);
    List<FileRequest> requests = new ArrayList<FileRequest>();
    for (Path file : arguments) {
      requests.add(new FileRequest(file));
    }
    harness
        .application
        .documents()
        .openFiles(
            requests, Opening.Source.LAUNCH, harness.application.documents().opener().patience());
    awaitTabs(harness, 4);
    assertShows(harness, arguments.get(2));
    assertEquals(before + 1, harness.view.selectionChanges);
  }

  private SessionStore store() {
    return new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("settings")));
  }

  /** Starts the session's owner over an empty session, with no tab. */
  private Harness owner() throws InterruptedException {
    Harness harness = restore(1);
    harness.application.documents().closeAll(null);
    harness.awaitIdle("close");
    return harness;
  }

  /** Starts an application over the saved session and waits for the restore to end. */
  private Harness restore(final int tabs) throws InterruptedException {
    final Harness harness = harness();
    SessionStore store = store();
    harness.application.startSession(store, store.load(), true);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return harness.application.documents().count() == tabs
                && !harness.application.sessionController().restoring();
          }
        },
        "the restore ended");
    harness.awaitIdle("restore");
    return harness;
  }

  @Test
  void aRestoreOfTenTabsSelectsAtMostTwiceAndEndsOnTheSavedActiveTab() throws Exception {
    Harness saved = owner();
    openAll(saved, files("session", 10), 10);
    saved.application.documents().select(3);
    saved.ui.runPending();
    saved.close();

    Harness restored = restore(10);
    assertShows(restored, 3);
    assertTrue(restored.view.selectionChanges <= 2, "changes " + restored.view.selectionChanges);
  }

  @Test
  void aRestoreWithoutASavedActiveTabEndsOnTheLastRestored() throws Exception {
    Harness saved = owner();
    openAll(saved, files("session", 3), 3);
    saved.application.documents().newDocument();
    saved.ui.runPending();
    saved.close();

    Harness restored = restore(3);
    assertShows(restored, 2);
    assertTrue(restored.view.selectionChanges <= 2, "changes " + restored.view.selectionChanges);
  }

  @Test
  void singleActionsSelectTheirTab() throws Exception {
    Harness harness = harness();
    List<Path> files = files("single", 4);
    final DocumentController documents = harness.application.documents();
    documents.newDocument();
    assertShows(harness, 0);
    documents.activeEditor().type("x");

    openAll(harness, List.of(files.get(0)), 2);
    assertShows(harness, 1);

    final AtomicReference<EditorController> placed = new AtomicReference<EditorController>();
    documents.open(
        files.get(1),
        new Consumer<EditorController>() {
          @Override
          public void accept(EditorController editor) {
            placed.set(editor);
          }
        });
    awaitTabs(harness, 3);
    assertShows(harness, 2);
    assertSame(documents.activeEditor(), placed.get());

    documents.open(new FileRequest(files.get(2)));
    awaitTabs(harness, 4);
    assertShows(harness, 3);

    documents.select(1);
    documents.closeActive();
    harness.awaitIdle("close");
    documents.select(0);
    documents.reopenClosed();
    awaitTabs(harness, 4);
    assertShows(harness, 3);
  }

  @Test
  void aRequestEndingOnAFileAnotherWindowShowsKeepsTheSelection() throws Exception {
    final Windows windows = new Windows(temp, true);
    try {
      final ApplicationController first = windows.first();
      ApplicationController second = windows.second();
      List<Path> files = files("elsewhere", 4);
      windows.open(second, files.get(3));
      windows.open(first, files.get(0));
      FakeView view = windows.view(first);
      FakeView.FakeTab shown = view.selected;
      int before = view.selectionChanges;
      first.documents().open(List.of(files.get(1), files.get(2), files.get(3)));
      windows.await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return first.documents().count() == 3;
            }
          },
          "two tabs landed");
      windows.settle("open");
      assertSame(shown, view.selected);
      assertEquals(before, view.selectionChanges);
      assertEquals(1, second.documents().count());
      assertEquals(
          files.get(3).toString(),
          second.documents().labels().get(second.documents().activeIndex()));
    } finally {
      windows.close();
    }
  }

  @Test
  void aWindowShowingNoneShowsTheFirstLandedWhenAnotherWindowShowsTheLast() throws Exception {
    final Windows windows = new Windows(temp, true);
    try {
      final ApplicationController first = windows.first();
      ApplicationController second = windows.second();
      List<Path> files = files("elsewhere", 2);
      windows.open(second, files.get(1));
      first.documents().open(List.of(files.get(0), files.get(1)));
      windows.await(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return first.documents().count() == 1;
            }
          },
          "the first tab landed");
      windows.settle("open");
      FakeView view = windows.view(first);
      assertSame(view.tabs.get(0), view.selected);
      assertEquals(0, first.documents().activeIndex());
      assertEquals(1, view.selectionChanges);
    } finally {
      windows.close();
    }
  }

  @Test
  void aMovedOrTornOffTabIsSelectedInItsNewWindow() throws Exception {
    Windows windows = new Windows(temp, true);
    try {
      ApplicationController first = windows.first();
      ApplicationController second = windows.second();
      List<Path> files = files("moved", 3);
      windows.open(first, files.get(0));
      windows.open(second, files.get(1));
      windows.open(second, files.get(2));
      second.documents().select(0);
      Document moved = first.documents().activeDocument();
      windows.set.moveDocument(first, moved, second, new WindowSet.Placement(2, null, null));
      assertSame(windows.view(second).tabs.get(2), windows.view(second).selected);
      assertEquals(2, second.documents().activeIndex());

      ApplicationController torn =
          windows.set.moveDocument(
              second, second.documents().activeDocument(), null, new WindowSet.Placement(0, 5, 5));
      assertSame(windows.view(torn).tabs.get(0), windows.view(torn).selected);
      assertEquals(0, torn.documents().activeIndex());
    } finally {
      windows.close();
    }
  }
}
