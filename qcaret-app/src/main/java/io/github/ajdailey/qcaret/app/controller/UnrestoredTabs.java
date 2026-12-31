package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.session.Session;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The saved tabs one window restores, in their saved order. An entry waits until its tab opened or
 * its file failed; until then every save writes it as it was, in its place among the open tabs, so
 * a quit, an error exit or a kill meanwhile loses no tab, and the snapshot of an unsaved buffer it
 * names is never pruned. An entry ends with its own open alone, also when the user opens its file
 * meanwhile: that tab takes the entry's state once the entry's open answers. Entries of a closed
 * window move to another one ({@link #takeWaiting}). Confined to the UI thread.
 */
final class UnrestoredTabs {
  private enum State {
    /** Its open has not ended. */
    WAITS,
    /** Its file did not open and may still be there: every save of this run writes it. */
    KEPT,
    /** Its tab opened, or no tab is to open. */
    ENDED
  }

  /** One saved tab, or a file the user opened that has not answered. */
  static final class Entry {
    private final Session.Tab tab;

    /** The position in {@link UnrestoredTabs#opening}, or -1 for a file the user opened. */
    private final int part;

    /** The request and position of a file the user opened, else null and 0. */
    private final Opening<OpenDocument> request;

    private final int requestPart;
    private Session.Tab saved;
    private OpenDocument open;
    private State state = State.WAITS;

    private Entry(Session.Tab tab, int part) {
      this(tab, part, null, 0);
    }

    private Entry(Session.Tab tab, int part, Opening<OpenDocument> request, int requestPart) {
      this.tab = tab;
      this.part = part;
      this.request = request;
      this.requestPart = requestPart;
      this.saved = tab;
    }

    /** Returns the tab as it was saved. */
    Session.Tab tab() {
      return tab;
    }

    /** Reports whether the tab's open has not ended. */
    boolean waits() {
      return state == State.WAITS;
    }

    /** Reports whether a save writes the entry. */
    private boolean saves() {
      return state != State.ENDED;
    }

    /** Returns its position in {@link UnrestoredTabs#opening}. */
    int part() {
      return part;
    }

    /** Records the tab the entry opened in; every save writes that tab from now on. */
    void opened(OpenDocument d) {
      open = d;
      state = State.ENDED;
    }

    /** Records that no tab opens: the file is gone, was canceled or shows in another window. */
    void end() {
      state = State.ENDED;
    }

    /** Keeps the entry for the next start: its file did not open and may still be there. */
    void keep() {
      state = State.KEPT;
    }

    /** Drops the unsaved buffer, which could not be read and is offered for recovery. */
    void dropBuffer() {
      saved = saved.withBuffer("");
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
      if (entry.waits()) {
        waiting.add(entry);
      }
    }
    return waiting;
  }

  /** Returns the ids of the unsaved buffers the saved entries name. */
  Set<String> buffers() {
    Set<String> ids = new HashSet<String>();
    for (Entry entry : entries) {
      if (entry.saves() && !entry.saved.buffer().isEmpty()) {
        ids.add(entry.saved.buffer());
      }
    }
    return ids;
  }

  /**
   * Adds a file the user opens, which every save writes where its tab will go until it answers.
   *
   * @param tab the file as a session tab
   * @param request the open it belongs to
   * @param position its position in the open
   * @return the entry, for {@link #ended}
   */
  Entry opening(Session.Tab tab, Opening<OpenDocument> request, int position) {
    Entry entry = new Entry(tab, -1, request, position);
    entries.add(entry);
    return entry;
  }

  /** Forgets a file the user opened, unless it is kept. */
  void ended(Entry entry) {
    if (entry.part < 0 && !entry.saves()) {
      entries.remove(entry);
    }
  }

  /**
   * Returns the kept entry of a file the user opened after the entry's own open failed, or null.
   * One that names an unsaved buffer is no such entry: its text opens by itself.
   *
   * @param requested the path as requested
   * @param real the real path
   */
  Entry kept(Path requested, Path real) {
    for (Entry entry : entries) {
      if (entry.state == State.KEPT
          && entry.saved.buffer().isEmpty()
          && (names(entry, requested) || names(entry, real))) {
        return entry;
      }
    }
    return null;
  }

  /** Returns the session's tab of a file that has not opened from it, or null. */
  Session.Tab saved(Path requested, Path real) {
    for (Entry entry : entries) {
      if (entry.saves()
          && (entry.request == null || entry.state == State.KEPT)
          && (names(entry, requested) || names(entry, real))) {
        return entry.saved;
      }
    }
    return null;
  }

  private static boolean names(Entry entry, Path file) {
    return file.toAbsolutePath().normalize().toString().equals(entry.saved.path());
  }

  /** Records that a waiting tab is late, so it takes no focus when it opens. */
  void late(Session.Tab tab) {
    Entry entry = find(tab);
    if (entry != null && entry.waits() && !opening.isLate(entry.part)) {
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
    if (now != shown || (active != null && active.saves())) {
      return null;
    }
    return active != null && active.open != null ? active.open : opening.lastLanded();
  }

  /**
   * Takes the entries out for another window, which adds them with {@link #adopt}. A file the user
   * opened that has not answered ends with its window.
   *
   * @return the entries, in order
   */
  List<Entry> takeAll() {
    List<Entry> taken = new ArrayList<Entry>();
    for (Entry entry : new ArrayList<Entry>(entries)) {
      if (entry.saves() && (entry.part >= 0 || entry.state == State.KEPT)) {
        taken.add(entry);
        entries.remove(entry);
      }
    }
    return taken;
  }

  /** Returns the kept entries that name no unsaved buffer: what the user may forget. */
  List<Entry> unreachable() {
    List<Entry> found = new ArrayList<Entry>();
    for (Entry entry : entries) {
      if (entry.state == State.KEPT && entry.saved.buffer().isEmpty()) {
        found.add(entry);
      }
    }
    return found;
  }

  /** Reports whether a save writes an entry of a file, so another open of it adds none. */
  boolean holds(Path file) {
    for (Entry entry : entries) {
      if (entry.saves() && names(entry, file)) {
        return true;
      }
    }
    return false;
  }

  /** Adds an entry of a closing window after the window's own. */
  void adopt(Entry from) {
    Entry entry = add(from.tab);
    entry.saved = from.saved;
    entry.state = from.state;
  }

  /**
   * Adds the waiting entries to the window's open tabs, each where its tab would open.
   *
   * @param documents the tabs a save writes, in tab order
   * @param tabs their session tabs, in the same order
   * @param at the shown tab's index, or -1
   * @return the tabs to save; the saved active tab stays the active one while the window restores,
   *     and while its file is out and the user chose no other tab
   */
  Merged merge(List<OpenDocument> documents, List<Session.Tab> tabs, int at) {
    if (!restoring && !anySaved()) {
      return new Merged(tabs, at);
    }
    List<Object> keys = new ArrayList<Object>(documents);
    List<Session.Tab> merged = new ArrayList<Session.Tab>(tabs);
    Object now = at < 0 ? null : keys.get(at);
    for (int n = 0; n < entries.size(); n++) {
      Entry entry = entries.get(n);
      if (entry.saves()) {
        int index = entry.request == null ? index(n, keys) : requestIndex(entry, keys);
        keys.add(index, entry);
        merged.add(index, entry.saved);
      }
    }
    boolean out = active != null && active.saves() && now == shown;
    if (active != null && (restoring || out)) {
      int saved = keys.indexOf(active.open == null ? active : active.open);
      if (saved >= 0) {
        return new Merged(merged, saved);
      }
    }
    return new Merged(merged, now == null ? -1 : keys.indexOf(now));
  }

  private boolean anySaved() {
    for (Entry entry : entries) {
      if (entry.saves()) {
        return true;
      }
    }
    return false;
  }

  /** As {@link Opening#index}: after the nearest earlier entry, before the nearest later one. */
  private int index(int n, List<Object> keys) {
    for (int i = n - 1; i >= 0; i--) {
      int at = entries.get(i).request == null ? position(entries.get(i), keys) : -1;
      if (at >= 0) {
        return at + 1;
      }
    }
    for (int i = n + 1; i < entries.size(); i++) {
      int at = entries.get(i).request == null ? position(entries.get(i), keys) : -1;
      if (at >= 0) {
        return at;
      }
    }
    return keys.size();
  }

  /** Returns where the tab of a file the user opened goes, by the files of its request. */
  private int requestIndex(Entry entry, List<Object> keys) {
    for (int p = entry.requestPart - 1; p >= 0; p--) {
      int at = requested(entry.request, p, keys);
      if (at >= 0) {
        return at + 1;
      }
    }
    for (int p = entry.requestPart + 1; p < entry.request.size(); p++) {
      int at = requested(entry.request, p, keys);
      if (at >= 0) {
        return at;
      }
    }
    return keys.size();
  }

  private int requested(Opening<OpenDocument> request, int part, List<Object> keys) {
    for (Entry entry : entries) {
      if (entry.request == request && entry.requestPart == part) {
        return keys.indexOf(entry);
      }
    }
    OpenDocument tab = request.tab(part);
    return tab == null ? -1 : keys.indexOf(tab);
  }

  private static int position(Entry entry, List<Object> keys) {
    return keys.indexOf(entry.open == null ? entry : entry.open);
  }
}
