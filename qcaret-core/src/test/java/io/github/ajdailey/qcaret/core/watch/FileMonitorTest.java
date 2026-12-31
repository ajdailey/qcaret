package io.github.ajdailey.qcaret.core.watch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.testkit.Poll;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.IOException;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class FileMonitorTest {
  private static final Duration BOUND = Duration.ofSeconds(20);

  /** A poll interval no test waits for. */
  private static final long NEVER = 3_600_000;

  @TempDir Path dir;

  private final List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
  private final List<Path> checked = new CopyOnWriteArrayList<Path>();
  private Workers workers;
  private FileMonitor monitor;

  @BeforeEach
  void createWorkers() {
    workers =
        new Workers(
            1,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failures.add(error);
              }
            });
  }

  @AfterEach
  void closeWorkers() throws Exception {
    if (monitor != null) {
      monitor.close();
    }
    assertTrue(workers.close(Workers.CLOSE_BOUND));
    assertEquals(0, workers.liveThreads());
  }

  private FileMonitor recording(long pollMillis) {
    return recording(pollMillis, true);
  }

  private FileMonitor recording(long pollMillis, boolean useWatchService) {
    monitor =
        new FileMonitor(
            workers,
            pollMillis,
            useWatchService,
            new FileMonitor.Listener() {
              @Override
              public void check(List<Path> files) {
                checked.addAll(files);
              }
            });
    return monitor;
  }

  private BooleanSupplier checkedAtLeast(final int count) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return checked.size() >= count;
      }
    };
  }

  private BooleanSupplier stopped() {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return !monitor.running() && workers.liveThreads() == 0;
      }
    };
  }

  @Test
  void pollsEveryFileUntilTheLastIsUnwatched() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    Path b = Files.writeString(dir.resolve("b.txt"), "b");
    recording(20);
    monitor.watch(a);
    monitor.watch(b);
    assertTrue(Poll.until(checkedAtLeast(6), BOUND));
    assertTrue(checked.contains(a) && checked.contains(b));
    monitor.unwatch(a);
    monitor.unwatch(b);
    assertTrue(Poll.until(stopped(), BOUND));
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void aShorterIntervalTakesEffectWhileRunning() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    recording(NEVER);
    monitor.watch(a);
    monitor.setPollMillis(20);
    assertTrue(Poll.until(checkedAtLeast(3), BOUND));
    monitor.unwatch(a);
    assertTrue(Poll.until(stopped(), BOUND));
  }

  @Test
  void aRequestedCheckRunsWithoutWaitingForThePoll() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    Path b = Files.writeString(dir.resolve("b.txt"), "b");
    recording(NEVER);
    monitor.watch(a);
    monitor.watch(b);
    monitor.check(b);
    assertTrue(Poll.until(checkedAtLeast(1), BOUND));
    assertEquals(b, checked.get(0));
    monitor.checkAll();
    assertTrue(Poll.until(checkedAtLeast(3), BOUND));
    assertTrue(checked.subList(1, 3).containsAll(List.of(a, b)));
  }

  @Test
  void oneDirectoryIsRegisteredOnceAndReleasedWithItsLastFile() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    Path b = Files.writeString(dir.resolve("b.txt"), "b");
    recording(NEVER);
    monitor.watch(a);
    monitor.watch(b);
    monitor.watch(b);
    BooleanSupplier registered =
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return monitor.watchedDirectories() == 1;
          }
        };
    assertTrue(Poll.until(registered, BOUND));
    monitor.unwatch(a);
    monitor.unwatch(b);
    assertTrue(monitor.running());
    monitor.unwatch(b);
    assertTrue(Poll.until(stopped(), BOUND));
    assertEquals(0, monitor.watchedDirectories());
  }

  private BooleanSupplier registered(final int directories) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return monitor.watchedDirectories() == directories;
      }
    };
  }

  /**
   * On Windows a registered directory blocks the rename of its ancestors; Linux and macOS rename
   * either way, so there the test checks the keys only.
   */
  @Test
  void aSuspendedTreeHoldsNoKeyUntilResumedUnderItsNewPath() throws Exception {
    final Path ws = Files.createDirectories(dir.resolve("ws").resolve("Keep")).getParent();
    Path open = Files.writeString(ws.resolve("Keep").resolve("open.txt"), "a");
    Path other = Files.writeString(dir.resolve("other.txt"), "b");
    final Path renamed = dir.resolve("wsr");
    recording(NEVER);
    monitor.watch(open);
    monitor.watch(other);
    assertTrue(Poll.until(registered(2), BOUND));
    if (OS.WINDOWS.isCurrentOs()) {
      assertThrows(
          IOException.class,
          new Executable() {
            @Override
            public void execute() throws IOException {
              Files.move(ws, renamed);
            }
          },
          "a registered folder blocks the rename of its parent");
    }
    monitor.suspend(ws);
    assertEquals(1, monitor.watchedDirectories());
    Files.move(ws, renamed);
    Path moved = renamed.resolve("Keep").resolve("open.txt");
    monitor.watch(moved);
    monitor.unwatch(open);
    monitor.resume(ws);
    assertTrue(Poll.until(registered(2), BOUND));
    monitor.suspend(renamed);
    assertEquals(1, monitor.watchedDirectories());
    monitor.resume(renamed);
    assertTrue(Poll.until(registered(2), BOUND));
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void aThrowingListenerIsReportedOnceAndChecksGoOn() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    final AtomicInteger calls = new AtomicInteger();
    monitor =
        new FileMonitor(
            workers,
            10,
            true,
            new FileMonitor.Listener() {
              @Override
              public void check(List<Path> files) {
                calls.incrementAndGet();
                throw new IllegalStateException("mock check failure");
              }
            });
    monitor.watch(a);
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return calls.get() >= 5;
              }
            },
            BOUND));
    assertEquals(1, failures.size());
  }

  @Test
  void aDirectoryEventRequestsACheckOfItsFile() throws Exception {
    String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
    Assumptions.assumeFalse(os.contains("mac"), "the macOS WatchService polls");
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    Path b = Files.writeString(dir.resolve("b.txt"), "b");
    recording(NEVER);
    monitor.watch(a);
    monitor.watch(b);
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return monitor.watchedDirectories() == 1;
              }
            },
            BOUND));
    Files.writeString(a, "changed");
    assertTrue(Poll.until(checkedAtLeast(1), BOUND));
    assertTrue(checked.contains(a));
    assertFalse(checked.contains(b));
  }

  @Test
  void closeStopsTheThreadAndLaterWatchesDoNothing() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    recording(NEVER);
    monitor.watch(a);
    monitor.close();
    assertTrue(Poll.until(stopped(), BOUND));
    monitor.watch(a);
    assertFalse(monitor.running());
  }

  /**
   * Each system's {@code watchServiceByDefault} decides whether the directory is registered; a
   * change is checked either way, through the directory event (no poll is due) or through the poll.
   */
  @ParameterizedTest
  @ValueSource(strings = {"Windows 11", "Mac OS X", "Linux"})
  void eachSystemRegistersDirectoriesExactlyWhenItsTraitSays(String osName) throws Exception {
    final boolean watching = OsTraits.of(osName).watchServiceByDefault();
    assertEquals(!osName.startsWith("Mac"), watching);
    final Path a = Files.writeString(dir.resolve("a.txt"), "a");
    final List<Path> changed = new CopyOnWriteArrayList<Path>();
    monitor =
        new FileMonitor(
            workers,
            watching ? NEVER : 50,
            watching,
            new FileMonitor.Listener() {
              @Override
              public void check(List<Path> files) {
                checked.addAll(files);
                try {
                  if (Files.readString(a).equals("changed")) {
                    changed.add(a);
                  }
                } catch (IOException e) {
                  // A read during the write; the write's later events or the next poll check again.
                }
              }
            });
    monitor.watch(a);
    if (watching) {
      assertTrue(Poll.until(registered(1), BOUND));
    } else {
      assertTrue(Poll.until(checkedAtLeast(1), BOUND));
      assertEquals(0, monitor.watchedDirectories());
    }
    Files.writeString(a, "changed");
    assertTrue(
        Poll.until(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return !changed.isEmpty();
              }
            },
            BOUND));
    assertEquals(watching ? 1 : 0, monitor.watchedDirectories());
    assertTrue(failures.isEmpty(), failures.toString());
  }

  /** A path whose file system answers only once the latch opens; its parent is such a path too. */
  private static Path hanging(final Path real, final CountDownLatch back) {
    return (Path)
        Proxy.newProxyInstance(
            FileMonitorTest.class.getClassLoader(),
            new Class<?>[] {Path.class},
            new InvocationHandler() {
              @Override
              public Object invoke(Object self, Method method, Object[] arguments)
                  throws Throwable {
                switch (method.getName()) {
                  case "getParent":
                    return hanging(real.getParent(), back);
                  case "equals":
                    return String.valueOf(arguments[0]).equals(real.toString());
                  case "getFileSystem", "register":
                    back.await();
                    break;
                  default:
                    break;
                }
                return method.invoke(real, arguments);
              }
            });
  }

  /**
   * Regression: a directory that hangs was registered under the lock, so the next watch or unwatch
   * on the UI thread waited for it.
   */
  @Test
  void aDirectoryThatHangsHoldsBackNoCallAndNoOtherDirectory() throws Exception {
    final CountDownLatch back = new CountDownLatch(1);
    final Path hung = hanging(Files.createDirectory(dir.resolve("hung")).resolve("a.txt"), back);
    final Path b = Files.writeString(dir.resolve("b.txt"), "b");
    recording(20);
    monitor.watch(hung);
    try {
      assertTimeoutPreemptively(
          BOUND,
          new Executable() {
            @Override
            public void execute() throws Exception {
              assertTrue(Poll.until(checkedAtLeast(2), BOUND));
              monitor.watch(b);
              assertTrue(Poll.until(checkedFile(b), BOUND));
              monitor.suspend(hung.getParent());
              monitor.resume(hung.getParent());
              monitor.unwatch(b);
              monitor.unwatch(hung);
              monitor.close();
            }
          });
    } finally {
      back.countDown();
    }
    assertTrue(Poll.until(stopped(), BOUND));
  }

  private BooleanSupplier checkedFile(final Path file) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return checked.contains(file);
      }
    };
  }

  /** The JDK gives one key per directory: a cancel must not end the registration after it. */
  @Test
  void aDirectoryWatchedAgainAtOnceKeepsItsKey() throws Exception {
    Path a = Files.writeString(dir.resolve("a.txt"), "a");
    Path other =
        Files.writeString(Files.createDirectory(dir.resolve("other")).resolve("b.txt"), "b");
    recording(NEVER);
    monitor.watch(other);
    for (int i = 0; i < 20; i++) {
      monitor.watch(a);
      assertTrue(Poll.until(registered(2), BOUND));
      monitor.unwatch(a);
    }
    monitor.watch(a);
    assertTrue(Poll.until(registered(2), BOUND));
    checked.clear();
    Files.writeString(a, "changed");
    assertTrue(Poll.until(checkedFile(a), BOUND));
  }
}
