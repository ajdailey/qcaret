package io.github.ajdailey.qcaret.bootstrap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class BootTest {
  private static final FolderCheck ACCEPT = answering(true);

  @TempDir Path temp;

  private static FolderCheck answering(final boolean accepted) {
    return new FolderCheck() {
      @Override
      public boolean accepts(Path folder) {
        return accepted;
      }
    };
  }

  @Test
  void findsSettingsBeforeDoubleDash() {
    assertEquals("a", Boot.settingsArgument(new String[] {"-m", "--settings", "a", "f"}));
    assertEquals("b", Boot.settingsArgument(new String[] {"--settings=b"}));
    assertNull(Boot.settingsArgument(new String[] {"--", "--settings", "c"}));
    assertNull(Boot.settingsArgument(new String[] {"--settings"}));
  }

  @Test
  void homeIsParentOfLib() {
    Path lib = temp.resolve("qcaret").resolve("lib");
    assertEquals(temp.resolve("qcaret"), Boot.home(lib.resolve("qcaret.jar")));
    assertEquals(temp, Boot.home(temp.resolve("qcaret.jar")));
  }

  @Test
  void settingsDirectoryIsCreated() throws Exception {
    Path dir = Boot.settingsDirectory(temp.resolve("s").resolve("t").toString());
    assertTrue(Files.isDirectory(dir));
  }

  /** A --settings value that cannot be a folder prints the launcher's line, before any natives. */
  @Test
  void aSettingsValueThatCannotBeAFolderPrintsTheLaunchersLine() throws Exception {
    final Path file = Files.writeString(temp.resolve("file.txt"), "mock");
    IOException notFolder =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                Boot.settingsDirectory(file.toString());
              }
            });
    assertEquals(
        "qcaret: --settings: " + file.toRealPath() + " is not a folder" + System.lineSeparator(),
        printed(notFolder));
    InvalidPathException empty =
        assertThrows(
            InvalidPathException.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                Boot.settingsDirectory("");
              }
            });
    assertEquals(
        "qcaret: --settings is not a valid path"
            + System.lineSeparator()
            + "Try 'qcaret --help'."
            + System.lineSeparator(),
        printed(empty));
    assertEquals(
        "qcaret: --settings: IOException" + System.lineSeparator(), printed(new IOException()));
  }

  private static String printed(Exception failure) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    Boot.reportSettings(failure, new PrintStream(out, true, StandardCharsets.UTF_8));
    return out.toString(StandardCharsets.UTF_8);
  }

  @Test
  void aCreatedSettingsDirectoryIsOwnerOnlyAndAnExistingOneKeepsItsPermissions() throws Exception {
    assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"));
    Path created = Boot.settingsDirectory(temp.resolve("created").toString());
    assertEquals(
        "rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(created)));

    Path shared = Files.createDirectory(temp.resolve("shared"));
    Files.setPosixFilePermissions(shared, PosixFilePermissions.fromString("rwxrwxr-x"));
    Boot.settingsDirectory(shared.toString());
    assertEquals("rwxrwxr-x", PosixFilePermissions.toString(Files.getPosixFilePermissions(shared)));
  }

  @Test
  void nativesLocationPrecedence() throws Exception {
    Path home = Files.createDirectory(temp.resolve("home"));
    Map<String, String> env = Map.of("XDG_CACHE_HOME", temp.resolve("xdg").toString());
    NativesLocation user =
        NativesLocation.resolve(home, null, Target.LINUX_X86_64, "3.135.0", env, "/u", ACCEPT);
    assertEquals(
        temp.resolve("xdg").resolve("qcaret").resolve("swt").resolve("3.135.0-linux-x86_64"),
        user.dir());
    assertTrue(user.writable());

    Path settings = temp.resolve("settings");
    assertEquals(
        settings.resolve("cache").resolve("swt").resolve("3.135.0-linux-x86_64"),
        NativesLocation.resolve(home, settings, Target.LINUX_X86_64, "3.135.0", env, "/u", ACCEPT)
            .dir());

    // On Linux, a marker beside bin/qcaret; the installation directory's wins.
    Path bin = Files.createDirectory(home.resolve("bin"));
    Files.createFile(bin.resolve("qcaret.conf"));
    assertEquals(
        bin.resolve("cache").resolve("swt").resolve("3.135.0-linux-x86_64"),
        NativesLocation.resolve(home, null, Target.LINUX_X86_64, "3.135.0", env, "/u", ACCEPT)
            .dir());
    assertEquals(
        Path.of(
            "/u", "Library", "Caches", "io.github.ajdailey.qcaret", "swt", "3.135.0-macos-aarch64"),
        NativesLocation.resolve(home, null, Target.MACOS_AARCH64, "3.135.0", env, "/u", ACCEPT)
            .dir());
    assertEquals(
        Path.of("/u", "AppData", "Local", "QCaret", "cache", "swt", "3.135.0-windows-x86_64"),
        NativesLocation.resolve(
                home, null, Target.WINDOWS_X86_64, "3.135.0", Map.of(), "/u", ACCEPT)
            .dir());
    Path local = temp.resolve("local");
    assertEquals(
        local.resolve("QCaret").resolve("cache").resolve("swt").resolve("3.135.0-windows-x86_64"),
        NativesLocation.resolve(
                home,
                null,
                Target.WINDOWS_X86_64,
                "3.135.0",
                Map.of("LocalAppData", local.toString()),
                "/u",
                ACCEPT)
            .dir());

    Files.createFile(home.resolve("portable.txt"));
    assertEquals(
        home.resolve("cache").resolve("swt").resolve("3.135.0-windows-x86_64"),
        NativesLocation.resolve(home, null, Target.WINDOWS_X86_64, "3.135.0", env, "/u", ACCEPT)
            .dir());
    Files.delete(home.resolve("portable.txt"));
    Files.createFile(home.resolve("qcaret.conf"));
    assertEquals(
        home.resolve("cache").resolve("swt").resolve("3.135.0-linux-x86_64"),
        NativesLocation.resolve(home, null, Target.LINUX_X86_64, "3.135.0", env, "/u", ACCEPT)
            .dir());

    Path bundled = Files.createDirectories(home.resolve("lib").resolve("swt"));
    NativesLocation bundle =
        NativesLocation.resolve(home, settings, Target.LINUX_X86_64, "3.135.0", env, "/u", ACCEPT);
    assertEquals(bundled, bundle.dir());
    assertFalse(bundle.writable());
  }

  /** Another account could replace a library under a folder the check refuses. */
  @Test
  void aRefusedSettingsOrPortableFolderTakesThePerUserCache() throws Exception {
    Path home = Files.createDirectory(temp.resolve("home"));
    Map<String, String> env = Map.of("XDG_CACHE_HOME", temp.resolve("xdg").toString());
    Path cache =
        temp.resolve("xdg").resolve("qcaret").resolve("swt").resolve("3.135.0-linux-x86_64");
    FolderCheck refuse = answering(false);
    Path settings = temp.resolve("settings");
    assertEquals(
        cache,
        NativesLocation.resolve(home, settings, Target.LINUX_X86_64, "3.135.0", env, "/u", refuse)
            .dir());
    Files.createFile(home.resolve("portable.txt"));
    assertEquals(
        cache,
        NativesLocation.resolve(home, null, Target.LINUX_X86_64, "3.135.0", env, "/u", refuse)
            .dir());
  }

  @Test
  void relativeXdgCacheHomeIsIgnored() throws Exception {
    Path dir =
        NativesLocation.resolve(
                temp, null, Target.LINUX_X86_64, "3", Map.of("XDG_CACHE_HOME", "rel"), "/u", ACCEPT)
            .dir();
    assertEquals(Path.of("/u", ".cache", "qcaret", "swt", "3-linux-x86_64"), dir);
  }

  @Test
  void macRelaunchDecision() {
    Map<String, String> onMain = Map.of("JAVA_STARTED_ON_FIRST_THREAD_7", "1");
    assertEquals(
        MacRelaunch.Decision.PROCEED, MacRelaunch.decide(Target.LINUX_X86_64, Map.of(), 7, null));
    assertEquals(
        MacRelaunch.Decision.PROCEED, MacRelaunch.decide(Target.MACOS_AARCH64, onMain, 7, null));
    assertEquals(
        MacRelaunch.Decision.RELAUNCH, MacRelaunch.decide(Target.MACOS_AARCH64, Map.of(), 7, null));
    assertEquals(
        MacRelaunch.Decision.FAIL, MacRelaunch.decide(Target.MACOS_X86_64, Map.of(), 7, "true"));
  }

  @Test
  void relaunchCommandKeepsEachArgument() {
    assertEquals(
        List.of(
            "/j/bin/java",
            "-XstartOnFirstThread",
            "--enable-native-access=ALL-UNNAMED",
            "-Dqcaret.relaunched=true",
            "-Dqcaret.terminal=true",
            "-jar",
            Path.of("/q/lib/qcaret.jar").toString(),
            "a b",
            "; rm x"),
        MacRelaunch.command(
            "/j/bin/java", Path.of("/q/lib/qcaret.jar"), true, new String[] {"a b", "; rm x"}));
  }
}
