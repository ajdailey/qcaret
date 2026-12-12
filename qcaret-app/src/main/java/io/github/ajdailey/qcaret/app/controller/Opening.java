package io.github.ajdailey.qcaret.app.controller;

/**
 * Chooses which tabs of one open request show: the files of a multi-file open in request order, a
 * single open, or a window's session restore. Confined to the UI thread.
 *
 * <p>A landed tab shows when the window shows none or its file is the request's last. When the last
 * file fails, the last file in request order that opened shows once every file has ended. A last
 * file another window shows is not a failure: that window shows it, and this one keeps its
 * selection. A restored tab is never last, so it shows only in an empty window; {@link #lastLanded}
 * names the last one restored.
 *
 * @param <T> the tab's document
 */
final class Opening<T> {
  private final int count;
  private int parts;
  private int ended;
  private boolean lastFailed;
  private int best = -1;
  private T bestTab;

  /**
   * Creates the selection of a request.
   *
   * @param count the request's file count; 0 for a session restore, which has no last file
   */
  Opening(int count) {
    this.count = count;
  }

  /**
   * Numbers the request's next file.
   *
   * @return its position in request order, from 0
   */
  int add() {
    return parts++;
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
