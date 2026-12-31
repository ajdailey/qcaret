package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The running opens of one {@link DocumentOpener} as its {@link DocumentOpener.Progress} shows
 * them: from {@link DocumentOpener#PROGRESS_DELAY_MILLIS} after the first began until the last
 * ends. Confined to the UI thread apart from {@link #read}.
 */
final class LoadProgress {
  /** One running open; {@code total} and {@code read} are written by its worker. */
  static class Item {
    Path path;
    volatile long total;
    volatile long read;

    Item(Path path) {
      this.path = path;
    }
  }

  private final UiDispatcher ui;
  private final DocumentOpener.Progress listener;
  private final List<Item> items = new ArrayList<Item>();
  private final AtomicBoolean reportPending = new AtomicBoolean();
  private final Runnable show =
      new Runnable() {
        @Override
        public void run() {
          if (!items.isEmpty()) {
            shown = true;
            shownPercent = -1;
            report();
          }
        }
      };
  private final Runnable reportPosted =
      new Runnable() {
        @Override
        public void run() {
          reportPending.set(false);
          report();
        }
      };
  private volatile boolean shown;
  private int shownPercent;
  private int shownFiles;

  LoadProgress(UiDispatcher ui, DocumentOpener.Progress listener) {
    this.ui = ui;
    this.listener = listener;
  }

  /** Lists an open; the first of a run of opens starts the delay. */
  void started(Item item) {
    items.add(item);
    if (items.size() == 1 && !shown) {
      ui.timerExec(DocumentOpener.PROGRESS_DELAY_MILLIS, show);
    }
  }

  /** Records what an open's worker read. */
  void read(Item item, long bytes) {
    item.read = bytes;
    if (shown && reportPending.compareAndSet(false, true)) {
      ui.asyncExec(reportPosted);
    }
  }

  /** Takes an open off the list; the last one ends the delay and what shows. */
  void ended(Item item) {
    if (!items.remove(item)) {
      return;
    }
    if (!items.isEmpty()) {
      report();
      return;
    }
    ui.cancelTimer(show);
    if (shown) {
      shown = false;
      listener.progressEnded();
    }
  }

  /** Ends the list without a call to the listener. */
  void close() {
    ui.cancelTimer(show);
    items.clear();
    shown = false;
  }

  /** Passes the opens' progress to the listener when it changed. */
  private void report() {
    if (!shown || items.isEmpty()) {
      return;
    }
    long read = 0;
    long total = 0;
    for (Item item : items) {
      read += item.read;
      total += item.total;
    }
    int percent = total == 0 ? 0 : (int) Math.min(100, read * 100 / total);
    if (percent != shownPercent || items.size() != shownFiles) {
      shownPercent = percent;
      shownFiles = items.size();
      listener.progress(shownFiles == 1 ? items.get(0).path : null, shownFiles, percent);
    }
  }
}
