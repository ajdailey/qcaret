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
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.NotDirectoryException;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class BootTest {
  @TempDir Path temp;

  @Test
  void aNativesFailureNamesThePathAndTheReason() {
    assertEquals(
        "/mock/cache: access denied", Boot.nativesReason(new AccessDeniedException("/mock/cache")));
    assertEquals(
        "/mock/cache: a file is in the folder's place",
        Boot.nativesReason(new FileAlreadyExistsException("/mock/cache")));
    assertEquals(
        "/mock/cache: a folder on this path is missing or is a file",
        Boot.nativesReason(new NoSuchFileException("/mock/cache")));
    assertEquals(
        "/mock/cache: not a folder", Boot.nativesReason(new NotDirectoryException("/mock/cache")));
    assertEquals(
        "/mock/cache: DirectoryNotEmptyException",
        Boot.nativesReason(new DirectoryNotEmptyException("/mock/cache")));
    assertEquals(
        "/mock/cache: No space left",
        Boot.nativesReason(new FileSystemException("/mock/cache", null, "No space left")));
    assertEquals("mock failure", Boot.nativesReason(new IOException("mock\nfailure")));
  }

  /** The real failures: a file in the folder's place, and one in place of a parent folder. */
  @Test
  void aFileInThePathOfTheNativesFolderGivesPlainWords() throws IOException {
    Path file = Files.createFile(temp.resolve("mock-file"));
    assertEquals(file + ": a file is in the folder's place", creationFailure(file));
    String below = creationFailure(file.resolve("cache").resolve("swt"));
    assertTrue(below.contains("mock-file"), below);
    assertFalse(below.contains("Exception"), below);
  }

  private static String creationFailure(Path dir) {
    IOException failure =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                Natives.createOwnerOnly(dir);
              }
            });
    return Boot.nativesReason(failure);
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

  private static Path natives(Path home, Target target, Map<String, String> env) {
    return NativesLocation.resolve(home, target, "3.135.0", env, "/u").dir();
  }

  @Test
  void nativesComeFromTheInstallationElseThePerUserCache() throws Exception {
    Path home = Files.createDirectory(temp.resolve("home"));
    Path xdg = temp.resolve("xdg");
    Map<String, String> env = Map.of("XDG_CACHE_HOME", xdg.toString());
    Path linux = xdg.resolve("qcaret").resolve("swt").resolve("3.135.0-linux-x86_64");
    assertEquals(linux, natives(home, Target.LINUX_X86_64, env));
    assertTrue(NativesLocation.resolve(home, Target.LINUX_X86_64, "3.135.0", env, "/u").writable());
    assertEquals(
        Path.of(
            "/u", "Library", "Caches", "io.github.ajdailey.qcaret", "swt", "3.135.0-macos-aarch64"),
        natives(home, Target.MACOS_AARCH64, env));
    assertEquals(
        Path.of("/u", "AppData", "Local", "QCaret", "cache", "swt", "3.135.0-windows-x86_64"),
        natives(home, Target.WINDOWS_X86_64, Map.of()));
    Path local = temp.resolve("local");
    assertEquals(
        local.resolve("QCaret").resolve("cache").resolve("swt").resolve("3.135.0-windows-x86_64"),
        natives(home, Target.WINDOWS_X86_64, Map.of("LocalAppData", local.toString())));

    // The portable markers move the settings, never the libraries.
    Files.createFile(home.resolve("portable.txt"));
    Files.createFile(home.resolve("qcaret.conf"));
    Files.createFile(Files.createDirectory(home.resolve("bin")).resolve("qcaret.conf"));
    assertEquals(linux, natives(home, Target.LINUX_X86_64, env));

    Path bundled = Files.createDirectories(home.resolve("lib").resolve("swt"));
    NativesLocation bundle =
        NativesLocation.resolve(home, Target.LINUX_X86_64, "3.135.0", env, "/u");
    assertEquals(bundled, bundle.dir());
    assertFalse(bundle.writable());

    // The universal zip: each target's folder, and no other target's.
    Path windows = Files.createDirectory(bundled.resolve("windows-x86_64"));
    assertEquals(
        new NativesLocation(windows, false),
        NativesLocation.resolve(home, Target.WINDOWS_X86_64, "3.135.0", env, "/u"));
    assertEquals(linux, natives(home, Target.LINUX_X86_64, env));
  }

  @Test
  void relativeXdgCacheHomeIsIgnored() {
    Path dir =
        NativesLocation.resolve(
                temp, Target.LINUX_X86_64, "3", Map.of("XDG_CACHE_HOME", "rel"), "/u")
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
