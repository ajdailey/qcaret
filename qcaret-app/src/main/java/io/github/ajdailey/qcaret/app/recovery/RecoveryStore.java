package io.github.ajdailey.qcaret.app.recovery;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.io.Digests;
import io.github.ajdailey.qcaret.core.io.FileStamp;
import io.github.ajdailey.qcaret.core.io.FolderEntries;
import io.github.ajdailey.qcaret.core.io.LinkHops;
import io.github.ajdailey.qcaret.core.io.PathFormException;
import io.github.ajdailey.qcaret.core.io.ProcessLock;
import io.github.ajdailey.qcaret.core.io.RealFolders;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.IOException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The directories under {@code <settings>/recovery/}, one per instance, owner-only, each with an
 * {@code owner.lock} its instance holds through an OS lock for its life. The lock decides whether
 * an instance is alive; the presence of a directory says nothing. {@link SafePaths#holdLock} keeps
 * a held {@code owner.lock} out of every open and save: a save replaces the file, the lock stays on
 * the old one, and the next start lists a live instance's buffers as a crash's. A new directory has
 * no owner until its lock is taken, so creating it and taking its lock happen under {@value #GATE}
 * in the settings directory, and a claim takes a directory's lock only under it too: otherwise a
 * sibling's claim locks the new directory, finds no file and deletes it, and the starting instance
 * runs with recovery off. {@code <settings>/snapshot/} holds the buffers of a quit with {@code
 * session.snapshot} on. Every method blocks and runs on a worker; the caller serializes them.
 */
public final class RecoveryStore {
  /** The recovery directory's name in the settings directory. */
  public static final String DIRECTORY = "recovery";

  /** The snapshot directory's name in the settings directory. */
  public static final String SNAPSHOT = "snapshot";

  /** The lock file's name in an instance directory. */
  public static final String LOCK = "owner.lock";

  /** Marks a directory whose files the dialog showed; its time is the first offer's. */
  static final String OFFERED = "offered";

  /** The file {@link #open} and {@link #claimDead} lock in turn, in the settings directory. */
  static final String GATE = "recovery.lock";

  /** The names of the directories QCaret makes in the recovery directory. */
  private static final Pattern INSTANCE = Pattern.compile("[0-9]+-[0-9]+-[0-9]+|snapshot-[0-9]+");

  /** The files {@link #cleanUp} deletes, a cut-off write's temporary file included. */
  private static final Pattern OWN_FILE =
      Pattern.compile("owner\\.lock|offered|.+\\.qcr|\\.qcaret-[0-9]+\\.tmp");

  /** A private directory of {@code AtomicFiles} on Windows. */
  private static final Pattern STAGING = Pattern.compile("\\.qcaret-[0-9]+");

  /** How long {@link #open} and {@link #claimDead} wait for {@value #GATE} by default. */
  private static final long GATE_WAIT_MILLIS = 2000;

  private static final long GATE_POLL_MILLIS = 5;

  private static final Runnable NOTHING =
      new Runnable() {
        @Override
        public void run() {
          // No step.
        }
      };

  private static final Logger LOG = LoggerFactory.getLogger(RecoveryStore.class);

  /** How a recovered buffer's original file stands. */
  public enum Original {
    /** The buffer has no file. */
    NONE,
    /** The file holds the bytes the buffer started from. */
    UNCHANGED,
    /** The file changed since. */
    CHANGED,
    /** The file is gone. */
    MISSING,
    /** The file exists and cannot be read. */
    UNREADABLE,
    /** The path names a device, another computer or something else than a regular file. */
    NOT_CHECKED,
    /** The file was not compared yet, or does not answer. */
    UNKNOWN
  }

  /**
   * One file of a dead instance.
   *
   * @param file the recovery file
   * @param header its header; null when the header does not parse
   * @param damaged true when the file is not complete or its trailer digest does not match
   * @param original {@link Original#UNKNOWN} until {@link #original} compares the file; {@link
   *     Original#NONE} for a buffer without a file or a damaged entry
   * @param unreadable true when the recovery file cannot be read; header is then null
   */
  public record Entry(
      Path file,
      RecoveryFile.Header header,
      boolean damaged,
      Original original,
      boolean unreadable) {}

  /** A dead instance's directory, locked until {@link #close}, with the files it holds. */
  public static final class Claim implements AutoCloseable {
    private final Path directory;
    private final ProcessLock lock;
    private final List<Entry> entries;

    Claim(Path directory, ProcessLock lock, List<Entry> entries) {
      this.directory = directory;
      this.lock = lock;
      this.entries = List.copyOf(entries);
    }

    /**
     * Returns the files.
     *
     * @return the entries, oldest first by file name
     */
    public List<Entry> entries() {
      return entries;
    }

    /**
     * Records that the dialog showed the files; {@link #claimDead} counts their age from the first
     * such call.
     *
     * @param now the time in milliseconds
     */
    @WorkerThread
    public void offered(long now) {
      Path marker = directory.resolve(OFFERED);
      try {
        if (Files.notExists(marker, LinkOption.NOFOLLOW_LINKS)) {
          Files.createFile(marker);
          Files.setLastModifiedTime(marker, FileTime.fromMillis(now));
        }
      } catch (IOException e) {
        LOG.warn("Cannot record a recovery offer: {}", LogText.oneLine(e.getMessage()));
      }
    }

    /** Releases the lock, then deletes the directory when no recovery file is left. */
    @Override
    public void close() {
      release(directory, lock);
      try {
        if (recoveryFiles(directory).isEmpty()) {
          cleanUp(directory);
        }
      } catch (IOException e) {
        LOG.warn("Cannot clean a recovery directory: {}", LogText.oneLine(e.getMessage()));
      }
    }
  }

  private final Path settings;
  private final Path root;
  private final Path snapshots;
  private final Path own;
  private final long gateWait;
  private final Runnable created;
  private ProcessLock lock;

  /** The dead instances the last {@link #claimDead} could not lock or read. */
  private int skipped;

  /** The ids of the snapshot files this store wrote. */
  private final Set<String> written = new HashSet<String>();

  /**
   * Creates the store; nothing is touched until {@link #open}.
   *
   * @param settings the settings directory
   * @param instance this instance's directory name, a plain file name
   * @throws IOException when the name is not plain
   */
  public RecoveryStore(Path settings, String instance) throws IOException {
    this(settings, instance, GATE_WAIT_MILLIS, NOTHING);
  }

  /**
   * Creates the store with a gate wait and a step between creating the directory and locking it.
   *
   * @param settings the settings directory
   * @param instance this instance's directory name, a plain file name
   * @param gateWait how long {@link #open} and {@link #claimDead} wait for {@value #GATE}, in
   *     milliseconds
   * @param created runs in {@link #open} after the directory exists and before its lock is taken
   * @throws IOException when the name is not plain
   */
  RecoveryStore(Path settings, String instance, long gateWait, Runnable created)
      throws IOException {
    this.settings = settings;
    this.root = SafePaths.child(settings, DIRECTORY);
    this.snapshots = SafePaths.child(settings, SNAPSHOT);
    this.own = SafePaths.child(root, instance);
    this.gateWait = gateWait;
    this.created = created;
  }

  /**
   * Creates this instance's directory and takes its lock, both under {@value #GATE}.
   *
   * @throws IOException when the directory cannot be created or locked, another account owns it or
   *     the recovery folder or can write either, one of them is a link, or the gate stays held
   */
  public void open() throws IOException {
    ProcessLock gate = gate(settings, gateWait);
    if (gate == null) {
      throw new IOException("Recovery folder is busy");
    }
    try {
      SafePaths.settingsDirectory(root);
      RealFolders.check(root);
      SafePaths.settingsDirectory(own);
      RealFolders.check(own);
      created.run();
      ProcessLock taken = ProcessLock.tryAcquire(own.resolve(LOCK));
      if (taken == null) {
        throw new IOException("Recovery folder is locked");
      }
      try {
        hold(own);
      } catch (IOException e) {
        release(own, taken);
        throw e;
      }
      lock = taken;
    } finally {
      closeGate(gate);
    }
  }

  /**
   * Takes {@value #GATE} in a settings directory, creating the directory, polling until the wait
   * ends.
   *
   * @return the lock, or null when it stayed held or the thread was interrupted
   */
  private static ProcessLock gate(Path settings, long waitMillis) throws IOException {
    Path file = SafePaths.settingsDirectory(settings).resolve(GATE);
    long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(waitMillis);
    ProcessLock taken = ProcessLock.tryAcquire(file);
    while (taken == null && System.nanoTime() < deadline) {
      try {
        Thread.sleep(GATE_POLL_MILLIS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return null;
      }
      taken = ProcessLock.tryAcquire(file);
    }
    return taken;
  }

  private static void closeGate(ProcessLock gate) {
    try {
      gate.close();
    } catch (IOException e) {
      LOG.warn("Cannot release {}: {}", GATE, LogText.oneLine(e.getMessage()));
    }
  }

  /**
   * Reports whether {@link #open} succeeded and {@link #close} has not run.
   *
   * @return true while the lock is held
   */
  public boolean isOpen() {
    return lock != null;
  }

  /**
   * Writes a buffer's file as {@link #write(RecoveryFile.Header, TextSnapshot, Runnable)} does.
   *
   * @param header the header
   * @param text the buffer's text
   * @throws IOException when the write fails; an older file for the buffer stays
   */
  public void write(RecoveryFile.Header header, TextSnapshot text) throws IOException {
    write(header, text, NOTHING);
  }

  /**
   * Writes a buffer's file.
   *
   * @param header the header
   * @param text the buffer's text
   * @param step runs after each block of the file, as in {@link #writeSnapshots}
   * @throws IOException when the write fails; an older file for the buffer stays
   */
  public void write(RecoveryFile.Header header, TextSnapshot text, Runnable step)
      throws IOException {
    RecoveryFile.write(file(own, header.id()), header, text, step);
  }

  /**
   * Deletes a buffer's file.
   *
   * @param id the buffer's id
   * @throws IOException when the file cannot be deleted
   */
  public void delete(String id) throws IOException {
    Files.deleteIfExists(file(own, id));
  }

  /**
   * Releases the lock and deletes this instance's directory, or keeps it for the next start.
   *
   * @param keep true to keep the directory, which then belongs to a dead instance
   */
  public void close(boolean keep) {
    if (lock == null) {
      return;
    }
    release(own, lock);
    lock = null;
    if (!keep) {
      try {
        cleanUp(own);
      } catch (IOException e) {
        LOG.warn("Cannot delete the recovery directory: {}", LogText.oneLine(e.getMessage()));
      }
    }
  }

  /**
   * Finds the directories of dead instances: each whose {@code owner.lock} can be acquired. A link
   * or junction, and a directory without a trace of QCaret, is left alone. One whose files were
   * first offered before the limit goes with them, and so does one without files. Files no start
   * has offered never go by age. The others are read and the directory stays locked until its claim
   * closes, so a second start lists it only then. A file that cannot be read is listed as
   * unreadable and logged; the directory's other files are listed as usual. A directory that cannot
   * be locked or read is logged and counted in {@link #skipped}. The locks are taken under {@value
   * #GATE}; when it stays held, nothing is claimed and the next start lists the directories. No
   * original file is read.
   *
   * @param oldest the time of the first {@link Claim#offered}, in milliseconds, before which a
   *     directory's files are deleted
   * @return the claims
   * @throws IOException when the recovery directory cannot be listed or {@value #GATE} not taken
   */
  @WorkerThread
  public List<Claim> claimDead(long oldest) throws IOException {
    skipped = 0;
    List<Claim> claims = new ArrayList<Claim>();
    if (!RealFolders.isFolder(root)) {
      if (Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
        leftAlone(root);
      }
      return claims;
    }
    List<Path> directories = new ArrayList<Path>();
    for (Path entry : FolderEntries.list(root, "*")) {
      if (RealFolders.isFolder(entry)) {
        if (instance(entry)) {
          directories.add(entry);
        }
      } else if (!RealFolders.isFile(entry)) {
        leftAlone(entry);
      }
    }
    List<Path> locked = new ArrayList<Path>();
    List<ProcessLock> locks = new ArrayList<ProcessLock>();
    ProcessLock gate = gate(settings, gateWait);
    if (gate == null) {
      LOG.info("Recovery directory is busy; dead instances are listed at the next start");
      return claims;
    }
    try {
      for (Path directory : directories) {
        ProcessLock taken = take(directory);
        if (taken != null) {
          locked.add(directory);
          locks.add(taken);
        }
      }
    } finally {
      closeGate(gate);
    }
    for (int i = 0; i < locked.size(); i++) {
      Claim claim = claim(locked.get(i), locks.get(i), oldest);
      if (claim != null) {
        claims.add(claim);
      }
    }
    return claims;
  }

  /**
   * Returns the directories of dead instances the last {@link #claimDead} could not lock or read,
   * whose files no dialog offers.
   *
   * @return their number
   */
  @WorkerThread
  public int skipped() {
    return skipped;
  }

  /**
   * Reports whether QCaret made a directory: by its name, its lock file or a recovery file. One of
   * another name that cannot be listed is not QCaret's, and logged.
   */
  @WorkerThread
  private static boolean instance(Path directory) {
    if (INSTANCE.matcher(String.valueOf(directory.getFileName())).matches()
        || RealFolders.isFile(directory.resolve(LOCK))) {
      return true;
    }
    try {
      return !recoveryFiles(directory).isEmpty();
    } catch (IOException e) {
      LOG.warn(
          "Left alone in the recovery folder: {} cannot be listed: {}",
          LogText.oneLine(directory),
          LogText.reason(e));
      return false;
    }
  }

  private static void leftAlone(Path entry) {
    LOG.warn(
        "Left alone in the settings folder: {} is a link or no plain file", LogText.oneLine(entry));
  }

  /** Takes a directory's lock and holds it; null when another holds it or it cannot be taken. */
  @WorkerThread
  private ProcessLock take(Path directory) {
    ProcessLock taken = null;
    try {
      taken = ProcessLock.tryAcquire(directory.resolve(LOCK));
      if (taken != null) {
        hold(directory);
      }
      return taken;
    } catch (IOException e) {
      LOG.warn("Cannot lock a recovery directory: {}", LogText.oneLine(e.getMessage()));
      skipped++;
      release(directory, taken);
      return null;
    }
  }

  @WorkerThread
  private Claim claim(Path directory, ProcessLock taken, long oldest) {
    try {
      List<Entry> entries = new ArrayList<Entry>();
      boolean expired = expired(directory, oldest);
      for (Path file : recoveryFiles(directory)) {
        if (expired) {
          deleteExpired(file);
        } else {
          entries.add(readable(file));
        }
      }
      Claim claim = new Claim(directory, taken, entries);
      if (entries.isEmpty()) {
        claim.close();
        return null;
      }
      return claim;
    } catch (IOException e) {
      LOG.warn("Cannot read a recovery directory: {}", LogText.oneLine(e.getMessage()));
      skipped++;
      release(directory, taken);
      return null;
    }
  }

  /** Reports whether a directory's files were first offered before the limit. */
  @WorkerThread
  private static boolean expired(Path directory, long oldest) {
    try {
      Path marker = directory.resolve(OFFERED);
      return RealFolders.isFile(marker)
          && Files.getLastModifiedTime(marker, LinkOption.NOFOLLOW_LINKS).toMillis() < oldest;
    } catch (IOException e) {
      // Never offered, or not known to be.
      return false;
    }
  }

  @WorkerThread
  private static void deleteExpired(Path file) {
    try {
      Files.deleteIfExists(file);
    } catch (IOException e) {
      LOG.warn("Cannot delete an expired recovery file: {}", LogText.oneLine(e.getMessage()));
    }
  }

  /** Returns a file's entry, marked unreadable when it cannot be read. */
  @WorkerThread
  private static Entry readable(Path file) {
    try {
      return entry(file);
    } catch (IOException e) {
      LOG.warn(
          "Cannot read recovery file {}: {}",
          LogText.oneLine(file.getFileName()),
          LogText.oneLine(e.getMessage()));
      return new Entry(file, null, false, Original.NONE, true);
    }
  }

  @WorkerThread
  private static Entry entry(Path file) throws IOException {
    try {
      // A text larger than the heap opens in no run of this size: its body is not read here.
      boolean fits = Files.size(file) <= Runtime.getRuntime().maxMemory();
      RecoveryFile.Header header = fits ? RecoveryFile.check(file) : RecoveryFile.header(file);
      Original original = header.path().isEmpty() ? Original.NONE : Original.UNKNOWN;
      return new Entry(file, header, false, original, false);
    } catch (RecoveryFile.DamagedException e) {
      LOG.warn(
          "Damaged recovery file {}: {}",
          LogText.oneLine(file.getFileName()),
          LogText.oneLine(e.getMessage()));
      RecoveryFile.Header header;
      try {
        header = RecoveryFile.header(file);
      } catch (RecoveryFile.DamagedException unreadable) {
        header = null;
      }
      return new Entry(file, header, true, Original.NONE, false);
    }
  }

  /**
   * Compares the original file with the base its header recorded. Nobody has chosen the file yet,
   * so it is read only as a regular file on this computer, its links followed, up to the base's
   * size. The read can block without end on a mounted drive; {@link #claimDead} does not call it.
   *
   * @param header the recovery file's header
   * @param token stops the read
   * @return how the file stands; {@link Original#UNKNOWN} when canceled
   */
  @WorkerThread
  public static Original original(RecoveryFile.Header header, CancellationToken token) {
    if (header.path().isEmpty()) {
      return Original.NONE;
    }
    try {
      Path path = onThisComputer(header.path());
      if (path == null) {
        return Original.NOT_CHECKED;
      }
      FileStamp stamp = FileStamp.read(path);
      if (stamp == null) {
        return header.baseSize() < 0 ? Original.NONE : Original.MISSING;
      }
      if (!Files.isRegularFile(path)) {
        return Original.NOT_CHECKED;
      }
      if (stamp.size() != header.baseSize()) {
        return Original.CHANGED;
      }
      boolean same = header.baseSha256().equals(Digests.of(path, stamp.size(), token));
      return same ? Original.UNCHANGED : Original.CHANGED;
    } catch (InvalidPathException | NoSuchFileException e) {
      return Original.MISSING;
    } catch (CancellationException e) {
      return Original.UNKNOWN;
    } catch (IOException e) {
      LOG.warn("Cannot read a recovered buffer's file: {}", LogText.oneLine(e.getMessage()));
      return Original.UNREADABLE;
    }
  }

  /**
   * Returns a path with its links followed, or null when it is not absolute, names a device or
   * leads to another computer.
   */
  @WorkerThread
  private static Path onThisComputer(String text) throws IOException {
    try {
      SafePaths.checkForm(text);
    } catch (PathFormException e) {
      return null;
    }
    Path path = Path.of(text).normalize();
    if (!path.isAbsolute() || OsTraits.current().deviceNames().onNetwork(null, path.toString())) {
      return null;
    }
    LinkHops.Reach reach = LinkHops.follow(path);
    return reach.kind() == LinkHops.Kind.LOCAL ? reach.path() : null;
  }

  /** Keeps a directory's lock file out of every open and save while this process holds it. */
  private static void hold(Path directory) throws IOException {
    SafePaths.holdLock(directory.resolve(LOCK), UiText.RECOVERY_LOCK_REFUSED.text());
  }

  private static void release(Path directory, ProcessLock held) {
    SafePaths.releaseLock(directory.resolve(LOCK));
    try {
      if (held != null) {
        held.close();
      }
    } catch (IOException e) {
      LOG.warn("Cannot release {}: {}", LOCK, LogText.oneLine(e.getMessage()));
    }
  }

  /** Lists a directory's recovery files by name; an entry that is no regular file stays there. */
  private static List<Path> recoveryFiles(Path directory) throws IOException {
    List<Path> files = new ArrayList<Path>();
    for (Path file : FolderEntries.list(directory, "*" + RecoveryFile.SUFFIX)) {
      if (RealFolders.isFile(file)) {
        files.add(file);
      } else {
        leftAlone(file);
      }
    }
    files.sort(Comparator.naturalOrder());
    return files;
  }

  /**
   * Deletes the files QCaret writes in an instance's directory, each on its own, then the directory
   * when nothing else is in it.
   */
  private static void cleanUp(Path directory) throws IOException {
    if (!RealFolders.isFolder(directory)) {
      return;
    }
    for (Path entry : FolderEntries.list(directory, "*")) {
      String name = String.valueOf(entry.getFileName());
      try {
        if (STAGING.matcher(name).matches()) {
          // Windows: a write a crash cut off leaves its private directory.
          cleanUp(entry);
        } else if (OWN_FILE.matcher(name).matches() && RealFolders.isFile(entry)) {
          Files.deleteIfExists(entry);
        }
      } catch (IOException e) {
        LOG.warn("Cannot delete {}: {}", LogText.oneLine(entry), LogText.reason(e));
      }
    }
    try {
      Files.deleteIfExists(directory);
    } catch (DirectoryNotEmptyException e) {
      LOG.info("Other files stay in {}", LogText.oneLine(directory));
    }
  }

  private static Path file(Path directory, String id) throws IOException {
    return SafePaths.child(directory, id + RecoveryFile.SUFFIX);
  }

  // Snapshots.

  /**
   * Writes the snapshot files of one quit; the folder is created and checked once, before the
   * first. A file this store did not write is not replaced: it can hold text no tab has opened.
   *
   * @param headers the headers
   * @param texts the buffers' texts, in the headers' order
   * @param step runs after each block of a file; a disk that stops ends the steps
   * @throws IOException when a write fails; the files written before it stay
   */
  public void writeSnapshots(
      List<RecoveryFile.Header> headers, List<TextSnapshot> texts, Runnable step)
      throws IOException {
    SafePaths.settingsDirectory(snapshots);
    RealFolders.check(snapshots);
    for (int i = 0; i < headers.size(); i++) {
      writeSnapshot(headers.get(i), texts.get(i), step);
    }
  }

  private void writeSnapshot(RecoveryFile.Header header, TextSnapshot text, Runnable step)
      throws IOException {
    Path file = file(snapshots, header.id());
    if (!written.contains(header.id()) && Files.exists(file, LinkOption.NOFOLLOW_LINKS)) {
      throw new IOException("A snapshot of an earlier run has the name " + file.getFileName());
    }
    written.add(header.id());
    RecoveryFile.write(file, header, text, step);
  }

  /**
   * Returns a buffer's snapshot file.
   *
   * @param settings the settings directory
   * @param id the buffer's id
   * @return the file, which may not exist
   * @throws IOException when the id is not a plain name or the directory is a link
   */
  @WorkerThread
  public static Path snapshotFile(Path settings, String id) throws IOException {
    Path directory = SafePaths.child(settings, SNAPSHOT);
    if (Files.exists(directory, LinkOption.NOFOLLOW_LINKS)) {
      RealFolders.check(directory);
    }
    return file(directory, id);
  }

  /**
   * Deletes a recovery or snapshot file.
   *
   * @param file the file
   * @throws IOException when it cannot be deleted
   */
  public static void deleteFile(Path file) throws IOException {
    Files.deleteIfExists(file);
  }

  /**
   * Moves the snapshot files of earlier runs as {@link #moveSnapshotsToRecovery} does. The files
   * this store wrote stay: they hold the text of open tabs.
   *
   * @param directory the directory's name, a plain file name
   * @param except the ids of the other buffers whose files stay
   * @return the number of files moved
   * @throws IOException as {@link #moveSnapshotsToRecovery} does
   */
  public int moveSnapshots(String directory, Set<String> except) throws IOException {
    Set<String> stay = new HashSet<String>(except);
    stay.addAll(written);
    return moveSnapshotsToRecovery(settings, directory, stay);
  }

  /**
   * Moves snapshot files into a directory under {@code recovery/}, where the next {@link
   * #claimDead} lists them as a dead instance's buffers. Does nothing when there is none. The
   * directory is created and filled under {@value #GATE}, so no claim finds it empty.
   *
   * @param settings the settings directory
   * @param directory the directory's name, a plain file name
   * @param except the ids of the buffers whose files stay
   * @return the number of files moved
   * @throws IOException when a directory cannot be listed or created or is a link, a file cannot be
   *     moved, or the gate stays held; the other files are moved, and those not moved stay in
   *     {@code snapshot/}
   */
  public static int moveSnapshotsToRecovery(Path settings, String directory, Set<String> except)
      throws IOException {
    Path from = SafePaths.child(settings, SNAPSHOT);
    if (!RealFolders.isFolder(from)) {
      if (Files.exists(from, LinkOption.NOFOLLOW_LINKS)) {
        leftAlone(from);
      }
      return 0;
    }
    List<Path> files = new ArrayList<Path>();
    for (Path file : recoveryFiles(from)) {
      if (!except.contains(id(file))) {
        files.add(file);
      }
    }
    if (files.isEmpty()) {
      return 0;
    }
    Path recovery = SafePaths.child(settings, DIRECTORY);
    ProcessLock gate = gate(settings, GATE_WAIT_MILLIS);
    if (gate == null) {
      throw new IOException("Recovery folder is busy");
    }
    try {
      SafePaths.settingsDirectory(recovery);
      RealFolders.check(recovery);
      Path to = SafePaths.child(recovery, directory);
      SafePaths.settingsDirectory(to);
      RealFolders.check(to);
      moveEach(files, to);
    } finally {
      closeGate(gate);
    }
    return files.size();
  }

  private static void moveEach(List<Path> files, Path to) throws IOException {
    int failed = 0;
    IOException last = null;
    for (Path file : files) {
      try {
        Files.move(file, to.resolve(file.getFileName()));
      } catch (IOException e) {
        failed++;
        last = e;
      }
    }
    if (last != null) {
      throw new IOException(
          failed + " of " + files.size() + " not moved, the last: " + LogText.reason(last), last);
    }
  }

  /**
   * Returns the id of the buffer a recovery or snapshot file holds.
   *
   * @param file the file
   * @return its name without the suffix
   */
  public static String id(Path file) {
    String name = String.valueOf(file.getFileName());
    return name.endsWith(RecoveryFile.SUFFIX)
        ? name.substring(0, name.length() - RecoveryFile.SUFFIX.length())
        : name;
  }

  /**
   * Deletes the snapshot files this store wrote, but some. A file of an earlier run stays: its text
   * can be open in no tab.
   *
   * @param kept the ids to keep
   * @throws IOException when a file cannot be deleted
   */
  public void pruneSnapshots(Set<String> kept) throws IOException {
    for (String id : new ArrayList<String>(written)) {
      if (!kept.contains(id)) {
        Files.deleteIfExists(file(snapshots, id));
        written.remove(id);
      }
    }
  }
}
