package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.ipc.InstanceServer;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** Launches as real processes: the arbiter's contract is between processes. */
class LauncherProcessTest {
  private static final long BOUND_SECONDS = 60;
  private static final String END = "end of output";
  private static final String NATIVE_ACCESS = "--enable-native-access=ALL-UNNAMED";
  private static final String PRIMARY = Launcher.Handoff.PRIMARY.name();
  private static final String HANDED = Launcher.Handoff.HANDED.name();
  private static final long LOG_WAIT_SECONDS = 10;

  @TempDir Path temp;

  /** One {@link LaunchMain}. */
  private static final class Child {
    private final Process process;
    private final BufferedWriter in;
    private final BlockingQueue<String> lines = new LinkedBlockingQueue<String>();
    private final List<String> log = Collections.synchronizedList(new ArrayList<String>());
    private final CountDownLatch logEnded = new CountDownLatch(1);

    /** A child whose handoff log {@link #log} returns. */
    Child(Path directory, Workers workers, String... mode) throws IOException {
      this(directory, workers, NATIVE_ACCESS, ProcessBuilder.Redirect.PIPE, mode);
    }

    /**
     * A child with standard error sent to {@code errors}; {@link ProcessBuilder.Redirect#PIPE}
     * applies the handoff log configuration and keeps the log for {@link #log}.
     */
    Child(
        Path directory,
        Workers workers,
        String nativeAccess,
        ProcessBuilder.Redirect errors,
        String... mode)
        throws IOException {
      List<String> command = new ArrayList<String>();
      command.add(Path.of(System.getProperty("java.home"), "bin", "java").toString());
      command.add(nativeAccess);
      command.add("-XX:TieredStopAtLevel=1");
      boolean keepsLog = errors == ProcessBuilder.Redirect.PIPE;
      if (keepsLog) {
        command.add("-Djava.util.logging.config.file=" + logConfiguration());
      }
      command.add("-cp");
      command.add(System.getProperty("java.class.path"));
      command.add(LaunchMain.class.getName());
      command.add(directory.toString());
      command.addAll(List.of(mode));
      process = new ProcessBuilder(command).redirectError(errors).start();
      in =
          new BufferedWriter(
              new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
      workers.start(
          Workers.Kind.IPC,
          new Runnable() {
            @Override
            public void run() {
              readOutput();
            }
          });
      if (keepsLog) {
        workers.start(
            Workers.Kind.IPC,
            new Runnable() {
              @Override
              public void run() {
                readLog();
              }
            });
      } else {
        logEnded.countDown();
      }
    }

    private static String logConfiguration() throws IOException {
      try {
        return Path.of(
                LauncherProcessTest.class.getResource("/launch-main-logging.properties").toURI())
            .toString();
      } catch (URISyntaxException e) {
        throw new IOException(e);
      }
    }

    /** Keeps standard error, where the child's logging configuration writes. */
    private void readLog() {
      try (BufferedReader err =
          new BufferedReader(
              new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
        String line = err.readLine();
        while (line != null) {
          log.add(line);
          line = err.readLine();
        }
      } catch (IOException e) {
        log.add(e.toString());
      } finally {
        logEnded.countDown();
      }
    }

    /** Returns the log, waiting a bounded time for the child to end it. */
    List<String> log() throws InterruptedException {
      logEnded.await(LOG_WAIT_SECONDS, TimeUnit.SECONDS);
      synchronized (log) {
        return new ArrayList<String>(log);
      }
    }

    private void readOutput() {
      try (BufferedReader out =
          new BufferedReader(
              new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
        String line = out.readLine();
        while (line != null) {
          lines.add(line);
          line = out.readLine();
        }
      } catch (IOException e) {
        lines.add(e.toString());
      }
      lines.add(END);
    }

    void send() throws IOException {
      send("");
    }

    void send(String line) throws IOException {
      in.write(line);
      in.newLine();
      in.flush();
    }

    /**
     * Returns the first line starting with {@code prefix}, without the prefix; logs are skipped.
     */
    String await(String prefix) throws InterruptedException {
      long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(BOUND_SECONDS);
      while (true) {
        String line = lines.poll(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
        if (line == null || END.equals(line)) {
          return "missing: " + prefix;
        }
        if (line.startsWith(prefix)) {
          return line.substring(prefix.length());
        }
      }
    }

    void end() throws InterruptedException {
      process.destroyForcibly();
      assertTrue(process.waitFor(BOUND_SECONDS, TimeUnit.SECONDS));
    }
  }

  /**
   * The primary closes once every launch has failed its claim and one request is in delivery, so
   * the launches fail their handoffs together.
   */
  @Test
  void sixteenLaunchesOfAnEndingPrimaryLeaveOnePrimaryAndTheRestHanded() throws Exception {
    int launches = 16;
    List<Child> children = new ArrayList<Child>();
    final CountDownLatch delivering = new CountDownLatch(1);
    final CountDownLatch closed = new CountDownLatch(1);
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      try {
        for (int i = 0; i < launches; i++) {
          children.add(new Child(temp, workers));
        }
        for (Child child : children) {
          assertEquals("", child.await(LaunchMain.READY));
        }
        try (InstanceServer ending = InstanceServer.claim(temp)) {
          assertNotNull(ending);
          assertTrue(ending.start(workers));
          ending.deliverTo(
              new InstanceServer.Receiver() {
                @Override
                public boolean deliver(StartupRequest request) {
                  delivering.countDown();
                  try {
                    closed.await(BOUND_SECONDS, TimeUnit.SECONDS);
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                  }
                  return false;
                }
              });
          for (Child child : children) {
            child.send();
          }
          awaitHanding(children);
          assertTrue(delivering.await(BOUND_SECONDS, TimeUnit.SECONDS));
          ending.close();
        } finally {
          closed.countDown();
        }
        assertOnePrimaryAndTheRestHanded(children);
      } finally {
        for (Child child : children) {
          child.end();
        }
      }
    }
  }

  /**
   * Connections held by a killed primary fail together; one launch claims, the rest hand over. The
   * kill follows every launch's failed claim and the first request at the primary.
   */
  @Test
  void sixteenLaunchesOfAKilledPrimaryLeaveOnePrimaryAndTheRestHanded() throws Exception {
    int launches = 16;
    List<Child> children = new ArrayList<Child>();
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      Child holder = new Child(temp, workers, LaunchMain.HOLD);
      try {
        assertEquals("", holder.await(LaunchMain.HOLDING));
        for (int i = 0; i < launches; i++) {
          children.add(new Child(temp, workers));
        }
        for (Child child : children) {
          assertEquals("", child.await(LaunchMain.READY));
        }
        for (Child child : children) {
          child.send();
        }
        awaitHanding(children);
        assertEquals("", holder.await(LaunchMain.HELD));
        holder.end();
        assertOnePrimaryAndTheRestHanded(children);
      } finally {
        holder.end();
        for (Child child : children) {
          child.end();
        }
      }
    }
  }

  /** Waits for each launch to fail its claim and start its handoff. */
  private static void awaitHanding(List<Child> children) throws InterruptedException {
    for (Child child : children) {
      assertEquals("", child.await(LaunchMain.HANDING));
    }
  }

  /** Reads each launch's outcome, then has the primary count what it received. */
  private static void assertOnePrimaryAndTheRestHanded(List<Child> children) throws Exception {
    List<String> outcomes = new ArrayList<String>();
    Child primary = null;
    for (Child child : children) {
      String outcome = child.await(LaunchMain.OUTCOME);
      outcomes.add(outcome);
      if (PRIMARY.equals(outcome)) {
        primary = child;
      }
    }
    String why = outcomes + otherLogs(children, outcomes);
    assertEquals(1, Collections.frequency(outcomes, PRIMARY), why);
    assertEquals(children.size() - 1, Collections.frequency(outcomes, HANDED), why);
    primary.send();
    assertEquals(String.valueOf(children.size() - 1), primary.await(LaunchMain.RECEIVED));
  }

  /** Returns the log of each launch that was neither PRIMARY nor HANDED; empty when none. */
  private static String otherLogs(List<Child> children, List<String> outcomes)
      throws InterruptedException {
    StringBuilder text = new StringBuilder();
    for (int i = 0; i < children.size(); i++) {
      String outcome = outcomes.get(i);
      if (PRIMARY.equals(outcome) || HANDED.equals(outcome)) {
        continue;
      }
      text.append(System.lineSeparator()).append("launch ").append(i).append(' ').append(outcome);
      appendCollapsed(text, children.get(i).log());
    }
    return text.toString();
  }

  /** Appends log lines, folding a run of lines that differ only in their timestamp into one. */
  private static void appendCollapsed(StringBuilder text, List<String> log) {
    String previous = null;
    int repeats = 0;
    for (String line : log) {
      String message = line.substring(line.indexOf(' ') + 1);
      if (message.equals(previous)) {
        repeats++;
        continue;
      }
      appendRepeats(text, repeats);
      repeats = 0;
      previous = message;
      text.append(System.lineSeparator()).append("  ").append(line);
    }
    appendRepeats(text, repeats);
  }

  private static void appendRepeats(StringBuilder text, int repeats) {
    if (repeats > 0) {
      text.append(" (").append(repeats).append(" more)");
    }
  }

  @Test
  void aPrimaryThatReadsEveryFileInTheSettingsDirectoryKeepsTheLock() throws Exception {
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      Child primary = new Child(temp, workers);
      Child second = new Child(temp, workers);
      try {
        assertEquals("", primary.await(LaunchMain.READY));
        primary.send();
        assertEquals(PRIMARY, primary.await(LaunchMain.OUTCOME));
        primary.send(LaunchMain.READ.strip());
        // instance.lock, instance.endpoint, recovery.lock, and owner.lock and a mock buffer in
        // recovery/live.
        assertEquals("5", primary.await(LaunchMain.READ));
        assertEquals("", second.await(LaunchMain.READY));
        second.send();
        assertEquals(HANDED, second.await(LaunchMain.OUTCOME));
        primary.send();
        assertEquals("1", primary.await(LaunchMain.RECEIVED));
      } finally {
        second.end();
        primary.end();
      }
    }
  }

