package io.github.ajdailey.qcaret.launcher;

import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.ErrorExitMarker;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.ViewDefaults;
import io.github.ajdailey.qcaret.app.config.WindowState;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.HandoffGroups;
import io.github.ajdailey.qcaret.app.controller.WindowSet;
import io.github.ajdailey.qcaret.app.ipc.InstanceServer;
import io.github.ajdailey.qcaret.app.log.EventLoopWatchdog;
import io.github.ajdailey.qcaret.app.log.LogFiles;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionLock;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.theme.EditorSchemes;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeColors;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.ui.swt.AppMenu;
import io.github.ajdailey.qcaret.ui.swt.BrowserPreview;
import io.github.ajdailey.qcaret.ui.swt.ErrorExitBox;
import io.github.ajdailey.qcaret.ui.swt.MainWindow;
import io.github.ajdailey.qcaret.ui.swt.MainWindowSlot;
import io.github.ajdailey.qcaret.ui.swt.ModalShells;
import io.github.ajdailey.qcaret.ui.swt.SwtThemeService;
import io.github.ajdailey.qcaret.ui.swt.SwtUiDispatcher;
import io.github.ajdailey.qcaret.ui.swt.WindowViews;
import io.github.ajdailey.qcaret.ui.swt.platform.LaunchDocuments;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import io.github.ajdailey.qcaret.ui.swt.platform.SystemPrograms;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Composes the application and runs the SWT event loop on the calling thread, which becomes the UI
 * thread. The theme resolves before the first Shell, and {@link SwtThemeService#open} starts the
 * platform's theme follow: GTK sets the native theme for light and dark, win32 sets it for every
 * mode and rebuilds the main windows on a later change of side, and cocoa pins the application
 * appearance. The window opens at the command-line geometry, else the remembered one; the placement
 * is saved at quit only when the command line gave no {@code --window-*} option and no {@code -m}.
 * A start that owns the session ({@link StartupRequest#ownsSession}), with or without files,
 * restores it: the session's bounds place every window it lists, the first included, and {@code
 * qcaret.conf} places the first window of any other start. With {@code session.restore} off and no
 * {@code --session} ({@link StartupRequest#restoresWindows}), the owning start opens none of the
 * session's windows and moves the snapshot files to a recovery directory, as an error-exit skip
 * does. A {@code --window-*} option wins over both. File arguments open in tabs, after the restore;
 * a window left without a tab opens an untitled document. On macOS a start that names nothing takes
 * the files the system hands it as open-document events before the first window ({@link
 * LaunchDocuments}) and runs as a start with those files, owning the session as it would without
 * them. The session file is read before the Display, like the settings. A start that would restore
 * first takes {@link SessionLock}. The first quit listener releases it, once the quit has written
 * the session and closed the recovery files, so a launch during the quit takes it; {@link #run}
 * releases it on any other end. A quit canceled at a prompt keeps it. When another instance holds
 * it, and for a launch whose handoff failed while a primary runs, the start reads Recent Files from
 * the file, and restores and saves no session. A lock file that cannot be created or locked leaves
 * the start restoring, with a WARN. A start after an internal error that cannot copy the session it
 * skips releases the lock at once and saves no session. At {@code -d 2} and above an {@link
 * EventLoopWatchdog} logs UI-thread stalls, at INFO for a stall that began before the "Main window
 * open" line and at WARN for a later one. A JVM shutdown hook ({@link ShutdownHook}) runs the quit
 * when the process is ended without it. On the primary instance with the debug log file attached,
 * other processes' old log files are deleted on a lifecycle worker ({@link FileLog#prune}). A
 * primary's {@link InstanceServer} accepts handoffs from the start of {@link #run} and, once the
 * first window is open and the session started, delivers handed launches to {@link
 * WindowSet#receiveHandoff}; quit closes it before the workers, and so does a run that ends before
 * the first window. {@link UiFailures} handles a failure of a UI-thread task and passes a browser
 * failure to the Browser preview panes ({@link PreviewFailures}); its quit writes the crash file
 * and the {@link ErrorExitMarker}, which the next start reads before the Display ({@link
 * ErrorExitStart}). The loop ends when every main window is disposed or that quit threw. After that
 * quit, unless it threw, the {@link ExitNotice} shows the error and the crash file. Then {@link
 * BrowserPreview#awaitClosedBrowsers} lets closed browsers finish their first page, the Display is
 * disposed and {@link #run} returns.
 */
final class Gui {
  private static final Logger LOG = LoggerFactory.getLogger(Gui.class);

  /** Receives the composed application once the window is open; for tests. */
  interface Observer {
    /**
     * Called on the UI thread after the window opens.
     *
     * @param window the main window
     * @param controller the application controller
     * @param workers the thread owner
     */
    void opened(MainWindow window, ApplicationController controller, Workers workers);
  }

  private final StartupRequest request;
  private final ConfigStore config;
  private final Preferences preferences;
  private final PrintStream err;
  private final Observer observer;
  private final LogFiles logFiles;
  private final InstanceServer server;
  private final boolean beside;
  private final SystemPrograms programs;
  private SessionLock sessionLock;
  private final List<Shell> shells = new ArrayList<Shell>();
  private final PreviewFailures previews = new PreviewFailures();
  private ExitNotice exitNotice;
  private String message;
  private String scriptNotice;
  private boolean browserData = true;
  private LaunchDocuments documentEvents = LaunchDocuments.PLATFORM;

  /**
   * Creates the composition of an instance without a handoff listener.
   *
   * @param request the command line
   * @param config the settings store
   * @param preferences the settings loaded before the Display
   * @param err receives the SWT start failure
   * @param observer notified once the window is open, or null
   * @param logFiles the debug log file
   * @param programs starts every window's desktop programs
   */
  Gui(
      StartupRequest request,
      ConfigStore config,
      Preferences preferences,
      PrintStream err,
      Observer observer,
      LogFiles logFiles,
      SystemPrograms programs) {
    this(request, config, preferences, err, observer, null, logFiles, false, programs);
  }

  /**
   * Creates the composition.
   *
   * @param request the command line
   * @param config the settings store
   * @param preferences the settings loaded before the Display
   * @param err receives the SWT start failure
   * @param observer notified once the window is open, or null
   * @param server the handoff listener when this instance is the primary, else null; {@link #run}
   *     closes it
   * @param logFiles the debug log file
   * @param beside true when a primary runs and this launch could not hand over to it
   * @param programs starts every window's desktop programs
   */
  Gui(
      StartupRequest request,
      ConfigStore config,
      Preferences preferences,
      PrintStream err,
      Observer observer,
      InstanceServer server,
      LogFiles logFiles,
      boolean beside,
      SystemPrograms programs) {
    this.request = request;
    this.config = config;
    this.preferences = preferences;
    this.err = err;
    this.observer = observer;
    this.logFiles = logFiles;
    this.server = server;
    this.beside = beside;
    this.programs = programs;
  }

  /**
   * Sets what the start script said, which the first window shows once.
   *
   * @param text the sentence, or null for none
   * @return this
   */
  Gui withScriptNotice(String text) {
    scriptNotice = text;
    return this;
  }

  /**
   * Sets a message the first window shows once the command line's files are requested.
   *
   * @param text the message, or null for none
   * @return this composition
   */
  Gui withMessage(String text) {
    message = text;
    return this;
  }

  /**
   * Sets whether the embedded browser has its data folder ({@link PlatformSetup#apply}).
   *
   * @param placed false makes the Browser preview renderer unavailable; true by default
   * @return this composition
   */
  Gui withBrowserData(boolean placed) {
    browserData = placed;
    return this;
  }

  /**
   * Sets where a start that names nothing takes the system's open-document events from.
   *
   * @param events the events; {@link LaunchDocuments#PLATFORM} by default
   * @return this composition
   */
  Gui withDocumentEvents(LaunchDocuments events) {
    documentEvents = events;
    return this;
  }

  /**
   * Sets what shows the message after a quit for UI-thread failures.
   *
   * @param notice the notice; {@link ErrorExitBox} by default
   * @return this composition
   */
  Gui withExitNotice(ExitNotice notice) {
    exitNotice = notice;
    return this;
  }

  /**
   * Runs until every main window closes.
   *
   * @return 0, {@link Launcher#EXIT_SWT} when the Display cannot be created, or {@link
   *     Launcher#EXIT_UI_FAILURE} when {@link UiFailures} ran the quit
   */
  int run() {
    Workers workers =
        new Workers(Runtime.getRuntime().availableProcessors(), new Launcher.FailureLogger());
    Display display = null;
    try {
      if (server != null && !server.start(workers)) {
        LOG.debug("Handoff listener not started: workers are closed");
      }
      SessionStore sessions = new SessionStore(config.location());
      boolean without = beside;
      if (!beside && !request.multi() && request.restoresSession()) {
        try {
          sessionLock = SessionLock.acquire(sessions.location());
          without = sessionLock == null;
        } catch (IOException e) {
          LOG.warn(
              "Session lock unavailable; restoring without it: {}",
              LogText.oneLine(e.getMessage()));
        }
        if (without) {
          LOG.info("Another instance owns the session; this one runs without it");
        }
      }
      final ErrorExitMarker marker = new ErrorExitMarker(config.location());
      boolean owns = request.ownsSession(without);
      boolean opensWindows = request.restoresWindows(preferences.options().sessionRestore());
      ViewDefaults absent = preferences.state().view();
      Session session = without ? sessions.load(absent).recentOnly() : sessions.load(absent);
      ErrorExitStart errorExit =
          ErrorExitStart.begin(
              marker,
              owns,
              opensWindows,
              config.location().directory(),
              session,
              System.currentTimeMillis());
      if (errorExit.session().failed()) {
        // Clear History takes the lock for its rewrite, which needs it free in this process too.
        releaseSession();
        sessionLock = null;
      }
      if (errorExit.skipped()) {
        session = session.withoutWindows();
      } else if (owns && !opensWindows) {
        LOG.info("session.restore is off; the session's windows are not opened");
        ErrorExitStart.moveSnapshots(config.location().directory(), System.currentTimeMillis());
        session = session.withoutWindows();
      }
      ThemeColors colors =
          ThemeColors.read(config.location().directory(), preferences.appearance().themeFile());
      try {
        // The first Display reference loads SWT's natives; a failed load also reaches here.
        Display.setAppName("QCaret");
        display = new Display();
      } catch (LinkageError | SWTError e) {
        err.println("qcaret: SWT failed to start: " + LogText.oneLine(e.getMessage()));
        LOG.debug("SWT failed to start", e);
        return Launcher.EXIT_SWT;
      }
      StartupRequest start = withLaunchDocuments(display);
      return runWindows(
          display, workers, sessions, session, colors, without, marker, errorExit, start);
    } finally {
      if (server != null) {
        server.close();
      }
      if (!workers.isClosed()) {
        // The quit has waited for them already.
        workers.close();
      }
      if (display != null) {
        BrowserPreview.awaitClosedBrowsers(display);
        display.dispose();
      }
      releaseSession();
    }
  }

  private void releaseSession() {
    if (sessionLock == null) {
      return;
    }
    try {
      sessionLock.close();
    } catch (IOException e) {
      LOG.warn("Cannot release the session lock: {}", LogText.oneLine(e.getMessage()));
    }
  }

  /**
   * Returns the command line with the files the system handed this start as open-document events,
   * or the command line itself. Only a start that names nothing collects them ({@link
   * LaunchDocuments#collect}).
   */
  private StartupRequest withLaunchDocuments(Display display) {
    if (!HandoffDocuments.namesNothing(request)) {
      return request;
    }
    List<Path> launched = documentEvents.collect(display);
    if (!launched.isEmpty()) {
      LOG.info("Started with {} files from the system", launched.size());
    }
    return HandoffDocuments.withFiles(request, launched);
  }

  /** Composes the application on the Display and runs the event loop until every window closes. */
  private int runWindows(
      final Display display,
      Workers workers,
      SessionStore sessions,
      Session session,
      ThemeColors colors,
      boolean without,
      ErrorExitMarker marker,
      ErrorExitStart errorExit,
      StartupRequest start) {
    final SwtThemeService system = SwtThemeService.open(display, preferences.theme());
    final Palette palette =
        colors.over(
            EditorSchemes.palette(
                preferences.appearance().editorColors(), preferences.theme(), system.systemDark()));
    if (server != null && logFiles instanceof FileLog fileLog && fileLog.attached()) {
      pruneLogs(workers, fileLog);
    }
    final SwtUiDispatcher ui = new SwtUiDispatcher(display);
    boolean remember = !start.multi() && !without && !start.placesWindow();
    final WindowSet set =
        new WindowSet(
            workers,
            ui,
            config,
            preferences,
            system,
            MemoryBudget.fromRuntime(),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys(), PlatformTraits.PLATFORM.linuxKeys()),
            remember);
    set.addQuitListener(this::releaseSession);
    set.theme().setColors(colors);
    set.setLogging(LogConfigurator.RECENT, logFiles);
    final UiFailures failures =
        new UiFailures(
            System::nanoTime,
            set::quit,
            marker,
            new CrashLog(config.location().directory()),
            previews);
    display.setRuntimeExceptionHandler(failures::runtime);
    display.setErrorHandler(failures::error);
    if (!browserData) {
      BrowserPreview.withoutData(display);
    }
    final WindowViews views =
        new WindowViews(
            display,
            new WindowViews.Factory() {
              @Override
              public MainWindow create(ApplicationController controller) {
                return register(
                    new MainWindow(display, controller.theme().palette(), programs), controller);
              }
            });
    system.setWindowRebuild(views);
    set.setFactory(
        new WindowSet.Factory() {
          @Override
          public ApplicationController create(
              WindowSet owner, WindowGeometry.Request at, boolean maximized) {
            WindowState remembered = owner.settings().current().window();
            MainWindow window = new MainWindow(display, palette, programs);
            MainWindowSlot slot = new MainWindowSlot(window);
            ApplicationController controller = new ApplicationController(owner, slot);
            register(window, controller);
            views.add(slot, controller);
            previews.add(slot);
            window.place(
                at,
                new WindowGeometry.Request(null, null, remembered.width(), remembered.height()));
            if (maximized) {
              window.shell().setMaximized(true);
            }
            window.open();
            return controller;
          }
        });
    // macOS application menu.
    AppMenu.hook(display, set);
    set.setHandoffHold(
        new HandoffGroups.Hold() {
          @Override
          public void whenClear(Runnable task) {
            ModalShells.whenClear(ui, display, task);
          }
        });
    final MainWindow window = new MainWindow(display, palette, programs);
    MainWindowSlot slot = new MainWindowSlot(window);
    ApplicationController controller = new ApplicationController(set, slot);
    register(window, controller);
    views.add(slot, controller);
    previews.add(slot);
    controller.loadGrammars();
    boolean restore = start.ownsSession(without) && !errorExit.session().failed();
    WindowState remembered =
        restore && !session.windows().isEmpty()
            ? session.windows().get(0).bounds()
            : preferences.window();
    window.place(
        new WindowGeometry.Request(start.x(), start.y(), start.width(), start.height()),
        new WindowGeometry.Request(
            remembered.x(), remembered.y(), remembered.width(), remembered.height()));
    if (remembered.maximized() && !start.placesWindow()) {
      window.shell().setMaximized(true);
    }
    window.open();
    final EventLoopWatchdog watchdog =
        EventLoopWatchdog.enabled()
            ? new EventLoopWatchdog(
                workers,
                ui,
                display.getThread(),
                EventLoopWatchdog.INTERVAL_MILLIS,
                EventLoopWatchdog.BOUND_MILLIS,
                EventLoopWatchdog.LOGGING)
            : null;
    // Runs after the loop's first dispatch, which paints the window.
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            logGeometry(window.shell());
            if (watchdog != null) {
              watchdog.windowOpened();
            }
          }
        });
    if (errorExit.notice()) {
      controller.noticeErrorExit(errorExit.skipped(), errorExit.crashFile());
    }
    if (errorExit.session().failed()) {
      controller.noticeSessionNotKept();
    } else if (errorExit.session().copy() != null) {
      controller.noticeSessionKept(errorExit.session().copy());
    }
    controller.startSession(sessions, session, restore, start);
    if (message != null) {
      controller.noticeUnopenedNames(message);
    }
    if (scriptNotice != null) {
      controller.noticeStartScript(scriptNotice);
    }
    CmdStreams.closeAfterWindow();
    window.showStatusNow();
    if (watchdog != null) {
      watchdog.start();
    }
    Thread hook = registerHook(set, ui, workers);
    try {
      if (server != null) {
        listen(set, ui);
      }
      if (observer != null) {
        observer.opened(window, controller, workers);
      }
      while (anyOpen() && !failures.quitFailed()) {
        // The handlers above take a task's failure; these take one SWT raises outside a task.
        try {
          if (!display.readAndDispatch()) {
            display.sleep();
          }
        } catch (Exception e) {
          failures.runtime(e);
        } catch (Error e) {
          failures.error(e);
        }
      }
      if (failures.failed() && !failures.quitFailed()) {
        showExitNotice(display, failures.exitText());
      }
      return failures.failed() ? Launcher.EXIT_UI_FAILURE : 0;
    } finally {
      removeHook(hook);
    }
  }

  /** Shows the exit notice; a failure to show it is logged at WARN. */
  private void showExitNotice(final Display display, String text) {
    ExitNotice notice = exitNotice;
    if (notice == null) {
      notice =
          new ExitNotice() {
            @Override
            public void show(String message) {
              ErrorExitBox.show(display, message);
            }
          };
    }
    try {
      notice.show(text);
    } catch (Exception | SWTError e) {
      LOG.warn(
          "Exit notice not shown: {}",
          LogText.oneLine(e.getClass().getSimpleName() + ": " + e.getMessage()));
    }
  }

  /**
   * Delivers handed launches to {@link WindowSet#receiveHandoff} on the UI thread; quit closes the
   * listener before the workers.
   */
  private void listen(final WindowSet set, final SwtUiDispatcher ui) {
    set.addQuitListener(server::close);
    server.deliverTo(
        new InstanceServer.Receiver() {
          @Override
          public boolean deliver(final StartupRequest handed) {
            if (set.isQuitting()) {
              return false;
            }
            ui.asyncExec(
                new Runnable() {
                  @Override
                  public void run() {
                    set.receiveHandoff(handed);
                  }
                });
            return true;
          }
        });
  }

  /**
   * Attaches a window to its controller and adds its shell to the loop's, dropping disposed ones.
   */
  private MainWindow register(MainWindow window, ApplicationController controller) {
    window.attach(controller);
    for (Iterator<Shell> i = shells.iterator(); i.hasNext(); ) {
      if (i.next().isDisposed()) {
        i.remove();
      }
    }
    shells.add(window.shell());
    return window;
  }

  private boolean anyOpen() {
    for (Shell shell : shells) {
      if (!shell.isDisposed()) {
        return true;
      }
    }
    return false;
  }

  /** Runs {@link FileLog#prune} on a {@code qcaret-lifecycle-} worker. */
  private static void pruneLogs(Workers workers, final FileLog fileLog) {
    boolean started =
        workers.tryStart(
            Workers.Kind.LIFECYCLE,
            new Runnable() {
              @Override
              public void run() {
                fileLog.prune(Instant.now(), FileLog::running);
              }
            });
    if (!started) {
      LOG.debug("Old log files not pruned: workers are closed");
    }
  }

  /** Registers the JVM shutdown hook that quits when the process is ended without a quit. */
  private Thread registerHook(
      final WindowSet set, final SwtUiDispatcher ui, final Workers workers) {
    CountDownLatch finished = new CountDownLatch(1);
    set.addFinishListener(finished::countDown);
    Thread hook =
        workers.shutdownHook(
            new ShutdownHook(
                new Runnable() {
                  @Override
                  public void run() {
                    ui.asyncExec(
                        new Runnable() {
                          @Override
                          public void run() {
                            set.quit();
                          }
                        });
                  }
                },
                finished,
                new Runnable() {
                  @Override
                  public void run() {
                    if (server != null) {
                      server.close();
                    }
                  }
                },
                ShutdownHook.BOUND,
                workers::liveThreadNames));
    Runtime.getRuntime().addShutdownHook(hook);
    return hook;
  }

  /** Removes the hook after an ordered quit; the JVM may already be running it. */
  private static void removeHook(Thread hook) {
    try {
      Runtime.getRuntime().removeShutdownHook(hook);
    } catch (IllegalStateException e) {
      LOG.debug("Shutdown in progress; the hook stays");
    }
  }

  private static void logGeometry(Shell shell) {
    if (shell.isDisposed() || !LOG.isInfoEnabled()) {
      return;
    }
    Rectangle area = shell.getClientArea();
    Point location = shell.getLocation();
    Point size = shell.getSize();
    Rectangle work = shell.getMonitor().getClientArea();
    LOG.info(
        "Main window open: client area {}x{}, location {},{}, size {}x{}, work area {},{} {}x{},"
            + " zoom {}",
        area.width,
        area.height,
        location.x,
        location.y,
        size.x,
        size.y,
        work.x,
        work.y,
        work.width,
        work.height,
        shell.getMonitor().getZoom());
  }
}
