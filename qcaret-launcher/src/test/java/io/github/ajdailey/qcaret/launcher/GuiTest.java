package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.config.Appearance;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.config.WindowState;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.log.LogFiles;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionLock;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.app.theme.EditorSchemes;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.Rgb;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.testkit.Poll;
import io.github.ajdailey.qcaret.core.util.os.FileConfinement;
import io.github.ajdailey.qcaret.ui.swt.MainWindow;
import io.github.ajdailey.qcaret.ui.swt.platform.BrowserBehavior;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.Charset;
import java.nio.charset.CharsetDecoder;
import java.nio.charset.CharsetEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Startup to shutdown through the composed application, on the test thread as UI thread. The
 * position assertions need X11 (Xvfb), not Wayland, and are skipped on SWT GTK 4, which cannot move
 * a window.
 */
@Tag("swt")
class GuiTest {
  private static final long BOUND_NANOS = TimeUnit.SECONDS.toNanos(10);
  private static final boolean POSITIONED = !"1".equals(System.getenv("SWT_GTK4"));
  private static final String UNTITLED = "Untitled 1 - QCaret";

  @TempDir Path temp;

  @BeforeEach
  void createSettings() throws Exception {
    Files.createDirectory(temp.resolve("settings"));
  }

  /**
   * Waits for the client area and the title, records them and the location, then quits. The title
   * follows a document on a later UI turn, which SWT runs only once the startup events drain. At a
   * fractional monitor zoom a length reads back up to one point off ({@code ScaleSlack} in ui-swt),
   * so a size or location within that of the expected one is recorded as expected. A screen too
   * short for the window moves it up into the work area (150 % on 1080 px), as {@code
   * WindowGeometry.place} does, so the expected location is the requested one clamped there.
   */
  private static final class Recorder implements Gui.Observer {
    final int width;
    final int height;
    final Point requested;
    final String title;
    final List<String> observed = new ArrayList<String>();
    Workers workers;

    /** One point at a fractional monitor zoom, else 0; set when the window is recorded. */
    int slack;

    Recorder(int width, int height, String title) {
      this(width, height, null, title);
    }

    Recorder(int width, int height, Point requested, String title) {
      this.width = width;
      this.height = height;
      this.requested = requested;
      this.title = title;
    }

    @Override
    public void opened(
        final MainWindow window, final ApplicationController controller, Workers owned) {
      workers = owned;
      final Display display = window.shell().getDisplay();
      final long deadline = System.nanoTime() + BOUND_NANOS;
      display.timerExec(
          20,
          new Runnable() {
            @Override
            public void run() {
              Shell shell = window.shell();
              slack = shell.getMonitor().getZoom() % 100 == 0 ? 0 : 1;
              Rectangle area = shell.getClientArea();
              String shown = shell.getText();
              int shownWidth = near(area.width, width, slack);
              int shownHeight = near(area.height, height, slack);
              boolean ready = shownWidth == width && shownHeight == height && title.equals(shown);
              if (ready || System.nanoTime() > deadline) {
                observed.add(shown);
                observed.add(shownWidth + "x" + shownHeight);
                if (POSITIONED) {
                  observed.add(location(shell, slack).toString());
                }
                controller.quit();
              } else {
                display.timerExec(20, this);
              }
            }
          });
    }

    /** Returns the location, recorded as the requested one when it is where placement puts it. */
    private Point location(Shell shell, int slack) {
      Point at = shell.getLocation();
      if (requested == null) {
        return at;
      }
      Rectangle work = shell.getMonitor().getClientArea();
      Point size = shell.getSize();
      int x = Math.max(work.x, Math.min(requested.x, work.x + work.width - size.x));
      int y = Math.max(work.y, Math.min(requested.y, work.y + work.height - size.y));
      return Math.abs(at.x - x) <= slack && Math.abs(at.y - y) <= slack ? requested : at;
    }

    private static int near(int actual, int expected, int slack) {
      return Math.abs(actual - expected) <= slack ? expected : actual;
    }
  }

