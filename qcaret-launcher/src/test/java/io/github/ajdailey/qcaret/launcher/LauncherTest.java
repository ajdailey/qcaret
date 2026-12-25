package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.ipc.InstanceClient;
import io.github.ajdailey.qcaret.app.ipc.InstanceServer;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.util.os.FileConfinement;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import io.github.ajdailey.qcaret.core.workspace.HomeFolder;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LauncherTest {
  private final ByteArrayOutputStream out = new ByteArrayOutputStream();
  private final ByteArrayOutputStream err = new ByteArrayOutputStream();

  @TempDir Path temp;

  private int run(String... args) {
    return new Launcher(
            new PrintStream(out, true, StandardCharsets.UTF_8),
            new PrintStream(err, true, StandardCharsets.UTF_8))
        .run(args);
  }

  @Test
  void aRefusedHandoffToALivePrimaryRunsBesideIt() throws Exception {
    List<FileRequest> files = new ArrayList<FileRequest>();
    for (int i = 0; i < 300; i++) {
      files.add(new FileRequest(temp.resolve("mock" + i + ".txt")));
    }
    StartupRequest request = new StartupRequest(files, null, null, null, null, null, false);
    Launcher launcher =
        new Launcher(
            new PrintStream(out, true, StandardCharsets.UTF_8),
            new PrintStream(err, true, StandardCharsets.UTF_8));
    try (InstanceServer live = InstanceServer.claim(temp)) {
      assertNotNull(live);
      assertEquals(Launcher.Handoff.BESIDE, launcher.handOff(temp, request));
    }
  }

  /**
   * A user name that does not resolve fails the endpoint check on every attempt, so the launch runs
   * beside the primary without waiting for the endpoint or a successor.
   */
  @Test
  void aConfigurationFailureRunsBesideWithoutWaiting() throws Exception {
    String user = System.getProperty("user.name");
    try (InstanceServer live = InstanceServer.claim(temp)) {
      assertNotNull(live);
      System.setProperty("user.name", "qcaret-mock-nobody");
      long start = System.nanoTime();
      assertEquals(
          Launcher.Handoff.BESIDE, launcher().handOff(temp, handoff(temp.resolve("a.txt"))));
      long millis = (System.nanoTime() - start) / 1_000_000;
      assertTrue(millis < InstanceClient.ENDPOINT_WAIT.toMillis(), millis + " ms");
    } finally {
      System.setProperty("user.name", user);
    }
  }

  static StartupRequest handoff(Path file) {
    return StartupRequest.handoff(
        List.of(new FileRequest(file)), false, null, null, null, null, null, null);
  }

  private Launcher launcher() {
    return new Launcher(
        new PrintStream(out, true, StandardCharsets.UTF_8),
        new PrintStream(err, true, StandardCharsets.UTF_8));
  }

  /**
   * The primary closes while it delivers the launch's request, so the launch has failed its claim
   * and gets {@code ERR} after the lock is free.
   */
  @Test
  void aLaunchClaimsTheLockAPrimaryReleasedDuringItsHandoff() throws Exception {
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      final InstanceServer ending = InstanceServer.claim(temp);
      assertNotNull(ending);
      assertTrue(ending.start(workers));
      ending.deliverTo(
          new InstanceServer.Receiver() {
            @Override
            public boolean deliver(StartupRequest request) {
              ending.close();
              return false;
            }
          });
      Launcher launcher = launcher();
      assertEquals(
          Launcher.Handoff.PRIMARY, launcher.handOff(temp, handoff(temp.resolve("a.txt"))));
      assertNotNull(launcher.primary());
      launcher.primary().close();
    }
  }

  @Test
  void helpPrintsUsage() {
    assertEquals(0, run("-h"));
    assertTrue(out.toString(StandardCharsets.UTF_8).startsWith("Usage: qcaret"));
  }

  @Test
  void versionPrintsVersion() {
    assertEquals(0, run("--version"));
    assertTrue(out.toString(StandardCharsets.UTF_8).startsWith("qcaret "));
  }

  @Test
  void unknownOptionExits1() {
    assertEquals(1, run("--bogus"));
    assertTrue(err.toString(StandardCharsets.UTF_8).contains("Unknown option --bogus"));
  }

  @Test
  void settingsThatIsAFileExits1() throws Exception {
    Path file = Files.createFile(temp.resolve("file"));
    assertEquals(1, run("--settings", file.toString()));
  }

  /** A settings folder other accounts can write ends the launch as a folder that is a file does. */
  @Test
  void settingsOthersCanWriteExits1() throws Exception {
    Path settings = Files.createDirectory(temp.resolve("settings"));
    assumeTrue(settings.getFileSystem().supportedFileAttributeViews().contains("posix"));
    Files.setPosixFilePermissions(settings, PosixFilePermissions.fromString("rwxrwxrwx"));
    assertEquals(1, run("--settings", settings.toString()));
    assertTrue(
        err.toString(StandardCharsets.UTF_8)
            .contains("qcaret: --settings: every account can write " + settings.toRealPath()),
        err.toString(StandardCharsets.UTF_8));
  }

  /**
   * An existing per-user folder other accounts can write ends the launch; a portable one stays in
   * use with one WARN, and the later checks of that folder accept it.
   */
  @Test
  void anUntrustedPerUserFolderExits1AndAPortableOneWarns() throws Exception {
    final Path folder = Files.createDirectory(temp.resolve("settings"));
    assumeTrue(folder.getFileSystem().supportedFileAttributeViews().contains("posix"));
    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwxrwxr-x"));
    String reason = "other accounts in its group can write " + folder.toRealPath();
    assertFalse(launcher().checkSettings(new SettingsLocation(SettingsMode.PER_USER, folder)));
    assertTrue(err.toString(StandardCharsets.UTF_8).contains("qcaret: " + reason));
    final List<String> warnings = new ArrayList<String>();
    Handler capture =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            warnings.add(record.getMessage());
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    Logger logger = Logger.getLogger(Launcher.class.getName());
    logger.addHandler(capture);
    try {
      assertTrue(launcher().checkSettings(new SettingsLocation(SettingsMode.PORTABLE, folder)));
    } finally {
      logger.removeHandler(capture);
    }
    assertEquals(1, warnings.size(), warnings.toString());
    assertTrue(warnings.get(0).contains(reason), warnings.toString());
    assertEquals(folder.toRealPath(), SafePaths.settingsDirectory(folder));
  }

  @Test
  void explicitAndPortableSettingsOnLinuxMoveUserHome() {
    String home = System.getProperty("user.home");
    String saved = System.clearProperty(HomeFolder.PROPERTY);
    try {
      PlatformSetup.apply(
          OsTraits.of("Windows 11"), new SettingsLocation(SettingsMode.EXPLICIT, temp));
      PlatformSetup.apply(OsTraits.of("Linux"), new SettingsLocation(SettingsMode.PER_USER, temp));
      assertEquals(home, System.getProperty("user.home"));
      assertNull(System.getProperty(HomeFolder.PROPERTY));
      PlatformSetup.apply(OsTraits.of("Linux"), new SettingsLocation(SettingsMode.EXPLICIT, temp));
      assertEquals(temp.toString(), System.getProperty("user.home"));
      Path portable = temp.resolve("portable");
      PlatformSetup.apply(
          OsTraits.of("Linux"), new SettingsLocation(SettingsMode.PORTABLE, portable));
      assertEquals(portable.toString(), System.getProperty("user.home"));
      assertEquals(home, System.getProperty(HomeFolder.PROPERTY));
    } finally {
      System.setProperty("user.home", home);
      System.clearProperty(HomeFolder.PROPERTY);
      if (saved != null) {
        System.setProperty(HomeFolder.PROPERTY, saved);
      }
    }
  }

  @Test
  void onWindowsTheWebView2DataFolderIsInTheSettingsCache() throws Exception {
    String before = System.getProperty(FileConfinement.EDGE_DATA_DIR);
    String home = System.getProperty("user.home");
    try {
      System.clearProperty(FileConfinement.EDGE_DATA_DIR);
      PlatformSetup.apply(OsTraits.of("Linux"), new SettingsLocation(SettingsMode.PER_USER, temp));
      assertNull(System.getProperty(FileConfinement.EDGE_DATA_DIR));

      Path roaming = temp.resolve("roaming");
      SettingsLocation perUser =
          SettingsLocation.resolve(
              null, null, OsTraits.of("Windows 11"), Map.of("APPDATA", roaming.toString()), home);
      assertEquals(SettingsMode.PER_USER, perUser.mode());
      assertWebView2(roaming.resolve("QCaret"), perUser);

      Path installed = Files.createDirectories(temp.resolve("installed"));
      Files.writeString(installed.resolve(SettingsLocation.SETTINGS_FILE), "");
      SettingsLocation portable =
          SettingsLocation.resolve(
              null,
              installed.toString(),
              OsTraits.of("Windows 11"),
              Map.of("APPDATA", roaming.toString()),
              home);
      assertEquals(SettingsMode.PORTABLE, portable.mode());
      assertWebView2(installed, portable);

      Path explicit = temp.resolve("explicit");
      assertWebView2(explicit, new SettingsLocation(SettingsMode.EXPLICIT, explicit));
      assertEquals(home, System.getProperty("user.home"));
    } finally {
      if (before == null) {
        System.clearProperty(FileConfinement.EDGE_DATA_DIR);
      } else {
        System.setProperty(FileConfinement.EDGE_DATA_DIR, before);
      }
    }
  }

  @Test
  void aBrowserDataFolderThatCannotBePreparedReturnsFalse() {
    FileConfinement refused =
        new FileConfinement() {
          @Override
          public void confineHome(boolean perUser, Path settings) {}

          @Override
          public boolean placeBrowserData(BrowserData data) {
            return false;
          }
        };
    assertFalse(PlatformSetup.apply(refused, new SettingsLocation(SettingsMode.PER_USER, temp)));
    assertTrue(
        PlatformSetup.apply(
            OsTraits.of("Linux"), new SettingsLocation(SettingsMode.PER_USER, temp)));
  }

  /** A cleared WebView2 data folder logs one INFO line naming it. */
  @Test
  void aClearedBrowserDataFolderLogsOneInfoLine() {
    final Path folder = temp.resolve("cache").resolve("webview2");
    FileConfinement clearing =
        new FileConfinement() {
          @Override
          public void confineHome(boolean perUser, Path settings) {}

          @Override
          public boolean placeBrowserData(BrowserData data) {
            data.cleared(folder);
            return true;
          }
        };
    final List<String> records = new ArrayList<String>();
    Handler capture =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            records.add(record.getLevel().getName() + " " + record.getMessage());
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    Logger logger = Logger.getLogger(PlatformSetup.class.getName());
    logger.addHandler(capture);
    try {
      assertTrue(PlatformSetup.apply(clearing, new SettingsLocation(SettingsMode.PER_USER, temp)));
    } finally {
      logger.removeHandler(capture);
    }
    assertEquals(
        List.of("INFO Cleared WebView2 data folder " + folder + " to give the user write access"),
        records);
  }

  private static void assertWebView2(Path settings, SettingsLocation location) {
    assertTrue(PlatformSetup.apply(OsTraits.of("Windows 11"), location));
    assertEquals(
        settings.resolve("cache").resolve("webview2").toString(),
        System.getProperty(FileConfinement.EDGE_DATA_DIR));
  }
}
