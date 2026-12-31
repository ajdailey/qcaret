package io.github.ajdailey.qcaret.app.session;

import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.io.SettingsLinks;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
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
   * Copies the saved session, then deletes the copies past the newest {@link #KEEP}; a failed
   * delete logs at DEBUG.
   *
   * @param settings the settings directory
   * @param time the start's time
   * @param pid the process id
   * @return the copy, or null when no session is saved
   * @throws IOException when the session cannot be read or the copy cannot be written
   */
  public static Path keep(Path settings, Instant time, long pid) throws IOException {
    byte[] session;
    try (InputStream in = SettingsLinks.open(SafePaths.child(settings, SessionStore.FILE))) {
      session = in.readAllBytes();
    } catch (NoSuchFileException e) {
      return null;
    }
    Path folder = SafePaths.settingsDirectory(SafePaths.child(settings, FOLDER));
    Path copy = SafePaths.child(folder, "session-" + TIME.format(time) + "-" + pid + ".conf");
    AtomicFiles.writeOwnerOnly(copy, session);
    try {
      deletePast(folder, KEEP);
    } catch (IOException e) {
      LOG.debug("Cannot delete old session copies: {}", LogText.reason(e));
    }
    return copy;
  }

  /**
   * Deletes every copy, for Clear History: a copy holds the retained searches.
   *
   * @param settings the settings directory
   * @throws IOException when a copy cannot be deleted; the others are deleted
   */
  public static void deleteAll(Path settings) throws IOException {
    deletePast(SafePaths.child(settings, FOLDER), 0);
  }

  private static void deletePast(Path folder, int keep) throws IOException {
    List<String> names = new ArrayList<String>();
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
      for (Path entry : entries) {
        Path name = entry.getFileName();
        if (name != null && NAME.matcher(name.toString()).matches()) {
          names.add(name.toString());
        }
      }
    } catch (NoSuchFileException e) {
      return;
    }
    Collections.sort(names);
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
}
