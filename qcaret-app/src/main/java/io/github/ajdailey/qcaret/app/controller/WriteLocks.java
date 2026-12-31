package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.search.ReplaceRun;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

/**
 * One lock per file being written, over all windows, so two writes never reach one file at once:
 * the second waits, also for a canceled write in place, which runs to its end. A write to a drive
 * that hangs holds back no other file. A file is known by its real path and, where the system has
 * one, by its file key, which hard links share. A lock exists while a write holds or waits for it.
 * Thread-safe.
 */
final class WriteLocks {
  /** A file's lock and the writes that hold or wait for it. */
  private static final class Entry {
    final ReentrantLock lock = new ReentrantLock();
    int users;
  }

  /** A write's hold on its target; {@link #close} runs on the thread that took it. */
  final class Held implements ReplaceRun.FileLocks.Held {
    private final Path real;
    private final Object key;

    private Held(Path real, Object key) {
      this.real = real;
      this.key = key;
    }

    @Override
    public void close() {
      if (key != null) {
        unlock(key);
      }
      unlock(real);
    }
  }

  private final ReentrantLock guard = new ReentrantLock();

  /** By real path and by file key; guarded by {@link #guard}. */
  private final Map<Object, Entry> entries = new HashMap<Object, Entry>();

  /**
   * Waits until no other write holds the target. Reads the target's path, which can block without
   * end on a drive that hangs.
   *
   * @param target the file about to be written, which may not exist
   * @return the hold, closed after the write
   */
  @WorkerThread
  Held take(Path target) {
    return take(target, null);
  }

  /**
   * Waits for the target as {@link #take(Path)} does, up to a bound.
   *
   * @param target the file about to be written
   * @param bound the longest wait for each write that holds it, or null for none
   * @return the hold, or null when another write still holds the target
   */
  @WorkerThread
  Held take(Path target, Duration bound) {
    // A refused path is never read; the write then fails.
    final boolean refused = PathFormText.refusal(target.toString()) != null;
    Path real = refused ? target.toAbsolutePath().normalize() : real(target);
    if (!lock(real, bound)) {
      return null;
    }
    boolean taken = false;
    try {
      // Read under the first lock: a write that replaces the file gives it another key. Every
      // write takes the path before the key, so two never wait for each other.
      Object key = refused ? null : key(real);
      if (key != null && !lock(key, bound)) {
        return null;
      }
      taken = true;
      return new Held(real, key);
    } finally {
      if (!taken) {
        unlock(real);
      }
    }
  }

  /** Counts the locks held or waited for; for tests. */
  int size() {
    guard.lock();
    try {
      return entries.size();
    } finally {
      guard.unlock();
    }
  }

  /** Counts the writes waiting for a lock; for tests. */
  int waiting() {
    guard.lock();
    try {
      int waiting = 0;
      for (Entry entry : entries.values()) {
        waiting += entry.lock.getQueueLength();
      }
      return waiting;
    } finally {
      guard.unlock();
    }
  }

  @WorkerThread
  private boolean lock(Object of, Duration bound) {
    Entry entry;
    guard.lock();
    try {
      entry = entries.get(of);
      if (entry == null) {
        entry = new Entry();
        entries.put(of, entry);
      }
      entry.users++;
    } finally {
      guard.unlock();
    }
    boolean held = false;
    try {
      if (bound == null) {
        entry.lock.lock();
        held = true;
      } else {
        held = entry.lock.tryLock(bound.toNanos(), TimeUnit.NANOSECONDS);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    } finally {
      if (!held) {
        leave(of, entry);
      }
    }
    return held;
  }

  private void leave(Object of, Entry entry) {
    guard.lock();
    try {
      entry.users--;
      if (entry.users == 0) {
        entries.remove(of);
      }
    } finally {
      guard.unlock();
    }
  }

  private void unlock(Object of) {
    guard.lock();
    try {
      Entry entry = entries.get(of);
      entry.lock.unlock();
      leave(of, entry);
    } finally {
      guard.unlock();
    }
  }

  /** Returns the real path; for a file not on disk yet, its name in the folder's real path. */
  @WorkerThread
  private static Path real(Path target) {
    Path file = target.toAbsolutePath().normalize();
    try {
      return file.toRealPath();
    } catch (IOException e) {
      Path folder = file.getParent();
      return folder == null
          ? file
          : SaveAndReload.realFile(folder).resolve(String.valueOf(file.getFileName()));
    }
  }

  /** Returns the file's key, or null without a file or on a system that has none. */
  @WorkerThread
  private static Object key(Path real) {
    try {
      return Files.readAttributes(real, BasicFileAttributes.class).fileKey();
    } catch (IOException e) {
      return null;
    }
  }
}
