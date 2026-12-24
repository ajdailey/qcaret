package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.view.SearchScope;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.document.Document;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A tab move that takes a window's last tab follows {@link LastTab} as a close of that tab: an
 * untitled document, or with {@code tabs.closeWindowWithLastTab} on the window closes.
 */
class EmptiedWindowTest {
  private static final WindowSet.Placement END =
      new WindowSet.Placement(Integer.MAX_VALUE, null, null);

  @TempDir Path temp;

  private Windows windows;
  private WindowSet set;
  private ApplicationController first;

  @BeforeEach
  void setUp() {
    windows = new Windows(temp, false);
    set = windows.set;
    first = windows.first();
  }

  @AfterEach
  void tearDown() throws Exception {
    windows.close();
  }

  private Document open(ApplicationController window, String name) throws Exception {
    windows.open(window, Files.writeString(temp.resolve(name), name, StandardCharsets.UTF_8));
    return window.documents().activeDocument();
  }

  private void option(boolean on) {
    if (on) {
      LastTabTest.closeWindowWithLastTab(set.settings());
    }
  }

  private void assertClosed(ApplicationController window) {
    assertFalse(set.windows().contains(window));
    assertTrue(windows.view(window).hidden);
    assertTrue(windows.view(window).disposed);
  }

  /** The window a move emptied: closed with the option on, else open with an untitled document. */
  private void assertEmptied(ApplicationController window, boolean option) {
    if (option) {
      assertClosed(window);
    } else {
      assertTrue(set.windows().contains(window));
      assertFalse(windows.view(window).hidden);
      assertTrue(Harness.lonePristine(window.documents()), window.documents().labels().toString());
    }
  }

  /** The user's report: a tab moved to a new window and dragged back left an empty window. */
  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void aTabDraggedOutAndBackFollowsTheRuleInEachWindowItLeft(boolean on) throws Exception {
    option(on);
    Document document = open(first, "a.txt");
    first.moveTabToNewWindow(windows.view(first).selected.input, 700, 10);
    windows.ui.runPending();
    ApplicationController second = windows.controllers.get(1);
    assertEmptied(first, on);
    assertEquals(new WindowGeometry.Request(700, 10, null, null), windows.geometries.get(0));

    ApplicationController back = on ? windows.second() : first;
    if (on) {
      open(back, "b.txt");
    }
    second.moveTab(windows.view(second).selected.input, back, 0);
    windows.ui.runPending();
    assertEmptied(second, on);
    assertEquals(on ? List.of(back) : List.of(first, second), set.windows());
    assertSame(document, back.documents().openDocuments().get(0));
    assertSame(back, set.target());
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void theRuleRunsAfterTheMoveReturnsAndTheTargetShowsTheTab(boolean on) throws Exception {
    option(on);
    Document document = open(first, "a.txt");
    ApplicationController second = windows.second();
    open(second, "b.txt");
    assertSame(second, set.moveDocument(first, document, second, END));
    assertTrue(set.windows().contains(first), "closed during the move");
    assertFalse(windows.view(first).hidden, "hidden during the move");
    assertEquals(0, first.documents().count(), "an untitled document during the move");
    assertSame(document, second.documents().activeDocument());
    windows.ui.runPending();
    assertEmptied(first, on);
    assertSame(document, second.documents().activeDocument());
    assertTrue(windows.view(second).notices.isEmpty(), windows.view(second).notices.toString());
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void aWindowWithSearchResultsAndAWorkspaceFollowsTheRule(boolean on) throws Exception {
    option(on);
    Document document = open(first, "found.txt");
    first.workspace().set(temp);
    first.search().run(SearchControllerTest.form("found", SearchScope.CURRENT_DOCUMENT, ""));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !first.search().running();
          }
        },
        "search ends");
    windows.settle("search");
    ApplicationController second = windows.second();
    set.moveDocument(first, document, second, END);
    windows.settle("the rule");
    assertEmptied(first, on);
    assertEquals(List.of(document), second.documents().openDocuments());
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void moveToNewWindowOnTheOnlyTabMovesIt(boolean on) throws Exception {
    option(on);
    Document document = open(first, "only.txt");
    WindowGeometry.Request bounds = new WindowGeometry.Request(100, 120, 800, 600);
    windows.view(first).bounds = bounds;
    windows.view(first).maximized = true;
    first.execute(CommandId.MOVE_TO_NEW_WINDOW);
    windows.ui.runPending();
    ApplicationController moved = windows.controllers.get(1);
    assertEmptied(first, on);
    assertEquals(on ? 1 : 2, set.windows().size());
    assertEquals(List.of(document), moved.documents().openDocuments());
    if (on) {
      assertEquals(bounds, windows.geometries.get(0));
      assertTrue(windows.maximized.get(0));
    } else {
      assertEquals(new WindowGeometry.Request(null, null, null, null), windows.geometries.get(0));
      assertFalse(windows.maximized.get(0));
    }
  }

  @Test
  void moveToNewWindowWithOtherTabsLeavesThePlacementToTheWindowSystem() throws Exception {
    option(true);
    open(first, "stays.txt");
    open(first, "moves.txt");
    windows.view(first).bounds = new WindowGeometry.Request(100, 120, 800, 600);
    first.execute(CommandId.MOVE_TO_NEW_WINDOW);
    windows.ui.runPending();
    assertEquals(2, set.windows().size());
    assertEquals(new WindowGeometry.Request(null, null, null, null), windows.geometries.get(0));
    assertFalse(windows.maximized.get(0));
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void aMoveThatLeavesATabAppliesNoRule(boolean on) throws Exception {
    option(on);
    Document moved = open(first, "a.txt");
    first.documents().newDocument();
    Document untitled = first.documents().activeDocument();
    ApplicationController second = windows.second();
    set.moveDocument(first, moved, second, END);
    windows.ui.runPending();
    assertEquals(List.of(first, second), set.windows());
    assertEquals(List.of(untitled), first.documents().openDocuments());
    assertFalse(windows.view(first).hidden);
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void aMoveRefusedDuringASaveLeavesTheSourceAsItWas(boolean on) throws Exception {
    option(on);
    Document document = open(first, "busy.txt");
    ApplicationController second = windows.second();
    first.documents().activeEditor().type("x");
    first.execute(CommandId.SAVE);
    assertNull(set.moveDocument(first, document, second, END));
    windows.settle("save");
    assertEquals(List.of(first, second), set.windows());
    assertEquals(List.of(document), first.documents().openDocuments());
    assertFalse(windows.view(first).hidden);
  }

  @ParameterizedTest
  @ValueSource(booleans = {false, true})
  void aTabMovedBackBeforeTheRuleRunsAppliesNone(boolean on) throws Exception {
    option(on);
    Document document = open(first, "a.txt");
    ApplicationController second = windows.second();
    open(second, "b.txt");
    set.moveDocument(first, document, second, END);
    set.moveDocument(second, document, first, END);
    windows.ui.runPending();
    assertEquals(List.of(first, second), set.windows());
    assertEquals(List.of(document), first.documents().openDocuments());
  }
}
