package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.session.SessionText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Restores the saved windows for {@link SessionController}: the first into the window already open,
 * each further one into a new window at its saved bounds, and their tabs one after another in saved
 * order. A tab whose file does not answer ({@link OpenTurns}) is left behind and opens later at its
 * place, and the other files of its folder open after those of every other folder, at their places
 * too: a drive that hangs costs a patience for each file. Until a tab opened or its file failed,
 * every save writes it as it was: {@link UnrestoredTabs} holds the tabs of the open windows, {@link
 * #pending} the windows still to come.
 *
 * <p>A window can close during the restore; its waiting tabs go to the window activated last.
 * Confined to the UI thread.
 */
final class SessionRestore {
  /**
   * The wait for an unsaved buffer, whose read bounds its own wait for the original file ({@link
   * RecoveryController#restoreSnapshot}); past it the restore goes on without the tab.
   */
  static final Duration SNAPSHOT_PATIENCE = OpenTurns.PATIENCE.multipliedBy(2);

  /** The most file names one notice lists. */
  private static final int NOTICE_NAMES = 5;

  private static final Logger LOG = LoggerFactory.getLogger(SessionRestore.class);

  /** Goes on with the restore once, whichever of the tab's end and its lateness comes first. */
  private final class Step implements Runnable {
    private boolean taken;

    @Override
    public void run() {
      if (!taken) {
        taken = true;
        next();
      }
    }
  }

  /** A tab left for the end and the window its place is in, which ends its restore after it. */
  private record Held(Session.Tab tab, ApplicationController window) {}

  private final WindowSet set;
  private final RecoveryController recovery;
  private final UiDispatcher ui;
  private final Session loaded;
  private final ApplicationController first;
  private final Consumer<SessionRestore> finished;
  private final OpenTurns.Patience patience;
  private final List<String> skipped = new ArrayList<String>();

  /** The folders with a file that did not answer in time. */
  private final Set<Path> silent = new HashSet<Path>();

  /** The tabs of those folders, which open after the last window's, and the window of each. */
  private final Deque<Held> held = new ArrayDeque<Held>();

  /** The window of the held tab opened last. */
  private ApplicationController opened;

  private int windowIndex = -1;
  private int tabIndex;
  private ApplicationController window;

  /** The tab the restore waits for and what goes on after it. */
  private Session.Tab current;

  private Runnable step = NOTHING;
  private boolean searchesForgotten;
  private boolean running = true;
  private boolean closed;

  /**
   * Creates the restore, not started.
   *
   * @param set the windows
   * @param recovery reads the unsaved buffers
   * @param ui runs the timers
   * @param loaded the session
   * @param first the window open now
   * @param patience the patience the restored files share
   * @param finished runs once every tab opened, failed or is late
   */
  SessionRestore(
      WindowSet set,
      RecoveryController recovery,
      UiDispatcher ui,
      Session loaded,
      ApplicationController first,
      OpenTurns.Patience patience,
      Consumer<SessionRestore> finished) {
    this.set = set;
    this.recovery = recovery;
    this.ui = ui;
    this.loaded = loaded;
    this.first = first;
    this.patience = patience;
    this.finished = finished;
  }

  /** Starts with the first saved window. */
  void start() {
    next();
  }

  /** Reports whether saved windows and tabs are still opening, late tabs aside. */
  boolean running() {
    return running;
  }

  /** Stops the restore; a quit has captured what waits. */
  void close() {
    closed = true;
  }

  /** Leaves the retained searches out of the windows still to come. */
  void forgetSearches() {
    searchesForgotten = true;
  }

  /** Returns the saved windows not created yet, as they were saved. */
  List<Session.Window> pending() {
    List<Session.Window> pending = new ArrayList<Session.Window>();
    for (int i = windowIndex + 1; i < loaded.windows().size(); i++) {
      Session.Window saved = loaded.windows().get(i);
      pending.add(searchesForgotten ? saved.withoutSearches() : saved);
    }
    return pending;
  }

  /** Returns the ids of the unsaved buffers whose tab has not opened; no prune may delete them. */
  Set<String> buffers() {
    Set<String> ids = new HashSet<String>();
    for (Session.Window saved : pending()) {
      for (Session.Tab tab : saved.tabs()) {
        ids.add(tab.buffer());
      }
    }
    for (ApplicationController open : set.windows()) {
      ids.addAll(open.documents().unrestored().buffers());
    }
    ids.remove("");
    return ids;
  }

  /**
   * Hands a closing window's entries, waiting and kept, to the other window activated last: the
   * user has not seen their tabs.
   *
   * @param closing the window, still open
   */
  void windowClosing(ApplicationController closing) {
    ApplicationController target = null;
    for (ApplicationController open : set.activationOrder()) {
      if (open != closing) {
        target = open;
      }
    }
    if (target == null) {
      return;
    }
    for (UnrestoredTabs.Entry entry : closing.documents().unrestored().takeAll()) {
      target.documents().unrestored().adopt(entry);
      Session.Tab tab = entry.tab();
      if (entry.waits() && !toCome(tab)) {
        // Its open ended with the window, without a call.
        open(tab, target, tab == current ? step : NOTHING);
      }
    }
  }

  private static final Runnable NOTHING =
      new Runnable() {
        @Override
        public void run() {
          // The restore has gone on.
        }
      };

  /** Reports whether the restore has yet to open a tab. */
  private boolean toCome(Session.Tab tab) {
    for (Held waits : held) {
      if (waits.tab() == tab) {
        return true;
      }
    }
    List<Session.Tab> tabs = saved();
    for (int i = tabIndex; i < tabs.size(); i++) {
      if (tabs.get(i) == tab) {
        return true;
      }
    }
    return false;
  }

  private List<Session.Tab> saved() {
    return windowIndex < 0 || windowIndex >= loaded.windows().size()
        ? List.of()
        : loaded.windows().get(windowIndex).tabs();
  }

  /** Opens the next saved tab, or ends the restore. */
  private void next() {
    if (closed) {
      return;
    }
    Session.Tab tab = nextTab();
    while (tab != null) {
      ApplicationController owner = owner(tab);
      if (owner != null) {
        current = tab;
        step = new Step();
        open(tab, owner, step);
        return;
      }
      tab = nextTab();
    }
    running = false;
    finished.accept(this);
  }

  /** Returns the next tab to open, taking the next window as needed; null at the end. */
  private Session.Tab nextTab() {
    while (windowIndex < loaded.windows().size()) {
      while (tabIndex < saved().size()) {
        Session.Tab tab = saved().get(tabIndex++);
        Path folder = folder(tab);
        if (folder == null || !silent.contains(folder)) {
          return tab;
        }
        held.add(new Held(tab, window));
      }
      ended(window);
      windowIndex++;
      tabIndex = 0;
      if (windowIndex < loaded.windows().size()) {
        restoreWindow(loaded.windows().get(windowIndex));
      }
    }
    ended(opened);
    opened = null;
    if (held.isEmpty()) {
      return null;
    }
    Held next = held.remove();
    opened = next.window();
    return next.tab();
  }

  /** Ends a window's restore unless tabs of it are held; one that closed has none. */
  private void ended(ApplicationController ending) {
    if (ending == null || !set.windows().contains(ending)) {
      return;
    }
    for (Held waits : held) {
      if (waits.window() == ending) {
        return;
      }
    }
    ending.documents().restoreEnded();
  }

  /** Returns the folder of a saved tab's file; null for an unsaved buffer and a bad path. */
  private static Path folder(Session.Tab tab) {
    try {
      return tab.buffer().isEmpty() ? Path.of(tab.path()).getParent() : null;
    } catch (InvalidPathException e) {
      return null;
    }
  }

  /** Returns the window a saved tab waits in, or null once it ended. */
  private ApplicationController owner(Session.Tab tab) {
    for (ApplicationController open : set.windows()) {
      UnrestoredTabs.Entry entry = open.documents().unrestored().find(tab);
      if (entry != null && entry.waits()) {
        return open;
      }
    }
    return null;
  }

  /** Takes a saved window; one that cannot be created gives its tabs to the first window. */
  private void restoreWindow(Session.Window saved) {
    window = windowIndex == 0 ? first : set.openRestored(saved.bounds());
    if (window == null) {
      LOG.warn("A session window was not created; its tabs open in the first window");
      ApplicationController target = set.windows().contains(first) ? first : set.target();
      if (target != null) {
        for (Session.Tab tab : saved.tabs()) {
          target.documents().unrestored().entry(tab);
        }
      }
      return;
    }
    if (!set.windows().contains(window)) {
      return;
    }
    window.documents().beginRestore(saved.tabs(), saved.active());
    WorkspaceBrowse browse = window.workspace().browse();
    browse.restore(saved.browse().filter(), saved.browse().hidden());
    browse.restoreFolders(
        saved.workspace(), saved.browse().folder(), saved.browser(), paths(saved.expanded()));
    setWeights(window.view(), saved);
    window.search().restore(searchesForgotten ? List.of() : saved.searches(), saved.results());
    window.documents().restoreClosed(saved.closed());
    window.documents().restoreDisplay(saved.display());
    window.bookmarkList().restore(saved.display().bookmarks());
    window.outline().restore(saved.display().outline());
    window.alwaysOnTop().restore(saved.onTop());
  }

  private static void setWeights(MainView view, Session.Window window) {
    int[] side = SessionText.numbers(window.sideWeights());
    if (validWeights(side)) {
      view.setSideWeights(side);
    }
    int[] docks = SessionText.numbers(window.dockWeights());
    if (validWeights(docks)) {
      view.setDockWeights(docks);
    }
    int[] results = SessionText.numbers(window.resultsWeights());
    if (validWeights(results)) {
      view.setResultsWeights(results);
    }
  }

  private static boolean validWeights(int[] weights) {
    return weights.length == 2 && weights[0] > 0 && weights[1] > 0;
  }

  /** Returns the paths that parse. */
  static List<Path> paths(List<String> names) {
    List<Path> paths = new ArrayList<Path>();
    for (String name : names) {
      try {
        paths.add(Path.of(name));
      } catch (InvalidPathException e) {
        LOG.debug("A session path does not parse");
      }
    }
    return paths;
  }

  /** Opens a waiting tab in a window; {@code on} runs once it opened, failed or is late. */
  private void open(Session.Tab tab, ApplicationController owner, Runnable on) {
    if (tab.buffer().isEmpty()) {
      openFile(tab, owner, on);
    } else {
      openBuffer(tab, owner, on);
    }
  }

  private void openFile(final Session.Tab tab, ApplicationController owner, final Runnable on) {
    owner
        .documents()
        .restore(
            tab,
            patience,
            new Consumer<String>() {
              @Override
              public void accept(String name) {
                skip(name);
              }
            },
            new Runnable() {
              @Override
              public void run() {
                silent.add(folder(tab));
                on.run();
              }
            },
            on);
  }

  /**
   * Opens a tab's unsaved buffer. One whose buffer cannot be read opens its file; one whose file
   * has unsaved changes in another tab stays waiting, so its snapshot is kept for the next start.
   */
  private void openBuffer(
      final Session.Tab tab, final ApplicationController owner, final Runnable on) {
    final boolean[] failed = new boolean[1];
    final Runnable late =
        new Runnable() {
          @Override
          public void run() {
            owner.documents().unrestored().late(tab);
            on.run();
          }
        };
    ui.timerExec((int) SNAPSHOT_PATIENCE.toMillis(), late);
    recovery.restoreSnapshot(
        tab,
        owner.documents(),
        new Consumer<String>() {
          @Override
          public void accept(String problem) {
            LOG.warn("A snapshot buffer was not restored: {}", LogText.oneLine(problem));
            owner.queueNotice(problem);
            failed[0] = true;
          }
        },
        new Runnable() {
          @Override
          public void run() {
            ui.cancelTimer(late);
            bufferEnded(tab, owner, failed[0], on);
          }
        });
  }

  private void bufferEnded(
      Session.Tab tab, ApplicationController started, boolean failed, Runnable on) {
    ApplicationController owner = closed ? null : owner(tab);
    if (owner != started) {
      // Opened, or its window closed and the tab opens again in another one.
      on.run();
      return;
    }
    if (!failed) {
      owner.queueNotice(UiText.RECOVERY_TAB_DIRTY.format(tab.path()));
      on.run();
      return;
    }
    // The snapshot file stays and is offered for recovery.
    owner.documents().unrestored().find(tab).dropBuffer();
    if (tab.path().isEmpty()) {
      owner.documents().unrestored().find(tab).end();
      skip(tab.title());
      on.run();
    } else {
      openFile(tab, owner, on);
    }
  }

  private void skip(String name) {
    skipped.add(name);
    if (!running) {
      reportSkipped();
    }
  }

  /** Shows and logs the count of the files not tried, if any; every one stays in the session. */
  void reportNotTried() {
    int count = patience.notTried();
    if (count > 0) {
      LOG.warn("{} session files not opened: too many files do not answer", count);
      ApplicationController target = set.target();
      if (target != null) {
        target.queueNotice(UiText.SESSION_NOT_TRIED.format(count));
      }
    }
  }

  /** Shows and logs the names of the tabs that did not open, if any. */
  void reportSkipped() {
    if (skipped.isEmpty()) {
      return;
    }
    int shown = Math.min(NOTICE_NAMES, skipped.size());
    String names = String.join(", ", skipped.subList(0, shown));
    if (shown < skipped.size()) {
      names = UiText.SESSION_SKIPPED_MORE.format(names, skipped.size() - shown);
    }
    String notice = UiText.SESSION_SKIPPED.format(names);
    if (LOG.isWarnEnabled()) {
      LOG.warn("{}", LogText.oneLine(notice));
    }
    ApplicationController target = set.target();
    if (target != null) {
      target.queueNotice(notice);
    }
    skipped.clear();
  }

  /** Returns the comments the loaded file's save left out, not reported before the restore ends. */
  int droppedComments() {
    return loaded.droppedComments();
  }

  /** Shows the count once; the save after the restore clears the key. */
  void reportDroppedComments() {
    int dropped = loaded.droppedComments();
    ApplicationController target = set.target();
    if (dropped > 0 && target != null) {
      LOG.warn("The last save left out {} bookmark comments", dropped);
      target.queueNotice(
          UiText.SESSION_COMMENTS_DROPPED.format(dropped, SessionStore.MAX_COMMENTS));
    }
  }
}
