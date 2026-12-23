package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.SessionMode;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.PrintStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.eclipse.swt.widgets.Display;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * G2-D: on macOS a launch that hands off and names nothing takes the files of open-document events
 * first. Linux raises no such event, so the wait here ends at its first bound with no files; the
 * collection and stop rule are in {@code DocumentEventLoopTest}.
 *
 * <p>A launcher built with the default events loads no toolkit until a handoff waits. {@link
 * #helpVersionAndAUsageErrorLoadNoToolkit} runs the launch in its own class loader, which records
 * each class it defines: a class never defined was never initialized, and the JDK has no public way
 * to ask whether a class is initialized without initializing it. {@code PlatformTraits} initializes
 * {@code LoadedToolkit}, which loads SWT's GTK library through {@code Display} before {@code
 * PlatformSetup} runs.
 */
class HandoffDocumentsTest {
  private static final String PLATFORM_PACKAGE = "io.github.ajdailey.qcaret.ui.swt.platform.";

  @TempDir Path temp;

  /** Defines every class-path class itself and records its name. */
  private static final class RecordingLoader extends URLClassLoader {
    private final Set<String> defined = ConcurrentHashMap.newKeySet();

    RecordingLoader(URL[] urls) {
      super(urls, ClassLoader.getPlatformClassLoader());
    }

    @Override
    protected Class<?> findClass(String name) throws ClassNotFoundException {
      Class<?> type = super.findClass(name);
      defined.add(name);
      return type;
    }
  }

  private static URL[] classPath() throws Exception {
    List<URL> urls = new ArrayList<URL>();
    for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) {
      if (!entry.isEmpty()) {
        urls.add(Path.of(entry).toUri().toURL());
      }
    }
    return urls.toArray(new URL[0]);
  }

  private static int run(Class<?> launcher, String... args) throws Exception {
    PrintStream sink = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);
    Constructor<?> create = launcher.getConstructor(PrintStream.class, PrintStream.class);
    Method run = launcher.getMethod("run", String[].class);
    return (Integer) run.invoke(create.newInstance(sink, sink), (Object) args);
  }

  private static StartupRequest request(List<FileRequest> files, SessionMode session, Path diff) {
    return new StartupRequest(
        files, null, null, null, null, null, false, false, session, diff, diff);
  }

  @Tag("swt")
  @Test
  void onlyALaunchThatNamesNothingTakesTheSystemsFiles() {
    Path file = temp.resolve("mock.txt");
    assertTrue(HandoffDocuments.namesNothing(request(List.of(), SessionMode.DEFAULT, null)));
    assertFalse(
        HandoffDocuments.namesNothing(
            request(List.of(new FileRequest(file)), SessionMode.DEFAULT, null)));
    assertFalse(HandoffDocuments.namesNothing(request(List.of(), SessionMode.RESTORE, null)));
    assertFalse(HandoffDocuments.namesNothing(request(List.of(), SessionMode.SKIP, null)));
    assertFalse(HandoffDocuments.namesNothing(request(List.of(), SessionMode.DEFAULT, file)));
  }

  @Tag("swt")
  @Test
  void theSystemsFilesBecomeTheRequestsFiles() {
    StartupRequest empty = request(List.of(), SessionMode.DEFAULT, null);
    assertSame(empty, HandoffDocuments.withFiles(empty, List.of()));
    Path first = temp.resolve("first.txt");
    Path second = temp.resolve("second.txt");
    assertEquals(
        List.of(new FileRequest(first), new FileRequest(second)),
        HandoffDocuments.withFiles(empty, List.of(first, second)).files());
  }

  @Tag("swt")
  @Test
  void aLaunchThatNamesAFileOrRunsWithoutEventsIsHandedAsItIs() {
    StartupRequest named =
        request(List.of(new FileRequest(temp.resolve("mock.txt"))), SessionMode.DEFAULT, null);
    assertSame(
        named,
        HandoffDocuments.beforeHandoff(named, PlatformTraits.of("cocoa", false).launchDocuments()));
    StartupRequest empty = request(List.of(), SessionMode.DEFAULT, null);
    assertSame(
        empty,
        HandoffDocuments.beforeHandoff(empty, PlatformTraits.of("win32", false).launchDocuments()));
    assertSame(empty, HandoffDocuments.beforeHandoff(empty, HandoffDocuments.PLATFORM));
  }

  /** A launch whose handoff then fails opens a window on a second Display. */
  @Tag("swt")
  @Test
  void theWaitDisposesItsDisplay() {
    StartupRequest empty = request(List.of(), SessionMode.DEFAULT, null);
    assertSame(
        empty,
        HandoffDocuments.beforeHandoff(empty, PlatformTraits.of("cocoa", false).launchDocuments()));
    Display next = new Display();
    try {
      assertFalse(next.isDisposed());
    } finally {
      next.dispose();
    }
  }

  /**
   * No in-process positive control: GTK natives loaded in a second loader break later SWT tests in
   * the fork.
   */
  @Test
  void helpVersionAndAUsageErrorLoadNoToolkit() throws Exception {
    try (RecordingLoader loader = new RecordingLoader(classPath())) {
      Class<?> launcher = Class.forName(Launcher.class.getName(), true, loader);
      assertEquals(0, run(launcher, "--help"));
      assertEquals(0, run(launcher, "--version"));
      assertEquals(Launcher.EXIT_USAGE, run(launcher, "--no-such-option"));
      assertTrue(loader.defined.contains(Launcher.class.getName()), loader.defined.toString());
      assertFalse(
          loader.defined.contains(PLATFORM_PACKAGE + "PlatformTraits"), loader.defined.toString());
      assertFalse(
          loader.defined.contains(PLATFORM_PACKAGE + "LoadedToolkit"), loader.defined.toString());
      assertFalse(
          loader.defined.contains("org.eclipse.swt.widgets.Display"), loader.defined.toString());
    }
  }
}