  private ConfigStore config() {
    return new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("settings")));
  }

  private static StartupRequest request(
      List<FileRequest> files, Integer width, Integer height, Integer x, Integer y, boolean multi) {
    return new StartupRequest(files, width, height, x, y, null, multi);
  }

  private int run(StartupRequest request, Preferences preferences, Gui.Observer recorder) {
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    return new Gui(
            request, config(), preferences, err, recorder, LogFiles.NONE, new RecordingPrograms())
        .run();
  }

  @Test
  void theTitleIsSetBeforeTheEventLoopStarts() {
    final String[] title = new String[1];
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(MainWindow window, ApplicationController controller, Workers owned) {
            title[0] = window.shell().getText();
            controller.quit();
          }
        };
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    StartupRequest request = request(List.of(), 600, 400, 0, 0, true);
    assertEquals(
        0,
        new Gui(
                request,
                config(),
                Preferences.DEFAULTS,
                err,
                observer,
                LogFiles.NONE,
                new RecordingPrograms())
            .run());
    assertEquals(UNTITLED, title[0]);
  }

  /**
   * A confinement that cannot prepare the browser data folder makes the Browser preview renderer
   * unavailable in every window; a platform without the browser reports its own reason first.
   */
  @Test
  void anUnpreparedBrowserDataFolderMakesTheBrowserPreviewUnavailable() {
    FileConfinement refused =
        new FileConfinement() {
          @Override
          public void confineHome(boolean perUser, Path settings) {}

          @Override
          public boolean placeBrowserData(BrowserData data) {
            return false;
          }
        };
    boolean placed =
        PlatformSetup.apply(
            refused, new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("settings")));
    final String[] reason = new String[1];
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(MainWindow window, ApplicationController controller, Workers owned) {
            reason[0] = window.previewBrowserUnavailable();
            controller.quit();
          }
        };
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    StartupRequest request = request(List.of(), 600, 400, 0, 0, true);
    assertEquals(
        0,
        new Gui(
                request,
                config(),
                Preferences.DEFAULTS,
                err,
                observer,
                LogFiles.NONE,
                new RecordingPrograms())
            .withBrowserData(placed)
            .run());
    String platform = BrowserBehavior.PLATFORM.unavailable();
    assertEquals(platform != null ? platform : UiText.MARKDOWN_BROWSER_DATA.text(), reason[0]);
  }

  @Test
  void aListenerThatThrowsCostsOneEventAndTheLoopContinues() {
    final List<String> ran = new ArrayList<String>();
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(
              final MainWindow window, final ApplicationController controller, Workers owned) {
            window
                .shell()
                .addListener(
                    SWT.Help,
                    new Listener() {
                      @Override
                      public void handleEvent(Event event) {
                        ran.add("listener");
                        throw new IllegalStateException("mock listener failure");
                      }
                    });
            Display display = window.shell().getDisplay();
            display.asyncExec(
                new Runnable() {
                  @Override
                  public void run() {
                    window.shell().notifyListeners(SWT.Help, new Event());
                  }
                });
            display.asyncExec(
                new Runnable() {
                  @Override
                  public void run() {
                    ran.add("next");
                    controller.quit();
                  }
                });
          }
        };
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    StartupRequest request = request(List.of(), 600, 400, 0, 0, true);
    assertEquals(
        0,
        new Gui(
                request,
                config(),
                Preferences.DEFAULTS,
                err,
                observer,
                LogFiles.NONE,
                new RecordingPrograms())
            .run());
    assertEquals(List.of("listener", "next"), ran);
  }

  /** ISO-8859-1 whose first decoder request after {@link #arm} blocks until {@link #release}. */
  private static final class GatedCharset extends Charset {
    private final AtomicBoolean armed = new AtomicBoolean();
    private final CountDownLatch released = new CountDownLatch(1);
    private volatile boolean held;

    GatedCharset() {
      super("X-QCARET-TEST-GATE", null);
    }

    void arm() {
      armed.set(true);
    }

    boolean held() {
      return held;
    }

    void release() {
      released.countDown();
    }

    @Override
    public boolean contains(Charset other) {
      return StandardCharsets.ISO_8859_1.contains(other);
    }

    @Override
    public CharsetDecoder newDecoder() {
      if (armed.compareAndSet(true, false)) {
        held = true;
        try {
          released.await(BOUND_NANOS, TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
          Thread.currentThread().interrupt();
        }
      }
      return StandardCharsets.ISO_8859_1.newDecoder();
    }

    @Override
    public CharsetEncoder newEncoder() {
      return StandardCharsets.ISO_8859_1.newEncoder();
    }
  }

  /** Reopens the file once its tab shows, quits with the reopen's read held, then lets it go. */
  private static final class QuitDuringALoad implements Gui.Observer {
    final GatedCharset gate = new GatedCharset();
    boolean quitHeldALoad;
    Workers workers;

    @Override
    public void opened(MainWindow window, final ApplicationController controller, Workers owned) {
      workers = owned;
      final Display display = window.shell().getDisplay();
      final long deadline = System.nanoTime() + BOUND_NANOS;
      display.timerExec(
          20,
          new Runnable() {
            private boolean reopened;

            @Override
            public void run() {
              if (!reopened && controller.documents().activePath() != null) {
                reopened = true;
                gate.arm();
                controller.documents().reopenWithEncoding(gate);
              }
              if (gate.held() || System.nanoTime() > deadline) {
                quitHeldALoad = gate.held() && controller.documents().loading() == 1;
                controller.quit();
                gate.release();
              } else {
                display.timerExec(20, this);
              }
            }
          });
    }
  }

  @Test
  void aQuitDuringALoadEndsCleanly() throws Exception {
    Path file = Files.writeString(temp.resolve("notes.txt"), "mock\n");
    final QuitDuringALoad observer = new QuitDuringALoad();
    StartupRequest request = request(List.of(new FileRequest(file)), 600, 400, 0, 0, true);
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    assertEquals(
        0,
        new Gui(
                request,
                config(),
                Preferences.DEFAULTS,
                err,
                observer,
                LogFiles.NONE,
                new RecordingPrograms())
            .run());
    assertTrue(observer.quitHeldALoad, "the quit ran with no load held");
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return observer.workers.liveThreads() == 0;
              }
            },
            Duration.ofNanos(BOUND_NANOS)),
        observer.workers.liveThreadNames());
  }

  @Test
  void opensAtTheRequestedSizeThenShutsDownWithoutLeakingThreads() throws Exception {
    Path file = Files.createFile(temp.resolve("notes.txt"));
    String title = "notes.txt - " + file.toRealPath() + " - QCaret";
    final Recorder recorder = new Recorder(900, 600, new Point(50, 40), title);
    StartupRequest request = request(List.of(new FileRequest(file)), 900, 600, 50, 40, true);
    assertEquals(0, run(request, Preferences.DEFAULTS, recorder));
    assertEquals(placed(title, "900x600", "Point {50, 40}"), recorder.observed);
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return recorder.workers.liveThreads() == 0;
              }
            },
            Duration.ofSeconds(10)));
    for (Thread thread : Thread.getAllStackTraces().keySet()) {
      assertTrue(!thread.getName().startsWith("qcaret-") || !thread.isAlive(), thread.getName());
    }
  }

  @Test
  void aSavedThemeFileColorsTheWindowBeforeItOpensOnTheThemeSide() throws Exception {
    Path themes = Files.createDirectory(temp.resolve("settings").resolve("themes"));
    Files.writeString(
        themes.resolve("mock.theme"), "light.background = #123456\ndark.background = #654321\n");
    final List<Palette> palettes = new ArrayList<Palette>();
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(
              MainWindow window, final ApplicationController controller, Workers workers) {
            palettes.add(window.palette());
            window
                .shell()
                .getDisplay()
                .timerExec(
                    20,
                    new Runnable() {
                      @Override
                      public void run() {
                        controller.quit();
                      }
                    });
          }
        };
    Preferences preferences =
        Preferences.DEFAULTS
            .withTheme(ThemeMode.DARK)
            .withAppearance(new Appearance("mock", "", EditorSchemes.FOLLOW));
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    StartupRequest request = request(List.of(), null, null, null, null, true);
    assertEquals(
        0,
        new Gui(
                request,
                config(),
                preferences,
                err,
                observer,
                LogFiles.NONE,
                new RecordingPrograms())
            .run());
    assertEquals(new Rgb(0x65, 0x43, 0x21), palettes.get(0).background());
  }

  @Test
  void theRememberedPlacementOpensAndIsSavedAgain() {
    Preferences remembered =
        Preferences.DEFAULTS.withWindow(new WindowState(60, 50, 700, 500, false));
    assertTrue(config().save(Preferences.DEFAULTS, remembered));
    Recorder recorder = new Recorder(700, 500, new Point(60, 50), UNTITLED);
    assertEquals(0, run(request(List.of(), null, null, null, null, false), remembered, recorder));
    assertEquals(placed(UNTITLED, "700x500", "Point {60, 50}"), recorder.observed);
    WindowState saved = config().load().window();
    WindowState expected = remembered.window();
    assertNear(expected.width(), saved.width(), recorder.slack);
    assertNear(expected.height(), saved.height(), recorder.slack);
    assertEquals(expected.maximized(), saved.maximized());
    if (POSITIONED) {
      assertNear(expected.x(), saved.x(), recorder.slack);
      assertNear(expected.y(), saved.y(), recorder.slack);
    }
  }

  private static void assertNear(int expected, Integer actual, int slack) {
    assertTrue(
        actual != null && Math.abs(expected - actual) <= slack,
        expected + " +-" + slack + ": " + actual);
  }

  @Test
  void aCommandLinePlacementIsNotSavedBack() {
    Preferences remembered =
        Preferences.DEFAULTS.withWindow(new WindowState(60, 50, 700, 500, false));
    assertTrue(config().save(Preferences.DEFAULTS, remembered));
    Recorder recorder = new Recorder(900, 500, UNTITLED);
    assertEquals(0, run(request(List.of(), 900, null, null, null, false), remembered, recorder));
    assertEquals("900x500", recorder.observed.get(1));
    assertEquals(remembered.window(), config().load().window());
  }

  @Test
  void aMultiInstanceDoesNotSaveThePlacement() {
    // A size smaller than the CI runners' 1024 x 768 screens, so the window is not clamped.
    Preferences remembered =
        Preferences.DEFAULTS.withWindow(new WindowState(60, 50, 700, 500, false));
    Recorder recorder = new Recorder(700, 500, UNTITLED);
    assertEquals(0, run(request(List.of(), null, null, null, null, true), remembered, recorder));
    assertEquals("700x500", recorder.observed.get(1));
    assertEquals(WindowState.UNKNOWN, config().load().window());
  }

  @Test
  void aLaunchBesideAPrimaryRestoresNoSessionAndSavesNoSessionOrPlacement() throws Exception {
    Path file = Files.writeString(temp.resolve("saved.txt"), "saved\n");
    Session saved =
        new Session(
            List.of(
                new Session.Window(
                    WindowState.UNKNOWN,
                    List.of(
                        new Session.Tab(
                            file.toString(),
                            "",
                            "",
                            "",
                            "",
                            false,
                            4,
                            false,
                            List.of(new Session.View("0,0", 0, "")),
                            0,
                            false,
                            "",
                            "",
                            List.of(),
                            false)),
                    0,
                    "",
                    false,
                    "",
                    List.of(),
                    false,
                    "",
                    List.of(),
                    List.of(),
                    Session.Display.DEFAULTS,
                    "")),
            List.of(file.toString()),
            List.of());
    SessionStore sessions = new SessionStore(config().location());
    assertTrue(sessions.save(saved));
    Path session = config().location().directory().resolve(SessionStore.FILE);
    byte[] before = Files.readAllBytes(session);
    final List<Integer> tabs = new ArrayList<Integer>();
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(
              MainWindow window, final ApplicationController controller, Workers workers) {
            tabs.add(controller.documents().count());
            tabs.add(controller.windowSet().windows().size());
            window
                .shell()
                .getDisplay()
                .asyncExec(
                    new Runnable() {
                      @Override
                      public void run() {
                        controller.quit();
                      }
                    });
          }
        };
    StartupRequest request = request(List.of(), null, null, null, null, false);
    PrintStream err = new PrintStream(System.err, true, StandardCharsets.UTF_8);
    new Gui(
            request,
            config(),
            Preferences.DEFAULTS,
            err,
            observer,
            null,
            LogFiles.NONE,
            true,
            new RecordingPrograms())
        .run();
    assertEquals(List.of(1, 1), tabs);
    assertArrayEquals(before, Files.readAllBytes(session));
    assertEquals(WindowState.UNKNOWN, config().load().window());
  }

  /** Waits until the window shows one loaded document. */
  private static void awaitLoaded(Display display, final ApplicationController controller) {
    assertTrue(
        UiLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return controller.documents().count() == 1 && controller.documents().loading() == 0;
              }
            },
            Duration.ofSeconds(30)),
        "loaded");
  }

  /** A quit listener added after {@code Gui}'s; runs on the lifecycle worker before it closes. */
  private final class Successor implements Runnable {
    boolean took;
    int tabs = -1;

    @Override
    public void run() {
      tabs = 0;
      for (Session.Window window : new SessionStore(config().location()).load().windows()) {
        tabs += window.tabs().size();
      }
      try (SessionLock lock = SessionLock.acquire(config().location())) {
        took = lock != null;
      } catch (IOException e) {
        throw new IllegalStateException(e);
      }
    }
  }

  @Test
  void theQuitReleasesTheSessionLockAfterTheSave() throws Exception {
    Path file = Files.writeString(temp.resolve("a.txt"), "a\n");
    final Successor successor = new Successor();
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(MainWindow window, ApplicationController controller, Workers w) {
            awaitLoaded(window.shell().getDisplay(), controller);
            controller.windowSet().addQuitListener(successor);
            controller.quit();
          }
        };
    StartupRequest request = request(List.of(new FileRequest(file)), 800, 500, null, null, false);
    assertEquals(0, run(request, config().load(), observer));
    assertEquals(1, successor.tabs, "tabs in the session file at the release");
    assertTrue(successor.took, "the lock was still held during the quit");
  }

  @Test
  void aQuitCanceledAtThePromptKeepsTheSessionLock() throws Exception {
    Path file = Files.writeString(temp.resolve("a.txt"), "a\n");
    final List<SessionLock> afterCancel = new ArrayList<SessionLock>();
    Gui.Observer observer =
        new Gui.Observer() {
          @Override
          public void opened(MainWindow window, ApplicationController controller, Workers w) {
            final Display display = window.shell().getDisplay();
            awaitLoaded(display, controller);
            controller.documents().activeEditor().type("x");
            controller.requestQuit();
            final String title = UiText.UNSAVED_TITLE.text();
            assertTrue(
                UiLoop.runUntil(
                    display,
                    new BooleanSupplier() {
                      @Override
                      public boolean getAsBoolean() {
                        return !UiLoop.shells(display, title).isEmpty();
                      }
                    },
                    Duration.ofSeconds(30)),
                "no prompt");
            Shell prompt = UiLoop.shells(display, title).get(0);
            assertTrue(UiLoop.press(prompt, UiText.BUTTON_CANCEL.text()));
            assertFalse(controller.windowSet().isQuitting());
            try {
              afterCancel.add(SessionLock.acquire(config().location()));
            } catch (IOException e) {
              throw new IllegalStateException(e);
            }
            controller.quit();
          }
        };
    StartupRequest request = request(List.of(new FileRequest(file)), 800, 500, null, null, false);
    assertEquals(0, run(request, config().load(), observer));
    assertEquals(1, afterCancel.size());
    assertNull(afterCancel.get(0), "a canceled quit released the lock");
    try (SessionLock lock = SessionLock.acquire(config().location())) {
      assertNotNull(lock);
    }
  }

  /** The title, client size and, where positions apply, the location the recorder observes. */
  private static List<String> placed(String title, String size, String location) {
    return POSITIONED ? List.of(title, size, location) : List.of(title, size);
  }
}
