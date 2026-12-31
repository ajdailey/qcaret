package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.editor.DisplayProjection;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.ActivityIndicator;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.CpuSteps;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.document.DocumentFiles;
import io.github.ajdailey.qcaret.core.document.LoadCost;
import io.github.ajdailey.qcaret.core.document.LoadOptions;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import io.github.ajdailey.qcaret.core.document.LoadTooLargeException;
import io.github.ajdailey.qcaret.core.document.LoadedFile;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.text.EditorConfig;
import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.LongConsumer;

/**
 * Opens files for one window. A {@code qcaret-io-} worker resolves the path to its real path, the
 * UI thread offers it to {@link Listener#resolved} (an open document ends the open there), and a
 * second worker reads the file; every result reaches the open's {@link Listener} on the UI thread,
 * one call ending it, or none once the opener is closed or the workers refuse the task. Before
 * reading, the worker estimates the load's heap cost ({@link DocumentFiles#estimate}) and reserves
 * it from the {@link MemoryBudget}; a load the budget cannot hold is refused unread, and a load
 * whose text outgrows the estimate past the budget is refused when it gets there. A loaded document
 * arrives with its rows ({@link DisplayProjection#layout}), the settings its EditorConfig files and
 * modelines declare ({@link #setSettings}), and its reservation lowered to the retained cost, which
 * the listener owns from then on. Loaded documents reach {@link Listener#opened} in arrival order,
 * at most {@value #OPENED_PER_TURN} per UI task ({@link UiPacer}): each builds a tab, and a burst
 * of them, such as 100 handed files, otherwise holds every other UI task queued behind it for
 * seconds. {@link #close} cancels the running loads; a load that finishes after it, on the worker
 * or in a task already posted, drops its document and releases its reservation, so no document
 * reaches a closed window. Each open counts as one {@link ActivityIndicator} operation until it
 * ends: unread after {@link Listener#resolved}, refused, failed, loaded, canceled or closed. An
 * unchecked failure at any step reaches {@link Listener#failed}, and goes on to the worker's
 * handler.
 *
 * <p>Each open takes an {@link OpenTurns.Turn}. One whose file does not answer in time reaches
 * {@link Listener#late} and leaves the activity count and the progress; its worker stays until the
 * system answers. {@link #cancelLate} gives it up. One not tried since too many files do not answer
 * reaches {@link Listener#failed} with a {@link NotTriedException}.
 *
 * <p>An open still running {@value #PROGRESS_DELAY_MILLIS} ms after it started shows through {@link
 * Progress#progress}, with every other running open, until the last ends or {@link #cancelLoads}
 * stops them. A document of {@value #SLOW_PANE_LINES} lines or more reaches {@link Listener#opened}
 * one UI turn after {@link Progress#paneStarting} and an {@link ActivityIndicator} operation start,
 * so the notice and the busy cursor paint before the editor's build holds the UI thread; {@link
 * Progress#paneBuilt} and the operation's end follow the call. A canceled open ends at once, also
 * while its path resolves; what its worker delivers later is dropped and its reservation released.
 */
public final class DocumentOpener {
  /** An open was not tried, since too many files do not answer. */
  static final class NotTriedException extends IOException {
    private static final long serialVersionUID = 1L;

    NotTriedException() {
      super(UiText.OPEN_TOO_MANY_SILENT.text());
    }
  }

  /** Receives one open's results on the UI thread. */
  public interface Listener {
    /**
     * A path resolved, before the file is read.
     *
     * @param requested the path as requested
     * @param path the validated path
     * @return true to end the open unread, false to load the file
     */
    boolean resolved(Path requested, Path path);

    /**
     * Chooses how a resolved file loads.
     *
     * @param path the validated path
     * @param requested the options the open asked for
     * @return the options to load with
     */
    LoadOptions options(Path path, LoadOptions requested);

    /**
     * A file loaded.
     *
     * @param path the validated path
     * @param file the document and what the load found
     * @param layout the document's rows without wrap
     * @param reserved bytes reserved for the document, released by the listener when it closes
     */
    void opened(Path path, LoadedFile file, DisplayProjection.Layout layout, long reserved);

