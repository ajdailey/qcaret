package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.FileBaseline;
import io.github.ajdailey.qcaret.core.io.FileStamp;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import io.github.ajdailey.qcaret.core.watch.CheckSlots;
import io.github.ajdailey.qcaret.core.watch.FileCheck;
import io.github.ajdailey.qcaret.core.watch.FileMonitor;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Checks the files of one window's open documents for changes by other programs. A {@link
 * FileMonitor} names the files due; each runs {@link FileCheck} for its {@link Watch}es, on the
 * path the user opened, in one of the {@link CheckSlots} and posts what differs from the watch's
 * baseline to the {@link Listener} on the UI thread.
 *
 * <p>DO NOT check one file after another on one thread: a file on a drive that does not answer
 * would stop the checks of all others. A file has one check at a time; one due meanwhile runs once
 * after it.
 *
 * <p>Each watch has a generation. {@link #pause}, {@link #resume} and {@link #accept} raise it on
 * the UI thread; a result checked against an older generation is dropped and the file is checked
 * again, so a check that overlaps a save or a reload never reports the document's own write. A
 * paused watch is not checked. A file that cannot be read is logged at DEBUG and checked again at
 * the next poll.
 *
 * <p>A directory event wakes a check while another program is still writing, and a truncate and a
 * write are separate events, so a changed file is reported once its stamp holds for {@value
 * #QUIET_MILLIS} ms. One write then asks or reloads once. A file still changing after {@value
 * #QUIET_ATTEMPTS} waits is reported as it stands, so a log that never stops growing still shows.
 */
final class ExternalChanges {
  private static final Logger LOG = LoggerFactory.getLogger(ExternalChanges.class);

  /** Milliseconds a changed file's stamp must hold before the change is reported. */
  static final long QUIET_MILLIS = 100;

  /** Waits for a changed file to go quiet before it is reported anyway. */
  static final int QUIET_ATTEMPTS = 5;

  /** Receives the results of the current generation on the UI thread. */
  interface Listener {
    /**
     * A check found other bytes, no file, the same bytes under a newer stamp, or a missing file
     * back.
     *
     * @param watch the watch
     * @param result what the check found
     */
    void found(Watch watch, FileCheck.Result result);
  }

  /** One document's file as the checks see it. */
  static final class Watch {
    private volatile Path path;
    private volatile FileBaseline baseline;
    private final AtomicLong generation = new AtomicLong();
    private volatile boolean paused;
    private volatile boolean missing;

    private Watch(Path path, FileBaseline baseline) {
      this.path = path;
      this.baseline = baseline;
    }

    /** Returns the path the user opened. */
    Path path() {
      return path;
    }

    /** Returns what the document last matched, or null when no file existed. */
    FileBaseline baseline() {
      return baseline;
    }

    /** Marks the file missing; a missing file is not reported missing again. */
    void setMissing(boolean value) {
      missing = value;
    }
  }

  private final Workers workers;
  private final UiDispatcher ui;
  private final long quietMillis;
  private final Listener listener;
  private final FileMonitor monitor;
  private final List<Watch> watches = new CopyOnWriteArrayList<Watch>();
  private final CancellationToken token = new CancellationToken();
  private final AtomicLong passes = new AtomicLong();
  private final ReentrantLock lock = new ReentrantLock();

  /** The files being checked, until the change is reported; guarded by {@link #lock}. */
  private final Set<Path> checking = new HashSet<Path>();

  /** The files due again while they are checked; guarded by {@link #lock}. */
  private final Map<Path, Pass> dueAgain = new HashMap<Path, Pass>();

  private volatile CheckSlots slots;

  /** Runs on the worker before a file is read; a test seam, null otherwise. */
  private volatile Consumer<Path> beforeCheck;

  ExternalChanges(
      Workers workers, UiDispatcher ui, long pollMillis, OsTraits system, Listener listener) {
    this(workers, ui, pollMillis, QUIET_MILLIS, system, listener);
  }

  /**
   * Creates the checks.
   *
   * @param workers starts the monitor's thread and the checks
   * @param ui receives the results
   * @param pollMillis interval between checks of every open file
   * @param quietMillis how long a changed file's stamp must hold
   * @param system decides whether the monitor registers directories with a {@code WatchService}
   * @param listener receives the results
   */
  ExternalChanges(
      Workers workers,
      UiDispatcher ui,
      long pollMillis,
      long quietMillis,
      OsTraits system,
      Listener listener) {
    this.workers = workers;
    this.slots = new CheckSlots(workers);
    this.ui = ui;
    this.quietMillis = quietMillis;
    this.listener = listener;
    this.monitor =
        new FileMonitor(
            workers,
            pollMillis,
            system.watchServiceByDefault(),
            new FileMonitor.Listener() {
              @Override
              @WorkerThread
              public void check(List<Path> files) {
                checkFiles(files);
              }
            });
  }

  /** Shares the slots with the other windows; before the first {@link #watch}. */
  void setSlots(CheckSlots value) {
    slots = value;
  }

  void setBeforeCheck(Consumer<Path> hook) {
    beforeCheck = hook;
  }

  /** Sets the interval between checks of every open file ({@code file.pollSeconds}). */
  void setPollMillis(long pollMillis) {
    monitor.setPollMillis(pollMillis);
  }

  /** Starts checking a file against a baseline, null when no file exists yet. */
  Watch watch(Path path, FileBaseline baseline) {
    Watch watch = new Watch(path, baseline);
    watches.add(watch);
    monitor.watch(path);
    return watch;
  }

  /** Stops checking a watch's file. */
  void unwatch(Watch watch) {
    if (watches.remove(watch)) {
      watch.generation.incrementAndGet();
      monitor.unwatch(watch.path);
    }
  }

  /** Stops checking while the document writes or reads its file; results in flight are dropped. */
  void pause(Watch watch) {
    watch.paused = true;
    watch.generation.incrementAndGet();
  }

  /** Checks again against a new path and baseline, after a save or a reload. */
  void resume(Watch watch, Path path, FileBaseline baseline) {
    if (!path.equals(watch.path) && watches.contains(watch)) {
      monitor.watch(path);
      monitor.unwatch(watch.path);
    }
    watch.path = path;
    watch.baseline = baseline;
    watch.missing = false;
    watch.paused = false;
    watch.generation.incrementAndGet();
  }

  /** Takes a newer baseline the document has not loaded: same bytes, or a change the user kept. */
  void accept(Watch watch, FileBaseline baseline) {
    watch.baseline = baseline;
    watch.generation.incrementAndGet();
  }

  /** Checks every file now, as on window activation. */
  void checkAll() {
    monitor.checkAll();
  }

  /** Checks one watch's file now. */
  void check(Watch watch) {
    monitor.check(watch.path);
  }

  /**
   * Cancels the directory watches at or under a directory until {@link #resumeDirectories}; see
   * {@link FileMonitor#suspend}.
   */
  @WorkerThread
  void suspendDirectories(Path root) {
    monitor.suspend(root);
  }

  /** Ends one {@link #suspendDirectories}. */
  void resumeDirectories(Path root) {
    monitor.resume(root);
  }

  /** Counts the directories registered for events; for tests. */
  int watchedDirectories() {
    return monitor.watchedDirectories();
  }

  /** Stops every check. */
  void close() {
    token.cancel();
    monitor.close();
    watches.clear();
  }

  /** Reports whether the monitor's thread runs; for tests. */
  boolean running() {
    return monitor.running();
  }

  /**
   * Counts the finished checks of the files due together; for tests. Of several due while a file is
   * checked only the last counts, once the check that covers them all ended.
   */
  long passes() {
    return passes.get();
  }

  /** The files due together; counts a pass once each was checked. */
  private final class Pass {
    private final AtomicInteger left;

    Pass(int files) {
      left = new AtomicInteger(files);
    }

    void ended() {
      if (left.decrementAndGet() == 0) {
        passes.incrementAndGet();
      }
    }
  }

  @WorkerThread
  private void checkFiles(List<Path> files) {
    Pass pass = new Pass(files.size());
    for (Path file : files) {
      due(file, pass);
    }
  }

  /** Checks a file now, or once more after the check that runs. */
  private void due(Path file, Pass pass) {
    lock.lock();
    try {
      if (!checking.add(file)) {
        dueAgain.put(file, pass);
        return;
      }
    } finally {
      lock.unlock();
    }
    start(file, pass);
  }

  private void start(final Path file, final Pass pass) {
    slots.submit(
        file,
        new Runnable() {
          @Override
          @WorkerThread
          public void run() {
            checkFile(file, pass);
          }
        });
  }

  /** Ends a file's check and starts the one due meanwhile. */
  private void ended(Path file, Pass pass) {
    pass.ended();
    Pass next;
    lock.lock();
    try {
      next = dueAgain.remove(file);
      if (next == null) {
        checking.remove(file);
      }
    } finally {
      lock.unlock();
    }
    if (next != null) {
      start(file, next);
    }
  }

  /** Checks a file for each of its watches; a changed one is reported once it goes quiet. */
  @WorkerThread
  private void checkFile(Path file, Pass pass) {
    List<Found> changed = new ArrayList<Found>();
    boolean settles = false;
    try {
      for (Watch watch : watches) {
        if (watch.paused || !file.equals(watch.path)) {
          continue;
        }
        long generation = watch.generation.get();
        Found found = check(new Found(watch, generation, watch.baseline, null));
        if (found == null) {
          return;
        }
        if (found.result() == null) {
          continue;
        }
        if (found.result().state() == FileCheck.State.CHANGED) {
          changed.add(found);
        } else {
          post(found);
        }
      }
      settles = !changed.isEmpty() && settleLater(file, changed, 1, pass);
    } finally {
      if (!settles) {
        ended(file, pass);
      }
    }
  }

  /** Starts a wait for a changed file on a worker of its own, which holds no slot. */
  private boolean settleLater(
      final Path file, final List<Found> changed, final int attempt, final Pass pass) {
    return workers.tryStart(
        Workers.Kind.WATCH,
        new Runnable() {
          @Override
          public void run() {
            settle(file, changed, attempt, pass);
          }
        });
  }

  /** Waits for a changed file to go quiet, then looks at it again in a slot. */
  @WorkerThread
  private void settle(
      final Path file, final List<Found> changed, final int attempt, final Pass pass) {
    if (!monitor.pause(quietMillis) || token.isCanceled()) {
      ended(file, pass);
      return;
    }
    slots.submit(
        file,
        new Runnable() {
          @Override
          @WorkerThread
          public void run() {
            settled(file, changed, attempt, pass);
          }
        });
  }

  /** Reports a changed file that is quiet or was waited for often enough, else waits again. */
  @WorkerThread
  private void settled(Path file, List<Found> changed, int attempt, Pass pass) {
    boolean settles = false;
    try {
      List<Found> moving = new ArrayList<Found>();
      for (Found found : changed) {
        Found again = quiet(found) ? found : check(found);
        if (again == null) {
          return;
        }
        if (again == found) {
          post(found);
        } else if (again.result() != null) {
          if (again.result().state() == FileCheck.State.CHANGED && attempt < QUIET_ATTEMPTS) {
            moving.add(again);
          } else {
            post(again);
          }
        }
      }
      settles = !moving.isEmpty() && settleLater(file, moving, attempt + 1, pass);
    } finally {
      if (!settles) {
        ended(file, pass);
      }
    }
  }

  /** Reports whether a changed file still has the stamp the check read; unreadable means no. */
  @WorkerThread
  private static boolean quiet(Found found) {
    try {
      FileStamp now = FileStamp.read(found.watch().path);
      return found.result().current().stamp().equals(now);
    } catch (IOException e) {
      return false;
    }
  }

  /**
   * Checks a watch's file.
   *
   * @return the check's outcome, with a null result when there is nothing to report; null when
   *     canceled
   */
  @WorkerThread
  private Found check(Found found) {
    Watch watch = found.watch();
    FileBaseline baseline = found.baseline();
    FileCheck.Result result;
    Consumer<Path> hook = beforeCheck;
    if (hook != null) {
      hook.accept(watch.path);
    }
    try {
      result = FileCheck.check(watch.path, baseline, token);
    } catch (IOException e) {
      if (LOG.isDebugEnabled()) {
        LOG.debug(
            "Cannot check {}: {}",
            LogText.oneLine(String.valueOf(watch.path)),
            LogText.oneLine(e.getMessage()));
      }
      return new Found(watch, found.generation(), baseline, null);
    } catch (CancellationException e) {
      return null;
    }
    // A missing file that returned unchanged is reported, so its mark clears.
    boolean returned = watch.missing && result.current() != null;
    boolean nothing =
        result.state() == FileCheck.State.UNCHANGED && result.current() == baseline && !returned;
    boolean stillMissing = result.state() == FileCheck.State.MISSING && watch.missing;
    return new Found(watch, found.generation(), baseline, nothing || stillMissing ? null : result);
  }

  /**
   * Posts a result to the listener, which sees it only while the watch is open and has the
   * generation and baseline the check read, however late the file answered. A result against an
   * older one checks the file again: without that, a change found while an earlier result was on
   * its way to the UI thread waits for the next poll.
   */
  private void post(final Found found) {
    final Watch watch = found.watch();
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            if (watch.paused || !watches.contains(watch)) {
              return;
            }
            if (watch.generation.get() == found.generation()
                && watch.baseline == found.baseline()) {
              listener.found(watch, found.result());
            } else {
              // Compared with a baseline that is gone: what it found may still be news.
              check(watch);
            }
          }
        });
  }

  /** One check of a watch's file, against the generation and baseline it read. */
  private record Found(
      Watch watch, long generation, FileBaseline baseline, FileCheck.Result result) {}
}
