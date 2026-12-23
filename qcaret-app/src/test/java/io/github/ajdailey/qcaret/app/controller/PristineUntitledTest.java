package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.core.document.Document;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A lone pristine Untitled ({@link PristineUntitled}) closes when an open request's tab lands in
 * its window, and stays for a dirty or named tab, a restore, a tab move and New.
 */
class PristineUntitledTest {
  @TempDir Path temp;

  private final List<Windows> open = new ArrayList<Windows>();

  @AfterEach
  void tearDown() throws Exception {
    for (Windows windows : open) {
      windows.close();
    }
  }

  private Windows windows() {
    Windows windows = new Windows(temp, true);
    open.add(windows);
    return windows;
  }

  private Path file(String name, String text) throws Exception {
    return Files.writeString(temp.resolve(name), text).toRealPath();
  }

  /**
   * Returns a store over the settings directory, created first as a validated {@code --settings}
   * directory exists. Left to the recovery worker, the directory can appear after the quit's
   * session save, which then fails and leaves the next restore empty.
   */
  private SessionStore store() throws Exception {
    Path settings = Files.createDirectories(temp.resolve("settings"));
    return new SessionStore(new SettingsLocation(SettingsMode.EXPLICIT, settings));
  }

  private static void awaitTabs(final Windows windows, final int tabs) throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return windows.first().documents().count() == tabs
                && !windows.set.session().restoring();
          }
        },
        tabs + " tabs");
    windows.settle("open");
  }

  @Test
  void aLonePristineUntitledClosesWhenARequestLands() throws Exception {
    Windows windows = windows();
    DocumentController documents = windows.first().documents();
    documents.newDocument();
    Path a = file("a.txt", "a\n");
    Path b = file("b.txt", "b\n");
    documents.open(List.of(a, b));
    awaitTabs(windows, 2);
    assertEquals(List.of(a.toString(), b.toString()), documents.labels());
    assertEquals(1, documents.activeIndex());
    assertTrue(documents.closedFiles().isEmpty(), documents.closedFiles().toString());
  }

  @Test
  void aHandoffReplacesALonePristineUntitled() throws Exception {
    Windows windows = windows();
    DocumentController documents = windows.first().documents();
    documents.newDocument();
    Path a = file("a.txt", "a\n");
    windows.set.receiveHandoff(
        StartupRequest.handoff(
            List.of(new FileRequest(a)), false, null, null, null, null, null, null));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.labels().equals(List.of(a.toString()));
          }
        },
        "the handed file in place of Untitled 1");
    windows.settle("handoff");
  }

  @Test
  void aDirtyUntitledStays() throws Exception {
    Windows windows = windows();
    DocumentController documents = windows.first().documents();
    documents.newDocument();
    documents.activeEditor().type("x");
    Path a = file("a.txt", "a\n");
    windows.open(windows.first(), a);
    assertEquals(List.of("Untitled 1", a.toString()), documents.labels());
  }

  @Test
  void anEmptyNamedTabStays() throws Exception {
    Windows windows = windows();
    DocumentController documents = windows.first().documents();
    Path empty = file("empty.txt", "");
    windows.open(windows.first(), empty);
    Path a = file("a.txt", "a\n");
    windows.open(windows.first(), a);
    assertEquals(List.of(empty.toString(), a.toString()), documents.labels());
  }

  @Test
  void anUntitledBesideAnotherTabStays() throws Exception {
    Windows windows = windows();
    DocumentController documents = windows.first().documents();
    Path a = file("a.txt", "a\n");
    windows.open(windows.first(), a);
    documents.newDocument();
    Path b = file("b.txt", "b\n");
    windows.open(windows.first(), b);
    assertEquals(List.of(a.toString(), "Untitled 1", b.toString()), documents.labels());
  }

  @Test
  void aRestoreATabMoveAndNewKeepIt() throws Exception {
    Path a = file("a.txt", "a\n");
    Windows before = windows();
    SessionStore saved = store();
    before.first().startSession(saved, saved.load(), true);
    awaitTabs(before, 1);
    before.first().documents().closeAll(null);
    before.open(before.first(), a);
    open.remove(before);
    before.close();

    Windows windows = windows();
    DocumentController documents = windows.first().documents();
    documents.newDocument();
    SessionStore store = store();
    windows.first().startSession(store, store.load(), true);
    awaitTabs(windows, 2);
    assertEquals(List.of("Untitled 1", a.toString()), documents.labels());

    ApplicationController second = windows.second();
    second.documents().newDocument();
    Document moved = documents.documentOf(windows.view(windows.first()).tabs.get(1).input);
    assertSame(
        second,
        windows.set.moveDocument(
            windows.first(), moved, second, new WindowSet.Placement(1, null, null)));
    windows.settle("move");
    assertEquals(2, second.documents().count());

    second.documents().newDocument();
    assertEquals(3, second.documents().count());
  }
}