    /**
     * A load was refused, before or during reading: the budget cannot hold it.
     *
     * @param path the validated path
     * @param cost the estimate, or the projection of a load refused while reading
     * @param available bytes the budget could still reserve
     * @param maxHeap the maximum heap size
     */
    void tooLarge(Path path, LoadCost cost, long available, long maxHeap);

    /**
     * A load failed; not called for a canceled load.
     *
     * @param path the validated path, or the path as requested when it failed validation
     * @param error the failure
     * @param gone true when the file is not there and not on a drive that is out of reach
     */
    void failed(Path path, IOException error, boolean gone);

    /**
     * An open was canceled; nothing else arrives for it.
     *
     * @param path the validated path, or the path as requested while it resolves
     */
    void canceled(Path path);

    /**
     * The file did not answer in time ({@link OpenTurns}); one of the other calls ends the open
     * once it does.
     *
     * @param path the path as requested, or validated once resolved
     */
    void late(Path path);
  }

  /** Receives the progress of the window's running loads on the UI thread. */
  public interface Progress {
    /**
     * The running loads' progress changed, or they ran past the delay and show from now on.
     *
     * @param path the file when one load runs, else null
     * @param files the running loads
     * @param percent how much of their files was read, from 0 to 100
     */
    void progress(Path path, int files, int percent);

    /** No load shows any more. */
    void progressEnded();

    /**
     * A large document's editor is about to be built on the next UI turn.
     *
     * @param path the file
     * @param lines the document's lines
     */
    void paneStarting(Path path, int lines);

    /** The editor announced by {@link #paneStarting} is built, or the opener closed first. */
    void paneBuilt();
  }

  /** How long a load reads before it shows. */
  static final int PROGRESS_DELAY_MILLIS = 300;

  /**
   * Lines from which a document's editor is built a UI turn after {@link Progress#paneStarting}.
   */
  static final int SLOW_PANE_LINES = 500_000;

  /** The most loaded documents one UI task hands to {@link Listener#opened}. */
  static final int OPENED_PER_TURN = 4;

  /** One open. Confined to the UI thread apart from what {@link LoadProgress.Item} names. */
  private static final class Load extends LoadProgress.Item {
    final Path requested;
    final CancellationToken token = new CancellationToken();
    final Listener listener;
    OpenTurns.Turn turn;

    /** Not counted as activity: ended or late. */
    boolean idle;

    /** Its last call to the listener was made or is due. */
    boolean over;

    Load(Path path, Listener listener) {
      super(path);
      this.requested = path;
      this.listener = listener;
    }
  }

  private final Workers workers;
  private final UiDispatcher ui;
  private final MemoryBudget budget;
  private final ActivityIndicator activity;
  private final Progress progress;
  private final LoadProgress shown;
  private final UiPacer opened;
  private final List<Load> loads = new ArrayList<Load>();
  private OpenTurns turns;
  private volatile boolean closed;
  private volatile FileSettingsReader settings;

  /**
   * Creates the opener.
   *
   * @param workers starts the loads
   * @param ui runs the results on the UI thread
   * @param budget the documents' heap share
   * @param activity counts the running loads
   * @param progress receives the running loads' progress
   */
  public DocumentOpener(
      Workers workers,
      UiDispatcher ui,
      MemoryBudget budget,
      ActivityIndicator activity,
      Progress progress) {
    this.workers = workers;
    this.ui = ui;
    this.budget = budget;
    this.activity = activity;
    this.progress = progress;
    this.shown = new LoadProgress(ui, progress);
    this.opened = new UiPacer(ui, OPENED_PER_TURN);
    this.turns = new OpenTurns(ui);
  }

  /** Shares the turns of every window; without a call this opener counts its own files. */
  void setTurns(OpenTurns value) {
    turns = value;
  }

  /** Creates the patience the files of one request share. */
  OpenTurns.Patience patience() {
    return turns.patience();
  }

  /**
   * Sets what reads the settings a file declares, before and after its load on the worker; null
   * reads none.
   *
   * @param reader the reader, or null
   */
  void setSettings(FileSettingsReader reader) {
    settings = reader;
  }

