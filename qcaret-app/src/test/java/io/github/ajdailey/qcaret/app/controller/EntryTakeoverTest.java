package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.config.WindowState;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.core.document.Document;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/**
 * A file the user opens whose session entry was kept or still waits: what its tab takes, what the
 * open itself still does, and which entry it takes. {@link HungDriveTest} has the drive's side.
 */
class EntryTakeoverTest {
  @TempDir Path temp;

  private Path h;
  private Windows windows;

  @BeforeEach
  void create() throws Exception {
    Files.createDirectories(temp.resolve("settings"));
    h = temp.resolve("h.txt");
    Files.write(h, "caf\u00e9\ntwo\nthree\nfour\n".getBytes(StandardCharsets.ISO_8859_1));
    h = h.toRealPath();
    windows = new Windows(temp, true);
    windows.set.turns().setPatience(OpenTurns.PATIENCE, OpenTurns.PATIENCE);
    start(new Session(List.of(), List.of(), List.of()), null);
  }

  @AfterEach
  void close() throws Exception {
    windows.close();
  }

  private void start(Session session, StartupRequest request) throws InterruptedException {
    SessionStore store =
        new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("settings")));
    if (request == null) {
      windows.first().startSession(store, session, true);
    } else {
      windows.first().startSession(store, session, true, request);
    }
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !windows.set.session().restoring();
          }
        },
        "the restore");
    windows.settle("restore");
  }

  /** An entry of h.txt with every part a tab can have, folds aside. */
  private Session.Tab entry(String comment, int line) {
    return new Session.Tab(
        h.toString(),
        "",
        "",
        "ISO-8859-1",
        "",
        false,
        7,
        true,
        List.of(new Session.View("6,6", 0, ""), new Session.View("10,12", 0, "")),
        1,
        true,
        "30,70",
        "" + line,
        List.of(new Session.Comment(line, comment)),
        true,
        "",
        "");
  }

  private static DocumentController documents(ApplicationController window) {
    return window.documents();
  }

  private UnrestoredTabs.Entry keep(ApplicationController window, Session.Tab tab) {
    UnrestoredTabs.Entry entry = window.documents().unrestored().entry(tab);
    entry.keep();
    return entry;
  }

  private Document opened(ApplicationController window) {
    DocumentController documents = window.documents();
    return documents.openDocuments().get(documents.labels().indexOf(h.toString()));
  }

  private Session.Tab saved(ApplicationController window) {
    for (Session.Tab tab : window.documents().sessionTabs(false)) {
      if (tab.path().equals(h.toString())) {
        return tab;
      }
    }
    throw new AssertionError("h.txt is not saved");
  }

  @Test
  void aTakeoverGivesTheTabWhatARestoreGives() throws Exception {
    Session.Tab entry = entry("mock comment", 2);
    keep(windows.first(), entry);
    windows.open(windows.first(), h);
    assertEquals(entry, saved(windows.first()));
    assertTrue(opened(windows.first()).text().toString().startsWith("caf\u00e9\n"));
  }

  @Test
  void aForgottenEntryIsNotTaken() throws Exception {
    keep(windows.first(), entry("mock comment", 2)).end();
    windows.open(windows.first(), h);
    assertFalse(opened(windows.first()).isReadOnly());
    assertEquals(List.of(), saved(windows.first()).comments());
  }

  private static StartupRequest request(FileRequest file) {
    return StartupRequest.handoff(List.of(file), false, null, null, null, null, null, null);
  }

  private static int line(DocumentController documents, Document document) {
    int caret = documents.editorOf(document).selections().selections().primary().caret();
    return document.text().lineAt(caret);
  }

  @Test
  void theRequestsLineAndReadOnlyFlagHoldOverTheEntry() throws Exception {
    keep(windows.first(), entry("mock comment", 2));
    windows.first().open(request(new FileRequest(h, 4, 1, true, null)), false);
    windows.settle("open");
    Document document = opened(windows.first());
    assertEquals(3, line(windows.first().documents(), document));
    assertTrue(document.isReadOnly());
    assertEquals("mock comment", windows.first().documents().bookmarksOf(document).comment(2));
  }

  /** The user's tab is there first; the entry's own late answer moves neither caret nor focus. */
  @Test
  void aLateEntryLeavesTheCaretAndTheShownTabAlone() throws Exception {
    HungDrive hung = new HungDrive("h");
    windows.set.turns().setResolver(hung);
    Session.Tab entry = entry("mock comment", 2);
    final DocumentController documents = documents(windows.first());
    documents.beginRestore(List.of(entry), -1);
    documents.restore(
        entry,
        windows.set.turns().patience(),
        new Consumer<String>() {
          @Override
          public void accept(String name) {
            throw new AssertionError(name);
          }
        },
        noOp(),
        noOp());
    windows.set.turns().setResolver(new HungDrive());
    windows.first().open(request(new FileRequest(h, 4, 1, false, null)), false);
    awaitTab(documents);
    Document document = opened(windows.first());
    assertEquals(3, line(documents, document));
    documents.newDocument();
    int shown = documents.activeIndex();
    hung.back();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.unrestored().waiting().isEmpty();
          }
        },
        "the entry");
    assertEquals(shown, documents.activeIndex());
    assertEquals("mock comment", documents.bookmarksOf(document).comment(2));
    documents.select(documents.labels().indexOf(h.toString()));
    windows.ui.runPending();
    assertEquals(2, saved(windows.first()).views().size(), "the entry's split");
    int first = documents.activeEditors().get(0).selections().selections().primary().caret();
    assertEquals(3, document.text().lineAt(first));
  }

  /** The carets, the scroll, the split, the focus and the view modes are the user's. */
  @Test
  void aLateEntryWithoutMarksLeavesTheViewOfTheUsersTab() throws Exception {
    HungDrive hung = new HungDrive("h");
    windows.set.turns().setResolver(hung);
    Session.Tab entry =
        new Session.Tab(
            h.toString(),
            "",
            "",
            "ISO-8859-1",
            "",
            false,
            4,
            false,
            List.of(new Session.View("6,6", 2, ""), new Session.View("10,12", 1, "")),
            1,
            true,
            "30,70",
            "",
            List.of(),
            false,
            "preview",
            "hex");
    final DocumentController documents = documents(windows.first());
    documents.beginRestore(List.of(entry), -1);
    documents.restore(
        entry,
        windows.set.turns().patience(),
        new Consumer<String>() {
          @Override
          public void accept(String name) {
            throw new AssertionError(name);
          }
        },
        noOp(),
        noOp());
    windows.ui.runLongTimers();
    windows.ui.runPending();
    windows.set.turns().setResolver(new HungDrive());
    windows.first().open(request(new FileRequest(h, 4, 1, false, null)), false);
    awaitTab(documents);
    Document document = opened(windows.first());
    documents.split(true);
    EditorController focused = documents.editorOf(document);
    FakeView.FakeEditor view = (FakeView.FakeEditor) focused.view();
    int scrolled = view.scrolledTo;
    int focusedCalls = view.focused;
    Session.Tab before = saved(windows.first());
    hung.back();
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.unrestored().waiting().isEmpty();
          }
        },
        "the entry");
    windows.settle("the entry");
    assertEquals(before, saved(windows.first()));
    assertEquals(focused, documents.editorOf(document));
    assertEquals(3, line(documents, document));
    assertEquals(scrolled, view.scrolledTo);
    assertEquals(focusedCalls, view.focused);
  }

  /** Restores an entry in a window and waits for its end. */
  private void restore(DocumentController documents, Session.Tab entry) throws Exception {
    final boolean[] done = new boolean[1];
    documents.restore(
        entry,
        windows.set.turns().patience(),
        new Consumer<String>() {
          @Override
          public void accept(String name) {
            throw new AssertionError(name);
          }
        },
        noOp(),
        new Runnable() {
          @Override
          public void run() {
            done[0] = true;
          }
        });
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return done[0];
          }
        },
        "the entry");
    windows.settle("the entry");
  }

  private Session.Tab plain(String selections, String bookmarks) {
    return new Session.Tab(
        h.toString(),
        "",
        "",
        "ISO-8859-1",
        "",
        false,
        4,
        false,
        List.of(new Session.View(selections, 0, "")),
        0,
        false,
        "",
        bookmarks,
        List.of(),
        false,
        "",
        "");
  }

  @Test
  void aFileTwiceInASessionTakesTheSecondEntrysStateAndTheMarksOfBoth() throws Exception {
    DocumentController documents = documents(windows.first());
    Session.Tab one = plain("0,0", "1");
    Session.Tab two = plain("15,15", "2");
    documents.beginRestore(List.of(one, two), 0);
    restore(documents, one);
    restore(documents, two);
    Document document = opened(windows.first());
    assertEquals(3, line(documents, document));
    assertArrayEquals(new int[] {1, 2}, documents.bookmarksOf(document).lines());
  }

  @Test
  void aSessionTabOfAFileInAnotherWindowShowsNothingThere() throws Exception {
    ApplicationController first = windows.first();
    windows.open(first, h);
    windows.open(first, Files.writeString(temp.resolve("a.txt"), "a\n").toRealPath());
    int shown = first.documents().activeIndex();
    int raised = windows.view(first).raised;
    ApplicationController second = windows.second();
    Session.Tab entry = plain("0,0", "1");
    second.documents().beginRestore(List.of(entry), 0);
    restore(second.documents(), entry);
    assertEquals(shown, first.documents().activeIndex());
    assertEquals(raised, windows.view(first).raised);
    assertArrayEquals(new int[] {1}, first.documents().bookmarksOf(opened(first)).lines());
  }

  private void awaitTab(final DocumentController documents) throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.labels().contains(h.toString());
          }
        },
        "the tab");
  }

  private static Runnable noOp() {
    return new Runnable() {
      @Override
      public void run() {
        // The test waits for the entry.
      }
    };
  }

  /** The launch's file is the kept one: the title is released and names it. */
  @Test
  void aLaunchThatTakesAnEntryEndsTheTitlesHold() throws Exception {
    windows.close();
    windows = new Windows(temp, true);
    final int[] opens = new int[1];
    windows
        .set
        .turns()
        .setResolver(
            new OpenTurns.Resolver() {
              @Override
              public synchronized Path resolve(Path path) throws IOException {
                if (path.equals(h) && opens[0]++ == 0) {
                  throw new IOException("mock drive failure");
                }
                return path.toRealPath();
              }
            });
    Session.Window window =
        new Session.Window(
            WindowState.UNKNOWN,
            List.of(entry("mock comment", 2)),
            0,
            "",
            false,
            "",
            List.of(),
            false,
            "",
            List.of(),
            List.of(),
            Session.Display.DEFAULTS,
            "");
    start(new Session(List.of(window), List.of(), List.of()), request(new FileRequest(h)));
    assertEquals("mock comment", saved(windows.first()).comments().get(0).text());
    assertEquals(
        UiText.WINDOW_TITLE_FILE.format("h.txt", h),
        windows.first().windowTitle().show(windows.first().documents()));
  }

  @Test
  void aTakeoverByTheEntrysOwnOpenThatFailsKeepsTheEntry() throws Exception {
    HungDrive hung = new HungDrive("h");
    windows.set.turns().setResolver(hung);
    Session.Tab broken = entry("mock comment", -7);
    final DocumentController documents = documents(windows.first());
    documents.beginRestore(List.of(broken), -1);
    documents.restore(
        broken,
        windows.set.turns().patience(),
        new Consumer<String>() {
          @Override
          public void accept(String name) {
            throw new AssertionError(name);
          }
        },
        noOp(),
        noOp());
    windows.set.turns().setResolver(new HungDrive());
    documents.open(List.of(h));
    awaitTab(documents);
    hung.back();
    assertThrows(
        RuntimeException.class,
        new Executable() {
          @Override
          public void execute() throws InterruptedException {
            windows.await(
                new BooleanSupplier() {
                  @Override
                  public boolean getAsBoolean() {
                    return documents.unrestored().waiting().isEmpty();
                  }
                },
                "the entry");
            windows.settle("the entry");
          }
        });
    windows.settle("the entry");
    assertEquals(1, documents.unrestored().unreachable().size());
    assertTrue(windows.views.get(0).notices.contains(UiText.OPEN_MARKS_NOT_ADDED.format("h.txt")));
  }

  @Test
  void theWindowsOwnEntryGoesFirstAndAClosedWindowsIsHandedOn() throws Exception {
    ApplicationController second = windows.second();
    keep(windows.first(), entry("first", 2));
    keep(second, entry("second", 3));
    windows.open(second, h);
    assertEquals("second", saved(second).comments().get(0).text());
    second.documents().closeActive();
    assertEquals(1, windows.first().documents().unrestored().unreachable().size());

    windows.first().closeWindow();
    windows.ui.runPending();
    assertEquals(List.of(second), windows.set.windows());
    windows.open(second, h);
    assertEquals("first", saved(second).comments().get(0).text());
  }

  @Test
  void aFileTheUserOpenedIsSavedInItsPlaceWhileItIsWaitedFor() throws Exception {
    windows.set.turns().setResolver(new HungDrive("h"));
    final Path a = Files.writeString(temp.resolve("a.txt"), "a\n").toRealPath();
    final Path b = Files.writeString(temp.resolve("b.txt"), "b\n").toRealPath();
    Path h2 = temp.resolve("h2.txt");
    final DocumentController documents = documents(windows.first());
    documents.open(List.of(a, h, h2, b));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.labels().containsAll(List.of(a.toString(), b.toString()));
          }
        },
        "the healthy files");
    List<String> paths = new ArrayList<String>();
    for (Session.Tab tab : documents.sessionTabs(false)) {
      paths.add(tab.path());
    }
    assertEquals(List.of(a.toString(), h.toString(), h2.toString(), b.toString()), paths);
    assertEquals(3, documents.sessionActive(false), "the shown tab b.txt");
  }

  /** A folder whose listing fails half way does not prove that a file is gone. */
  @Test
  void aFolderWhoseListingFailsKeepsTheEntry() throws Exception {
    Path missing = temp.resolve("folder").resolve("missing.txt");
    Files.createDirectory(missing.getParent());
    Files.writeString(missing.resolveSibling("other.txt"), "other\n");
    assertTrue(DocumentOpener.gone(missing));
    DirectoryStream<Path> failing =
        new DirectoryStream<Path>() {
          @Override
          public Iterator<Path> iterator() {
            throw new DirectoryIteratorException(new IOException("mock listing failure"));
          }

          @Override
          public void close() {}
        };
    assertFalse(DocumentOpener.holdsAnything(failing));
  }
}
