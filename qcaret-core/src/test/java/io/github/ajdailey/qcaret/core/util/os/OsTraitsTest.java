package io.github.ajdailey.qcaret.core.util.os;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class OsTraitsTest {
  private static final OsTraits WINDOWS = OsTraits.of("Windows 11");
  private static final OsTraits MAC = OsTraits.of("Mac OS X");
  private static final OsTraits LINUX = OsTraits.of("Linux");

  @ParameterizedTest
  @CsvSource({
    "Windows 11, windows",
    "Windows Server 2022, windows",
    "Mac OS X, mac",
    "Linux, linux",
    "FreeBSD, linux"
  })
  void theNameChoosesTheSystem(String osName, String expected) {
    OsTraits expectedTraits =
        switch (expected) {
          case "windows" -> WINDOWS;
          case "mac" -> MAC;
          default -> LINUX;
        };
    assertSame(expectedTraits, OsTraits.of(osName));
    assertSame(expectedTraits, OsTraits.of(osName.toUpperCase(Locale.ROOT)));
    assertSame(LINUX, OsTraits.of(null));
  }

  @Test
  void theProcessTraitsFollowOsName() {
    assertSame(OsTraits.of(System.getProperty("os.name")), OsTraits.current());
  }

  /** Lists the yes-or-no answers and the lock kind. */
  private static String answers(OsTraits os) {
    return "ignoresCase="
        + os.fileNamesIgnoreCase()
        + " lock="
        + os.fileLock()
        + " names="
        + os.deviceNames().getClass().getSimpleName()
        + " confinement="
        + os.fileConfinement().getClass().getSimpleName()
        + " watch="
        + os.watchServiceByDefault();
  }

  /** Every question is abstract and each system's class answers it itself. */
  @Test
  void eachSystemImplementsEveryQuestion() throws NoSuchMethodException {
    List<Class<?>> systems = List.of(WindowsTraits.class, MacTraits.class, LinuxTraits.class);
    for (Method question : OsTraits.class.getDeclaredMethods()) {
      if (Modifier.isStatic(question.getModifiers())) {
        continue;
      }
      assertFalse(question.isDefault(), question.getName());
      for (Class<?> system : systems) {
        assertEquals(
            system,
            system
                .getDeclaredMethod(question.getName(), question.getParameterTypes())
                .getDeclaringClass());
      }
    }
  }

  @Test
  void onNetworkIsAnotherShareOnWindowsAndTheAutomounterElsewhere() {
    DeviceNames windows = OsTraits.of("Windows 11").deviceNames();
    assertTrue(windows.onNetwork("C:\\docs", "\\\\host\\share\\a.png"));
    assertTrue(windows.onNetwork(null, "//host/share/a.png"));
    assertTrue(windows.onNetwork("\\\\srv\\docs", "\\\\srv\\other\\a.png"));
    assertFalse(windows.onNetwork("\\\\SRV\\docs\\sub", "\\\\srv\\DOCS\\img\\a.png"));
    assertFalse(windows.onNetwork("C:\\docs", "C:\\docs\\a.png"));
    for (String system : List.of("Linux", "Mac OS X")) {
      DeviceNames posix = OsTraits.of(system).deviceNames();
      assertTrue(posix.onNetwork(null, "/net"));
      assertTrue(posix.onNetwork("/home/u", "/net/host/a.png"));
      assertFalse(posix.onNetwork(null, "/network/a.png"));
      assertFalse(posix.onNetwork(null, "/home/net/a.png"));
    }
  }

  @Test
  void eachSystemAnswersItsQuestions() {
    assertEquals(
        "ignoresCase=true lock=CHANNEL names=WindowsDeviceNames"
            + " confinement=WindowsFileConfinement watch=true",
        answers(WINDOWS));
    assertEquals(
        "ignoresCase=true lock=FLOCK_MACOS names=MacDeviceNames confinement=MacFileConfinement"
            + " watch=false",
        answers(MAC));
    assertEquals(
        "ignoresCase=false lock="
            + (LinuxTraits.ARM64 ? "FLOCK_LINUX_ARM64" : "FLOCK_LINUX")
            + " names=FileNames confinement=LinuxFileConfinement watch=true",
        answers(LINUX));
  }

  @Test
  void arm64IsNamedByEitherJdkSpelling() {
    assertTrue(LinuxTraits.arm64("aarch64"));
    assertTrue(LinuxTraits.arm64("arm64"));
    assertFalse(LinuxTraits.arm64("amd64"));
    assertFalse(LinuxTraits.arm64(null));
  }

  @Test
  void perUserSettingsFollowTheSystem(@TempDir Path temp) {
    Path home = temp.resolve("home");
    Path xdg = temp.resolve("xdg");
    assertEquals(
        xdg.resolve("qcaret"), LINUX.userSettings(Map.of("XDG_CONFIG_HOME", xdg.toString()), home));
    assertEquals(
        home.resolve(".config").resolve("qcaret"),
        LINUX.userSettings(Map.of("XDG_CONFIG_HOME", "relative"), home));
    Path appData = temp.resolve("Roaming");
    assertEquals(
        appData.resolve("QCaret"),
        WINDOWS.userSettings(Map.of("APPDATA", appData.toString()), home));
    assertEquals(
        appData.resolve("QCaret"),
        WINDOWS.userSettings(Map.of("AppData", appData.toString()), home));
    assertEquals(
        xdg.resolve("qcaret").resolve("QCaret"),
        WINDOWS.userSettings(
            Map.of("APPDATA", xdg.resolve("qcaret").toString(), "appdata", appData.toString()),
            home),
        "an exact name wins");
    assertEquals(
        home.resolve("AppData").resolve("Roaming").resolve("QCaret"),
        WINDOWS.userSettings(Map.<String, String>of(), home));
    assertEquals(
        home.resolve("Library").resolve("Application Support").resolve("QCaret"),
        MAC.userSettings(Map.<String, String>of(), home));
  }

  @Test
  void onlyLinuxHasALauncherDirectory(@TempDir Path temp) {
    assertEquals(temp.resolve("bin"), LINUX.launcherDirectory(temp));
    assertNull(WINDOWS.launcherDirectory(temp));
    assertNull(MAC.launcherDirectory(temp));
  }

  @Test
  void eachSystemHasItsFontFolders() {
    assertEquals(
        List.of(Path.of("C:/Windows", "Fonts"), Path.of("C:/Local", "Microsoft/Windows/Fonts")),
        WINDOWS.fontDirectories(
            Map.of("WINDIR", "C:/Windows", "LOCALAPPDATA", "C:/Local"), "C:/home"));
    assertEquals(
        List.of(Path.of("C:/Windows", "Fonts"), Path.of("C:/Local", "Microsoft/Windows/Fonts")),
        WINDOWS.fontDirectories(
            Map.of("windir", "C:/Windows", "LocalAppData", "C:/Local"), "C:/home"));
    assertFalse(
        LINUX
            .fontDirectories(Map.of("xdg_data_home", "/d"), "/home/mock")
            .contains(Path.of("/d/fonts")),
        "Linux compares names exactly");
    assertEquals(
        List.of(
            Path.of("/System/Library/Fonts"),
            Path.of("/Library/Fonts"),
            Path.of("/home/mock/Library/Fonts")),
        MAC.fontDirectories(Map.<String, String>of(), "/home/mock"));
    assertEquals(
        List.of(
            Path.of("/home/mock/.fonts"),
            Path.of("/home/mock/.local/share/fonts"),
            Path.of("/usr/local/share/fonts"),
            Path.of("/usr/share/fonts")),
        LINUX.fontDirectories(Map.<String, String>of(), "/home/mock"));
    List<Path> xdg =
        LINUX.fontDirectories(
            Map.of("XDG_DATA_HOME", "/d", "XDG_DATA_DIRS", "/a:/b"), "/home/mock");
    assertTrue(xdg.containsAll(List.of(Path.of("/d/fonts"), Path.of("/a/fonts"))));
    assertTrue(xdg.contains(Path.of("/b/fonts")));
  }

  @Test
  void onlyANonEmptyAbsolutePathIsAccepted() {
    Path absolute = Path.of("/a").toAbsolutePath();
    assertEquals(absolute.resolve("c"), EnvPaths.absolute(absolute.resolve("b/../c").toString()));
    assertNull(EnvPaths.absolute(null));
    assertNull(EnvPaths.absolute(""));
    assertNull(EnvPaths.absolute("relative"));
    assertNull(EnvPaths.absolute("/a\0b"));
  }

  @Test
  void theDescriptionIsNameVersionAndArchitecture() {
    assertEquals(
        System.getProperty("os.name")
            + " "
            + System.getProperty("os.version")
            + " "
            + System.getProperty("os.arch"),
        OsTraits.description());
  }

  @Test
  void hiddenReadsTheEntryItself(@TempDir Path temp) throws Exception {
    Path plain = Files.createDirectory(temp.resolve("plain"));
    assertFalse(OsTraits.current().hidden(plain));
    if (OsTraits.current() == WINDOWS) {
      Files.setAttribute(plain, "dos:hidden", true);
      assertTrue(OsTraits.current().hidden(plain));
    } else {
      Path dot = Files.createDirectory(temp.resolve(".dot"));
      assertTrue(OsTraits.current().hidden(dot));
    }
  }

  @Test
  void runnableFilesFollowTheSystem(@TempDir Path temp) throws IOException {
    Path text = Files.writeString(temp.resolve("notes.txt"), "x\n");
    Path jar = Files.writeString(temp.resolve("tool.jar"), "x\n");
    Path terminal = Files.writeString(temp.resolve("shell.terminal"), "x\n");
    assertTrue(WINDOWS.runsInsteadOfOpening(jar));
    assertFalse(WINDOWS.runsInsteadOfOpening(terminal));
    assertFalse(WINDOWS.runsInsteadOfOpening(text));
    assertTrue(MAC.runsInsteadOfOpening(jar));
    assertTrue(MAC.runsInsteadOfOpening(terminal));
  }

  /** Windows reports every readable file as executable, so the execute bit is set on POSIX only. */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void theExecuteBitDecidesOnMacOsAndLinux(@TempDir Path temp) throws IOException {
    Path script = Files.writeString(temp.resolve("run.sh"), "x\n");
    Path terminal = Files.writeString(temp.resolve("shell.terminal"), "x\n");
    assertFalse(LINUX.runsInsteadOfOpening(terminal));
    assertFalse(MAC.runsInsteadOfOpening(script));
    assertFalse(LINUX.runsInsteadOfOpening(script));
    Files.setPosixFilePermissions(script, PosixFilePermissions.fromString("rwx------"));
    assertTrue(MAC.runsInsteadOfOpening(script));
    assertTrue(LINUX.runsInsteadOfOpening(script));
    assertFalse(WINDOWS.runsInsteadOfOpening(script));
  }
}
