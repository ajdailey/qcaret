package io.github.ajdailey.qcaret.launcher;

import io.github.ajdailey.qcaret.app.config.ErrorExitMarker;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionCopy;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * What a start does about the {@link ErrorExitMarker}, decided before the Display. A start that
 * restores the session and finds the marker skips the session's windows, keeps a copy of the
 * session ({@link SessionCopy}), since its own save replaces them, moves the snapshot files into a
 * recovery directory so the recovery dialog offers them, and deletes the marker. When the copy
 * fails, the start must not own the session, and the snapshot files stay: the session's tabs name
 * them, and the next start restores both. A start that finds the marker pending shows the notice,
 * naming the crash file the marker records when it is a {@link CrashLog} name; one that does not
 * restore rewrites the marker as shown.
 *
 * @param skipped true when the session's windows are not restored
 * @param notice true when the start shows the notice
 * @param crashFile the crash file the notice names, or null
 * @param session the copy of the skipped session; failed when the start must not own the session
 */
record ErrorExitStart(boolean skipped, boolean notice, Path crashFile, SessionCopy.Result session) {
  private static final Logger LOG = LoggerFactory.getLogger(ErrorExitStart.class);

  /**
   * Reads the marker and updates it for this start.
   *
   * @param marker the marker
   * @param restore true when this start restores and owns the session
   * @param opensWindows false when {@code session.restore} is off, so any start replaces the
   *     session's windows; a failed copy then keeps nothing
   * @param settings the settings directory
   * @param saved the session loaded from it
   * @param now the start time in milliseconds, which names the recovery directory and the copy
   * @return what the start does
   */
  static ErrorExitStart begin(
      ErrorExitMarker marker,
      boolean restore,
      boolean opensWindows,
      Path settings,
      Session saved,
      long now) {
    ErrorExitMarker.State state = marker.read();
    boolean skipped = restore && state != ErrorExitMarker.State.ABSENT;
    boolean notice = state == ErrorExitMarker.State.PENDING;
    Path crashFile = notice ? CrashLog.resolve(settings, marker.crashFile()) : null;
    SessionCopy.Result session = SessionCopy.Result.NONE;
    if (skipped) {
      LOG.info("The last run closed after an internal error; its session windows are skipped");
      try {
        session =
            SessionCopy.keep(
                settings, saved, Instant.ofEpochMilli(now), ProcessHandle.current().pid());
        if (session.failed() && !opensWindows) {
          session = SessionCopy.Result.NONE;
        }
        if (!session.failed()) {
          moveSnapshots(settings, now);
        }
      } finally {
        // A marker left behind would fail every later start the same way.
        marker.clear();
      }
    } else if (notice) {
      LOG.info("The last run closed after an internal error");
      marker.markShown();
    }
    return new ErrorExitStart(skipped, notice, crashFile, session);
  }

  /**
   * Moves the snapshot files into a recovery directory named for the start, so the recovery dialog
   * offers them; a failure logs a WARN.
   *
   * @param settings the settings directory
   * @param now the start time in milliseconds
   */
  static void moveSnapshots(Path settings, long now) {
    try {
      int moved = RecoveryStore.moveSnapshotsToRecovery(settings, "snapshot-" + now, Set.of());
      if (moved > 0) {
        LOG.info("{} snapshot buffers moved to recovery", moved);
      }
    } catch (IOException | DirectoryIteratorException e) {
      LOG.warn("Cannot move the snapshot buffers to recovery: {}", LogText.oneLine(e.getMessage()));
    }
  }
}
