package io.github.ajdailey.qcaret.dist;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.testkit.TempTrees;
import io.github.ajdailey.qcaret.core.text.TextEncoding;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Runs the packaged artifacts as a user would. Needs a display; the window assertions need X11
 * (Xvfb). Each launch uses its own settings directory, so natives are cached inside it.
 */
@Tag("swt")
class SmokeTest {
  private static final long BOUND_SECONDS = 60;
  private static final boolean POSITIONED = !"1".equals(System.getenv("SWT_GTK4"));
  private static final Pattern OPENED =
      Pattern.compile(
          "Main window open: client area (\\d+)x(\\d+), location (-?\\d+),(-?\\d+),"
              + " size (\\d+)x(\\d+), work area (-?\\d+),(-?\\d+) (\\d+)x(\\d+), zoom (\\d+)");

  @TempDir Path temp;

  private static Path jar() {
    return Path.of(System.getProperty("qcaret.jar"));
  }

  private static String java() {
    return Path.of(System.getProperty("java.home"), "bin", "java").toString();
  }

  /** A started process whose merged output is read into a queue on a reader thread. */
  private static final class Run implements AutoCloseable {
    final Process process;
    final BlockingQueue<String> lines = new LinkedBlockingQueue<String>();
    final List<String> seen = new ArrayList<String>();

    Run(List<String> command, Map<String, String> env, boolean clearEnv) throws IOException {
      ProcessBuilder builder = new ProcessBuilder(command).redirectErrorStream(true);
      if (clearEnv) {
        builder.environment().clear();
      }
      builder.environment().putAll(env);
      process = builder.start();
      final InputStream in = process.getInputStream();
      Thread reader =
          new Thread(
              new Runnable() {
                @Override
                public void run() {
                  try (BufferedReader r =
                      new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                    String line = r.readLine();
                    while (line != null) {
                      lines.add(line);
                      line = r.readLine();
                    }
                  } catch (IOException e) {
                    lines.add("read failed: " + e);
                  }
                }
              },
              "smoke-reader");
      reader.setDaemon(true);
      reader.start();
    }

    /** Returns the first line matching the pattern, or null after the bound. */
    Matcher await(Pattern pattern) throws InterruptedException {
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(BOUND_SECONDS);
      while (System.nanoTime() < deadline) {
        String line = lines.poll(100, TimeUnit.MILLISECONDS);
        if (line != null) {
          seen.add(line);
          Matcher m = pattern.matcher(line);
          if (m.find()) {
            return m;
          }
        } else if (!process.isAlive() && lines.isEmpty()) {
          return null;
        }
      }
      return null;
    }

