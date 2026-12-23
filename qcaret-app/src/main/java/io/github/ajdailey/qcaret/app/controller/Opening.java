package io.github.ajdailey.qcaret.app.controller;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Chooses where the tabs of one open request go and which show: the files of a multi-file open in
 * request order, a single open, or a window's session restore. Confined to the UI thread.
 *
 * <p>A multi-file request's tabs take its request order whatever order the loads end in: a new tab
 * goes after the tab of the nearest earlier file that has one, else before the tab of the nearest
 * later file, else at the end. A single open and a restore append, so separate requests keep
 * load-completion order.
 *
 * <p>A landed tab shows when the window shows none or its file is the request's last. When the last
 * file fails, the last file in request order that opened shows once every file has ended. A last
 * file another window shows is not a failure: that window shows it, and this one keeps its
 * selection. A restored tab is never last, so it shows only in an empty window; {@link #lastLanded}
 * names the last one restored.
 *
 * <p>A request ends once every file has landed, failed or shown elsewhere; {@link #takeEnd} reports
 * that once. A restore never ends this way.
 *
 * @param <T> the tab's document
 */
final class Opening<T> {
  /** What started a request. */
  enum Source {
    /** A command in the window: File > Open, a recent file, a drop, a path at the caret. */
    COMMAND,
    /** The command line of the launch that created the window; one request per window. */
    LAUNCH,
    /** Another launch, or a file the system opens with QCaret. */
    HANDOFF,
    /** A session restore. */
    SESSION
  }

  /** Receives the end of a request on the UI thread. */
  interface Ended {
    /**
     * Every file of a request ended.
     *
     * @param path the file of the landed tab latest in request order, or null when none landed
     * @param source what started the request
     */
    void openEnded(Path path, Source source);
  }

  private final int count;
  private final Source source;
  private final List<T> placed = new ArrayList<T>();
  private int parts;
  private int ended;
  private boolean lastFailed;
  private int best = -1;
  private T bestTab;
  private boolean endTaken;

  /**
   * Creates the selection of a request.
   *
   * @param count the request's file count; 0 for a session restore, which has no last file
   * @param source what started the request
   */
  Opening(int count, Source source) {
    this.count = count;
    this.source = source;
  }

  /**
   * Returns what started the request.
   *
   * @return the source
   */
  Source source() {
    return source;
  }

  /**
   * Reports the request's end, once.
   *
   * @return true on the first call after every file ended; false before, after, and for a restore
   */
  boolean takeEnd() {
    if (endTaken || count == 0 || ended < count) {
      return false;
    }
    endTaken = true;
    return true;
  }

  /**
   * Numbers the request's next file.
   *
   * @return its position in request order, from 0
   */
  int add() {
    if (parts < count) {
      placed.add(null);
    }
    return parts++;
  }

  /**
   * Returns the index a file's new tab takes.
   *
   * @param part the file's position from {@link #add}
   * @param tabs the window's tabs in order
   * @return the index, from 0 to the tab count
   */
  int index(int part, List<T> tabs) {
    for (int p = Math.min(part, placed.size()) - 1; p >= 0; p--) {
      int at = indexOf(p, tabs);
      if (at >= 0) {
        return at + 1;
      }
    }
    for (int p = part + 1; p < placed.size(); p++) {
      int at = indexOf(p, tabs);
      if (at >= 0) {
        return at;
      }
    }
    return tabs.size();
  }

  /**
   * Records the new tab a file opened in, for {@link #index}.
   *
   * @param part the file's position from {@link #add}
   * @param tab the tab
   */
  void placed(int part, T tab) {
    if (part < placed.size()) {
      placed.set(part, tab);
    }
  }

  private int indexOf(int part, List<T> tabs) {
    T tab = placed.get(part);
    return tab == null ? -1 : tabs.indexOf(tab);
  }

  /**
   * Reports whether a file is the request's last.
   *
   * @param part the file's position from {@link #add}
   * @return true for the last file of a request; false for every restored tab
   */
  boolean last(int part) {
    return part == count - 1;
  }

  /**
   * Records a file whose tab landed.
   *
   * @param part the file's position from {@link #add}
   * @param tab its tab
   * @param windowShowsNone true when the window shows no tab
   * @return the tab to show now, or null
   */
  T landed(int part, T tab, boolean windowShowsNone) {
    ended++;
    if (part > best) {
      best = part;
      bestTab = tab;
    }
    T fallback = fallback();
    if (fallback != null) {
      return fallback;
    }
    return windowShowsNone || last(part) ? tab : null;
  }

  /**
   * Records a file that ended without a tab: failed, refused or canceled.
   *
   * @param part the file's position from {@link #add}
   * @return the tab to show now, or null
   */
  T unopened(int part) {
    ended++;
    if (last(part)) {
      lastFailed = true;
    }
    return fallback();
  }

  /**
   * Records a file another window shows, which ends it there without a tab here.
   *
   * @param part the file's position from {@link #add}
   * @return the tab to show now, or null
   */
  T shownElsewhere(int part) {
    ended++;
    return fallback();
  }

  /**
   * Returns the landed tab latest in request order.
   *
   * @return the tab, or null when none landed
   */
  T lastLanded() {
    return bestTab;
  }

  private T fallback() {
    return lastFailed && ended == count ? bestTab : null;
  }
}
