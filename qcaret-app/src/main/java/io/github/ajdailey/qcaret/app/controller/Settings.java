package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The running settings: the one copy of {@link Preferences} every controller reads, and their route
 * to {@link ConfigStore}. Confined to the UI thread apart from {@link #flush}.
 *
 * <p>{@link #set} replaces the settings, tells the listeners and queues the change for a {@code
 * qcaret-lifecycle-} worker. Workers drain the queue in order under {@link #saveLock}, one save
 * from the first change's old settings to the last change's new ones, so the store writes exactly
 * the keys this process changed. {@link #refresh} takes up what another process saved.
 */
public final class Settings {
  private static final Logger LOG = LoggerFactory.getLogger(Settings.class);

  /**
   * What a refresh read: the file's settings, null when they cannot be used, and whether the file
   * could not be read or parsed while saving is on.
   */
  private record Read(Preferences settings, boolean invalid) {}

  /** Called on the UI thread after the settings changed. */
  public interface Listener {
    /**
     * The settings changed.
     *
     * @param before the old settings
     * @param after the new settings
     */
    void changed(Preferences before, Preferences after);
  }

  /** One queued change. */
  private record Change(Preferences before, Preferences after, Consumer<Boolean> saved) {}

  private final ConfigStore config;
  private final Workers workers;
  private final UiDispatcher ui;
  private final List<Listener> listeners = new ArrayList<Listener>();
  private final Queue<Change> pending = new ConcurrentLinkedQueue<Change>();

  /** Orders the writes of different workers; the UI thread never takes it. */
  private final ReentrantLock saveLock = new ReentrantLock();

  /** The last save failed, so the file lags these settings; guarded by {@link #saveLock}. */
  private boolean behind;

  private Preferences current;

  /** A refresh found the file unreadable or malformed and no caller took it yet; UI thread. */
  private boolean unreadable;

  /** {@link #takeUnreadable} has answered true once this run; UI thread. */
  private boolean unreadableTaken;

  Settings(ConfigStore config, Workers workers, UiDispatcher ui, Preferences initial) {
    this.config = config;
    this.workers = workers;
    this.ui = ui;
    this.current = initial;
  }

  /**
   * Returns the settings.
   *
   * @return the running settings
   */
  public Preferences current() {
    return current;
  }

  /**
   * Returns the settings when the file holds none, for the settings directory's mode.
   *
   * @return the defaults
   */
  public Preferences defaults() {
    return config.defaults();
  }

  /**
   * Adds a listener.
   *
   * @param listener called on the UI thread after each change
   */
  public void addListener(Listener listener) {
    listeners.add(listener);
  }

  /**
   * Removes a listener; a closed window leaves.
   *
   * @param listener the listener
   */
  public void removeListener(Listener listener) {
    listeners.remove(listener);
  }

  /**
   * Replaces the settings; equal settings do nothing.
   *
   * @param next the new settings
   */
  public void set(Preferences next) {
    set(next, null);
  }

  /**
   * Replaces the settings; equal settings do nothing.
   *
   * @param next the new settings
   * @param saved receives on the UI thread whether the file took them, or null
   */
  void set(Preferences next, Consumer<Boolean> saved) {
    if (next.equals(current)) {
      if (saved != null) {
        saved.accept(true);
      }
      return;
    }
    record(next, saved);
    startSave();
  }

  /**
   * Replaces the settings and saves the difference from the settings the file holds, also when the
   * running settings already equal them: a failed save leaves the file behind them.
   *
   * @param file the settings the file holds
   * @param next the new settings
   * @param saved receives on the UI thread whether the file took them
   */
  void setFrom(Preferences file, Preferences next, Consumer<Boolean> saved) {
    Preferences before = current;
    current = next;
    pending.add(new Change(file, next, saved));
    if (!next.equals(before)) {
      fire(before, next);
    }
    startSave();
  }

  private void startSave() {
    boolean started =
        workers.tryStart(
            Workers.Kind.LIFECYCLE,
            new Runnable() {
              @Override
              public void run() {
                flush();
              }
            });
    if (!started) {
      LOG.warn("Settings not saved: workers are closed");
    }
  }

  /**
   * Replaces the settings and queues the change without starting a worker; the caller runs {@link
   * #flush}.
   *
   * @param next the new settings
   */
  void record(Preferences next) {
    if (!next.equals(current)) {
      record(next, null);
    }
  }

  private void record(Preferences next, Consumer<Boolean> saved) {
    Preferences before = current;
    current = next;
    pending.add(new Change(before, next, saved));
    fire(before, next);
  }

  private void fire(Preferences before, Preferences after) {
    for (Listener listener : new ArrayList<Listener>(listeners)) {
      listener.changed(before, after);
    }
  }

  /** Saves every queued change. Blocking. */
  @WorkerThread
  void flush() {
    saveLock.lock();
    try {
      drain();
    } finally {
      saveLock.unlock();
    }
  }

  @WorkerThread
  private void drain() {
    List<Change> changes = new ArrayList<Change>();
    Change change = pending.poll();
    while (change != null) {
      changes.add(change);
      change = pending.poll();
    }
    if (changes.isEmpty()) {
      return;
    }
    Preferences first = changes.get(0).before();
    final boolean ok = config.save(first, changes.get(changes.size() - 1).after());
    behind = !ok;
    for (final Change done : changes) {
      if (done.saved() != null) {
        ui.asyncExec(
            new Runnable() {
              @Override
              public void run() {
                done.saved().accept(ok);
              }
            });
      }
    }
  }

  /**
   * Saves what is queued, reads the file on a worker and takes up what another process changed; the
   * listeners hear of it like any change. A failed save, a read-only directory or a file that
   * cannot be read or parsed keeps the running settings, which the file lags.
   *
   * @param done runs on the UI thread at the end, also when the workers are closed
   */
  void refresh(final Runnable done) {
    final Preferences requested = current;
    boolean started =
        workers.tryStart(
            Workers.Kind.LIFECYCLE,
            new Runnable() {
              @Override
              public void run() {
                final Read read = read();
                ui.asyncExec(
                    new Runnable() {
                      @Override
                      public void run() {
                        unreadable |= read.invalid();
                        adopt(requested, read.settings());
                        done.run();
                      }
                    });
              }
            });
    if (!started) {
      done.run();
    }
  }

  /**
   * Saves what is queued, then removes the search history from a malformed settings file and its
   * copy on a worker.
   *
   * @param done receives on the UI thread whether neither holds history; not called when the
   *     workers are closed
   */
  void forgetMalformedHistory(final Consumer<Boolean> done) {
    boolean started =
        workers.tryStart(
            Workers.Kind.LIFECYCLE,
            new Runnable() {
              @Override
              public void run() {
                final boolean ok = withoutMalformedHistory();
                ui.asyncExec(
                    new Runnable() {
                      @Override
                      public void run() {
                        done.accept(ok);
                      }
                    });
              }
            });
    if (!started) {
      LOG.debug("Malformed settings not cleared: workers are closed");
    }
  }

  @WorkerThread
  private boolean withoutMalformedHistory() {
    saveLock.lock();
    try {
      drain();
      return config.forgetMalformedHistory();
    } finally {
      saveLock.unlock();
    }
  }

  /**
   * Reports, once per run, that a refresh found the file unreadable or malformed while saving is
   * on.
   *
   * @return true the first time after such a refresh
   */
  boolean takeUnreadable() {
    if (!unreadable || unreadableTaken) {
      return false;
    }
    unreadableTaken = true;
    return true;
  }

  /** Reads the file once the queue is written. */
  @WorkerThread
  private Read read() {
    saveLock.lock();
    try {
      drain();
      Preferences read = config.reload();
      if (config.saveDisabled()) {
        return new Read(null, false);
      }
      return new Read(behind ? null : read, read == null);
    } finally {
      saveLock.unlock();
    }
  }

  private void adopt(Preferences requested, Preferences read) {
    if (read == null) {
      return;
    }
    Preferences before = current;
    Preferences next = before == requested ? read : ConfigStore.merge(requested, read, before);
    if (!next.equals(before)) {
      current = next;
      fire(before, next);
    }
  }
}
