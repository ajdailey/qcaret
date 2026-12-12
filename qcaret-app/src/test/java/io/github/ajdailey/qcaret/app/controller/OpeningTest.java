package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** Which landed tab of a request {@link Opening} shows. */
class OpeningTest {
  private static Opening<String> request(int count) {
    Opening<String> opening = new Opening<String>(count);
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
    Opening<String> opening = new Opening<String>(0);
    assertEquals("a", opening.landed(opening.add(), "a", true));
    assertNull(opening.landed(opening.add(), "b", false));
    assertNull(opening.unopened(opening.add()));
    assertNull(opening.landed(opening.add(), "d", false));
    assertEquals("d", opening.lastLanded());
  }
}