    /**
     * Destroys the process's descendants, then the process. On macOS the bootstrap relaunches a
     * child JVM, which outlives a parent destroyed alone.
     */
    @Override
    public void close() throws InterruptedException {
      List<ProcessHandle> descendants = new ArrayList<ProcessHandle>();
      Iterator<ProcessHandle> found = process.descendants().iterator();
      while (found.hasNext()) {
        descendants.add(found.next());
      }
      for (ProcessHandle descendant : descendants) {
        descendant.destroy();
      }
      process.destroy();
      if (!process.waitFor(BOUND_SECONDS, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        process.waitFor(BOUND_SECONDS, TimeUnit.SECONDS);
      }
      for (ProcessHandle descendant : descendants) {
        try {
          descendant.onExit().get(BOUND_SECONDS, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
          descendant.destroyForcibly();
        }
      }
    }
  }

  private static List<String> windowArgs(String level, Path settings, Path log) {
    List<String> args = new ArrayList<String>();
    args.add("-m");
    args.add("-d");
    args.add(level);
    args.add("--settings");
    args.add(settings.toString());
    args.add("--window-width");
    args.add("900");
    args.add("--window-height");
    args.add("600");
    args.add("--window-x");
    args.add("50");
    args.add("--window-y");
    args.add("40");
    args.add(log.toString());
    return args;
  }

  /**
   * Checks the logged window against the request: exact at a whole zoom, within one point at a
   * fractional one, where SWT rounds each value on its own; the location as the request clamped
   * into the work area, as placement moves a window the screen is too short for, except on SWT GTK
   * 4, which cannot move a window.
   */
  private static void assertOpened(Run run) throws InterruptedException {
    Matcher m = run.await(OPENED);
    assertNotNull(m, "no window line in " + run.seen);
    int slack = Integer.parseInt(m.group(11)) % 100 == 0 ? 0 : 1;
    int workX = Integer.parseInt(m.group(7));
    int workY = Integer.parseInt(m.group(8));
    int x = Math.max(workX, Math.min(50, workX + Integer.parseInt(m.group(9)) - number(m, 5)));
    int y = Math.max(workY, Math.min(40, workY + Integer.parseInt(m.group(10)) - number(m, 6)));
    assertNear(900, number(m, 1), slack, m.group());
    assertNear(600, number(m, 2), slack, m.group());
    if (POSITIONED) {
      assertNear(x, number(m, 3), slack, m.group());
      assertNear(y, number(m, 4), slack, m.group());
    }
  }

  private static int number(Matcher m, int group) {
    return Integer.parseInt(m.group(group));
  }

  private static void assertNear(int expected, int actual, int slack, String line) {
    assertTrue(Math.abs(expected - actual) <= slack, expected + " +-" + slack + ": " + line);
  }

  @Test
  void versionComesFromTheManifest() throws Exception {
    List<String> command = List.of(java(), "-jar", jar().toString(), "-v");
    try (Run run = new Run(command, Map.of(), false)) {
      assertNotNull(run.await(Pattern.compile("^qcaret ")), run.seen.toString());
      // First line: LogManager prints an error first when it cannot load RetainingLogManager.
      assertEquals("qcaret " + System.getProperty("qcaret.version"), run.seen.get(0));
      assertTrue(run.process.waitFor(BOUND_SECONDS, TimeUnit.SECONDS));
      assertEquals(0, run.process.exitValue());
    }
  }

  /** {@code qcaret.exe}'s start, over a copy of the jar in a folder with a CJK name. */
  @Test
  void urlClassLoaderStartRunsTheJar() throws Exception {
    Path folder;
    try {
      folder = temp.resolve("\u65e5\u672c");
    } catch (InvalidPathException e) {
      assumeTrue(false, "file names cannot hold CJK under sun.jnu.encoding here");
      return;
    }
    Path copy = Files.createDirectories(folder.resolve("lib")).resolve("qcaret.jar");
    Files.copy(jar(), copy);
    Path classes =
        Path.of(ExeLoaderProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI());
    List<String> command =
        List.of(java(), "-cp", classes.toString(), ExeLoaderProbe.class.getName(), "-v");
    try (Run run = new Run(command, Map.of("QCARET_PROBE_JAR", copy.toString()), false)) {
      assertNotNull(run.await(Pattern.compile("^qcaret ")), run.seen.toString());
      assertEquals("qcaret " + System.getProperty("qcaret.version"), run.seen.get(0));
      assertTrue(run.process.waitFor(BOUND_SECONDS, TimeUnit.SECONDS));
      assertEquals(0, run.process.exitValue());
    }
  }

  /** A Windows build wrote CRLF digests and listed natives in case-insensitive order. */
  @Test
  void jarContentDoesNotDependOnTheBuildHost() throws Exception {
    int digests = 0;
    int lists = 0;
    try (ZipFile zip = new ZipFile(jar().toFile())) {
      Enumeration<? extends ZipEntry> entries = zip.entries();
      while (entries.hasMoreElements()) {
        ZipEntry entry = entries.nextElement();
        if (entry.getName().endsWith(".sha256")) {
          digests++;
          try (InputStream in = zip.getInputStream(entry)) {
            String text = new String(in.readAllBytes(), StandardCharsets.US_ASCII);
            assertFalse(text.contains("\r"), entry.getName());
          }
        }
      }
      Properties index = new Properties();
      try (InputStream in = zip.getInputStream(zip.getEntry("META-INF/qcaret/index.properties"))) {
        index.load(in);
      }
      for (String key : index.stringPropertyNames()) {
        if (key.startsWith("natives.")) {
          lists++;
          List<String> names = List.of(index.getProperty(key).split(","));
          List<String> sorted = new ArrayList<String>(names);
          Collections.sort(sorted);
          assertEquals(sorted, names, key);
        }
      }
    }
    assertTrue(digests > 0);
    assertEquals(6, lists);
  }

  /** The jar copied alone carries QCaret's license and the third-party notices. */
  @Test
  void jarCarriesTheNotices() throws Exception {
    try (ZipFile zip = new ZipFile(jar().toFile())) {
      for (String name : List.of("LICENSE", "NOTICE", "THIRD-PARTY.txt")) {
        ZipEntry entry = zip.getEntry("META-INF/" + name);
        assertNotNull(entry, name);
        assertTrue(entry.getSize() > 0, name);
      }
      try (InputStream in = zip.getInputStream(zip.getEntry("META-INF/THIRD-PARTY.txt"))) {
        String text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        assertTrue(text.contains("Eclipse Temurin"), text);
      }
    }
  }

  @Test
  void universalJarOpensTheWindow() throws Exception {
    Path log = Files.writeString(temp.resolve("notes.txt"), "mock line\n");
    List<String> command = new ArrayList<String>();
    command.add(java());
    command.add("-jar");
    command.add(jar().toString());
    command.addAll(windowArgs("1", temp.resolve("settings"), log));
    try (Run run = new Run(command, Map.of(), false)) {
      assertOpened(run);
    }
    Path settings = temp.resolve("settings");
    assertTrue(Files.isDirectory(settings.resolve("cache").resolve("swt")));
    assertFalse(Files.exists(settings.resolve("logs")), "a run without -l wrote a logs folder");
    TempTrees.delete(settings, Duration.ofSeconds(BOUND_SECONDS));
  }

  /**
   * The Encoding menu's charsets. Windows and macOS keep the legacy ones in {@code jdk.charsets};
   * Linux's {@code java.base} carries most of them, so the module list is checked too.
   */
  static final List<String> ENCODINGS = TextEncoding.MENU;

  /**
   * With {@code -l} and {@code -m}, the logs folder holds one {@code qcaret-<pid>.log} and no lock
   * file, and the shutdown hook's line after SIGTERM reached it.
   */
  private static void assertOnlyTheLogFile(Path logs) throws IOException {
    List<Path> files = new ArrayList<Path>();
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(logs)) {
      for (Path entry : entries) {
        files.add(entry);
      }
    }
    assertEquals(1, files.size(), files.toString());
    Path file = files.get(0);
    assertTrue(file.getFileName().toString().matches("qcaret-[0-9]+\\.log"), file.toString());
    List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
    System.out.println("Log file " + file.getFileName() + ", first lines:");
    for (int i = 0; i < Math.min(5, lines.size()); i++) {
      System.out.println("  " + lines.get(i));
    }
    boolean hook = false;
    for (String line : lines) {
      hook |= line.contains("Exit requested by the system; quitting");
    }
    assertTrue(hook, "no shutdown hook line in " + file);
  }

