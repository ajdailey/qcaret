package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.view.ManualUiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ImageReadsTest {
  private static final Path HUNG = Path.of("mock").resolve("hung");
  private static final Path LOCAL = Path.of("mock").resolve("local");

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
  private final ImageReads reads = new ImageReads(new FileAnswers(turns, workers, ui));
  private final HeldReads held = new HeldReads();
  private final AtomicInteger hungReads = new AtomicInteger();

  /** Keeps the short patience, which the dispatcher ends at once, from a read that answers. */
  @BeforeEach
  void longPatience() {
    turns.setPatience(OpenTurns.PATIENCE, OpenTurns.PATIENCE);
  }

  @AfterEach
  void close() {
    held.release();
    workers.close();
  }

  /** Records a walk; reads under {@link #HUNG} hang. */
  private final class Recorder implements ImageReads.Walk {
    final List<Path> files;
    final CancellationToken token = new CancellationToken();
    final List<String> events = new ArrayList<String>();

    Recorder(Path... files) {
      this.files = List.of(files);
      reads.start(this.files, token, this);
    }

    @Override
    public void read(int index) {
      if (files.get(index).startsWith(HUNG)) {
        hungReads.incrementAndGet();
        held.run();
      }
    }

    @Override
    public void landed(int index) {
      events.add("landed " + index);
    }

    @Override
    public void skipped(int index) {
      events.add("skipped " + index);
    }

    @Override
    public void ended() {
      events.add("ended");
    }

    @Override
    public void answered() {
      events.add("answered");
    }

    void await(final String event) throws InterruptedException {
      assertTrue(
          ui.runUntil(
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return events.contains(event);
                }
              },
              Harness.BOUND),
          event + " in " + events);
    }
  }

  @Test
  void aHungFolderIsSkippedAfterItsPatienceAndReportedWhenItAnswers() throws Exception {
    Recorder first =
        new Recorder(HUNG.resolve("a.png"), HUNG.resolve("b.png"), LOCAL.resolve("c.png"));
    ui.runLongTimers();
    first.await("ended");
    assertEquals(List.of("skipped 0", "skipped 1", "landed 2", "ended"), first.events);
    Recorder second = new Recorder(LOCAL.resolve("c.png"), HUNG.resolve("a.png"));
    second.await("ended");
    assertEquals(List.of("landed 0", "skipped 1", "ended"), second.events);
    assertEquals(1, hungReads.get());
    assertEquals(1, turns.waiting());
    held.release();
    first.await("answered");
    second.await("answered");
  }

  /** Typing overtakes a render every pause: each new walk waits for the folder's one read. */
  @Test
  void overtakenWalksAddNoReadToAHungFolderAndEndOnce() throws Exception {
    List<Recorder> walks = new ArrayList<Recorder>();
    for (int i = 0; i < 20; i++) {
      Recorder walk = new Recorder(HUNG.resolve("a.png"));
      walks.add(walk);
      walk.token.cancel();
    }
    Recorder last = new Recorder(HUNG.resolve("a.png"));
    ui.runLongTimers();
    last.await("ended");
    assertEquals(1, hungReads.get());
    assertEquals(List.of("skipped 0", "ended"), last.events);
    for (Recorder walk : walks) {
      assertEquals(List.of("ended"), walk.events);
    }
    held.release();
    last.await("answered");
    assertEquals(List.of("ended"), walks.get(0).events);
  }
}
