package io.github.ajdailey.qcaret.core.watch;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.io.IOException;
import java.nio.file.ClosedWatchServiceException;
import java.nio.file.Path;
import java.nio.file.StandardWatchEventKinds;
import java.nio.file.WatchEvent;
import java.nio.file.WatchKey;
import java.nio.file.WatchService;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Tells a {@link Listener} which watched files to check: every file every {@code pollMillis}, every
 * file on {@link #checkAll}, one file on {@link #check}, and the files a directory event names. One
 * {@code qcaret-watch-} thread runs while any file is watched; it ends when the last file is
 * unwatched or on {@link #close}, and a later {@link #watch} starts another.
 *
 * <p>With {@code useWatchService}, each directory holding a watched file is registered once with a
 * {@link WatchService}, and its key is canceled when its last file is unwatched. One worker, which
 * runs while there is a step to take, registers and cancels in turn: the JDK keeps one key per
 * directory, so a cancel beside a registration would cancel the key just given out. A directory
 * that does not answer holds that worker, and the later ones are polled only, as is one that cannot
 * be registered. {@link #suspend} cancels the keys at or under a directory and registers none there
 * until {@link #resume}. Without it no directory is registered and only the poll and {@link
 * #checkAll} find a change; the caller passes {@code OsTraits.watchServiceByDefault}, false on
 * macOS, where the JDK 21 {@code WatchService} is itself a scan every 2 s. The poll stays on
 * regardless: a {@code WatchService} misses events on network mounts and never reports a change to
 * a symbolic link's target in another directory.
 *
 * <p>The listener runs on the thread, outside the lock. An exception from it is passed to the
 * thread's uncaught-exception handler once until a call completes, and checking goes on. Lock
 * order: {@code lock} alone. No file system call runs under it, since the UI thread takes it.
 */
public final class FileMonitor implements AutoCloseable {
  /** Receives the files to check on the monitor's thread. */
  public interface Listener {
    /**
     * Checks files.
     *
     * @param files watched files, each once, in the order they were first watched
     */
    @WorkerThread
    void check(List<Path> files);
  }

  /** Longest wait for a directory event before the thread looks for a request. */
  static final long SLICE_MILLIS = 100;

  /** Longest wait of {@link #suspend} for a directory that does not answer. */
  static final long SUSPEND_MILLIS = 250;

  private final Workers workers;
  private volatile long pollMillis;
  private final boolean useWatchService;
  private final Listener listener;
  private final ReentrantLock lock = new ReentrantLock();
  private final Map<Path, Integer> files = new HashMap<Path, Integer>();
  private final Set<Path> requested = new LinkedHashSet<Path>();
  private final Map<Path, WatchKey> keys = new HashMap<Path, WatchKey>();
  private final Set<Path> unregistered = new LinkedHashSet<Path>();
  private final Condition stepEnded = lock.newCondition();

  /** The directory the worker registers or cancels now, or null. */
  private Path current;

  /** True while the worker runs. */
  private boolean keeping;

  private final List<Path> suspended = new ArrayList<Path>();
  private final List<Path> order = new ArrayList<Path>();
  private boolean all;
  private boolean pollChanged;
  private boolean running;
  private boolean closed;
  private WatchService service;
  private boolean serviceFailed;

  /**
   * Creates the monitor; no thread runs until a file is watched.
   *
   * @param workers starts the thread
   * @param pollMillis interval between checks of every file
   * @param useWatchService whether directories are registered with a {@link WatchService}
   * @param listener receives the files to check
   */
  public FileMonitor(Workers workers, long pollMillis, boolean useWatchService, Listener listener) {
    this.workers = workers;
    this.pollMillis = pollMillis;
    this.useWatchService = useWatchService;
    this.listener = listener;
  }

  /**
   * Sets the interval between checks of every file; the next check is one new interval away.
   *
   * @param millis the interval
   */
  public void setPollMillis(long millis) {
    lock.lock();
    try {
      pollMillis = millis;
      pollChanged = true;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Watches a file; a file watched twice needs two {@link #unwatch} calls. Does no I/O.
   *
   * @param file the absolute path the user opened
   */
  public void watch(Path file) {
    lock.lock();
    try {
      if (closed) {
        return;
      }
      Integer count = files.get(file);
      files.put(file, count == null ? 1 : count + 1);
      if (count == null) {
        order.add(file);
      }
      if (!running) {
        try {
          workers.start(
              Workers.Kind.WATCH,
              new Runnable() {
                @Override
                public void run() {
                  loop();
                }
              });
          running = true;
        } catch (RejectedExecutionException e) {
          // The workers are closed: nothing is checked from now on.
        }
      }
    } finally {
      lock.unlock();
    }
  }

  /**
   * Stops watching a file once for each {@link #watch}.
   *
   * @param file the path given to {@link #watch}
   */
  public void unwatch(Path file) {
    lock.lock();
    try {
      Integer count = files.get(file);
      if (count == null) {
        return;
      }
      if (count > 1) {
        files.put(file, count - 1);
      } else {
        files.remove(file);
        order.remove(file);
        requested.remove(file);
      }
    } finally {
      lock.unlock();
    }
  }

  /** Requests a check of every watched file, as on window activation. */
  public void checkAll() {
    lock.lock();
    try {
      all = true;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Requests a check of one watched file.
   *
   * @param file the path given to {@link #watch}
   */
  public void check(Path file) {
    lock.lock();
    try {
      if (files.containsKey(file)) {
        requested.add(file);
      }
    } finally {
      lock.unlock();
    }
  }

  /**
   * Cancels the keys of the registered directories at or under a directory and registers none there
   * until {@link #resume}; the files stay watched and polled. Call before renaming or deleting the
   * directory: on Windows a key holds its directory open, and an open directory fails the rename of
   * any ancestor. Returns once the keys are canceled, at the latest after {@value #SUSPEND_MILLIS}
   * ms.
   *
   * @param root the directory
   */
  @WorkerThread
  public void suspend(Path root) {
    lock.lock();
    try {
      suspended.add(root);
      keepKeys();
      long left = TimeUnit.MILLISECONDS.toNanos(SUSPEND_MILLIS);
      while (left > 0 && keptUnder(root)) {
        left = stepEnded.awaitNanos(left);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } finally {
      lock.unlock();
    }
  }

  private boolean keptUnder(Path root) {
    if (current != null && current.startsWith(root)) {
      return true;
    }
    for (Path directory : keys.keySet()) {
      if (directory.startsWith(root)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Ends one {@link #suspend} of a directory. The thread registers the directories of the files
   * watched then, so a directory a rename moved registers under its new path.
   *
   * @param root the directory given to {@link #suspend}
   */
  public void resume(Path root) {
    lock.lock();
    try {
      suspended.remove(root);
    } finally {
      lock.unlock();
    }
  }

  /**
   * Counts the directories registered with the {@code WatchService}.
   *
   * @return directories
   */
  public int watchedDirectories() {
    lock.lock();
    try {
      return keys.size();
    } finally {
      lock.unlock();
    }
  }

  /**
   * Reports whether the monitor's thread runs.
   *
   * @return true while a file is watched and the monitor is open
   */
  public boolean running() {
    lock.lock();
    try {
      return running;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Holds the monitor's thread; a listener calls this while it waits for a file to go quiet.
   *
   * @param millis how long
   * @return false when the thread was interrupted, with the flag kept
   */
  @WorkerThread
  public boolean pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
    return true;
  }

  /** Stops the thread within one slice; later calls to {@link #watch} do nothing. */
  @Override
  public void close() {
    lock.lock();
    try {
      closed = true;
      files.clear();
      order.clear();
      requested.clear();
    } finally {
      lock.unlock();
    }
  }

  @WorkerThread
  private void loop() {
    boolean failing = false;
    boolean left = false;
    long nextPoll = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(pollMillis);
    try {
      while (true) {
        List<Path> due = new ArrayList<Path>();
        WatchService watching;
        lock.lock();
        try {
          if (closed || files.isEmpty()) {
            left = stop();
            return;
          }
          keepKeys();
          if (pollChanged) {
            pollChanged = false;
            nextPoll = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(pollMillis);
          }
          boolean poll = System.nanoTime() - nextPoll >= 0;
          if (poll || all) {
            due.addAll(order);
            all = false;
            requested.clear();
            if (poll) {
              nextPoll = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(pollMillis);
            }
          } else {
            due.addAll(requested);
            requested.clear();
          }
          watching = service;
        } finally {
          lock.unlock();
        }
        if (!due.isEmpty()) {
          try {
            listener.check(due);
            failing = false;
          } catch (Exception e) {
            if (!failing) {
              Thread self = Thread.currentThread();
              self.getUncaughtExceptionHandler().uncaughtException(self, e);
            }
            failing = true;
          }
        }
        waitForEvents(watching);
      }
    } catch (InterruptedException e) {
      lock.lock();
      try {
        left = stop();
      } finally {
        lock.unlock();
      }
      Thread.currentThread().interrupt();
    } finally {
      if (left) {
        keep();
      }
    }
  }

  /** Waits one slice for directory events and queues the files they name. */
  private void waitForEvents(WatchService watching) throws InterruptedException {
    if (watching == null) {
      Thread.sleep(SLICE_MILLIS);
      return;
    }
    WatchKey key;
    try {
      key = watching.poll(SLICE_MILLIS, TimeUnit.MILLISECONDS);
    } catch (ClosedWatchServiceException e) {
      return;
    }
    while (key != null) {
      List<WatchEvent<?>> events = key.pollEvents();
      key.reset();
      lock.lock();
      try {
        if (key.watchable() instanceof Path directory) {
          for (WatchEvent<?> event : events) {
            for (Path file : order) {
              Path name = file.getFileName();
              if (directory.equals(file.getParent())
                  && (event.kind() == StandardWatchEventKinds.OVERFLOW
                      || (name != null && name.equals(event.context())))) {
                requested.add(file);
              }
            }
          }
        }
      } finally {
        lock.unlock();
      }
      key = watching.poll();
    }
  }

  /** Starts the worker when a directory needs a step and none runs; called under the lock. */
  private void keepKeys() {
    if (keeping || nextStep() == null) {
      return;
    }
    keeping =
        workers.tryStart(
            Workers.Kind.WATCH,
            new Runnable() {
              @Override
              public void run() {
                keep();
              }
            });
  }

  /** What the worker does next: cancels a key, registers a directory or closes the service. */
  private record Step(Path directory, WatchKey cancel, WatchService service, boolean close) {}

  /** Returns the next step, or null when the keys match the watched files; under the lock. */
  private Step nextStep() {
    if (!running) {
      return service == null ? null : new Step(null, null, service, true);
    }
    Set<Path> directories = new LinkedHashSet<Path>();
    for (Path file : order) {
      Path directory = file.getParent();
      if (directory != null && !isSuspended(directory)) {
        directories.add(directory);
      }
    }
    for (Map.Entry<Path, WatchKey> key : keys.entrySet()) {
      if (!directories.contains(key.getKey())) {
        return new Step(key.getKey(), key.getValue(), service, false);
      }
    }
    unregistered.retainAll(directories);
    if (useWatchService && !serviceFailed) {
      for (Path directory : directories) {
        if (!keys.containsKey(directory) && !unregistered.contains(directory)) {
          return new Step(directory, null, service, false);
        }
      }
    }
    return null;
  }

  /**
   * Takes the steps in turn, each without the lock: a directory on a network share that hangs never
   * answers, and the UI thread takes the lock.
   */
  @WorkerThread
  private void keep() {
    Step step = begin();
    while (step != null) {
      WatchKey key = null;
      WatchService used = step.service();
      boolean ended = false;
      try {
        if (step.close()) {
          step.service().close();
        } else if (step.cancel() != null) {
          step.cancel().cancel();
        } else {
          if (used == null) {
            used = step.directory().getFileSystem().newWatchService();
          }
          key =
              step.directory()
                  .register(
                      used,
                      StandardWatchEventKinds.ENTRY_CREATE,
                      StandardWatchEventKinds.ENTRY_DELETE,
                      StandardWatchEventKinds.ENTRY_MODIFY);
        }
        ended = true;
      } catch (IOException | UnsupportedOperationException | ClosedWatchServiceException e) {
        // Polled only; a service that fails to close releases its handle all the same.
        ended = true;
      } finally {
        end(step, used, key, ended);
      }
      step = begin();
    }
  }

  private Step begin() {
    lock.lock();
    try {
      Step step = nextStep();
      current = step == null ? null : step.directory();
      keeping = step != null;
      stepEnded.signalAll();
      return step;
    } finally {
      lock.unlock();
    }
  }

  /** Records a step; a failure that was not caught ends the worker, and the files are polled. */
  private void end(Step step, WatchService used, WatchKey key, boolean ended) {
    lock.lock();
    try {
      if (step.close()) {
        service = null;
        keys.clear();
        unregistered.clear();
      } else if (step.cancel() != null) {
        keys.remove(step.directory());
      } else {
        service = used;
        serviceFailed = used == null;
        if (key == null) {
          unregistered.add(step.directory());
        } else {
          keys.put(step.directory(), key);
        }
      }
      if (!ended) {
        current = null;
        keeping = false;
      }
      stepEnded.signalAll();
    } finally {
      lock.unlock();
    }
  }

  private boolean isSuspended(Path directory) {
    for (Path root : suspended) {
      if (directory.startsWith(root)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Ends the thread's state; the worker closes the service. Called under the lock.
   *
   * @return true when the workers are closed and the caller must run {@link #keep} itself
   */
  private boolean stop() {
    running = false;
    keepKeys();
    if (keeping || service == null) {
      return false;
    }
    keeping = true;
    return true;
  }
}