  /** Unpacks the host's Linux bundle into the temp directory; skips on any other host. */
  private Path unpackLinuxBundle() throws Exception {
    String target = System.getProperty("qcaret.target.name");
    assumeTrue("linux-x86_64".equals(target), "the host bundle is " + target);
    assumeFalse(Boolean.getBoolean("qcaret.archives.skip"), "-Dqcaret.archives.skip=true");
    Path archive =
        Path.of(System.getProperty("qcaret.dist.dir"))
            .resolve(
                "qcaret-" + System.getProperty("qcaret.version") + "-linux-x86_64-portable.tar.gz");
    assertTrue(Files.isRegularFile(archive), archive.toString());
    Path unpacked = Files.createDirectory(temp.resolve("unpacked"));
    Process tar =
        new ProcessBuilder("tar", "-xzf", archive.toString(), "-C", unpacked.toString())
            .inheritIO()
            .start();
    assertTrue(tar.waitFor(BOUND_SECONDS, TimeUnit.SECONDS));
    assertEquals(0, tar.exitValue());
    return unpacked.resolve("qcaret");
  }

  @Test
  void linuxBundleCarriesThePortableMarker() throws Exception {
    Path home = unpackLinuxBundle();
    assertEquals(1, Files.readAllLines(home.resolve("portable.txt")).size());
    assertFalse(Files.exists(home.resolve("qcaret.conf")), "the archive holds qcaret.conf");
  }

