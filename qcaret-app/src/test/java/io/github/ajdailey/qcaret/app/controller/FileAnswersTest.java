package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.view.ManualUiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

class FileAnswersTest {
  private static final Runnable NOTHING =
      new Runnable() {
        @Override
        public void run() {}
      };

  private final ManualUiDispatcher ui = new ManualUiDispatcher();
  private final Workers workers =
      new Workers(
          1,
          new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
              throw new AssertionError(error);
            }
          });
  private final OpenTurns turns = new OpenTurns(ui);
  private final FileAnswers answers = new FileAnswers(turns, workers, ui);
  private final List<String> outcomes = new ArrayList<String>();
  private final FileAnswers.Answer recorder =
      new FileAnswers.Answer() {
        @Override
        public void answered(boolean late) {
          outcomes.add(late ? "late" : "answered");
        }

        @Override
        public void unanswered(boolean tried) {
          outcomes.add("unanswered");
        }
      };

  @AfterEach
  void close() {
    workers.close();
  }

  private void awaitOutcomes(final String... expected) throws InterruptedException {
    assertTrue(
        ui.runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return outcomes.size() == expected.length;
              }
            },
            Harness.BOUND));
    assertEquals(List.of(expected), outcomes);
  }

  @Test
  void aReadThatAnswersIsNotLate() throws Exception {
    answers.ask(answers.patience(), NOTHING, recorder);
    awaitOutcomes("answered");
  }

  @Test
  void aReadWithoutAnAnswerIsGivenUpAndItsLateAnswerStillArrives() throws Exception {
    HeldReads held = new HeldReads();
    answers.setBeforeRead(held);
    answers.ask(answers.patience(), NOTHING, recorder);
    ui.runLongTimers();
    awaitOutcomes("unanswered");
    assertEquals(1, turns.waiting());
    held.release();
    awaitOutcomes("unanswered", "late");
    assertEquals(0, turns.waiting());
  }

  @Test
  void closedWorkersGiveUpAtOnce() {
    workers.close();
    answers.ask(answers.patience(), NOTHING, recorder);
    assertEquals(List.of("unanswered"), outcomes);
    assertEquals(0, turns.waiting());
  }
}
