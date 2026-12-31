package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.view.ManualUiDispatcher;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The patience, the limit and the count of {@link OpenTurns}, with timers the test fires. */
class OpenTurnsTest {
  private final ManualUiDispatcher ui = new ManualUiDispatcher();
  private final OpenTurns turns = new OpenTurns(ui);
  private final List<String> events = new ArrayList<String>();

  @BeforeEach
  void setUp() {
    turns.setPatience(OpenTurns.PATIENCE, Duration.ofSeconds(6));
  }

  private OpenTurns.Turn take(final String name, OpenTurns.Patience patience) {
    OpenTurns.Turn turn =
        turns.turn(
            patience,
            new Runnable() {
              @Override
              public void run() {
                events.add("start " + name);
              }
            },
            new OpenTurns.Late() {
              @Override
              public void late() {
                events.add("late " + name);
              }
            });
    turn.take();
    return turn;
  }

  private void expire() {
    ui.runLongTimers();
    ui.runPending();
  }

  @Test
  void aFileWithoutAnAnswerIsLateOnceAndTheNextWaitIsShort() {
    OpenTurns.Patience patience = turns.patience();
    take("a", patience);
    assertEquals(List.of(5000), ui.longTimerDelays());
    expire();
    expire();
    assertEquals(List.of("start a", "late a"), events);
    assertEquals(1, turns.waiting());
    take("b", patience);
    assertEquals(List.of(6000), ui.longTimerDelays());
    take("c", turns.patience());
    assertEquals(List.of(6000, 5000), ui.longTimerDelays());
  }

  @Test
  void aFileThatAnswersStepByStepIsNotLate() {
    OpenTurns.Turn turn = take("a", turns.patience());
    turn.progress();
    expire();
    assertFalse(turn.late());
    turn.answered();
    expire();
    expire();
    assertFalse(turn.late());
    turn.end();
    assertEquals(0, turns.waiting());
    assertEquals(List.of(), ui.longTimerDelays());
  }

  @Test
  void aFileThatStopsAfterAStepIsLate() {
    OpenTurns.Turn turn = take("a", turns.patience());
    turn.progress();
    expire();
    expire();
    assertTrue(turn.late());
  }

  @Test
  void anAnswerPostedBeforeTheTimerRunsCountsAsInTime() {
    final OpenTurns.Turn turn = take("a", turns.patience());
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            turn.end();
          }
        });
    ui.runLongTimers();
    ui.runPending();
    assertEquals(List.of("start a"), events);
  }

  @Test
  void atTheLimitOneFileHoldsTheOthersUntilAnyFileEnds() {
    List<OpenTurns.Turn> taken = new ArrayList<OpenTurns.Turn>();
    OpenTurns.Patience patience = turns.patience();
    for (int i = 0; i < OpenTurns.MAX_WAITING + 6; i++) {
      taken.add(take("f" + i, patience));
    }
    assertEquals(OpenTurns.MAX_WAITING, events.size());
    expire();
    assertEquals(OpenTurns.MAX_WAITING, turns.waiting());
    assertTrue(events.contains("start f64"));
    assertFalse(events.contains("start f65"));
    expire();
    expire();
    assertEquals(OpenTurns.MAX_WAITING, turns.waiting());
    assertFalse(events.contains("late f64"));

    taken.get(0).end();
    expire();
    assertTrue(events.contains("late f64"));
    assertTrue(events.contains("start f65"));
    assertFalse(events.contains("start f66"));
    taken.get(65).end();
    assertTrue(events.contains("start f66"));
    for (OpenTurns.Turn turn : taken) {
      turn.end();
    }
    assertEquals(0, turns.waiting());
  }

  @Test
  void anAbandonedFileCountsUntilItsWorkerEndsAndAQueuedOneNeverStarts() {
    OpenTurns.Turn turn = take("a", turns.patience());
    turn.abandon();
    assertEquals(1, turns.waiting());
    expire();
    assertEquals(List.of("start a"), events);
    turn.end();
    turn.end();
    assertEquals(0, turns.waiting());
    List<OpenTurns.Turn> taken = new ArrayList<OpenTurns.Turn>();
    for (int i = 0; i < OpenTurns.MAX_WAITING + 1; i++) {
      taken.add(take("f" + i, turns.patience()));
    }
    taken.get(OpenTurns.MAX_WAITING).abandon();
    taken.get(0).end();
    assertFalse(events.contains("start f64"));
  }
}
