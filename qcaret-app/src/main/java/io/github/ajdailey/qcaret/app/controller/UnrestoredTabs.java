package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.session.Session;
import java.util.ArrayList;
import java.util.List;

/**
 * The saved tabs one window restores, in their saved order. An entry waits until its tab opened or
 * its file failed; until then every save writes it as it was, in its place among the open tabs, so
 * a quit, an error exit or a kill meanwhile loses no tab, and the snapshot of an unsaved buffer it
 * names is never pruned. An entry ends with its own open alone, also when the user opens its file
 * meanwhile: that tab takes the entry's state once the entry's open answers. Entries of a closed
 * window move to another one ({@link #takeWaiting}). Confined to the UI thread.
 */
final class UnrestoredTabs {
  /** One saved tab. */
  static final class Entry {
    private final Session.Tab tab;
    private final int part;
    private OpenDocument open;
    private boolean ended;

    private Entry(Session.Tab tab, int part) {
      this.tab = tab;
      this.part = part;
    }

    /** Returns the tab as it was saved. */
    Session.Tab tab() {
      return tab;
    }

    /** Reports whether the tab has not opened and its file has not failed. */
    boolean waits() {
      return !ended;
    }

    /** Returns the tab it opened in, or null. */
    OpenDocument open() {
      return open;
    }

    /** Returns its position in {@link UnrestoredTabs#opening}. */
    int part() {
      return part;
    }

    /** Records the tab the entry opened in; every save writes that tab from now on. */
    void opened(OpenDocument d) {
      open = d;
      ended = true;
    }

    /** Records that no tab opens: the file failed, was canceled or shows in another window. */
    void end() {
      ended = true;
    }
  }

  /** A window's tabs as a save writes them and the shown one's index, or -1. */
  record Merged(List<Session.Tab> tabs, int active) {}

  private final Opening<OpenDocument> opening =
      new Opening<OpenDocument>(0, Opening.Source.SESSION);
  private final List<Entry> entries = new ArrayList<Entry>();
  private Entry active;
  private boolean restoring;

  /** The tab the restore itself showed. */
  private OpenDocument shown;

  /** Returns the order of the window's restored tabs. */
  Opening<OpenDocument> opening() {
    return opening;
  }

  /**
   * Takes a window's saved tabs before the first opens.
   *
   * @param tabs the tabs in saved order
   * @param saved the saved active tab's index, or -1
   */
  void begin(List<Session.Tab> tabs, int saved) {
    int first = entries.size();
    for (Session.Tab tab : tabs) {
      add(tab);
    }
    if (saved >= 0 && saved < tabs.size()) {
      active = entries.get(first + saved);
    }
    restoring = true;
  }

  private Entry add(Session.Tab tab) {
    Entry entry = new Entry(tab, opening.add());
    entries.add(entry);
    return entry;
  }

  /** Returns a saved tab's entry, by identity: two tabs of one file can be equal. */
  Entry find(Session.Tab tab) {
    for (Entry entry : entries) {
      if (entry.tab == tab) {
        return entry;
      }
    }
    return null;
  }

  /** Returns a saved tab's entry, adding one for a tab not taken by {@link #begin}. */
  Entry entry(Session.Tab tab) {
    Entry entry = find(tab);
    return entry == null ? add(tab) : entry;
  }

  /** Reports whether a tab opened from an entry, not from an open of the user's. */
  boolean restored(OpenDocument d) {
    for (Entry entry : entries) {
      if (entry.open == d) {
        return true;
      }
    }
    return false;
  }

  /** Returns the waiting entries, in saved order. */
  List<Entry> waiting() {
    List<Entry> waiting = new ArrayList<Entry>();
    for (Entry entry : entries) {
      if (!entry.ended) {
        waiting.add(entry);
      }
    }
    return waiting;
  }

  /** Records that a waiting tab is late, so it takes no focus when it opens. */
  void late(Session.Tab tab) {
    Entry entry = find(tab);
    if (entry != null && !entry.ended && !opening.isLate(entry.part)) {
      opening.late(entry.part);
    }
  }

  /** Records the tab the restore showed, which {@link #finish} may replace. */
  void shown(OpenDocument d) {
    shown = d;
  }

  /**
   * Ends the window's restore: every entry opened, failed or is late.
   *
   * @param now the tab the window shows
   * @return the tab to select: the saved active one, else the last one restored; null to keep the
   *     window's tab, which the user chose or whose saved active tab is late
   */
  OpenDocument finish(OpenDocument now) {
    restoring = false;
    if (now != shown || (active != null && !active.ended)) {
      return null;
    }
    return active != null && active.open != null ? active.open : opening.lastLanded();
  }

  /**
   * Takes entries out for another window, which adds them with {@link #entry}.
   *
   * @param all false for the entries with an unsaved buffer only
   * @return the saved tabs, in order
   */
  List<Session.Tab> takeWaiting(boolean all) {
    List<Session.Tab> taken = new ArrayList<Session.Tab>();
    for (Entry entry : waiting()) {
      if (all || !entry.tab.buffer().isEmpty()) {
        taken.add(entry.tab);
        entries.remove(entry);
      }
    }
    return taken;
  }

  /**
   * Adds the waiting entries to the window's open tabs, each where its tab would open.
   *
   * @param documents the tabs a save writes, in tab order
   * @param tabs their session tabs, in the same order
   * @param at the shown tab's index, or -1
   * @return the tabs to save; while the window restores, the saved active tab stays the active one
   */
  Merged merge(List<OpenDocument> documents, List<Session.Tab> tabs, int at) {
    if (waiting().isEmpty() && !restoring) {
      return new Merged(tabs, at);
    }
    List<Object> keys = new ArrayList<Object>(documents);
    List<Session.Tab> merged = new ArrayList<Session.Tab>(tabs);
    Object now = at < 0 ? null : keys.get(at);
    for (int n = 0; n < entries.size(); n++) {
      Entry entry = entries.get(n);
      if (!entry.ended) {
        int index = index(n, keys);
        keys.add(index, entry);
        merged.add(index, entry.tab);
      }
    }
    if (restoring && active != null) {
      int saved = keys.indexOf(active.open == null ? active : active.open);
      if (saved >= 0) {
        return new Merged(merged, saved);
      }
    }
    return new Merged(merged, now == null ? -1 : keys.indexOf(now));
  }

  /** As {@link Opening#index}: after the nearest earlier entry, before the nearest later one. */
  private int index(int n, List<Object> keys) {
    for (int i = n - 1; i >= 0; i--) {
      int at = position(entries.get(i), keys);
      if (at >= 0) {
        return at + 1;
      }
    }
    for (int i = n + 1; i < entries.size(); i++) {
      int at = position(entries.get(i), keys);
      if (at >= 0) {
        return at;
      }
    }
    return keys.size();
  }

  private static int position(Entry entry, List<Object> keys) {
    return keys.indexOf(entry.open == null ? entry : entry.open);
  }
}
