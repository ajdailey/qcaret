package io.github.ajdailey.qcaret.app.session;

import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.io.SettingsLinks;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.Streams;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Copies of the session that a start after an internal error skips, since that start saves its own
 * windows over it: {@code <settings>/logs/session-<yyyyMMdd'T'HHmmssSSS'Z'>-<pid>.conf},
 * owner-only. The UTC time first makes the names sort by time. Each start has its own copy, so a
 * second error does not replace the first one's. Blocking.
 */
public final class SessionCopy {
  /** Copies kept in the logs folder. */
  static final int KEEP = 10;

  private static final Logger LOG = LoggerFactory.getLogger(SessionCopy.class);
  private static final String FOLDER = "logs";
  private static final Pattern NAME =
      Pattern.compile("session-[0-9]{8}T[0-9]{9}Z-[0-9]{1,18}\\.conf");
  private static final DateTimeFormatter TIME =
      DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmssSSS'Z'").withZone(ZoneOffset.UTC);

  private SessionCopy() {}

  /**
   * What {@link #keep} did.
   *
   * @param copy the copy, or null when there is none
   * @param failed true when a session with tabs could not be copied; the caller must not save over
   *     it
   */
  public record Result(Path copy, boolean failed) {
    /** No copy, and none needed. */
    public static final Result NONE = new Result(null, false);
  }

  /**
   * Copies the saved session when it has tabs, then deletes the copies past the newest {@link
   * #KEEP}, never the one just written, nor in a folder that is a link. A failed copy logs one
   * WARN, a failed delete logs at DEBUG.
   *
   * @param settings the settings directory
   * @param session the session loaded from it
   * @param time the start's time
   * @param pid the process id
   * @return the copy, or why there is none
   */
  public static Result keep(Path settings, Session session, Instant time, long pid) {
    if (!hasTabs(session)) {
      return Result.NONE;
    }
    Path folder;
    Path copy;
    try {
      byte[] content;
      try (InputStream in = SettingsLinks.open(SafePaths.child(settings, SessionStore.FILE))) {
        content = Streams.readLimited(in, SessionStore.MAX_BYTES);
      }
      folder = SafePaths.settingsDirectory(SafePaths.child(settings, FOLDER));
      copy = SafePaths.child(folder, "session-" + TIME.format(time) + "-" + pid + ".conf");
      AtomicFiles.writeOwnerOnly(copy, content);
    } catch (IOException e) {
      LOG.warn("Cannot keep a copy of the session: {}", LogText.reason(e));
      return new Result(null, true);
    }
    try {
      if (!SafePaths.passesLink(settings, SafePaths.child(settings, FOLDER))) {
        deletePast(folder, KEEP - 1, copy);
      }
    } catch (IOException e) {
      LOG.debug("Cannot delete old session copies: {}", LogText.reason(e));
    }
    return new Result(copy, false);
  }

  private static boolean hasTabs(Session session) {
    for (Session.Window window : session.windows()) {
      if (!window.tabs().isEmpty()) {
        return true;
      }
    }
    return false;
  }

  /**
   * Deletes every copy, for Clear History: a copy holds the retained searches.
   *
   * @param settings the settings directory
   * @throws IOException when a copy cannot be deleted; the others are deleted
   */
  public static void deleteAll(Path settings) throws IOException {
    deletePast(SafePaths.child(settings, FOLDER), 0, null);
  }

  /** Deletes the copies past the newest {@code keep}, leaving {@code spared} out of the count. */
  private static void deletePast(Path folder, int keep, Path spared) throws IOException {
    List<String> names;
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
      names = copies(entries, spared);
    } catch (NoSuchFileException | NotDirectoryException e) {
      return;
    }
    IOException failure = null;
    for (int i = 0; i < names.size() - keep; i++) {
      try {
        Files.deleteIfExists(SafePaths.child(folder, names.get(i)));
      } catch (IOException e) {
        failure = e;
      }
    }
    if (failure != null) {
      throw failure;
    }
  }

  /**
   * Returns the names of the copies among a folder's entries, oldest first.
   *
   * @param entries the entries
   * @param spared an entry to leave out, or null
   * @return the names
   * @throws IOException when the folder cannot be read to its end
   */
  static List<String> copies(Iterable<Path> entries, Path spared) throws IOException {
    List<String> names = new ArrayList<String>();
    try {
      for (Path entry : entries) {
        Path name = entry.getFileName();
        if (name != null && !entry.equals(spared) && NAME.matcher(name.toString()).matches()) {
          names.add(name.toString());
        }
      }
    } catch (DirectoryIteratorException e) {
      throw e.getCause();
    }
    Collections.sort(names);
    return names;
  }
}
