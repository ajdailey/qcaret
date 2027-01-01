package io.github.ajdailey.qcaret.launcher;

import io.github.ajdailey.qcaret.app.cli.CommandLine;
import io.github.ajdailey.qcaret.app.cli.CommandLineException;
import io.github.ajdailey.qcaret.app.cli.CommandLineParser;
import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.cli.Version;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.ipc.HandoffConfigurationException;
import io.github.ajdailey.qcaret.app.ipc.HandoffFailedException;
import io.github.ajdailey.qcaret.app.ipc.InstanceClient;
import io.github.ajdailey.qcaret.app.ipc.InstanceServer;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import io.github.ajdailey.qcaret.ui.swt.platform.LaunchDocuments;
import io.github.ajdailey.qcaret.ui.swt.platform.SystemPrograms;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Parses the command line, configures logging, resolves the settings directory and loads the
 * settings, configures the platform, opens the debug log file with {@code -l}, then hands over to
 * {@link Gui}. All of it runs before the Display exists, so the UI thread never waits on it. Exit
 * statuses: 0 normal, 1 bad command line or settings directory (a refused per-user folder also
 * shows its reason in a {@link StartNotice}), 3 SWT failed to load, 4 UI-thread failures quit the
 * application ({@link UiFailures}).
 *
 * <p>Without {@code -m} the launch becomes the primary instance of its settings directory, or hands
 * its files to the running primary and exits 0; on macOS a launch that names nothing first takes
 * the files the system sends as open-document events ({@link HandoffDocuments}). After a failed
 * handoff it claims the lock a primary that quit or died released, or hands over to the launch that
 * claimed it first ({@link #awaitSuccessor}); a {@link HandoffConfigurationException} skips that
 * wait. When neither follows, it logs one WARN and opens its own window beside the primary ({@code
 * Handoff.BESIDE}), which restores and saves no session and no window placement. A failed claim, or
 * a settings directory another user owns or can write, logs one WARN and the launch opens its own
 * window without the handoff ({@code Handoff.ALONE}); it restores the session only if it takes the
 * session lock. The primary writes {@code qcaret.log}, any other process {@code qcaret-<pid>.log}.
 *
 * <p>Records logged after the command line parses and before the file opens are kept ({@link
 * LogConfigurator#holdForFile}) and written into the file first; a launch that hands off or opens
 * no file discards them.
 */
public final class Launcher {
  /** What {@code bin/qcaret} says about this start, for the first window; unset for nothing. */
  static final String NOTICE_PROPERTY = "qcaret.notice";

  static final int EXIT_USAGE = 1;
  static final int EXIT_SWT = 3;
  static final int EXIT_UI_FAILURE = 4;

  /** Handoffs one launch tries; each one after the first needs a new primary. */
  private static final int HANDOFF_ATTEMPTS = 3;

  private static final long SUCCESSOR_POLL_MILLIS = 50;

  private static final Runnable NOTHING =
      new Runnable() {
        @Override
        public void run() {}
      };

  private static final Logger LOG = LoggerFactory.getLogger(Launcher.class);

  private final PrintStream out;
  private final PrintStream err;

  /**
   * Creates the launcher.
   *
   * @param out receives help and version text
   * @param err receives command-line errors
   */
  public Launcher(PrintStream out, PrintStream err) {
    this.out = out;
    this.err = err;
  }

  /**
   * Runs QCaret to completion.
   *
   * @param args the command line
   * @return the exit status
   */
  public int run(String[] args) {
    return run(args, List.of());
  }

  /**
   * Runs QCaret to completion. After a wildcard expansion the launch opens no command-line file
   * ({@link UnopenedNames}). Names it does not open are logged at INFO and shown in a message in
   * this launch's window, beside a running instance rather than handed to it.
   *
   * @param args the command line
   * @param expanded the patterns the Java launcher expanded in {@code args}
   * @return the exit status
   */
  public int run(String[] args, List<String> expanded) {
    CommandLine line;
    try {
      line = new CommandLineParser(Path.of("").toAbsolutePath()).parse(args);
    } catch (CommandLineException e) {
      err.println("qcaret: " + e.getMessage());
      err.println("Try 'qcaret --help'.");
      return EXIT_USAGE;
    }
    if (line.action() == CommandLine.Action.HELP) {
      out.print(CommandLineParser.usage());
      return 0;
    }
    if (line.action() == CommandLine.Action.VERSION) {
      out.println("qcaret " + Version.get());
      return 0;
    }
    LogConfigurator.setLevel(line.logLevel());
    LogConfigurator.holdForFile();
    try {
      return start(line, new UnopenedNames(expanded, line.unpassed()));
    } finally {
      LogConfigurator.endHold();
    }
  }

  /** Runs the launch after the command line parsed; ends the log hold before {@link Gui}. */
  private int start(CommandLine line, UnopenedNames unopened) {
    Thread.setDefaultUncaughtExceptionHandler(new FailureLogger());
    StartupRequest request = unopened.apply(line.request());
    String message = unopened.message();
    if (message != null && LOG.isInfoEnabled()) {
      LOG.info("{}", LogText.oneLine(message));
    }
    if (LOG.isDebugEnabled()) {
      for (FileRequest file : request.files()) {
        LOG.debug("Command-line file: {}", LogText.oneLine(file.path()));
      }
    }
    SettingsFolderCheck.warnOnLookupFailure(OsTraits.current().folderTrust());
    Path settings = null;
    if (request.settingsDirectory() != null) {
      settings = SettingsFolderCheck.explicit(request.settingsDirectory(), err);
      if (settings == null) {
        return EXIT_USAGE;
      }
    }
    SettingsLocation location = SettingsLocation.fromSystem(settings);
    StartNotice notice = refusalNotice != null ? refusalNotice : new DesktopStartNotice();
    if (!SettingsFolderCheck.check(location, err, notice)) {
      return EXIT_USAGE;
    }
    boolean browserData = PlatformSetup.apply(OsTraits.current(), location);
    if (LOG.isInfoEnabled()) {
      LOG.info(
          "QCaret {} on Java {} from {}",
          LogText.oneLine(Version.get()),
          LogText.oneLine(Runtime.version()),
          LogText.oneLine(System.getProperty("java.home")));
    }
    ConfigStore config = new ConfigStore(location);
    Preferences preferences = config.load();
    InstanceServer server = null;
    boolean beside = false;
    if (!request.multi()) {
      showsMessage = message != null;
      Handoff handoff = handOff(location.directory(), request);
      request = sent;
      if (handoff == Handoff.HANDED) {
        return 0;
      }
      server = handoff == Handoff.PRIMARY ? primary : null;
      beside = handoff == Handoff.BESIDE;
    }
    try {
      FileLog logFile =
          new FileLog(
              location.directory(),
              FileLog.fileName(server != null, ProcessHandle.current().pid()));
      if (line.logToFile() || preferences.debugLogFile()) {
        try {
          logFile.attach();
        } catch (IOException e) {
          LOG.warn("Cannot open the debug log file: {}", LogText.oneLine(e.getMessage()));
        }
      }
      LogConfigurator.endHold();
      return new Gui(
              request,
              config,
              preferences,
              err,
              null,
              server,
              logFile,
              beside,
              SystemPrograms.DESKTOP)
          .withMessage(message)
          .withScriptNotice(System.getProperty(NOTICE_PROPERTY))
          .withBrowserData(browserData)
          .run();
    } catch (IOException e) {
      err.println("qcaret: " + LogText.oneLine(e.getMessage()));
      return EXIT_USAGE;
    } finally {
      if (server != null) {
        server.close();
      }
    }
  }

  /** What the single-instance step decided. */
  enum Handoff {
    /** The files went to the running instance. */
    HANDED,
    /** This launch is the primary; {@link #primary} holds the listener. */
    PRIMARY,
    /** No handoff was possible; this launch runs on its own. */
    ALONE,
    /** A primary holds the lock and the handoff failed; this launch runs without the session. */
    BESIDE
  }

  private InstanceServer primary;

  /** True when this launch has a message about names it did not open; {@link #handOff} reads it. */
  private boolean showsMessage;

  /** The request {@link #handOff} sent or would send: the command line, with macOS's files. */
  private StartupRequest sent;

  private LaunchDocuments documentEvents = HandoffDocuments.PLATFORM;

  /** Null for a {@link DesktopStartNotice}, created only past the command line. */
  private StartNotice refusalNotice;

  private Duration publishedWait = InstanceClient.ENDPOINT_WAIT;

  private Duration successorWait = InstanceClient.SUCCESSOR_WAIT;

  private Runnable betweenEndpointReads = NOTHING;

  /** Returns the listener after {@link #handOff} answered {@link Handoff#PRIMARY}. */
  InstanceServer primary() {
    return primary;
  }

  /**
   * Sets where a handing launch that names nothing takes the platform's open-document events from.
   *
   * @param events the events; {@link HandoffDocuments#PLATFORM} by default
   * @return this launcher
   */
  Launcher withDocumentEvents(LaunchDocuments events) {
    documentEvents = events;
    return this;
  }

  /**
   * Sets where a refused per-user settings folder is shown besides standard error.
   *
   * @param notice the notice; a {@link DesktopStartNotice} by default
   * @return this launcher
   */
  Launcher withRefusalNotice(StartNotice notice) {
    refusalNotice = notice;
    return this;
  }

  /**
   * Sets the bounds of {@link #awaitSuccessor}.
   *
   * @param published how long the failed primary's endpoint may stay published; {@link
   *     InstanceClient#ENDPOINT_WAIT} by default
   * @param successor the longest wait; {@link InstanceClient#SUCCESSOR_WAIT} by default
   * @return this launcher
   */
  Launcher withSuccessorWait(Duration published, Duration successor) {
    publishedWait = published;
    successorWait = successor;
    return this;
  }

  /**
   * Sets a step {@link #awaitSuccessor} runs in each poll between reading the endpoint and checking
   * whether an endpoint file is present.
   *
   * @param step the step; does nothing by default
   * @return this launcher
   */
  Launcher withBetweenEndpointReads(Runnable step) {
    betweenEndpointReads = step;
    return this;
  }

  /**
   * Becomes the primary instance, or hands the launch to it. A launch with a message about names it
   * did not open runs beside a running primary instead, so the message shows in its own window.
   */
  Handoff handOff(Path directory, StartupRequest request) {
    sent = request;
    try {
      SafePaths.settingsDirectory(directory);
    } catch (IOException e) {
      LOG.warn("Single-instance handoff off: {}", LogText.oneLine(e.getMessage()));
      return Handoff.ALONE;
    }
    try {
      primary = InstanceServer.claim(directory);
    } catch (IOException e) {
      LOG.warn("Single-instance handoff off: {}", LogText.oneLine(e.getMessage()));
      return Handoff.ALONE;
    }
    if (primary != null) {
      return Handoff.PRIMARY;
    }
    if (showsMessage) {
      LOG.info("An instance is running; this launch opens its own window for its message");
      return Handoff.BESIDE;
    }
    sent = HandoffDocuments.beforeHandoff(request, documentEvents);
    try {
      OsTraits.current().foregroundRights().grantAny();
    } catch (IOException e) {
      LOG.debug(
          "The running instance may not come to the front: {}", LogText.oneLine(e.getMessage()));
    }
    for (int attempt = 1; ; attempt++) {
      try {
        InstanceClient.handOff(directory, sent);
        if (LOG.isInfoEnabled()) {
          LOG.info("Handed {} files to the running instance", sent.files().size());
        }
        return Handoff.HANDED;
      } catch (IOException e) {
        boolean next =
            e instanceof HandoffFailedException failed
                && attempt < HANDOFF_ATTEMPTS
                && awaitSuccessor(directory, failed.endpointId());
        if (primary != null) {
          return Handoff.PRIMARY;
        }
        if (!next) {
          LOG.warn(
              "Handoff to the running instance failed; opening a window: {}",
              LogText.oneLine(e.getMessage()));
          return Handoff.BESIDE;
        }
      }
    }
  }

  /**
   * Polls for what follows a failed handoff: this launch claims the lock, leaving {@link #primary}
   * set, or another launch claims it and writes a new endpoint. Launches fail together when a
   * primary ends, some before it releases the lock, so one claim attempt is not enough. A claim
   * that throws is logged at debug and tried again at the next poll: on Windows another launch's
   * read can hold the endpoint file the claim deletes.
   *
   * <p>The wait ends after {@code publishedWait} while an endpoint file is present, the failed one
   * or one {@code EndpointCheck} refuses, and after {@code successorWait} while none is: a
   * successor that has taken the lock but not yet written its endpoint gets the longer bound. A
   * primary that dies releases the lock to the next poll's claim, so neither bound delays that
   * takeover. A poll ends the wait only when its reading, the endpoint and whether a file is
   * present, matches the previous poll's: a successor can delete the failed endpoint and write its
   * own between the two reads of one poll, which reads as no endpoint with a file present.
   *
   * @param tried the endpoint the failed handoff read, or null
   * @return false when neither happened within the bounds
   */
  private boolean awaitSuccessor(Path directory, String tried) {
    long start = System.nanoTime();
    String previous = null;
    try {
      while (true) {
        try {
          primary = InstanceServer.claim(directory);
          if (primary != null) {
            return true;
          }
        } catch (IOException e) {
          if (LOG.isDebugEnabled()) {
            LOG.debug("No claim after the failed handoff: {}", LogText.oneLine(e.getMessage()));
          }
        }
        String now = InstanceClient.endpointId(directory);
        if (now != null && !now.equals(tried)) {
          return true;
        }
        betweenEndpointReads.run();
        long waited = System.nanoTime() - start;
        boolean missing = InstanceClient.endpointMissing(directory);
        String reading = missing + " " + now;
        boolean steady = reading.equals(previous);
        previous = reading;
        Duration bound = missing ? successorWait : publishedWait;
        if (steady && waited >= bound.toNanos()) {
          return false;
        }
        Thread.sleep(SUCCESSOR_POLL_MILLIS);
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return false;
    }
  }

  /** Logs a failure that escaped a task or a thread. */
  static final class FailureLogger implements Thread.UncaughtExceptionHandler {
    @Override
    public void uncaughtException(Thread thread, Throwable error) {
      LOG.error("Unhandled failure on thread {}", LogText.oneLine(thread.getName()), error);
    }
  }
}