  /** A save over the lock file would move the name to a new file the next launch can lock. */
  @Test
  void aPrimaryRefusesToSaveOverItsLockAndASecondLaunchIsHanded() throws Exception {
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      Child primary = new Child(temp, workers);
      Child second = new Child(temp, workers);
      try {
        assertEquals("", primary.await(LaunchMain.READY));
        primary.send();
        assertEquals(PRIMARY, primary.await(LaunchMain.OUTCOME));
        primary.send(LaunchMain.SAVE.strip());
        assertEquals(LaunchMain.REFUSED, primary.await(LaunchMain.SAVE));
        assertEquals("", second.await(LaunchMain.READY));
        second.send();
        assertEquals(HANDED, second.await(LaunchMain.OUTCOME));
        primary.send();
        assertEquals("1", primary.await(LaunchMain.RECEIVED));
      } finally {
        second.end();
        primary.end();
      }
    }
  }

  /** A save over {@code owner.lock} would free it, and a second start claims live buffers. */
  @Test
  void aPrimaryRefusesToSaveOverItsRecoveryLockAndASecondStartClaimsNothing() throws Exception {
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      Child primary = new Child(temp, workers);
      try {
        assertEquals("", primary.await(LaunchMain.READY));
        primary.send();
        assertEquals(PRIMARY, primary.await(LaunchMain.OUTCOME));
        primary.send(LaunchMain.SAVE_OWNER.strip());
        assertEquals(LaunchMain.REFUSED, primary.await(LaunchMain.SAVE_OWNER));
        Child second = new Child(temp, workers, LaunchMain.CLAIM.strip());
        try {
          assertEquals("0", second.await(LaunchMain.CLAIM));
        } finally {
          second.end();
        }
        primary.send();
        assertEquals("0", primary.await(LaunchMain.RECEIVED));
      } finally {
        primary.end();
      }
    }
  }

  /**
   * Denied native access stands for a JDK where the {@code flock} binding fails: the launch runs
   * alone with one WARN and no POSIX lock in its place.
   */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void aLaunchWithoutFlockRunsAloneWithOneWarning() throws Exception {
    Path errors = temp.resolve("errors.txt");
    Path settings = SafePaths.settingsDirectory(temp.resolve("settings"));
    try (Workers workers = new Workers(1, new Launcher.FailureLogger())) {
      Child child =
          new Child(
              settings,
              workers,
              "--enable-native-access=java.base",
              ProcessBuilder.Redirect.to(errors.toFile()));
      try {
        assertEquals("", child.await(LaunchMain.READY));
        child.send();
        assertEquals(Launcher.Handoff.ALONE.name(), child.await(LaunchMain.OUTCOME));
        assertEquals("missing: " + END, child.await(END));
      } finally {
        child.end();
      }
    }
    String log = Files.readString(errors);
    assertEquals(1, count(log, "WARNING: "), log);
    assertEquals(1, count(log, "Single-instance handoff off: flock is not available"), log);
    assertFalse(Files.exists(settings.resolve("instance.lock")));
  }

  private static int count(String text, String part) {
    int found = 0;
    int at = text.indexOf(part);
    while (at >= 0) {
      found++;
      at = text.indexOf(part, at + part.length());
    }
    return found;
  }
}
