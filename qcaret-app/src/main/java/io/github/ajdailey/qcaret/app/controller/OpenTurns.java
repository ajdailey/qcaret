package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounds the files that do not answer, such as those on a network share that hangs, over all
 * windows; one per {@link WindowSet}. Java cannot end a system call that hangs, so its worker stays
 * until the system answers. Each access to a user's file takes a {@link Turn}: an open, a restored
 * buffer. A file without an answer for its {@link Patience} is late: {@link Late#late} runs once,
 * the request goes on, and the file delivers when it answers.
 *
 * <p>With {@link #MAX_WAITING} files late, turns start one at a time, and the one that does not
 * answer is not late: it holds the turns behind it until it or another file ends. The JDK backs
 * blocked virtual threads with at most 256 platform threads, and saves and recovery files need some
 * of them.
 *
 * <p>Confined to the UI thread apart from {@link Turn#progress} and {@link Turn#answered}.
 */
final class OpenTurns {
  /** The wait for the first file of a request that does not answer. */
  static final Duration PATIENCE = Duration.ofSeconds(5);

  /** The wait for each file after one that did not answer. */
  static final Duration LATER_PATIENCE = Duration.ofMillis(250);

  /** Most files late at once, over all windows. */
  static final int MAX_WAITING = 64;

  /** Validates a user file's path on a worker. */
  interface Resolver {
    /**
     * Resolves a user file.
     *
     * @param path the path as requested
     * @return its real path
     * @throws IOException when the path is rejected
     */
    Path resolve(Path path) throws IOException;
  }

  /** Receives the end of a file's patience on the UI thread. */
  interface Late {
    /** The file did not answer in time; the request goes on without it. */
    void late();
  }

  /** The patience the files of one request share: long for the first late one, then short. */
  static final class Patience {
    private final Duration first;
    private final Duration later;
    private boolean unanswered;

    private Patience(Duration first, Duration later) {
      this.first = first;
      this.later = later;
    }

    /** Returns the wait for the request's next file. */
    int millis() {
      return (int) (unanswered ? later : first).toMillis();
    }

    /** Records a file that did not answer: the waits after it are short. */
    void unanswered() {
      unanswered = true;
    }
  }

  private enum State {
    QUEUED,
    RUNNING,
    LATE,
    ENDED
  }

  /** One file's turn, from its start until its worker ends. */
  final class Turn {
    private final Patience patience;
    private final Runnable start;
    private final Late late;
    private final Runnable timer =
        new Runnable() {
          @Override
          public void run() {
            // An answer already posted runs first.
            ui.asyncExec(expired);
          }
        };
    private final Runnable expired =
        new Runnable() {
          @Override
          public void run() {
            expire(Turn.this);
          }
        };
    private State state = State.QUEUED;
    private final AtomicLong steps = new AtomicLong();
    private volatile boolean answered;
    private long seen;

    private Turn(Patience patience, Runnable start, Late late) {
      this.patience = patience;
      this.start = start;
      this.late = late;
    }

    /**
     * Starts the file's worker now, or once the limit allows. {@link #end} can run before this
     * returns.
     */
    void take() {
      queue.add(this);
      pump();
    }

    /** Restarts the patience: the file answered a step. Callable from any thread. */
    void progress() {
      steps.incrementAndGet();
    }

    /** Ends the patience: every read of the file returned. Callable from any thread. */
    void answered() {
      answered = true;
    }

    /** Reports whether the request went on without the file. */
    boolean late() {
      return state == State.LATE;
    }

    /**
     * Gives up the wait: a queued turn never starts, and a running one stops holding the turns
     * behind it. {@link Late#late} does not run.
     */
    void abandon() {
      if (state == State.QUEUED) {
        end();
      } else if (state == State.RUNNING) {
        goOnWithout(this);
        pump();
      }
    }

    /** The file's worker ended, or the turn never started one. */
    void end() {
      switch (state) {
        case QUEUED -> queue.remove(this);
        case RUNNING -> running--;
        case LATE -> waiting--;
        default -> {
          return;
        }
      }
      state = State.ENDED;
      ui.cancelTimer(timer);
      pump();
    }
  }

  private final UiDispatcher ui;
  private final Deque<Turn> queue = new ArrayDeque<Turn>();
  private int running;
  private int waiting;
  private boolean pumping;
  private Duration first = PATIENCE;
  private Duration later = LATER_PATIENCE;
  private Resolver resolver = SafePaths::userFile;

  /**
   * Creates the turns.
   *
   * @param ui runs the timers
   */
  OpenTurns(UiDispatcher ui) {
    this.ui = ui;
  }

  /** Returns what resolves a path: {@link SafePaths#userFile} outside tests. */
  Resolver resolver() {
    return resolver;
  }

  /** Replaces {@link #resolver}; for tests. */
  void setResolver(Resolver value) {
    resolver = value;
  }

  /** Creates the patience of one request. */
  Patience patience() {
    return new Patience(first, later);
  }

  /** Replaces {@link #PATIENCE} and {@link #LATER_PATIENCE} from now on; for tests. */
  void setPatience(Duration first, Duration later) {
    this.first = first;
    this.later = later;
  }

  /**
   * Creates a turn; {@link Turn#take} starts it.
   *
   * @param patience the request's patience
   * @param start starts the file's worker on the UI thread; it must lead to one {@link Turn#end}
   * @param late runs when the file does not answer in time
   * @return the turn
   */
  Turn turn(Patience patience, Runnable start, Late late) {
    return new Turn(patience, start, late);
  }

  /** Starts queued turns in order while the limit allows. */
  private void pump() {
    if (pumping) {
      return;
    }
    pumping = true;
    try {
      while (!queue.isEmpty() && (running == 0 || running + waiting < MAX_WAITING)) {
        Turn next = queue.remove();
        next.state = State.RUNNING;
        running++;
        ui.timerExec(next.patience.millis(), next.timer);
        next.start.run();
      }
    } finally {
      pumping = false;
    }
  }

  private void expire(Turn turn) {
    if (turn.state != State.RUNNING || turn.answered) {
      return;
    }
    long steps = turn.steps.get();
    if (steps != turn.seen) {
      turn.seen = steps;
      ui.timerExec((int) turn.patience.first.toMillis(), turn.timer);
    } else if (waiting >= MAX_WAITING) {
      ui.timerExec((int) turn.patience.later.toMillis(), turn.timer);
    } else {
      turn.patience.unanswered();
      goOnWithout(turn);
      turn.late.late();
      pump();
    }
  }

  private void goOnWithout(Turn turn) {
    ui.cancelTimer(turn.timer);
    turn.state = State.LATE;
    running--;
    waiting++;
  }

  /** Counts the late files. */
  int waiting() {
    return waiting;
  }
}