  /**
   * Starts a load that is a request of its own.
   *
   * @param path the file as the user named it
   * @param options the forced charset, fallback and undo bounds
   * @param listener receives this open's results
   * @return cancels this open alone, at its next step; {@link Listener#canceled} ends it
   */
  public CancellationToken open(Path path, LoadOptions options, Listener listener) {
    return open(path, options, patience(), listener);
  }

  /**
   * Starts a load; called on the UI thread. A worker resolves the path ({@link SafePaths#userFile})
   * and the UI thread offers it to {@link Listener#resolved}; the file is read only when that
   * returns false. Does nothing once closed or once the workers are closed.
   *
   * @param path the file as the user named it
   * @param options the forced charset, fallback and undo bounds
   * @param patience the patience the request's files share
   * @param listener receives this open's results
   * @return cancels this open alone, at its next step; {@link #cancel} ends it at once
   */
  CancellationToken open(
      Path path, final LoadOptions options, OpenTurns.Patience patience, Listener listener) {
    final Load load = new Load(path, listener);
    if (closed) {
      return load.token;
    }
    loads.add(load);
    activity.setActive();
    shown.started(load);
    load.turn =
        turns.turn(
            path,
            patience,
            new Runnable() {
              @Override
              public void run() {
                if (!resolve(load, options)) {
                  over(load);
                  load.turn.end();
                }
              }
            },
            new OpenTurns.Late() {
              @Override
              public void late() {
                setIdle(load);
                shown.ended(load);
                load.listener.late(load.path);
              }

              @Override
              public void notTried() {
                if (!load.over) {
                  over(load);
                  load.listener.failed(load.path, new NotTriedException(), false);
                }
              }
            });
    load.turn.take();
    return load.token;
  }

  /** The failure reported for a load ended by an unchecked failure. */
  private static IOException stopped() {
    return new IOException(UiText.OPEN_STOPPED.text());
  }

  /**
   * Reports whether a file is not there: the name is a folder's, or its folder answers, holds
   * something and not the name. An unmounted drive leaves its mount folder empty.
   */
  @WorkerThread
  static boolean gone(Path file) {
    if (Files.isDirectory(file)) {
      return true;
    }
    Path folder = file.toAbsolutePath().getParent();
    return folder != null
        && Files.notExists(file, LinkOption.NOFOLLOW_LINKS)
        && holdsAnything(folder);
  }

