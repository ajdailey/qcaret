package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.editor.DisplayProjection;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionText;
import io.github.ajdailey.qcaret.app.view.RecoveryInput;
import io.github.ajdailey.qcaret.app.view.RecoveryRow;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.document.DocumentFiles;
import io.github.ajdailey.qcaret.core.document.LoadCost;
import io.github.ajdailey.qcaret.core.document.LoadOptions;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import io.github.ajdailey.qcaret.core.document.LoadTooLargeException;
import io.github.ajdailey.qcaret.core.io.FileBaseline;
import io.github.ajdailey.qcaret.core.io.RealFolders;
import io.github.ajdailey.qcaret.core.text.BidiControls;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.text.TextEncoding;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Recovery files for the buffers of every window, through {@link RecoveryStore}; one instance
 * directory and one lock per {@link WindowSet}. Every {@code recovery.intervalSeconds} the UI
 * thread takes a snapshot of each dirty buffer whose revision changed and queues its write; a save,
 * a close and an undo back to the saved text queue its delete. The queue runs in order on {@code
 * qcaret-io-} workers under {@link #runLock}, so a write cannot land after the delete that follows
 * it. No task of the queue reads a user's file ({@link RecoveryOriginals}). A buffer id is unique
 * in the instance and a moved tab keeps it, so a move leaves the buffer's file and written revision
 * as they are.
 *
 * <p>A revision counts as written only once its file is on disk: a failed write leaves it
 * unwritten, so the next interval retries, with one notice until a write succeeds.
 *
 * <p>{@link #open} takes the instance's lock; {@link #start} lists dead instances' buffers in the
 * recovery dialog ({@link RecoveryOffer}), shown by the window activated last. A recovered buffer
 * opens in the window holding its file, else in the window activated last. A restored buffer's old
 * file goes only after its new file is written, or when the buffer needs no recovery any more.
 * {@link #quitting} and {@link #finish} delete the instance directory, or write the remaining dirty
 * buffers and keep it when the process ends without an ordered quit. Confined to the UI thread
 * apart from the queue.
 */
final class RecoveryController implements RecoveryInput {
  private static final Logger LOG = LoggerFactory.getLogger(RecoveryController.class);

  /**
   * Instance directories opened in this process. The directory name ends with the count, so two
   * window sets of one JVM that open within one clock tick take different directories; a set given
   * the other's directory skips it in {@code claimDead} as its own.
   */
  private static final AtomicLong OPENED = new AtomicLong();

  /**
   * A buffer's write at the quit.
   *
   * @param header the header
   * @param buffer the buffer
   * @param old the file the buffer was restored from, or null
   * @param moved a rename moved the buffer's file, so a file with its revision names another path
   */
  private record LastWrite(
      RecoveryFile.Header header, DocumentController.Buffer buffer, Path old, boolean moved) {}

  private final WindowSet set;
  private final Workers workers;
  private final UiDispatcher ui;
  private final MemoryBudget budget;
  private final Path settings;
  private final Clock clock;
  private final LoadOptions options = LoadOptions.DEFAULTS;
  private final Queue<Runnable> queue = new ConcurrentLinkedQueue<Runnable>();

  /** The revision each buffer's file holds, as the UI thread has heard. */
  private final Map<String, Long> written = new HashMap<String, Long>();

  /** The revision of each buffer's write in the queue. */
  private final Map<String, Long> queued = new HashMap<String, Long>();

  /** The buffers that may have a file. */
  private final Set<String> tracked = new HashSet<String>();

  /** Restored buffers' old files, kept until the new file is written. */
  private final Map<String, Path> replaced = new HashMap<String, Path>();

  /** Buffers whose file outlives their document, for the next start. */
  private final Set<String> staying = new HashSet<String>();

  private final Map<String, String> created = new HashMap<String, String>();

  /** Buffers whose file a rename moved; the next interval writes them with the new path. */
  private final Set<String> renamed = new HashSet<String>();

  private final Consumer<String> bufferCleaned =
      new Consumer<String>() {
        @Override
        public void accept(String id) {
          cleaned(id);
        }
      };
  private final Runnable timer =
      new Runnable() {
        @Override
        public void run() {
          tick();
        }
      };

  /** Serializes the queue's tasks; the UI thread never takes it. */
  private final ReentrantLock runLock = new ReentrantLock();

  /** Counts the ended tasks and the blocks of the files written. */
  private final AtomicLong steps = new AtomicLong();

  private volatile long lastStep;

  /** Runs on the worker after each of the queue's tasks; a test seam, null otherwise. */
  private volatile Runnable afterTask;

  /** Guarded by {@link #runLock}. */
  private RecoveryStore store;

  /** Guarded by {@link #runLock}. */
  private final List<RecoveryStore.Claim> claims = new ArrayList<RecoveryStore.Claim>();

  /** The revision each buffer's file holds; guarded by {@link #runLock}. */
  private final Map<String, Long> onDisk = new HashMap<String, Long>();

  /** The writes of the quit, tried twice; guarded by {@link #runLock}. */
  private final List<LastWrite> lastWrites = new ArrayList<LastWrite>();

  /** The buffers whose last write failed; guarded by {@link #runLock}. */
  private final Set<String> unwritten = new HashSet<String>();

  private int intervalSeconds;
  private int keepDays;
  private boolean opened;
  private boolean started;
  private boolean closing;
  private volatile boolean keep;
  private final RecoveryOffer offers;
  private final RecoveryOriginals originals;

  RecoveryController(
      WindowSet set,
      Workers workers,
      UiDispatcher ui,
      MemoryBudget budget,
      Path settings,
      int intervalSeconds,
      int keepDays,
      Clock clock) {
    this.set = set;
    this.workers = workers;
    this.ui = ui;
    this.budget = budget;
    this.settings = settings;
    this.intervalSeconds = intervalSeconds;
    this.keepDays = keepDays;
    this.clock = clock;
    this.offers = new RecoveryOffer(this, set, budget);
    this.originals = new RecoveryOriginals(ui, set.answers());
  }

  /** Follows a new window's buffers. */
  void attach(DocumentController documents) {
    documents.setBufferCleaned(bufferCleaned);
    documents.setBufferMoved(this::renamed);
  }

  private void renamed(String id) {
    if (tracked.contains(id)) {
      renamed.add(id);
    }
  }

  /** Shows a notice in the window activated last. */
  void notice(String text) {
    ApplicationController window = set.target();
    if (window != null) {
      window.showNotice(text);
    }
  }

  /**
   * Takes the instance's lock and starts the interval; a restored buffer's file needs both before
   * the restore ends.
   *
   * @param named the ids of the snapshots the session names, whose tabs open them; every other
   *     snapshot goes to the recovery folder. Null for an instance that does not own the session
   */
  void open(final Set<String> named) {
    submit(
        new Runnable() {
          @Override
          public void run() {
            openStore();
            moveSnapshots(named);
          }
        });
    opened = true;
    schedule();
  }

  /**
   * Offers dead instances' buffers and the snapshots no tab opened; call once, after the session
   * restore.
   *
   * @param waiting the ids of the snapshots whose saved tabs are still to open; null for an
   *     instance that does not own the session
   */
  void start(Set<String> waiting) {
    if (started || closing) {
      return;
    }
    started = true;
    final Set<String> stay = waiting == null ? null : new HashSet<String>(waiting);
    final List<Path> replacing = new ArrayList<Path>(replaced.values());
    final long oldest = clock.millis() - TimeUnit.DAYS.toMillis(keepDays);
    submit(
        new Runnable() {
          @Override
          public void run() {
            if (stay != null) {
              for (Path old : replacing) {
                stay.add(RecoveryStore.id(old));
              }
            }
            claimDead(oldest, moveSnapshots(stay));
          }
        });
  }

  /** Sets {@code recovery.intervalSeconds}; the next write comes one interval from now. */
  void setIntervalSeconds(int seconds) {
    intervalSeconds = seconds;
    if (opened && !closing) {
      ui.cancelTimer(timer);
      schedule();
    }
  }

  /** Sets {@code recovery.keepDays}, which the next start applies. */
  void setKeepDays(int days) {
    keepDays = days;
  }

  private void schedule() {
    ui.timerExec((int) TimeUnit.SECONDS.toMillis(intervalSeconds), timer);
  }

  private void tick() {
    if (!closing) {
      write(set.dirtyBuffers());
      schedule();
    }
  }

  /** Writes the buffers whose revision changed and deletes the files of the others. */
  void write(List<DocumentController.Buffer> dirty) {
    Set<String> ids = new HashSet<String>();
    for (DocumentController.Buffer buffer : dirty) {
      ids.add(buffer.id());
      Long revision = buffer.snapshot().revision();
      if (renamed.remove(buffer.id())
          || (!revision.equals(written.get(buffer.id()))
              && !revision.equals(queued.get(buffer.id())))) {
        write(buffer);
      }
    }
    for (String id : new ArrayList<String>(tracked)) {
      if (!ids.contains(id)) {
        cleaned(id);
      }
    }
  }

  private void write(DocumentController.Buffer buffer) {
    write(buffer, null);
  }

  private void write(final DocumentController.Buffer buffer, final Consumer<Boolean> done) {
    tracked.add(buffer.id());
    queued.put(buffer.id(), buffer.snapshot().revision());
    final RecoveryFile.Header header = header(buffer);
    final Path old = replaced.get(buffer.id());
    submit(
        new Runnable() {
          @Override
          public void run() {
            writeFile(header, buffer, old, done);
          }
        });
  }

  /**
   * Writes one buffer's file now, for a quit that goes on without the buffer's save.
   *
   * @param buffer the buffer
   * @param done receives on the UI thread whether the file was written
   */
  void keep(DocumentController.Buffer buffer, Consumer<Boolean> done) {
    write(buffer, done);
  }

  /**
   * Leaves buffers' files in place when their documents close; call before a quit closes them.
   *
   * @param buffers the buffers {@link #keep} wrote
   */
  void leave(List<DocumentController.Buffer> buffers) {
    for (DocumentController.Buffer buffer : buffers) {
      staying.add(buffer.id());
    }
  }

  /** Records how a write ended; a failed one stays unwritten, so the next interval retries. */
  private void writeEnded(String id, Long revision, boolean ok) {
    if (revision.equals(queued.get(id))) {
      queued.remove(id);
    }
    if (ok && tracked.contains(id)) {
      written.put(id, revision);
      replaced.remove(id);
    }
  }

  private RecoveryFile.Header header(DocumentController.Buffer b) {
    String now = clock.instant().toString();
    String first = created.get(b.id());
    if (first == null) {
      first = now;
      created.put(b.id(), now);
    }
    FileBaseline base = b.base();
    return new RecoveryFile.Header(
        b.id(),
        b.path() == null ? "" : b.path().toString(),
        b.title() == null ? "" : b.title(),
        first,
        now,
        b.snapshot().revision(),
        b.snapshot().encoding().charset().name(),
        b.snapshot().encoding().bom(),
        b.snapshot().lineEnding().name(),
        base == null ? -1 : base.stamp().size(),
        base == null ? "" : base.stamp().modified().toInstant().toString(),
        base == null ? "" : base.digest(),
        b.language(),
        b.selections(),
        "");
  }

  private void cleaned(final String id) {
    if (staying.contains(id)) {
      return;
    }
    created.remove(id);
    renamed.remove(id);
    written.remove(id);
    queued.remove(id);
    if (tracked.remove(id)) {
      final Path old = replaced.remove(id);
      submit(
          new Runnable() {
            @Override
            public void run() {
              deleteFile(id, old);
            }
          });
    }
  }

  // The queue.

  /**
   * Counts what the queue got done. A wait for the queue ends only when the count stands for its
   * bound: a slow disk still gets blocks done, one that hangs none. Callable from any thread.
   */
  long steps() {
    return steps.get();
  }

  /** Returns the {@code System.nanoTime} of the last step. Callable from any thread. */
  long lastStep() {
    return lastStep;
  }

  private void step() {
    // First the time: a reader that sees the count sees its time or a later one.
    lastStep = System.nanoTime();
    steps.incrementAndGet();
  }

  /** Reports whether {@link #quitting} ran. */
  boolean closing() {
    return closing;
  }

  /** Runs a task once the offer has ended; see {@link RecoveryOffer#afterOffer}. */
  void afterOffer(Runnable task) {
    offers.afterOffer(task);
  }

  // The dialog's input, held by RecoveryOffer.

  @Override
  public List<RecoveryRow> rows() {
    return offers.rows();
  }

  @Override
  public void restore(int[] indexes) {
    offers.restore(indexes);
  }

  @Override
  public void discard(int[] indexes) {
    offers.discard(indexes);
  }

  @Override
  public void later() {
    offers.later();
  }

  /** Reports whether no task is queued or running and no original is being read; for tests. */
  boolean idle() {
    return queue.isEmpty() && !runLock.isLocked() && originals.idle();
  }

  /** Returns what reads recovered buffers' files, outside the queue. */
  RecoveryOriginals originals() {
    return originals;
  }

  /** Queues a task; package-private for tests that hold the queue. */
  void submit(Runnable task) {
    queue.add(task);
    boolean started =
        workers.tryStart(
            Workers.Kind.IO,
            new Runnable() {
              @Override
              public void run() {
                drain();
              }
            });
    if (!started) {
      LOG.debug("Recovery task queued: the workers are closed");
    }
  }

  void setAfterTask(Runnable hook) {
    afterTask = hook;
  }

  @WorkerThread
  private void drain() {
    runLock.lock();
    try {
      Runnable task = queue.poll();
      while (task != null) {
        task.run();
        step();
        Runnable seen = afterTask;
        if (seen != null) {
          seen.run();
        }
        task = queue.poll();
      }
    } finally {
      runLock.unlock();
    }
  }

  @WorkerThread
  private void openStore() {
    try {
      String instance =
          ProcessHandle.current().pid() + "-" + clock.millis() + "-" + OPENED.incrementAndGet();
      RecoveryStore opened = new RecoveryStore(settings, instance);
      opened.open();
      store = opened;
    } catch (IOException e) {
      LOG.warn("Recovery files are off: {}", LogText.oneLine(e.getMessage()));
      tell(UiText.RECOVERY_OFF, LogText.oneLine(PathFormText.message(e)), recoveryFolder());
    }
  }

  private String recoveryFolder() {
    return LogText.oneLine(settings.resolve(RecoveryStore.DIRECTORY));
  }

  /** Queues a notice for the window activated last. */
  private void tell(final UiText text, final String... values) {
    final Object[] shown = new Object[values.length];
    for (int i = 0; i < values.length; i++) {
      shown[i] = BidiControls.visible(values[i]);
    }
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            ApplicationController window = set.target();
            if (window != null) {
              window.queueNotice(text.format(shown));
            }
          }
        });
  }

  /**
   * Moves the snapshots of earlier runs but some to the recovery folder, where {@link #claimDead}
   * finds them.
   *
   * @return false when some could not be moved
   */
  @WorkerThread
  private boolean moveSnapshots(Set<String> except) {
    if (store == null || except == null) {
      return true;
    }
    try {
      int moved = store.moveSnapshots("snapshot-" + clock.millis(), except);
      if (moved > 0) {
        LOG.warn("{} snapshots no tab opened are offered for recovery", moved);
      }
      return true;
    } catch (IOException e) {
      LOG.warn("Cannot move the snapshots to recovery: {}", LogText.oneLine(e.getMessage()));
      return false;
    }
  }

  /** Offers the dead instances' files; one notice says when some text cannot be offered. */
  @WorkerThread
  private void claimDead(long oldest, boolean moved) {
    boolean listed = moved;
    final List<RecoveryOffer.Row> found = new ArrayList<RecoveryOffer.Row>();
    try {
      if (store != null) {
        claims.addAll(store.claimDead(oldest));
        listed = listed && store.skipped() == 0;
      }
    } catch (IOException e) {
      LOG.warn("Cannot list recovery files: {}", LogText.oneLine(e.getMessage()));
      listed = false;
    }
    if (!listed) {
      tell(UiText.RECOVERY_NOT_OFFERED, LogText.oneLine(settings));
    }
    for (RecoveryStore.Claim claim : claims) {
      for (RecoveryStore.Entry entry : claim.entries()) {
        found.add(new RecoveryOffer.Row(entry));
      }
    }
    originals.compare(
        found,
        offers::rowCompared,
        new Runnable() {
          @Override
          public void run() {
            offers.offer(found);
          }
        });
  }

  /** Writes a buffer's file, then deletes the file it replaces; a failed write deletes nothing. */
  @WorkerThread
  private void writeFile(
      RecoveryFile.Header header,
      DocumentController.Buffer buffer,
      Path old,
      final Consumer<Boolean> done) {
    final boolean ok = tryWrite(header, buffer);
    if (ok && old != null) {
      deleteRecovered(old);
    }
    final String id = buffer.id();
    final Long revision = buffer.snapshot().revision();
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            writeEnded(id, revision, ok);
            if (done != null) {
              done.accept(ok);
            }
          }
        });
  }

  @WorkerThread
  private boolean tryWrite(RecoveryFile.Header header, DocumentController.Buffer buffer) {
    if (store == null) {
      return false;
    }
    try {
      store.write(header, buffer.snapshot().text(), this::step);
      unwritten.remove(header.id());
      onDisk.put(header.id(), buffer.snapshot().revision());
      return true;
    } catch (IOException e) {
      LOG.warn("Cannot write a recovery file: {}", LogText.oneLine(e.getMessage()));
      boolean first = unwritten.isEmpty();
      unwritten.add(header.id());
      if (first) {
        ui.asyncExec(
            new Runnable() {
              @Override
              public void run() {
                notice(UiText.RECOVERY_WRITE_FAILED.text());
              }
            });
      }
      return false;
    }
  }

  @WorkerThread
  private void deleteFile(String id, Path old) {
    if (old != null) {
      deleteRecovered(old);
    }
    unwritten.remove(id);
    onDisk.remove(id);
    if (store != null) {
      try {
        store.delete(id);
      } catch (IOException e) {
        LOG.warn("Cannot delete a recovery file: {}", LogText.oneLine(e.getMessage()));
      }
    }
  }

  // Recovered buffers and claims.

  /** Returns the window holding the buffer's file, else {@code preferred}. */
  DocumentController receiver(
      DocumentController.Recovered recovered, DocumentController preferred) {
    DocumentController holder = recovered.real() == null ? null : set.holderAt(recovered.real());
    return holder == null ? preferred : holder;
  }

  /** Writes a recovered buffer in this instance's directory; its old file goes after that. */
  void adopt(DocumentController.Buffer buffer, Path old) {
    replaced.put(buffer.id(), old);
    write(buffer);
  }

  /** Queues the read of a dialog row's buffer. */
  void submitRead(final RecoveryOffer.Row row) {
    submit(
        new Runnable() {
          @Override
          public void run() {
            offers.read(row);
          }
        });
  }

  /** Queues the delete of a recovered buffer's file. */
  void submitDelete(final Path file) {
    submit(
        new Runnable() {
          @Override
          public void run() {
            deleteRecovered(file);
          }
        });
  }

  @WorkerThread
  private void deleteRecovered(Path file) {
    try {
      RecoveryStore.deleteFile(file);
    } catch (IOException e) {
      LOG.warn("Cannot delete a recovery file: {}", LogText.oneLine(e.getMessage()));
    }
  }

  /** Records in the queue that the dialog showed the claimed files. */
  void offered() {
    final long now = clock.millis();
    submit(
        new Runnable() {
          @Override
          public void run() {
            for (RecoveryStore.Claim claim : claims) {
              claim.offered(now);
            }
          }
        });
  }

  /** Closes the claims on dead instances' directories, in the queue. */
  void releaseClaims() {
    submit(
        new Runnable() {
          @Override
          public void run() {
            closeClaims();
          }
        });
  }

  @WorkerThread
  private void closeClaims() {
    for (RecoveryStore.Claim claim : claims) {
      claim.close();
    }
    claims.clear();
  }

  // Reading a buffer.

  /** A buffer read on a worker, or why it was not. */
  record Result(DocumentController.Recovered recovered, String problem) {}

  /**
   * Reserves the buffer's heap and reads its recovery file; nothing stays reserved on a failure.
   * The buffer's own file is not read: {@link RecoveryOriginals#resolve} follows.
   */
  @WorkerThread
  Result load(Path file) {
    LoadReservation reservation = null;
    Path name = file.getFileName();
    try {
      if (!RealFolders.isFile(file)) {
        throw new IOException(name + " is not a regular file");
      }
      LoadCost cost = DocumentFiles.estimate(file, options.limits());
      reservation = LoadReservation.reserve(budget, cost);
      if (reservation == null) {
        return new Result(null, UiText.RECOVERY_TOO_LARGE.format(name));
      }
      RecoveryFile.Loaded loaded = RecoveryFile.load(file, reservation);
      RecoveryFile.Header header = loaded.header();
      Document document = loaded.text().build(encoding(header), options.empty(), options.limits());
      DisplayProjection.Layout layout =
          DisplayProjection.layout(document.text(), 0, new CancellationToken());
      Path given = header.path().isEmpty() ? null : Path.of(header.path());
      Path real = given == null ? null : given.toAbsolutePath().normalize();
      FileBaseline base = given == null ? null : RecoveryOriginals.recorded(header);
      long reserved = reservation.keep(loaded.text().retainedBytes(options.limits()));
      return new Result(
          new DocumentController.Recovered(header, document, layout, real, given, base, reserved),
          null);
    } catch (RecoveryFile.DamagedException e) {
      return new Result(null, UiText.RECOVERY_DAMAGED_KEPT.text());
    } catch (LoadTooLargeException e) {
      return new Result(null, UiText.RECOVERY_TOO_LARGE.format(name));
    } catch (IOException | InvalidPathException e) {
      LOG.warn("Cannot read a recovery file: {}", LogText.oneLine(e.getMessage()));
      return new Result(null, UiText.RECOVERY_READ_FAILED.format(name));
    } finally {
      if (reservation != null) {
        reservation.close();
      }
    }
  }

  private static TextEncoding encoding(RecoveryFile.Header header) {
    Charset charset = SessionText.charset(header.encoding());
    if (charset == null) {
      LOG.warn(
          "The recovered encoding {} is not available; using UTF-8",
          LogText.oneLine(header.encoding()));
      return TextEncoding.of(StandardCharsets.UTF_8, false);
    }
    try {
      return TextEncoding.of(charset, header.bom());
    } catch (IllegalArgumentException e) {
      return TextEncoding.of(charset, false);
    }
  }

  // Snapshots.

  /**
   * Writes the buffers as the snapshot of a quit and deletes the others this run wrote. A snapshot
   * of an earlier run stays: its file goes with the recovery file of the buffer opened from it.
   *
   * @param buffers the dirty buffers
   * @param done receives on the UI thread whether every file was written
   */
  void writeSnapshot(final List<DocumentController.Buffer> buffers, final Consumer<Boolean> done) {
    final List<RecoveryFile.Header> headers = new ArrayList<RecoveryFile.Header>();
    for (DocumentController.Buffer buffer : buffers) {
      headers.add(header(buffer));
    }
    submit(
        new Runnable() {
          @Override
          public void run() {
            final boolean ok = writeSnapshots(headers, buffers);
            ui.asyncExec(
                new Runnable() {
                  @Override
                  public void run() {
                    done.accept(ok);
                  }
                });
          }
        });
  }

  @WorkerThread
  private boolean writeSnapshots(
      List<RecoveryFile.Header> headers, List<DocumentController.Buffer> buffers) {
    if (store == null) {
      return false;
    }
    try {
      Set<String> ids = new HashSet<String>();
      List<TextSnapshot> texts = new ArrayList<TextSnapshot>();
      for (DocumentController.Buffer buffer : buffers) {
        texts.add(buffer.snapshot().text());
        ids.add(buffer.id());
      }
      store.writeSnapshots(headers, texts, this::step);
      store.pruneSnapshots(ids);
      return true;
    } catch (IOException e) {
      LOG.warn("Cannot write the snapshot: {}", LogText.oneLine(e.getMessage()));
      return false;
    }
  }

  /**
   * Deletes the snapshots this run wrote, for a quit that goes on without them or not at all: the
   * next start would offer text the user has saved or discarded since. One stays while its buffer's
   * recovery file could not be written.
   */
  void dropSnapshots() {
    submit(
        new Runnable() {
          @Override
          public void run() {
            deleteSnapshots();
          }
        });
  }

  /** Deletes the snapshots this run wrote but those of buffers without a recovery file. */
  @WorkerThread
  private void deleteSnapshots() {
    if (store != null) {
      try {
        store.pruneSnapshots(unwritten);
      } catch (IOException e) {
        LOG.warn("Cannot delete a snapshot: {}", LogText.oneLine(e.getMessage()));
      }
    }
  }

  /**
   * Opens a session tab's snapshot buffer dirty; its file goes once the buffer's recovery file is
   * written.
   *
   * @param tab the tab
   * @param documents the window the tab belongs to
   * @param failed runs on the UI thread with a message when the snapshot is missing or damaged,
   *     which is kept
   * @param done runs on the UI thread at the end
   */
  void restoreSnapshot(
      final Session.Tab tab,
      final DocumentController documents,
      final Consumer<String> failed,
      final Runnable done) {
    submit(
        new Runnable() {
          @Override
          public void run() {
            readSnapshot(tab, documents, failed, done);
          }
        });
  }

  @WorkerThread
  private void readSnapshot(
      final Session.Tab tab,
      final DocumentController documents,
      final Consumer<String> failed,
      final Runnable done) {
    Result result = new Result(null, UiText.RECOVERY_READ_FAILED.format(tab.buffer()));
    Path found = null;
    try {
      found = RecoveryStore.snapshotFile(settings, tab.buffer());
      result = load(found);
    } catch (IOException e) {
      LOG.debug("Cannot find a snapshot: {}", LogText.oneLine(e.getMessage()));
    } finally {
      final Path file = found;
      final Result read = result;
      originals.resolve(
          read,
          new Consumer<Result>() {
            @Override
            public void accept(Result resolved) {
              snapshotRead(tab, documents, file, resolved, failed, done);
            }
          });
    }
  }

  private void snapshotRead(
      Session.Tab tab,
      DocumentController documents,
      Path file,
      Result read,
      Consumer<String> failed,
      Runnable done) {
    try {
      if (read.recovered() == null) {
        failed.accept(read.problem());
        return;
      }
      DocumentController.Buffer buffer =
          receiver(read.recovered(), documents).addRecovered(read.recovered(), tab);
      if (buffer == null) {
        budget.release(read.recovered().reserved());
      } else {
        adopt(buffer, file);
      }
    } finally {
      done.run();
    }
  }

  // Quit.

  /**
   * Stops the interval and queues the last writes. {@link #finish} tries one that failed again.
   *
   * @param unsaved the buffers to keep for the next start; the directory goes when there are none
   */
  void quitting(List<DocumentController.Buffer> unsaved) {
    closing = true;
    originals.cancelComparisons();
    ui.cancelTimer(timer);
    keep = !unsaved.isEmpty() || !staying.isEmpty();
    Set<String> ids = new HashSet<String>();
    for (DocumentController.Buffer buffer : unsaved) {
      ids.add(buffer.id());
      tracked.add(buffer.id());
      lastWrite(
          new LastWrite(
              header(buffer), buffer, replaced.get(buffer.id()), renamed.contains(buffer.id())));
    }
    for (String id : new ArrayList<String>(tracked)) {
      if (!ids.contains(id)) {
        cleaned(id);
      }
    }
  }

  private void lastWrite(final LastWrite last) {
    submit(
        new Runnable() {
          @Override
          public void run() {
            lastWrites.add(last);
            ensure(last);
          }
        });
  }

  /**
   * Writes a buffer unless its file holds the revision. It runs after the writes queued before the
   * quit, so it knows which of them failed; the UI thread may not have heard yet.
   */
  @WorkerThread
  private void ensure(LastWrite last) {
    String id = last.buffer().id();
    boolean held = Long.valueOf(last.buffer().snapshot().revision()).equals(onDisk.get(id));
    boolean done = held && !last.moved();
    if (!done && tryWrite(last.header(), last.buffer()) && last.old() != null) {
      deleteRecovered(last.old());
    }
  }

  /** Writes the texts whose last write failed again: the deletes since then can have made room. */
  @WorkerThread
  private void tryLastWritesAgain() {
    boolean again = false;
    for (LastWrite last : lastWrites) {
      if (unwritten.contains(last.buffer().id())) {
        again = true;
        ensure(last);
      }
    }
    lastWrites.clear();
    if (again) {
      deleteSnapshots();
    }
  }

  /** Runs the queue, closes the claims and releases the instance's lock. Blocking. */
  @WorkerThread
  void finish() {
    drain();
    runLock.lock();
    try {
      tryLastWritesAgain();
      closeClaims();
      if (store != null) {
        store.close(keep);
      }
    } finally {
      runLock.unlock();
    }
  }
}
