package io.github.ajdailey.qcaret.core.watch;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Runs the checks of watched files on {@code qcaret-watch-} workers, at most {@value
 * #MAX_PER_FOLDER} of one folder and {@value #MAX} in all at once; the others wait in the order
 * submitted. A file on a drive that does not answer holds its slot until it does, so it delays its
 * folder once {@value #MAX_PER_FOLDER} files of the folder hang. At most {@value #MAX_FURTHER}
 * slots go to folders that have one already, so the other folders are checked while files of fewer
 * than 24 folders hang. The limits leave the JDK, which backs blocked virtual threads with at most
 * 256 platform threads, enough of them for saves and recovery files. One per instance; thread-safe.
 */
public final class CheckSlots {
  /** Most checks of one folder's files at once. */
  public static final int MAX_PER_FOLDER = 4;

  /** Most checks at once. */
  public static final int MAX = 32;

  /** Most slots in use beside the first of each folder. */
  public static final int MAX_FURTHER = 8;

  /** One folder's waiting checks and its slots in use. */
  private static final class Folder {
    final Deque<Runnable> waiting = new ArrayDeque<Runnable>();
    int running;
  }

  private final Workers workers;
  private final ReentrantLock lock = new ReentrantLock();
  private final Map<Path, Folder> folders = new LinkedHashMap<Path, Folder>();
  private int running;

  /** The folders with a slot in use. */
  private int busy;

  /**
   * Creates the slots, all free.
   *
   * @param workers starts the workers
   */
  public CheckSlots(Workers workers) {
    this.workers = workers;
  }

  /**
   * Runs a check once a slot is free; never, after the workers close.
   *
   * @param file the file it reads
   * @param check the check
   */
  public void submit(Path file, Runnable check) {
    Path parent = file.getParent();
    Path key = parent == null ? file : parent;
    lock.lock();
    try {
      Folder folder = folders.get(key);
      if (folder == null) {
        folder = new Folder();
        folders.put(key, folder);
      }
      folder.waiting.add(check);
      fill();
    } finally {
      lock.unlock();
    }
  }

  /** Counts the slots in use, hung checks included. */
  public int running() {
    lock.lock();
    try {
      return running;
    } finally {
      lock.unlock();
    }
  }

  /** Starts a worker for each free slot a folder can use; called under the lock. */
  private void fill() {
    for (final Map.Entry<Path, Folder> entry :
        new ArrayList<Map.Entry<Path, Folder>>(folders.entrySet())) {
      Folder folder = entry.getValue();
      while (hasSlot(folder) && !folder.waiting.isEmpty()) {
        final Runnable first = folder.waiting.remove();
        if (!start(entry.getKey(), first)) {
          folder.waiting.clear();
          break;
        }
        if (folder.running == 0) {
          busy++;
        }
        folder.running++;
        running++;
      }
    }
  }

  private boolean hasSlot(Folder folder) {
    return running < MAX
        && (folder.running == 0
            || (folder.running < MAX_PER_FOLDER && running - busy < MAX_FURTHER));
  }

  private boolean start(final Path key, final Runnable first) {
    return workers.tryStart(
        Workers.Kind.WATCH,
        new Runnable() {
          @Override
          public void run() {
            work(key, first);
          }
        });
  }

  /** Runs a check, then frees its slot, whatever the check threw. */
  @WorkerThread
  private void work(Path key, Runnable check) {
    try {
      check.run();
    } finally {
      lock.lock();
      try {
        Folder folder = folders.get(key);
        folder.running--;
        running--;
        if (folder.running == 0) {
          busy--;
          if (folder.waiting.isEmpty()) {
            folders.remove(key);
          }
        }
        fill();
      } finally {
        lock.unlock();
      }
    }
  }
}
