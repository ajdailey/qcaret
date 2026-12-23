package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Which landed tab of a request {@link Opening} shows. */
class OpeningTest {
  private static Opening<String> request(int count) {
    Opening<String> opening = new Opening<String>(count, Opening.Source.COMMAND);
    for (int i = 0; i < count; i++) {
      assertEquals(i, opening.add());
    }
    return opening;
  }

  @Test
  void aBurstInAWindowWithTabsShowsOnlyTheLast() {
    Opening<String> opening = request(3);
    assertNull(opening.landed(0, "a", false));
    assertNull(opening.landed(1, "b", false));
    assertEquals("c", opening.landed(2, "c", false));
  }

  @Test
  void anEmptyWindowShowsTheFirstLandedThenTheLast() {
    Opening<String> opening = request(3);
    assertEquals("a", opening.landed(0, "a", true));
    assertNull(opening.landed(1, "b", false));
    assertEquals("c", opening.landed(2, "c", false));
  }

  @Test
  void loadsEndingInReverseStillEndOnTheLast() {
    Opening<String> opening = request(3);
    assertEquals("c", opening.landed(2, "c", true));
    assertNull(opening.landed(1, "b", false));
    assertNull(opening.landed(0, "a", false));
  }

  @Test
  void aFailedLastShowsTheLastThatOpenedOnceEveryFileEnded() {
    Opening<String> opening = request(3);
    assertNull(opening.unopened(2));
    assertNull(opening.landed(1, "b", false));
    assertEquals("b", opening.landed(0, "a", false));
  }

  @Test
  void aFailedLastEndingLastShowsTheLastThatOpened() {
    Opening<String> opening = request(3);
    assertNull(opening.landed(0, "a", false));
    assertNull(opening.landed(1, "b", false));
    assertEquals("b", opening.unopened(2));
  }

  @Test
  void anEarlierFailureChangesNothing() {
    Opening<String> opening = request(3);
    assertNull(opening.unopened(0));
    assertNull(opening.landed(1, "b", false));
    assertEquals("c", opening.landed(2, "c", false));
  }

  @Test
  void aRequestEndingOnAFileAnotherWindowShowsKeepsTheSelection() {
    Opening<String> opening = request(3);
    assertNull(opening.landed(0, "a", false));
    assertNull(opening.landed(1, "b", false));
    assertNull(opening.shownElsewhere(2));

    Opening<String> first = request(3);
    assertNull(first.shownElsewhere(2));
    assertNull(first.landed(1, "b", false));
    assertNull(first.landed(0, "a", false));
  }

  @Test
  void aWindowShowingNoneShowsTheFirstLandedWhenAnotherWindowShowsTheLast() {
    Opening<String> opening = request(2);
    assertNull(opening.shownElsewhere(1));
    assertEquals("a", opening.landed(0, "a", true));
  }

  @Test
  void aFailedLastStillFallsBackPastAFileAnotherWindowShows() {
    Opening<String> opening = request(3);
    assertNull(opening.landed(0, "a", false));
    assertNull(opening.shownElsewhere(1));
    assertEquals("a", opening.unopened(2));
  }

  @Test
  void aSingleOpenShowsItsTab() {
    Opening<String> opening = request(1);
    assertEquals("a", opening.landed(0, "a", false));
  }

  @Test
  void aRestoreShowsOnlyInAnEmptyWindowAndNamesTheLastRestored() {
    Opening<String> opening = new Opening<String>(0, Opening.Source.SESSION);
    assertEquals("a", opening.landed(opening.add(), "a", true));
    assertNull(opening.landed(opening.add(), "b", false));
    assertNull(opening.unopened(opening.add()));
    assertNull(opening.landed(opening.add(), "d", false));
    assertEquals("d", opening.lastLanded());
  }

  /** Lands each part in the given order, inserting each tab at {@link Opening#index}. */
  private static List<String> land(Opening<String> opening, List<String> tabs, int... order) {
    for (int part : order) {
      String tab = "f" + part;
      tabs.add(opening.index(part, tabs), tab);
      opening.placed(part, tab);
    }
    return tabs;
  }

  @Test
  void loadsEndingInReverseStillTakeTheRequestOrderAfterTheTabsOpenNow() {
    List<String> tabs = new ArrayList<String>(List.of("x", "y"));
    assertEquals(List.of("x", "y", "f0", "f1", "f2", "f3"), land(request(4), tabs, 3, 2, 1, 0));
  }

  @Test
  void loadsEndingInAnyOrderTakeTheRequestOrder() {
    assertEquals(
        List.of("f0", "f1", "f2", "f3", "f4"),
        land(request(5), new ArrayList<String>(), 2, 4, 0, 3, 1));
  }

  @Test
  void aFileWithoutANewTabLeavesTheOthersInOrder() {
    assertEquals(List.of("f0", "f2", "f3"), land(request(4), new ArrayList<String>(), 3, 0, 2));
  }

  @Test
  void aClosedTabIsSkipped() {
    Opening<String> opening = request(3);
    List<String> tabs = land(opening, new ArrayList<String>(), 0);
    tabs.remove("f0");
    tabs.add("other");
    assertEquals(List.of("other", "f1", "f2"), land(opening, tabs, 2, 1));
  }

  @Test
  void aSingleOpenAndARestoreAppend() {
    List<String> tabs = new ArrayList<String>(List.of("x"));
    assertEquals(1, request(1).index(0, tabs));
    Opening<String> restore = new Opening<String>(0, Opening.Source.SESSION);
    assertEquals(1, restore.index(restore.add(), tabs));
  }

  @Test
  void aRequestEndsOnceEveryFileEndedAndReportsItsSource() {
    Opening<String> opening = new Opening<String>(3, Opening.Source.LAUNCH);
    for (int i = 0; i < 3; i++) {
      opening.add();
    }
    assertEquals(Opening.Source.LAUNCH, opening.source());
    opening.landed(2, "c", false);
    assertFalse(opening.takeEnd());
    opening.unopened(0);
    opening.shownElsewhere(1);
    assertTrue(opening.takeEnd());
    assertFalse(opening.takeEnd());
  }

  @Test
  void aRestoreNeverEnds() {
    Opening<String> restore = new Opening<String>(0, Opening.Source.SESSION);
    restore.landed(restore.add(), "a", true);
    assertFalse(restore.takeEnd());
  }
}