  @Test
  void linuxBundleRunsWithoutASystemJava() throws Exception {
    Path home = unpackLinuxBundle();
    // PATH holds only what bin/qcaret runs besides java.
    Path bin = Files.createDirectory(temp.resolve("path"));
    Files.createSymbolicLink(bin.resolve("uname"), Path.of("/usr/bin/uname"));
    Files.createSymbolicLink(bin.resolve("readlink"), Path.of("/usr/bin/readlink"));
    Files.createSymbolicLink(bin.resolve("mkdir"), Path.of("/usr/bin/mkdir"));
    List<String> command = new ArrayList<String>();
    command.add(home.resolve("bin").resolve("qcaret").toString());
    Path log = Files.writeString(temp.resolve("bundle.txt"), "mock line\n");
    command.add("-l");
    command.addAll(windowArgs("debug", temp.resolve("bundle-settings"), log));
    Map<String, String> env = new HashMap<String, String>();
    env.put("PATH", bin.toString());
    env.put("GDK_BACKEND", "x11");
    env.put("HOME", temp.toString());
    for (String name : List.of("DISPLAY", "XAUTHORITY")) {
      String value = System.getenv(name);
      if (value != null) {
        env.put(name, value);
      }
    }
    try (Run run = new Run(command, env, true)) {
      Matcher java = run.await(Pattern.compile("on Java (\\S+) from (\\S+)"));
      assertNotNull(java, run.seen.toString());
      assertEquals(home.resolve("runtime").toRealPath().toString(), java.group(2));
      assertOpened(run);
      // The line the benchmark harness times startup by.
      assertNotNull(run.await(Pattern.compile("First paint of file text")), run.seen.toString());
    }
    assertOnlyTheLogFile(temp.resolve("bundle-settings").resolve("logs"));

    String release = Files.readString(home.resolve("runtime").resolve("release"));
    assertTrue(release.contains("jdk.charsets"), release);
    assertTrue(release.contains("jdk.localedata"), release);
    assertTrue(release.contains("java.management"), release);
    assertFalse(Files.exists(home.resolve("runtime").resolve("bin").resolve("keytool")));
    List<String> probe = new ArrayList<String>();
    probe.add(home.resolve("runtime").resolve("bin").resolve("java").toString());
    probe.add("-cp");
    probe.add(
        Path.of(CharsetProbe.class.getProtectionDomain().getCodeSource().getLocation().toURI())
            .toString());
    probe.add(CharsetProbe.class.getName());
    probe.addAll(ENCODINGS);
    try (Run run = new Run(probe, Map.of(), false)) {
      assertNotNull(run.await(Pattern.compile("^charsets missing: 0$")), run.seen.toString());
    }
  }

  /**
   * The bundle's {@code bin/qcaret} under a stub {@code runtime/bin/java} that prints {@code
   * SWT_GTK4} and its arguments: {@code --gtk4} before {@code --} sets the variable and is dropped;
   * after {@code --} it passes through as a file name.
   */
  @Test
  void linuxLauncherGtk4OptionSetsTheEnvironment() throws Exception {
    Path bundle = unpackLinuxBundle();
    Path home = Files.createDirectory(temp.resolve("stub"));
    Path launcher =
        Files.copy(
            bundle.resolve("bin").resolve("qcaret"),
            Files.createDirectory(home.resolve("bin")).resolve("qcaret"));
    Path java =
        Files.writeString(
            Files.createDirectories(home.resolve("runtime").resolve("bin")).resolve("java"),
            "#!/bin/sh\necho \"SWT_GTK4=${SWT_GTK4:-}\"\nfor a do echo \"arg $a\"; done\n");
    Files.setPosixFilePermissions(java, PosixFilePermissions.fromString("rwx------"));
    Files.setPosixFilePermissions(launcher, PosixFilePermissions.fromString("rwx------"));
    ProcessBuilder builder =
        new ProcessBuilder(launcher.toString(), "-m", "--gtk4", "--", "--gtk4")
            .redirectErrorStream(true);
    builder.environment().clear();
    builder.environment().put("PATH", "/usr/bin:/bin");
    Process process = builder.start();
    List<String> lines = new ArrayList<String>();
    try (BufferedReader r =
        new BufferedReader(
            new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
      String line = r.readLine();
      while (line != null) {
        lines.add(line);
        line = r.readLine();
      }
    }
    assertTrue(process.waitFor(BOUND_SECONDS, TimeUnit.SECONDS));
    assertEquals(
        List.of(
            "SWT_GTK4=1",
            "arg --enable-native-access=ALL-UNNAMED",
            "arg -XX:MaxRAMPercentage=50",
            "arg -jar",
            "arg " + home.toRealPath().resolve("lib").resolve("qcaret.jar"),
            "arg -m",
            "arg --",
            "arg --gtk4"),
        lines);
  }
}
