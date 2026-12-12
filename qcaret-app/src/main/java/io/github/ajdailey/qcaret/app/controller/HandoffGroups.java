package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Groups the handoffs a running instance receives: they collect until {@link #QUIET_MILLIS} pass
 * with no new one and open as one request, their files in arrival order, so the request selects
 * only the last arrival's last file. Confined to the UI thread.
 *
 * <p>A handoff with {@code -n}, a {@code --window-*} option or {@code --diff} opens alone, and so
 * does each group: such a handoff, or one whose target window differs from the group's, first
 * closes the group. Per-file options ({@code +line}, {@code -r}, {@code -e}) stay with their file.
 * A closed request waits in the {@link Hold}, one at a time in arrival order, then goes to the
 * opener. {@link #stop} drops every request not yet opened with a WARN.
 */
public final class HandoffGroups {
  /** Quiet time after the last handoff that closes a group. */
  static final int QUIET_MILLIS = 200;

  /** Holds a closed request until it may open, such as while a modal dialog shows. */
  public interface Hold {
    /**
     * Runs a task once nothing holds it; on the UI thread.
     *
     * @param task the task
     */
    void whenClear(Runnable task);
  }

  /** A hold that runs each task at once. */
  static final Hold NONE =
      new Hold() {
        @Override
        public void whenClear(Runnable task) {
          task.run();
        }
      };

  /** Opens one closed request. */
  interface Opener {
    /**
     * Opens a request.
     *
     * @param request the request
     */
    void open(StartupRequest request);
  }

  private static final Logger LOG = LoggerFactory.getLogger(HandoffGroups.class);

  private record Closed(StartupRequest request, int handoffs) {}

  private final UiDispatcher ui;
  private final Opener opener;
  private final List<StartupRequest> group = new ArrayList<StartupRequest>();
  private final Deque<Closed> ready = new ArrayDeque<Closed>();
  private Hold hold = NONE;
  private Object target;
  private Closed held;
  private boolean stopped;

  private final Runnable quiet =
      new Runnable() {
        @Override
        public void run() {
          close();
        }
      };

  /**
   * Creates the grouping.
   *
   * @param ui arms the quiet timer
   * @param opener opens each closed request
   */
  HandoffGroups(UiDispatcher ui, Opener opener) {
    this.ui = ui;
    this.opener = opener;
  }

  /**
   * Sets the hold closed requests wait in.
   *
   * @param hold the hold
   */
  void setHold(Hold hold) {
    this.hold = hold;
  }

  /**
   * Adds a handoff.
   *
   * @param request the handoff
   * @param window the window it would open in now, or null
   */
  void add(StartupRequest request, Object window) {
    if (LOG.isDebugEnabled()) {
      LOG.debug("Handoff received: {} files", request.files().size());
    }
    if (stopped) {
      WindowSet.logDropped(request);
      return;
    }
    if (!shares(request)) {
      close();
      release(new Closed(request, 1));
      return;
    }
    if (!group.isEmpty() && window != target) {
      close();
    }
    group.add(request);
    target = window;
    ui.cancelTimer(quiet);
    ui.timerExec(QUIET_MILLIS, quiet);
  }

  /** Drops the requests not yet opened with a WARN; the quit has begun. */
  void stop() {
    stopped = true;
    ui.cancelTimer(quiet);
    for (StartupRequest request : group) {
      WindowSet.logDropped(request);
    }
    group.clear();
    if (held != null) {
      WindowSet.logDropped(held.request());
      held = null;
    }
    for (Closed closed : ready) {
      WindowSet.logDropped(closed.request());
    }
    ready.clear();
  }

  private static boolean shares(StartupRequest request) {
    return !request.newWindow() && !request.placesWindow() && request.diffLeft() == null;
  }

  private void close() {
    ui.cancelTimer(quiet);
    if (group.isEmpty()) {
      return;
    }
    List<FileRequest> files = new ArrayList<FileRequest>();
    for (StartupRequest request : group) {
      files.addAll(request.files());
    }
    Closed closed = new Closed(group.get(0).withFiles(files), group.size());
    group.clear();
    target = null;
    release(closed);
  }

  private void release(Closed closed) {
    ready.add(closed);
    next();
  }

  private void next() {
    if (held != null || ready.isEmpty()) {
      return;
    }
    final Closed closed = ready.poll();
    held = closed;
    hold.whenClear(
        new Runnable() {
          @Override
          public void run() {
            if (held != closed) {
              return;
            }
            held = null;
            if (LOG.isDebugEnabled()) {
              LOG.debug(
                  "Handed request opens: {} files from {} handoffs",
                  closed.request().files().size(),
                  closed.handoffs());
            }
            opener.open(closed.request());
            next();
          }
        });
  }
}