  @WorkerThread
  private static boolean holdsAnything(Path folder) {
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
      return holdsAnything(entries);
    } catch (IOException e) {
      return false;
    }
  }

  /** Reports whether a listing has an entry; one that fails has none. */
  @WorkerThread
  static boolean holdsAnything(DirectoryStream<Path> entries) {
    try {
      return entries.iterator().hasNext();
    } catch (DirectoryIteratorException e) {
      return false;
    }
  }

  /** Resolves the path on a worker; false when the workers are closed. */
  private boolean resolve(final Load load, final LoadOptions options) {
    final Path requested = load.path;
    final OpenTurns.Resolver resolving = turns.resolver();
    return workers.tryStart(
        Workers.Kind.IO,
        new Runnable() {
          @Override
          public void run() {
            Path file = null;
            IOException error = null;
            boolean missing = false;
            try {
              file = resolving.resolve(requested);
            } catch (IOException e) {
              error = e;
              missing = gone(requested);
            } finally {
              final boolean gone = missing;
              final Path real = file;
              final IOException failure = real == null && error == null ? stopped() : error;
              ui.asyncExec(
                  new Runnable() {
                    @Override
                    public void run() {
                      resolved(load, real, failure, gone, options);
                    }
                  });
            }
          }
        });
  }

  /** Ends an open whose path resolved after a cancel or not at all; loads any other. */
  private void resolved(
      Load load, Path file, IOException error, boolean gone, LoadOptions options) {
    load.turn.progress();
    boolean reading = false;
    try {
      if (load.over) {
        return;
      }
      if (load.token.isCanceled()) {
        over(load);
        load.listener.canceled(file == null ? load.requested : file);
      } else if (file == null) {
        over(load);
        load.listener.failed(load.requested, error, gone);
      } else {
        load.path = file;
        reading = offer(load, options);
      }
    } finally {
      if (!reading) {
        load.turn.end();
      }
    }
  }

  /** Offers a resolved path to the listener, which ends the open unread or lets it load. */
  private boolean offer(Load load, LoadOptions options) {
    boolean reading = false;
    boolean answered = false;
    try {
      reading =
          !load.listener.resolved(load.requested, load.path)
              && !load.over
              && read(load, load.listener.options(load.path, options));
      answered = true;
    } finally {
      if (!reading) {
        over(load);
      }
      if (!answered) {
        load.listener.failed(load.path, stopped(), false);
      }
    }
    return reading;
  }

  private boolean read(final Load load, final LoadOptions options) {
    final Path file = load.path;
    final CancellationToken token = load.token;
    return workers.tryStart(
        Workers.Kind.IO,
        new Runnable() {
          @Override
          public void run() {
            boolean posted = false;
            try {
              token.check();
              LoadCost cost = DocumentFiles.estimate(file, options.limits());
              load.turn.progress();
              load.total = cost.fileBytes();
              if (cost.fileBytes() > DocumentFiles.MAX_BYTES) {
                posted = true;
                postTooLarge(load, cost, budget.available());
                return;
              }
              try (LoadReservation reservation = LoadReservation.reserve(budget, cost)) {
                if (reservation == null) {
                  posted = true;
                  postTooLarge(load, cost, budget.available());
                  return;
                }
                reservation.setProgress(
                    new LongConsumer() {
                      @Override
                      public void accept(long bytes) {
                        load.turn.progress();
                        if (bytes >= load.total) {
                          load.turn.answered();
                        }
                        shown.read(load, bytes);
                      }
                    });
                FileSettingsReader declared = settings;
                EditorConfig.Result config =
                    declared == null ? EditorConfig.Result.NONE : declared.editorConfig(file);
                load.turn.progress();
                LoadOptions with = declared == null ? options : declared.options(options, config);
                LoadedFile loaded = DocumentFiles.load(file, with, reservation, token);
                load.turn.answered();
                if (declared != null && !loaded.binary()) {
                  loaded = loaded.withSettings(declared.settings(config, loaded.document().text()));
                }
                DisplayProjection.Layout layout = layout(loaded, token);
                long reserved = reservation.keep(loaded.retainedBytes());
                posted = true;
                post(load, new Loaded(loaded, layout, reserved), null, false);
              }
            } catch (LoadTooLargeException e) {
              posted = true;
              postTooLarge(load, e.cost(), budget.available());
            } catch (IOException e) {
              posted = true;
              post(load, null, e, gone(load.requested));
            } catch (CancellationException e) {
              posted = true;
              post(load, null, null, false);
            } finally {
              if (!posted) {
                post(load, null, stopped(), false);
              }
            }
          }
        });
  }

  /** Lays out a loaded file's text as a {@link CpuSteps} step. */
  @WorkerThread
  private static DisplayProjection.Layout layout(
      final LoadedFile loaded, final CancellationToken token) {
    return CpuSteps.compute(
        token,
        new CpuSteps.Compute<DisplayProjection.Layout>() {
          @Override
          @WorkerThread
          public DisplayProjection.Layout run() {
            return DisplayProjection.layout(loaded.document().text(), 0, token);
          }
        });
  }

  /** Ends an open: nothing its worker delivers later reaches the listener. */
  private void over(Load load) {
    if (!load.over) {
      load.over = true;
      loads.remove(load);
      shown.ended(load);
      setIdle(load);
    }
  }

  private void setIdle(Load load) {
    if (!load.idle) {
      load.idle = true;
      activity.setIdle();
    }
  }

  /**
   * Cancels every open the progress shows, also one still resolving its path; each ends with {@link
   * Listener#canceled}, on a later UI turn. Called on the UI thread.
   */
  public void cancelLoads() {
    cancel(false);
  }

  /** Cancels every late open as {@link #cancelLoads} does the others. */
  void cancelLate() {
    cancel(true);
  }

  private void cancel(boolean late) {
    for (Load load : new ArrayList<Load>(loads)) {
      if (load.idle == late) {
        cancel(load);
      }
    }
  }

  /** Reports whether a file, late or not, is still to open. */
  boolean opening() {
    return !loads.isEmpty();
  }

  /**
   * Cancels one open as {@link #cancelLoads} does; does nothing once it ended.
   *
   * @param token the token {@code open} returned
   */
  void cancel(CancellationToken token) {
    for (Load load : new ArrayList<Load>(loads)) {
      if (load.token == token) {
        cancel(load);
      }
    }
  }

  private void cancel(final Load load) {
    load.token.cancel();
    over(load);
    load.turn.abandon();
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            if (!closed) {
              load.listener.canceled(load.path);
            }
          }
        });
  }

  /**
   * Cancels the running opens; no result reaches a listener afterwards. Called on the UI thread.
   */
  public void close() {
    closed = true;
    shown.close();
    for (Load load : new ArrayList<Load>(loads)) {
      load.token.cancel();
      over(load);
      load.turn.abandon();
    }
  }

  /**
   * Counts the opens that have not ended, late ones aside. Called on the UI thread.
   *
   * @return the count
   */
  public int running() {
    int count = 0;
    for (Load load : loads) {
      if (!load.idle) {
        count++;
      }
    }
    return count;
  }

  /** A loaded file on its way to the UI thread, holding its reservation. */
  private record Loaded(LoadedFile file, DisplayProjection.Layout layout, long reserved) {}

  /**
   * Posts a result; a loaded file dropped here or on the UI thread releases its reservation. No
   * result and no error reports a cancel.
   */
  private void post(
      final Load load, final Loaded loaded, final IOException error, final boolean gone) {
    final Loaded kept = closed ? null : loaded;
    if (kept == null && loaded != null) {
      budget.release(loaded.reserved());
    }
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            load.turn.end();
            if (load.over || load.token.isCanceled() || (kept == null && error == null)) {
              drop(load, kept);
            } else if (error != null) {
              over(load);
              load.listener.failed(load.path, error, gone);
            } else {
              shown.ended(load);
              opened.run(
                  new Runnable() {
                    @Override
                    public void run() {
                      deliver(load, kept);
                    }
                  });
            }
          }
        });
  }

  /** Releases a document nothing takes; an open not over yet reports its cancel. */
  private void drop(Load load, Loaded loaded) {
    if (loaded != null) {
      budget.release(loaded.reserved());
    }
    if (!load.over) {
      over(load);
      load.listener.canceled(load.path);
    }
  }

  /** Hands a loaded document to the listener on its pacer turn, unless closed or canceled since. */
  private void deliver(Load load, Loaded loaded) {
    if (load.over || load.token.isCanceled()) {
      drop(load, loaded);
    } else if (loaded.file().document().text().lineCount() >= SLOW_PANE_LINES) {
      openSlow(load, loaded);
    } else {
      over(load);
      load.listener.opened(load.path, loaded.file(), loaded.layout(), loaded.reserved());
    }
  }

  /** Shows the notice and the busy cursor, then opens the document on the next UI turn. */
  private void openSlow(final Load load, final Loaded loaded) {
    activity.setActive();
    progress.paneStarting(load.path, loaded.file().document().text().lineCount());
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            try {
              if (load.over || load.token.isCanceled()) {
                drop(load, loaded);
              } else {
                over(load);
                load.listener.opened(load.path, loaded.file(), loaded.layout(), loaded.reserved());
              }
            } finally {
              progress.paneBuilt();
              activity.setIdle();
            }
          }
        });
  }

  private void postTooLarge(final Load load, final LoadCost cost, final long available) {
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            load.turn.end();
            if (load.over || load.token.isCanceled()) {
              drop(load, null);
            } else {
              over(load);
              load.listener.tooLarge(load.path, cost, available, budget.maxHeap());
            }
          }
        });
  }
}
