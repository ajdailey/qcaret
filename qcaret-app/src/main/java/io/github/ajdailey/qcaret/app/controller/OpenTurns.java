package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Bounds the files that do not answer, such as those on a network share that hangs, over all
 * windows; one per {@link WindowSet}. Java cannot end a system call that hangs, so its worker stays
 * until the system answers. Each access to a user's file takes a {@link Turn}: an open, a restored
 * buffer. A file without an answer for its {@link Patience} is late: {@link Late#late} runs once,
 * the request goes on, and the file delivers when it answers.
 *
 * <p>The JDK backs blocked virtual threads with at most 256 platform threads, and with all of them
 * blocked the whole program stops. The files running or late, over all windows, bound the workers:
 *
 * <ul>
 *   <li>Turns start side by side up to {@link #MAX_WAITING}, then one at a time, each for its
 *       patience, those last that lie where nothing answered ({@link SilentFolders}).
 *   <li>From {@link #MAX_BACKGROUND} on, a file the user did not ask for is not tried when it lies
 *       where nothing answered or is not known.
 *   <li>From {@link #MAX_ALL} on, no file is tried.
 * </ul>
 *
 * <p>{@link Late#notTried} runs in place of the start of a file that is not tried.
 *
 * <p>Confined to the UI thread apart from {@link Turn#progress} and {@link Turn#answered}.
 */
final class OpenTurns {
  /** The wait for the first file of a request that does not answer. */
  static final Duration PATIENCE = Duration.ofSeconds(5);

  /** The wait for each file after one that did not answer. */
  static final Duration LATER_PATIENCE = Duration.ofMillis(250);

  /** The files running or late, over all windows, from which turns start one at a time. */
  static final int MAX_WAITING = 64;

  /** The files running or late past which a silent folder gets no background worker. */
  static final int MAX_BACKGROUND = 128;

  /** The files running or late past which none is tried. */
  static final int MAX_ALL = 200;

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

  /** Receives on the UI thread that a request goes on without a file; at most one call. */
  interface Late {
    /** The file did not answer in time; the request goes on without it. */
    void late();

    /** Too many files do not answer: no worker started, and none will. */
    void notTried();
  }

  /**
   * What the files of one request share: the patience, long for the first late one, then short,
   * whether the user asked for them, and the folders where nothing answered.
   */
  static final class Patience {
    private final Duration first;
    private final Duration later;
    private final boolean background;
    private final SilentFolders folders = new SilentFolders();
    private boolean unanswered;
    private int notTried;

    private Patience(Duration first, Duration later, boolean background) {
      this.background = background;
      this.first = first;
      this.later = later;
    }

    /** Returns the wait for the request's next file. */
    int millis() {
      return (int) (unanswered ? later : first).toMillis();
    }

    /** Reports whether nothing answered where a file lies ({@link SilentFolders}). */
    boolean silent(Path file) {
      return folders.silent(file);
    }

    /** Counts the request's files that were not tried. */
    int notTried() {
      return notTried;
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
    private final Path file;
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

    private Turn(Path file, Patience patience, Runnable start, Late late) {
      this.file = file;
      this.patience = patience;
      this.start = start;
      this.late = late;
    }

    /**
     * Starts the file's worker now, or once the limit allows. {@link #end} can run before this
     * returns; {@link Late} cannot.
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

    private void answers() {
      if (file != null) {
        patience.folders.answered(file);
      }
    }

    /** The file's worker ended, or the turn never started one. */
    void end() {
      switch (state) {
        case QUEUED -> queue.remove(this);
        case RUNNING -> {
          running--;
          answers();
        }
        case LATE -> {
          waiting--;
          answers();
        }
        default -> {
          return;
        }
      }
      state = State.ENDED;
      ui.cancelTimer(timer);
      pump();
      tellRoom();
    }
  }

  private final UiDispatcher ui;
  private final Deque<Turn> queue = new ArrayDeque<Turn>();

  private final List<Runnable> waitingForRoom = new ArrayList<Runnable>();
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

  /** Creates the patience of a request of the user's. */
  Patience patience() {
    return new Patience(first, later, false);
  }

  /** Creates the patience of a request the user did not make, such as a session's. */
  Patience backgroundPatience() {
    return new Patience(first, later, true);
  }

  /** Replaces {@link #PATIENCE} and {@link #LATER_PATIENCE} from now on; for tests. */
  void setPatience(Duration first, Duration later) {
    this.first = first;
    this.later = later;
  }

  /**
   * Creates a turn; {@link Turn#take} starts it.
   *
   * @param file the file, or null when it is not known
   * @param patience the request's patience
   * @param start starts the file's worker on the UI thread; it must lead to one {@link Turn#end}
   * @param late runs when the file does not answer in time or is not tried
   * @return the turn
   */
  Turn turn(Path file, Patience patience, Runnable start, Late late) {
    return new Turn(file, patience, start, late);
  }

  /** Starts queued turns while the limits allow. */
  private void pump() {
    if (pumping) {
      return;
    }
    pumping = true;
    try {
      while (!queue.isEmpty() && (running == 0 || running + waiting < MAX_WAITING)) {
        Turn next = next();
        if (mayTry(next)) {
          next.state = State.RUNNING;
          running++;
          ui.timerExec(next.patience.millis(), next.timer);
          next.start.run();
        } else {
          refuse(next);
        }
      }
    } finally {
      pumping = false;
    }
  }

  /** Takes the first queued turn whose file does not lie where nothing answers, else the first. */
  private Turn next() {
    for (Turn turn : queue) {
      if (turn.file == null || !turn.patience.silent(turn.file)) {
        queue.remove(turn);
        return turn;
      }
    }
    return queue.remove();
  }

  private boolean mayTry(Turn turn) {
    int held = running + waiting;
    boolean suspect = turn.file == null || turn.patience.silent(turn.file);
    return held < (turn.patience.background && suspect ? MAX_BACKGROUND : MAX_ALL);
  }

  /**
   * Runs a task on a later UI turn once fewer than {@link #MAX_BACKGROUND} files run or are late.
   */
  void whenRoom(Runnable task) {
    waitingForRoom.add(task);
    tellRoom();
  }

  private void tellRoom() {
    if (running + waiting < MAX_BACKGROUND) {
      for (Runnable task : waitingForRoom) {
        ui.asyncExec(task);
      }
      waitingForRoom.clear();
    }
  }

  private void refuse(final Turn turn) {
    turn.state = State.ENDED;
    turn.patience.notTried++;
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            turn.late.notTried();
          }
        });
  }

  private void expire(Turn turn) {
    if (turn.state != State.RUNNING || turn.answered) {
      return;
    }
    long steps = turn.steps.get();
    if (steps != turn.seen) {
      turn.seen = steps;
      ui.timerExec((int) turn.patience.first.toMillis(), turn.timer);
    } else {
      turn.patience.unanswered();
      goOnWithout(turn);
      try {
        turn.late.late();
      } finally {
        pump();
      }
    }
  }

  private void goOnWithout(Turn turn) {
    ui.cancelTimer(turn.timer);
    turn.state = State.LATE;
    running--;
    waiting++;
    if (turn.file != null) {
      turn.patience.folders.late(turn.file);
    }
  }

  /** Counts the late files. */
  int waiting() {
    return waiting;
  }
}
