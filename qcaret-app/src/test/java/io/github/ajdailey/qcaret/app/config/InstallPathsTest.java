package io.github.ajdailey.qcaret.app.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class InstallPathsTest {
  @TempDir Path temp;

  private Path install;
  private Path file;

  @BeforeEach
  void layout() throws IOException {
    install = Files.createDirectories(temp.resolve("install"));
    file =
        Files.writeString(Files.createDirectories(install.resolve("docs")).resolve("a.txt"), "a");
  }

  private static InstallPaths paths(SettingsMode mode, Path directory, Path home) {
    return new InstallPaths(new SettingsLocation(mode, directory, home));
  }

  @Test
  void aRelativeValueResolvesAgainstTheInstallationNotTheWorkingDirectory() throws IOException {
    String expected = install.toRealPath().resolve("docs").resolve("a.txt").toString();
    for (SettingsMode mode : SettingsMode.values()) {
      InstallPaths paths = paths(mode, temp.resolve("settings"), install);
      assertEquals(expected, paths.read("docs/a.txt"), mode.name());
      assertEquals(install.toRealPath().toString(), paths.read("."), mode.name());
    }
    assertNotEquals(Path.of("docs", "a.txt").toAbsolutePath().toString(), expected);
  }

  @Test
  void withoutAnInstallationTheSettingsDirectoryIsTheBase() throws IOException {
    Path settings = Files.createDirectories(temp.resolve("settings"));
    InstallPaths paths = paths(SettingsMode.EXPLICIT, settings, null);
    assertEquals(settings.toRealPath().resolve("x").toString(), paths.read("x"));
    Path inside = Files.writeString(settings.resolve("y.txt"), "y");
    assertEquals("y.txt", paths.write(inside.toString()));
  }

  @Test
  void absoluteValuesReadNormalizedAndBlankValuesUnchanged() {
    InstallPaths paths = paths(SettingsMode.PORTABLE, install, install);
    assertEquals(file.toString(), paths.read(file.toString()));
    assertEquals(
        file.toString(),
        paths.read(
            install.resolve("docs").resolve("..").resolve("docs").resolve("a.txt").toString()));
    assertEquals("", paths.read(""));
    assertEquals(" ", paths.read(" "));
  }

  @Test
  void onWindowsAForwardSlashValueReadsWithBackslashesAndADrivelessRootStays() {
    Assumptions.assumeTrue(File.separatorChar == '\\', "Windows path parsing");
    InstallPaths paths = paths(SettingsMode.PORTABLE, install, install);
    assertEquals(
        String.join(File.separator, "C:", "gate", "mock", "in.log"),
        paths.read("C:/gate/mock/in.log"));
    // A root without a drive is not absolute and stays as stored.
    assertEquals("/mock/a.log", paths.read("/mock/a.log"));
  }

  @Test
  void portableAndExplicitModeWriteAPathUnderTheInstallationRelative() throws IOException {
    Path settings = Files.createDirectories(install.resolve("bin"));
    InstallPaths[] relative = {
      paths(SettingsMode.PORTABLE, install, install),
      paths(SettingsMode.PORTABLE, settings, install),
      paths(SettingsMode.EXPLICIT, temp.resolve("elsewhere"), install)
    };
    for (InstallPaths paths : relative) {
      assertEquals("docs/a.txt", paths.write(file.toString()));
      assertEquals("docs", paths.write(install.resolve("docs").toString()));
      assertEquals(".", paths.write(install.toString()));
      assertEquals(
          "docs/gone/b.txt",
          paths.write(install.resolve("docs").resolve("gone").resolve("b.txt").toString()));
    }
  }

  @Test
  void perUserModeWritesEveryPathAsGiven() {
    InstallPaths paths = paths(SettingsMode.PER_USER, temp.resolve("settings"), install);
    assertEquals(file.toString(), paths.write(file.toString()));
    assertEquals(install.toString(), paths.write(install.toString()));
  }

  @Test
  void aPathOutsideTheInstallationStaysAbsolute() throws IOException {
    InstallPaths paths = paths(SettingsMode.PORTABLE, install, install);
    Path outside = Files.writeString(temp.resolve("outside.txt"), "o");
    assertEquals(outside.toString(), paths.write(outside.toString()));
    String escape = install.resolve("..").resolve("outside.txt").toString();
    assertEquals(escape, paths.write(escape));
    Path sibling = Files.createDirectories(temp.resolve("install2"));
    assertEquals(sibling.toString(), paths.write(sibling.toString()));
  }

  private Path link(Path target) throws IOException {
    Path link = temp.resolve("link");
    try {
      return Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      Assumptions.assumeTrue(false, "symbolic links unavailable: " + e);
      return null;
    }
  }

  @Test
  void aBaseGivenThroughALinkWritesBothOfItsNamesRelative() throws IOException {
    Path link = link(install);
    InstallPaths paths = paths(SettingsMode.PORTABLE, link, link);
    assertEquals("docs/a.txt", paths.write(link.resolve("docs").resolve("a.txt").toString()));
    assertEquals("docs/a.txt", paths.write(file.toRealPath().toString()));
    assertEquals(".", paths.write(install.toRealPath().toString()));
    assertEquals(file.toRealPath().toString(), paths.read("docs/a.txt"));
  }

  /** The value a save wrote before only text was compared still reads as the same file. */
  @Test
  void aLinkFromOutsideIntoTheInstallationStaysAbsoluteAndBothFormsRead() throws IOException {
    Path through = link(install).resolve("docs").resolve("a.txt");
    InstallPaths paths = paths(SettingsMode.PORTABLE, install, install);
    assertEquals(through.toString(), paths.write(through.toString()));
    assertEquals(through.toString(), paths.read(through.toString()));
    assertTrue(Files.isSameFile(through, Path.of(paths.read("docs/a.txt"))));
  }

  @Test
  void aLinkInTheInstallationToAFolderOutsideWritesRelative() throws IOException {
    Path outside = Files.createDirectories(temp.resolve("outside"));
    Files.writeString(outside.resolve("b.txt"), "b");
    try {
      Files.createSymbolicLink(install.resolve("shared"), outside);
    } catch (IOException | UnsupportedOperationException e) {
      Assumptions.assumeTrue(false, "symbolic links unavailable: " + e);
    }
    InstallPaths paths = paths(SettingsMode.PORTABLE, install, install);
    Path through = install.resolve("shared").resolve("b.txt");
    assertEquals("shared/b.txt", paths.write(through.toString()));
    assertTrue(Files.isSameFile(through, Path.of(paths.read("shared/b.txt"))));
  }

  @Test
  void aParentStepInsideStaysInsideAndOneOutLeavesThePathAbsolute() {
    InstallPaths paths = paths(SettingsMode.PORTABLE, install, install);
    String within = install.resolve("docs").resolve("..").resolve("x.txt").toString();
    assertEquals("x.txt", paths.write(within));
    String escape = install.resolve("docs").resolve("..").resolve("..").resolve("x.txt").toString();
    assertEquals(escape, paths.write(escape));
  }

  @Test
  void onWindowsPathsCompareWithoutCaseInDriveAndNetworkForms() {
    Assumptions.assumeTrue(File.separatorChar == '\\', "Windows path parsing");
    InstallPaths drive =
        paths(SettingsMode.PORTABLE, Path.of("Q:\\Mock\\App"), Path.of("Q:\\Mock\\App"));
    assertEquals("docs/A.txt", drive.write("q:\\mock\\APP\\docs\\A.txt"));
    assertEquals("docs/A.txt", drive.write("Q:/Mock/App/docs/A.txt"));
    assertEquals(".", drive.write("q:\\mock\\app"));
    InstallPaths share =
        paths(
            SettingsMode.PORTABLE,
            Path.of("\\\\mock.invalid\\Share\\App"),
            Path.of("\\\\mock.invalid\\Share\\App"));
    assertEquals("docs/a.txt", share.write("\\\\MOCK.invalid\\share\\app\\docs\\a.txt"));
    assertEquals("R:\\Mock\\App\\a.txt", drive.write("R:\\Mock\\App\\a.txt"));
  }
}
