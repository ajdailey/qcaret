package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.config.WindowState;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionCopy;
import io.github.ajdailey.qcaret.app.session.SessionLock;
import io.github.ajdailey.qcaret.app.session.SessionRewrite;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.session.SessionText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Saves the session of every window and has {@link SessionRestore} restore it; one per {@link
 * WindowSet}. {@link #start} takes the loaded file. With {@code restore} true this instance owns
 * the session and saves it from then on, during the restore too: a tab or window that has not
 * opened yet is written as it was saved. An instance that did not restore never saves, so {@code
 * -m} cannot replace the session.
 *
 * <p>A change arms one timer of {@value #DELAY_MILLIS} ms; further changes before it fires share
 * it, so a burst of edits cannot put the save off for good. The timer captures the state on the UI
 * thread and numbers the capture; a {@code qcaret-lifecycle-} worker writes it under {@link
 * #saveLock}, skipping a capture a later one has written, so the debounced save and the shutdown
 * save cannot land out of order. An unchanged session writes nothing. A timed save whose write
 * fails re-arms the timer from the UI thread at the {@link SaveBackoff} delay, so the session
 * reaches the file without a further change.
 *
 * <p>A quit that asks saves nothing from {@link #quitStarted} on, and captures the windows after
 * the last answer and before the first close ({@link #quitAnswered}), so the last save lists every
 * tab and a file an untitled document was saved to at a prompt. A Cancel ({@link #quitCanceled})
 * returns to the live state.
 *
 * <p>Only the holder of {@link SessionLock} writes the file. The launcher takes it for an instance
 * that restores; any other instance takes it for the one rewrite of {@link #forgetSearches}.
 *
 * <p>The per-file LRU holds {@value SessionStore#MAX_FILES} entries keyed by the opened document's
 * real path. Confined to the UI thread apart from {@link #write} and {@code retry}.
 */
final class SessionController implements DocumentController.FileMemory {
  /** Milliseconds from a change to the save it arms. */
  static final int DELAY_MILLIS = 2000;

  private static final Logger LOG = LoggerFactory.getLogger(SessionController.class);

  /** The per-file state, least recently used first. */
  private static final class FileLru extends LinkedHashMap<String, Session.FileState> {
    private static final long serialVersionUID = 1L;

    FileLru() {
      super(16, 0.75f, true);
    }

    @Override
    protected boolean removeEldestEntry(Map.Entry<String, Session.FileState> eldest) {
      return size() > SessionStore.MAX_FILES;
    }
  }

  /** One numbered capture. */
  record Capture(long sequence, Session session) {}

  private final WindowSet set;
  private final RecoveryController recovery;
  private final Workers workers;
  private final UiDispatcher ui;
  private final Map<String, Session.FileState> files = new FileLru();
  private final List<WindowState> placements = new ArrayList<WindowState>();
  private final SessionLimitNotice limits;
  private final Runnable changes =
      new Runnable() {
        @Override
        public void run() {
          changed();
        }
      };
  private final Runnable timer =
      new Runnable() {
        @Override
        public void run() {
          armed = false;
          save();
        }
      };

  /** Orders the writes of different workers; the UI thread never takes it. */
  private final ReentrantLock saveLock = new ReentrantLock();

  /** The newest capture written; guarded by {@link #saveLock}. */
  private long written;

  /** The session the file holds; guarded by {@link #saveLock}. */
  private Session lastWritten;

  /** True when the newest capture did not reach the file; guarded by {@link #saveLock}. */
  private boolean writeFailed;

  /** Guarded by {@link #saveLock}. */
  private final SaveBackoff backoff = new SaveBackoff();

  private SessionStore store;
  private boolean owner;
  private SessionRestore restoration;
  private boolean armed;
  private boolean closed;
  private long captured;
  private boolean held;
  private List<Session.Window> quitWindows;
  private ApplicationController first;
  private Runnable after =
      new Runnable() {
        @Override
        public void run() {
          LOG.debug("Session started with nothing to open after it");
        }
      };

  SessionController(WindowSet set, RecoveryController recovery, Workers workers, UiDispatcher ui) {
    this.set = set;
    this.recovery = recovery;
    this.workers = workers;
    this.ui = ui;
    this.limits = new SessionLimitNotice(set, ui);
  }

  /** Follows a new window's documents. */
  void attach(DocumentController documents) {
    documents.setFileMemory(this);
    documents.setSessionListener(changes);
  }

  /**
   * Takes the loaded session.
   *
   * @param window the window open now
   * @param sessions the store the session was loaded from
   * @param loaded the session
   * @param restore true to open its windows and tabs and own the file from then on
   * @param launchFiles true when {@code then} opens files named at the launch; a restore then keeps
   *     the window title plain until that open ends ({@link WindowTitle})
   * @param then runs on the UI thread at the end; it gives the window open now its first document
   */
  void start(
      ApplicationController window,
      SessionStore sessions,
      Session loaded,
      boolean restore,
      boolean launchFiles,
      Runnable then) {
    first = window;
    after = then;
    store = sessions;
    lastWritten = loaded;
    recovery.open(restore ? set.reserveBuffers(loaded) : null);
    List<Session.FileState> states = loaded.files();
    for (int i = states.size() - 1; i >= 0; i--) {
      files.put(states.get(i).path(), states.get(i));
    }
    if (!restore) {
      restoreRecent(loaded);
      recovery.start(null);
      after.run();
      return;
    }
    owner = true;
    restoreRecent(loaded);
    if (launchFiles) {
      window.windowTitle().hold();
    }
    for (Session.Window saved : loaded.windows()) {
      placements.add(saved.bounds());
    }
    SessionRestore started =
        new SessionRestore(
            set, recovery, ui, loaded, window, set.turns().backgroundPatience(), this::finish);
    restoration = started;
    started.start();
  }

  private void restoreRecent(Session loaded) {
    List<Path> recent = SessionRestore.paths(loaded.recent());
    for (ApplicationController window : set.windows()) {
      window.recentFiles().restore(recent);
    }
  }

  /** Ends the restore: late tabs still open afterwards. */
  private void finish(SessionRestore ended) {
    for (ApplicationController window : set.windows()) {
      if (window != first && window.documents().count() == 0) {
        window.documents().newDocument();
      }
    }
    after.run();
    set.openHandedLaunches();
    ended.reportSkipped();
    ended.reportNotTried();
    recovery.start(waitingBuffers());
    ended.reportDroppedComments();
    changed();
  }

  @Override
  public Session.FileState state(Path path) {
    return files.get(path.toString());
  }

  /** Moves the state of the files under a renamed entry to their new paths, keeping the order. */
  void moved(PathMove move) {
    List<Session.FileState> states = new ArrayList<Session.FileState>(files.values());
    List<Session.FileState> next = new ArrayList<Session.FileState>(states.size());
    boolean any = false;
    for (Session.FileState state : states) {
      Path path;
      try {
        path = Path.of(state.path());
      } catch (InvalidPathException e) {
        path = null;
      }
      Path moved = move.real(path);
      any |= moved != path;
      next.add(moved == path ? state : state.withPath(moved.toString()));
    }
    if (any) {
      files.clear();
      for (Session.FileState state : next) {
        files.put(state.path(), state);
      }
      changed();
    }
  }

  @Override
  public void remember(Session.FileState state) {
    files.put(state.path(), state);
    changed();
  }

  /**
   * Reports whether this instance saves the session.
   *
   * @return true after {@link #start} with {@code restore} true
   */
  boolean owner() {
    return owner;
  }

  /** Reports whether saved windows and tabs are still opening, late tabs aside. */
  boolean restoring() {
    return restoration != null && restoration.running();
  }

  /** Returns the ids of the unsaved buffers whose tab has not opened ({@link SessionRestore}). */
  Set<String> waitingBuffers() {
    return restoration == null ? Set.of() : restoration.buffers();
  }

  /** Hands a closing window's waiting tabs on ({@link SessionRestore#windowClosing}). */
  void windowClosing(ApplicationController window) {
    if (restoration != null) {
      restoration.windowClosing(window);
    }
  }

  /** Reports whether the save timer is armed. */
  boolean armed() {
    return armed;
  }

  /** Arms the timer unless it runs or this instance does not save. */
  void changed() {
    arm(DELAY_MILLIS);
  }

  /** Saves without waiting for the timer. */
  void saveNow() {
    if (owner && !held) {
      ui.cancelTimer(timer);
      armed = false;
      save();
    }
  }

  private void arm(int delay) {
    if (owner && !armed && !closed && !held) {
      armed = true;
      ui.timerExec(delay, timer);
    }
  }

  private void save() {
    if (closed) {
      return;
    }
    final Capture capture = capture(false);
    boolean started =
        workers.tryStart(
            Workers.Kind.LIFECYCLE,
            new Runnable() {
              @Override
              public void run() {
                if (!write(capture)) {
                  retry();
                }
              }
            });
    if (!started) {
      LOG.debug("Session not saved: workers are closed");
    }
  }

  /** Re-arms the timer at the backoff delay; the store logged the failure. */
  @WorkerThread
  private void retry() {
    final int delay;
    saveLock.lock();
    try {
      delay = backoff.delay();
    } finally {
      saveLock.unlock();
    }
    if (delay > 0) {
      LOG.debug("Session save retries in {} ms", delay);
      ui.asyncExec(
          new Runnable() {
            @Override
            public void run() {
              arm(delay);
            }
          });
    }
  }

  /** Holds further saves while a quit asks about unsaved documents. */
  void quitStarted() {
    if (owner && !closed) {
      held = true;
      ui.cancelTimer(timer);
      armed = false;
    }
  }

  /** Keeps the windows as they stand after the last answer, before the quit closes documents. */
  void quitAnswered() {
    if (held) {
      quitWindows = windows(false);
    }
  }

  /** Ends the hold after a Cancel or a failed save. */
  void quitCanceled() {
    held = false;
    changed();
  }

  /**
   * Removes the retained searches from the session file now: an owner writes a new capture, which
   * {@link SearchController#forgetHistory} left them out of, and restores the windows still to come
   * without theirs; any other instance goes through {@link SessionRewrite}. Either deletes the
   * copies {@link SessionCopy} kept.
   *
   * @param done receives the result on the UI thread
   */
  void forgetSearches(final Consumer<SessionRewrite.Result> done) {
    if (restoration != null) {
      restoration.forgetSearches();
    }
    final boolean own = owner;
    final Capture capture = owner && !closed ? capture(false) : null;
    boolean started =
        workers.tryStart(
            Workers.Kind.LIFECYCLE,
            new Runnable() {
              @Override
              public void run() {
                final SessionRewrite.Result result =
                    withoutCopies(capture == null ? removeSearches(own) : rewritten(capture));
                ui.asyncExec(
                    new Runnable() {
                      @Override
                      public void run() {
                        done.accept(result);
                      }
                    });
              }
            });
    if (!started) {
      LOG.debug("Session searches not removed: workers are closed");
      done.accept(SessionRewrite.Result.FAILED);
    }
  }

  /** Deletes the session copies; a failure turns a removal into {@code FAILED}. */
  @WorkerThread
  private SessionRewrite.Result withoutCopies(SessionRewrite.Result result) {
    SessionStore sessions = store;
    if (sessions == null) {
      return result;
    }
    try {
      SessionCopy.deleteAll(sessions.location().directory());
      return result;
    } catch (IOException e) {
      LOG.warn("Cannot delete the session copies: {}", LogText.reason(e));
      return result == SessionRewrite.Result.REMOVED ? SessionRewrite.Result.FAILED : result;
    }
  }

  /** Writes a capture without searches; the first save can have made an {@code .invalid} copy. */
  @WorkerThread
  private SessionRewrite.Result rewritten(Capture capture) {
    SessionStore sessions = store;
    boolean ok = write(capture) && (sessions == null || sessions.forgetMalformedSearches());
    return ok ? SessionRewrite.Result.REMOVED : SessionRewrite.Result.FAILED;
  }

  @WorkerThread
  private SessionRewrite.Result removeSearches(boolean own) {
    saveLock.lock();
    try {
      SessionStore sessions = store;
      return sessions == null
          ? SessionRewrite.Result.REMOVED
          : SessionRewrite.withoutSearches(sessions, own);
    } finally {
      saveLock.unlock();
    }
  }

  /**
   * Captures the session and numbers the capture. A quit's windows stand in for the live ones.
   *
   * @param buffers true when the dirty buffers were written as snapshots
   * @return the capture
   */
  Capture capture(boolean buffers) {
    List<Session.Window> windows = quitWindows == null ? windows(buffers) : quitWindows;
    List<String> names = new ArrayList<String>();
    for (Path path : set.recentPaths()) {
      names.add(path.toString());
    }
    List<Session.FileState> states = new ArrayList<Session.FileState>(files.values());
    Collections.reverse(states);
    SessionRestore from = restoration;
    int dropped = from != null && from.running() ? from.droppedComments() : 0;
    return new Capture(++captured, new Session(windows, names, states, dropped));
  }

  private List<Session.Window> windows(boolean buffers) {
    List<Session.Window> list = new ArrayList<Session.Window>();
    for (ApplicationController window : set.windows()) {
      list.add(window(window, bounds(window, list.size()), buffers));
    }
    if (restoration != null) {
      list.addAll(restoration.pending());
    }
    return list;
  }

  /** Returns a window's bounds; a {@code --window-*} start keeps the placements it loaded. */
  private WindowState bounds(ApplicationController window, int index) {
    if (!set.rememberWindow() && index < placements.size()) {
      return placements.get(index);
    }
    return window.windowState();
  }

  private static Session.Window window(
      ApplicationController window, WindowState bounds, boolean buffers) {
    DocumentController documents = window.documents();
    WorkspaceController workspace = window.workspace();
    FolderRestore.Folders folders = workspace.browse().sessionFolders();
    SearchController search = window.search();
    MainView view = window.view();
    return new Session.Window(
        bounds,
        documents.sessionTabs(buffers),
        documents.sessionActive(buffers),
        folders.workspace(),
        folders.browser(),
        SessionText.numbers(view.sideWeights()),
        folders.expanded(),
        search.resultsShown(),
        SessionText.numbers(view.dockWeights()),
        search.retained(),
        documents.closedFiles(),
        documents
            .sessionDisplay(window.bookmarkList().shown())
            .withOutline(window.outline().shown()),
        SessionText.numbers(view.resultsWeights()),
        new Session.Browse(
            folders.browsed(),
            workspace.browse().options().filter().text(),
            workspace.browse().options().hidden()),
        window.alwaysOnTop().saved());
  }

  /**
   * Writes a capture unless a later one was written or the file holds it already.
   *
   * @param capture the capture
   * @return false when this capture, or the later one in its place, did not reach the file
   */
  @WorkerThread
  boolean write(Capture capture) {
    saveLock.lock();
    try {
      if (store == null) {
        return true;
      }
      if (capture.sequence() <= written) {
        return !writeFailed;
      }
      written = capture.sequence();
      SessionStore.Write outcome = SessionStore.Write.WRITTEN;
      if (!capture.session().equals(lastWritten)) {
        outcome = store.write(capture.session());
        if (outcome == SessionStore.Write.WRITTEN) {
          lastWritten = capture.session();
          limits.check(capture.session());
        }
      }
      writeFailed = outcome != SessionStore.Write.WRITTEN;
      backoff.record(outcome);
      return !writeFailed;
    } finally {
      saveLock.unlock();
    }
  }

  /**
   * Stops the timer and the restore and returns the last capture.
   *
   * @param buffers true when the dirty buffers were written as snapshots
   * @return the capture, or null when this instance does not save
   */
  Capture close(boolean buffers) {
    closed = true;
    ui.cancelTimer(timer);
    if (restoration != null) {
      restoration.close();
    }
    return owner ? capture(buffers) : null;
  }
}
