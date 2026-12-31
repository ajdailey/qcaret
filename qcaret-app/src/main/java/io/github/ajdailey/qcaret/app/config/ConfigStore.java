package io.github.ajdailey.qcaret.app.config;

import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import io.github.ajdailey.qcaret.core.io.PropertiesFiles;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.io.SettingsLinks;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.Streams;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loads and saves {@link Preferences} in {@code qcaret.conf} in the settings directory. Both block,
 * so they run off the UI thread; a lock serializes them. Thread-safe.
 *
 * <p>The file is Java properties with {@code version=1}; a file without {@code version} is read as
 * version 1, so an empty portable marker is valid. It is read through {@link PropertiesFiles}, as
 * UTF-8 or, when it holds a malformed UTF-8 sequence, ISO-8859-1, and written as ASCII with Unicode
 * escapes. A file that cannot be read, is over {@link #MAX_BYTES}, does not parse or has another
 * version is malformed: defaults apply, one WARN names it, and the first save copies it to {@code
 * qcaret.conf.invalid} before replacing it. A value that does not parse falls back to its default.
 * A read-only settings directory disables saving with one WARN. Only file names and keys are
 * logged, never values.
 *
 * <p>{@link #save} re-reads the file and writes only the keys that differ between the two settings
 * it is given, so another process's newer values and keys this version does not know stay. A
 * missing or malformed file gets every key. Saves write atomically ({@link AtomicFiles}), through a
 * symbolic link to the file it names. Two processes saving within the same read and write can still
 * lose one write: no file lock is held.
 *
 * <p>The path keys ({@code search.history.directory.N}, {@code workspace.favorite.N}, {@code
 * workspace.default}) pass through {@link InstallPaths}: a load resolves a relative value, a save
 * writes a path under the installation relative in portable and explicit mode. A load that reads a
 * stored value {@link InstallPaths#write} would change rewrites the file first with those keys
 * relative, as a save writes it, so a path stored absolute keeps working after the installation
 * moves; a save is not certain to follow in a run.
 */
public final class ConfigStore {
  /** Largest file read or written; a longer one is malformed. */
  public static final int MAX_BYTES = 1 << 20;

  /** The format version written. */
  public static final String VERSION = "1";

  static final String VERSION_KEY = "version";
  static final String INVALID_SUFFIX = ".invalid";

  private static final Logger LOG = LoggerFactory.getLogger(ConfigStore.class);

  /** A line of a malformed file, after a UTF-8 BOM or not, holding a key outside the history. */
  private static final Pattern NO_HISTORY =
      Pattern.compile(
          "(?s)(?!.*search\\.history\\.)(\u00ef\u00bb\u00bf)?[ \\t\\f]*"
              + "[A-Za-z][\\w.-]*[ \\t\\f]*[=:]");

  private final SettingsLocation location;
  private final InstallPaths paths;
  private final ReentrantLock lock = new ReentrantLock();
  private boolean keepInvalid;
  private boolean saveDisabled;

  /**
   * Creates the store; nothing is read until {@link #load}.
   *
   * @param location the settings directory
   */
  public ConfigStore(SettingsLocation location) {
    this.location = location;
    this.paths = new InstallPaths(location);
  }

  /**
   * Returns the settings directory.
   *
   * @return the location
   */
  public SettingsLocation location() {
    return location;
  }

  /**
   * Returns the settings when the file holds none: {@link Preferences#DEFAULTS}, with {@code
   * session.snapshot} on in per-user mode.
   *
   * @return the defaults for this location's mode
   */
  public Preferences defaults() {
    return PreferenceKeys.read(
        new Properties(), Path.of(SettingsLocation.SETTINGS_FILE), location.mode());
  }

  /**
   * Reports whether saving is disabled because the directory is read-only.
   *
   * @return true after a load or save found the directory read-only
   */
  public boolean saveDisabled() {
    lock.lock();
    try {
      return saveDisabled;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Reads the settings. Blocking.
   *
   * @return the settings; defaults when the file is missing or malformed
   */
  public Preferences load() {
    lock.lock();
    try {
      Path dir = location.directory();
      if (Files.isDirectory(dir) && !Files.isWritable(dir)) {
        disableSaving();
      }
      Path file = SafePaths.child(dir, SettingsLocation.SETTINGS_FILE);
      Properties properties = read(file);
      if (properties == null) {
        return defaults();
      }
      relativize(file, properties);
      for (String key : properties.stringPropertyNames()) {
        if (PreferenceKeys.holdsPath(key)) {
          properties.setProperty(key, paths.read(properties.getProperty(key)));
        }
      }
      return PreferenceKeys.read(properties, file, location.mode());
    } catch (IOException e) {
      LOG.warn(
          "Cannot read settings in {}: {}",
          LogText.oneLine(location.directory()),
          LogText.oneLine(e.getMessage()));
      keepInvalid = true;
      return defaults();
    } finally {
      lock.unlock();
    }
  }

  /**
   * Reads the settings again, as {@link #load}, for a process that already runs on them. Blocking.
   *
   * @return the settings; defaults when the file is missing, null when it cannot be read or parsed
   */
  public Preferences reload() {
    lock.lock();
    try {
      Preferences read = load();
      return keepInvalid ? null : read;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Writes the keys that differ between two settings over the file's current keys, atomically,
   * creating a per-user directory first, and replaces a legacy {@code ui.themeFile} line with
   * {@code ui.editorColors}. Does nothing when no key differs, the file is valid and holds no
   * legacy line. Blocking.
   *
   * @param before the settings the change started from
   * @param after the settings to save
   * @return false when saving is disabled or the write failed, which is logged
   */
  public boolean save(Preferences before, Preferences after) {
    lock.lock();
    try {
      if (saveDisabled) {
        return false;
      }
      Path dir = location.directory();
      if (location.mode() == SettingsMode.PER_USER && !Files.isDirectory(dir)) {
        SafePaths.settingsDirectory(dir);
      }
      Path file = SafePaths.child(dir, SettingsLocation.SETTINGS_FILE);
      Map<String, String> changed = changes(before, after);
      Properties properties = read(file);
      if (properties == null) {
        properties = new Properties();
        changed.putAll(PreferenceKeys.write(after));
      } else if (!PreferenceKeys.dropLegacy(properties, after) && changed.isEmpty()) {
        return true;
      }
      for (Map.Entry<String, String> entry : changed.entrySet()) {
        if (entry.getValue() == null) {
          properties.remove(entry.getKey());
        } else if (PreferenceKeys.holdsPath(entry.getKey())) {
          properties.setProperty(entry.getKey(), paths.write(entry.getValue()));
        } else {
          properties.setProperty(entry.getKey(), entry.getValue());
        }
      }
      properties.setProperty(VERSION_KEY, VERSION);
      byte[] bytes = format(properties);
      if (bytes.length > MAX_BYTES) {
        LOG.warn("Settings not saved: {} would be over 1 MiB", SettingsLocation.SETTINGS_FILE);
        return false;
      }
      if (keepInvalid && Files.exists(file)) {
        Path invalid = SafePaths.child(dir, SettingsLocation.SETTINGS_FILE + INVALID_SUFFIX);
        try (InputStream in = SettingsLinks.open(file)) {
          AtomicFiles.writeReplacingLink(invalid, in);
        }
      }
      keepInvalid = false;
      AtomicFiles.writeReplacingLink(SettingsLinks.resolve(file), bytes);
      return true;
    } catch (IOException e) {
      saveFailed(e);
      return false;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Removes the search history from {@code qcaret.conf.invalid} and from a malformed {@code
   * qcaret.conf} ({@link MalformedFile}). A failure logs one WARN. Blocking.
   *
   * @return false when either file may still hold history
   */
  public boolean forgetMalformedHistory() {
    lock.lock();
    try {
      Path dir = location.directory();
      Path file = SafePaths.child(dir, SettingsLocation.SETTINGS_FILE);
      Path invalid = SafePaths.child(dir, SettingsLocation.SETTINGS_FILE + INVALID_SUFFIX);
      MalformedFile.retainLines(invalid, MAX_BYTES, NO_HISTORY);
      if (read(file) == null && keepInvalid) {
        MalformedFile.retainLines(file, MAX_BYTES, NO_HISTORY);
      }
      return true;
    } catch (IOException e) {
      LOG.warn(
          "Cannot remove the search history from a malformed {} or {}: {}",
          SettingsLocation.SETTINGS_FILE,
          SettingsLocation.SETTINGS_FILE + INVALID_SUFFIX,
          LogText.reason(e));
      return false;
    } finally {
      lock.unlock();
    }
  }

  /**
   * Writes the file with every path key {@link InstallPaths#write} changes rewritten, unless saving
   * is disabled or no key changes.
   */
  private void relativize(Path file, Properties properties) {
    if (saveDisabled) {
      return;
    }
    Properties rewritten = new Properties();
    rewritten.putAll(properties);
    boolean changed = false;
    for (String key : properties.stringPropertyNames()) {
      if (PreferenceKeys.holdsPath(key)) {
        String stored = properties.getProperty(key);
        String written = paths.write(stored);
        if (!written.equals(stored)) {
          rewritten.setProperty(key, written);
          changed = true;
        }
      }
    }
    if (!changed) {
      return;
    }
    rewritten.setProperty(VERSION_KEY, VERSION);
    try {
      AtomicFiles.writeReplacingLink(SettingsLinks.resolve(file), format(rewritten));
      LOG.info(
          "Path keys under the installation rewritten relative in {}",
          SettingsLocation.SETTINGS_FILE);
    } catch (IOException e) {
      saveFailed(e);
    }
  }

  private void saveFailed(IOException e) {
    // A denied move alone says nothing about the directory: on Windows a directory at the
    // target or a file open elsewhere is denied too, and the next save can succeed.
    if (Files.isDirectory(location.directory()) && !Files.isWritable(location.directory())) {
      disableSaving();
    } else {
      LOG.warn(
          "Cannot save settings in {}: {}",
          LogText.oneLine(location.directory()),
          LogText.oneLine(e.getMessage()));
    }
  }

  /**
   * Applies another process's changes to settings that moved on since they were read.
   *
   * @param base the settings both sides started from
   * @param theirs the settings as read from the file
   * @param mine the settings to keep otherwise
   * @return {@code mine} with the keys that differ between {@code base} and {@code theirs}, apart
   *     from keys {@code mine} also changed: those are saved after the file was read
   */
  public static Preferences merge(Preferences base, Preferences theirs, Preferences mine) {
    Properties keys = new Properties();
    keys.putAll(PreferenceKeys.write(mine));
    Map<String, String> changedHere = changes(base, mine);
    for (Map.Entry<String, String> entry : changes(base, theirs).entrySet()) {
      if (changedHere.containsKey(entry.getKey())) {
        continue;
      }
      if (entry.getValue() == null) {
        keys.remove(entry.getKey());
      } else {
        keys.setProperty(entry.getKey(), entry.getValue());
      }
    }
    // Every key is present, so no mode's default applies.
    return PreferenceKeys.read(
        keys, Path.of(SettingsLocation.SETTINGS_FILE), SettingsMode.EXPLICIT);
  }

  /** Returns the keys that differ, each with its new value or null when it goes. */
  private static Map<String, String> changes(Preferences before, Preferences after) {
    Map<String, String> old = PreferenceKeys.write(before);
    Map<String, String> next = PreferenceKeys.write(after);
    Map<String, String> changed = new HashMap<String, String>();
    for (Map.Entry<String, String> entry : next.entrySet()) {
      if (!entry.getValue().equals(old.get(entry.getKey()))) {
        changed.put(entry.getKey(), entry.getValue());
      }
    }
    for (String key : old.keySet()) {
      if (!next.containsKey(key)) {
        changed.put(key, null);
      }
    }
    return changed;
  }

  /**
   * Returns the file's properties, or null when it is missing or, with {@link #keepInvalid} set,
   * when it is malformed or cannot be read.
   */
  private Properties read(Path file) {
    byte[] bytes;
    try (InputStream in = SettingsLinks.open(file)) {
      bytes = Streams.readLimited(in, MAX_BYTES);
    } catch (NoSuchFileException e) {
      keepInvalid = false;
      return null;
    } catch (IOException e) {
      if (!keepInvalid) {
        LOG.warn(
            "Cannot read settings in {}: {}",
            LogText.oneLine(location.directory()),
            LogText.oneLine(e.getMessage()));
      }
      keepInvalid = true;
      return null;
    }
    Properties properties = parse(bytes);
    if (properties == null) {
      malformed(file);
      return null;
    }
    keepInvalid = false;
    return properties;
  }

  /** Returns the properties, or null when the bytes do not parse or name another version. */
  private static Properties parse(byte[] bytes) {
    Properties properties;
    try {
      properties = PropertiesFiles.parse(bytes);
    } catch (IllegalArgumentException | IOException e) {
      return null;
    }
    String version = properties.getProperty(VERSION_KEY);
    if (version != null && !VERSION.equals(version.strip())) {
      return null;
    }
    return properties;
  }

  /** Returns the file content: sorted keys, ASCII with Unicode escapes, no date comment. */
  private static byte[] format(Properties properties) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    properties.store(out, null);
    String text = out.toString(StandardCharsets.US_ASCII);
    StringBuilder kept = new StringBuilder();
    for (String line : text.split("\\R")) {
      if (!line.startsWith("#")) {
        kept.append(line).append('\n');
      }
    }
    return kept.toString().getBytes(StandardCharsets.US_ASCII);
  }

  private void malformed(Path file) {
    if (!keepInvalid) {
      LOG.warn(
          "Malformed settings file {}; defaults apply and it is kept as {} before the next save",
          LogText.oneLine(file),
          SettingsLocation.SETTINGS_FILE + INVALID_SUFFIX);
    }
    keepInvalid = true;
  }

  private void disableSaving() {
    if (!saveDisabled) {
      saveDisabled = true;
      LOG.warn(
          "Settings directory {} is read-only; settings are not saved",
          LogText.oneLine(location.directory()));
    }
  }
}
