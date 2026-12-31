package io.github.ajdailey.qcaret.app.view;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class NoticeQueueTest {
  private final ManualUiDispatcher ui = new ManualUiDispatcher();
  private final List<String> line = new ArrayList<String>();
  private final NoticeQueue queue = new NoticeQueue(ui, recorder(line));

  private static NoticeQueue.Line recorder(final List<String> shown) {
    return new NoticeQueue.Line() {
      @Override
      public void show(String text) {
        shown.add(text);
      }
    };
  }

  @Test
  void noticesShowInArrivalOrderEachForItsFullTime() {
    queue.add("one");
    queue.add("two");
    queue.add("three");
    assertEquals(List.of("one"), line);
    assertEquals(List.of("two", "three"), queue.waiting());
    for (String expected : List.of("one", "two", "three")) {
      assertEquals(expected, queue.showing());
      assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
      ui.runLongTimers();
    }
    assertEquals(List.of("one", "two", "three", ""), line);
    assertNull(queue.showing());
    assertEquals(List.of(), ui.longTimerDelays());
  }

  @Test
  void aRepeatOfAShowingOrWaitingNoticeIsNotAddedAgain() {
    queue.add("one");
    queue.add("two");
    queue.add("one");
    queue.add("two");
    assertEquals(List.of("two"), queue.waiting());
    ui.runLongTimers();
    ui.runLongTimers();
    assertEquals(List.of("one", "two", ""), line);
  }

  @Test
  void aRepeatOfTheOnlyNoticeRestartsItsTime() {
    queue.add("one");
    queue.add("one");
    assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
    assertEquals(List.of("one"), line);
    ui.runLongTimers();
    assertEquals(List.of("one", ""), line);
  }

  @Test
  void pastTheBoundTheOldestWaitingNoticeIsDropped() {
    queue.add("showing");
    List<String> expected = new ArrayList<String>();
    for (int i = 0; i <= NoticeQueue.MAX_WAITING; i++) {
      queue.add("waiting " + i);
      expected.add("waiting " + i);
    }
    expected.remove(0);
    assertEquals(expected, queue.waiting());
    assertEquals("showing", queue.showing());
  }

  @Test
  void emptyAndNullNoticesAreIgnored() {
    queue.add("");
    queue.add(null);
    assertEquals(List.of(), line);
    assertEquals(List.of(), ui.longTimerDelays());
  }

  @Test
  void endRemovesAWaitingNoticeOrMovesPastTheShowingOne() {
    queue.add("one");
    queue.add("two");
    queue.add("three");
    queue.end("two");
    assertEquals(List.of("three"), queue.waiting());
    queue.end("one");
    assertEquals("three", queue.showing());
    assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
    queue.end("absent");
    assertEquals(List.of("one", "three"), line);
  }

  @Test
  void clearRemovesEveryNoticeAndClearsTheLine() {
    queue.add("one");
    queue.add("two");
    queue.clear();
    assertEquals(List.of("one", ""), line);
    assertNull(queue.showing());
    assertEquals(List.of(), queue.waiting());
    assertEquals(List.of(), ui.longTimerDelays());
  }

  @Test
  void aNoticeShownNowPutsAQueuedOneBackFirstForItsFullTime() {
    queue.add("startup");
    queue.add("later");
    queue.showNow("action");
    assertEquals("action", queue.showing());
    assertEquals(List.of("startup", "later"), queue.waiting());
    assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
    ui.runLongTimers();
    assertEquals("startup", queue.showing());
    assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
    ui.runLongTimers();
    ui.runLongTimers();
    assertEquals(List.of("startup", "action", "startup", "later", ""), line);
  }

  @Test
  void aNoticeShownNowReplacesAnEarlierOneShownNow() {
    queue.add("startup");
    queue.showNow("first action");
    queue.showNow("second action");
    assertEquals("second action", queue.showing());
    assertEquals(List.of("startup"), queue.waiting());
  }

  @Test
  void aNoticeShownNowLeavesTheWaitingOnesOnce() {
    queue.add("one");
    queue.add("two");
    queue.showNow("two");
    assertEquals("two", queue.showing());
    assertEquals(List.of("one"), queue.waiting());
    queue.showNow("two");
    assertEquals(List.of("one"), queue.waiting());
    assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
  }

  @Test
  void aNoticePutBackPastTheBoundDropsTheNewestWaiting() {
    queue.add("showing");
    List<String> expected = new ArrayList<String>();
    expected.add("showing");
    for (int i = 0; i < NoticeQueue.MAX_WAITING; i++) {
      queue.add("waiting " + i);
      expected.add("waiting " + i);
    }
    expected.remove(expected.size() - 1);
    queue.showNow("action");
    assertEquals(expected, queue.waiting());
  }

  /** A theme rebuild moves the queue to the new window's line without restarting the time. */
  @Test
  void aMovedQueueShowsOnTheNewLineWithItsTimeAndOrderKept() {
    queue.add("one");
    queue.add("two");
    List<String> next = new ArrayList<String>();
    queue.moveTo(recorder(next));
    assertEquals(List.of("one"), next);
    assertEquals(List.of(NoticeQueue.SHOW_MILLIS), ui.longTimerDelays());
    ui.runLongTimers();
    ui.runLongTimers();
    assertEquals(List.of("one", "two", ""), next);
    assertEquals(List.of("one"), line);
  }

  @Test
  void aRestingTextShowsWheneverNoNoticeDoes() {
    queue.rest("resting");
    queue.add("one");
    queue.rest("resting now");
    assertEquals(List.of("resting", "one"), line);
    ui.runLongTimers();
    queue.showNow("two");
    queue.clear();
    queue.rest("");
    assertEquals(List.of("resting", "one", "resting now", "two", "resting now", ""), line);
    assertNull(queue.showing());
  }
}
