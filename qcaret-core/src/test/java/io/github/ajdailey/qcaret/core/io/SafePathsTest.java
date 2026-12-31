package io.github.ajdailey.qcaret.core.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.util.os.FolderTrust;
import io.github.ajdailey.qcaret.core.util.os.ForeignGroup;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class SafePathsTest {
  @TempDir Path temp;

  @AfterEach
  void release() {
    SafePaths.releaseLock(temp.resolve("instance.lock"));
    SafePaths.releaseLock(temp.resolve("owner.lock"));
  }

  @Test
  void rejectsTheHeldLockFileUntilItIsReleased() throws Exception {
    final Path lock = Files.createFile(temp.resolve("instance.lock"));
    SafePaths.holdLock(lock, "mock refusal");
    IOException refused =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                SafePaths.userFile(lock);
              }
            });
    assertEquals("mock refusal", refused.getMessage());
    SafePaths.releaseLock(lock);
    assertEquals(lock.toRealPath(), SafePaths.userFile(lock));
  }

  @Test
  void holdsEachLockUntilItsOwnRelease() throws Exception {
    final Path instance = Files.createFile(temp.resolve("instance.lock"));
    final Path owner = Files.createFile(temp.resolve("owner.lock"));
    SafePaths.holdLock(instance, "mock instance");
    SafePaths.holdLock(owner, "mock owner");
    IOException refused =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                SafePaths.userFile(owner);
              }
            });
    assertEquals("mock owner", refused.getMessage());
    SafePaths.releaseLock(instance);
    assertEquals(instance.toRealPath(), SafePaths.userFile(instance));
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            SafePaths.userFile(owner);
          }
        });
  }

  @Test
  void rejectsALinkToTheHeldLockFile() throws Exception {
    Path lock = Files.createFile(temp.resolve("instance.lock"));
    assumeTrue(Files.readAttributes(lock, BasicFileAttributes.class).fileKey() != null);
    final Path hard = Files.createLink(temp.resolve("hard"), lock);
    final Path soft = Files.createSymbolicLink(temp.resolve("soft"), lock);
    SafePaths.holdLock(lock, "mock refusal");
    for (final Path link : List.of(hard, soft)) {
      assertThrows(
          IOException.class,
          new Executable() {
            @Override
            public void execute() throws IOException {
              SafePaths.userFile(link);
            }
          });
    }
  }

  @Test
  void acceptsOtherFilesWhileALockIsHeld() throws Exception {
    Path other = Files.createFile(temp.resolve("mock.txt"));
    SafePaths.holdLock(Files.createFile(temp.resolve("instance.lock")), "mock refusal");
    assertEquals(other.toRealPath(), SafePaths.userFile(other));
  }

  private static void rejects(final String path) {
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws Throwable {
            SafePaths.userFile(path);
          }
        },
        path);
  }

  @Test
  void existingFileResolvesToRealPath() throws Exception {
    Path file = Files.createFile(temp.resolve("notes.txt"));
    Path dotted = temp.resolve("sub").resolve("..").resolve("notes.txt");
    assertEquals(file.toRealPath(), SafePaths.userFile(dotted.toString()));
  }

  @Test
  void missingFileNeedsParentDirectory() throws Exception {
    assertEquals(
        temp.toRealPath().resolve("later.txt"),
        SafePaths.userFile(temp.resolve("later.txt").toString()));
    rejects(temp.resolve("nodir").resolve("x.txt").toString());
  }

  @Test
  void rejectsDirectoryNulAndEmpty() {
    rejects(temp.toString());
    rejects("a\0b");
    rejects("");
  }

  /** Each rejection of a path's text carries its reason, which the user's notice names. */
  @Test
  void aRejectedFormCarriesItsReason() {
    assertEquals(PathFormException.Reason.EMPTY, formReason(""));
    assertEquals(PathFormException.Reason.NUL, formReason("a\0b"));
    if (File.separatorChar == '\\') {
      assertEquals(PathFormException.Reason.INVALID, formReason("C:\\notes\\a<b.txt"));
    }
  }

  private static PathFormException.Reason formReason(final String path) {
    return assertThrows(
            PathFormException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                SafePaths.userFile(path);
              }
            },
            path)
        .reason();
  }

  @Test
  void rejectsFifo() throws Exception {
    assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"), "no POSIX");
    Path fifo = temp.resolve("pipe");
    Process mkfifo;
    try {
      mkfifo = new ProcessBuilder("mkfifo", fifo.toString()).inheritIO().start();
    } catch (IOException e) {
      assumeTrue(false, "no mkfifo");
      return;
    }
    assumeTrue(mkfifo.waitFor() == 0 && Files.exists(fifo), "mkfifo failed");
    rejects(fifo.toString());
  }

  @Test
  void rejectsDevice() {
    Path device = Path.of("/dev/null");
    assumeTrue(Files.exists(device), "no /dev/null");
    rejects(device.toString());
  }

  @Test
  void deviceNamesAreRefusedOnlyOnWindows() throws IOException {
    boolean windows = File.separatorChar == '\\';
    for (String name : List.of("nul.txt", "COM1")) {
      try {
        assertEquals(temp.toRealPath().resolve(name), SafePaths.userFile(temp.resolve(name)));
        assertFalse(windows, name);
      } catch (IOException e) {
        assertTrue(windows, name + ": " + e);
        assertTrue(e instanceof PathFormException, e.toString());
        assertEquals(PathFormException.Reason.DEVICE, ((PathFormException) e).reason());
        assertEquals("Path names a Windows device", e.getMessage());
      }
    }
  }

  @Test
  void deviceFormsAreCheckedWhereNamesOpenDevices() throws IOException {
    final OsTraits windows = OsTraits.of("Windows 11");
    PathFormException refused =
        assertThrows(
            PathFormException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                SafePaths.checkForm("C:\\logs\\COM1", windows);
              }
            });
    assertEquals(PathFormException.Reason.DEVICE, refused.reason());
    assertEquals("Path names a Windows device", refused.getMessage());
    SafePaths.checkForm("C:\\logs\\COM1", OsTraits.of("Linux"));
    SafePaths.checkForm("COM1", OsTraits.of("Mac OS X"));
  }

  @Test
  void aNameEndingInADotOrSpaceIsRefusedWhereTheSystemDropsThem() throws IOException {
    final OsTraits windows = OsTraits.of("Windows 11");
    for (final String name : List.of("a.", "a ", "a. ", "..a.")) {
      IOException refused =
          assertThrows(
              IOException.class,
              new Executable() {
                @Override
                public void execute() throws IOException {
                  SafePaths.checkNewName(name, windows);
                }
              },
              name);
      assertEquals("Name ends in a dot or space, which Windows drops", refused.getMessage());
      SafePaths.checkNewName(name, OsTraits.of("Linux"));
      SafePaths.checkNewName(name, OsTraits.of("Mac OS X"));
    }
    SafePaths.checkNewName("a.b", windows);
    SafePaths.checkNewName(" a", windows);
    SafePaths.checkNewName(".gitignore", windows);
  }

  @Test
  void settingsDirectoryIsOwnerOnly() throws Exception {
    Path dir = SafePaths.settingsDirectory(temp.resolve("a").resolve("settings"));
    assertTrue(Files.isDirectory(dir));
    assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
    assertEquals("rwx------", PosixFilePermissions.toString(Files.getPosixFilePermissions(dir)));
  }

  @Test
  void aSettingsPathThatIsAFileIsNotAFolder() throws Exception {
    final Path file = Files.writeString(temp.resolve("file.txt"), "mock");
    IOException refused =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                SafePaths.settingsDirectory(file);
              }
            });
    assertEquals(file.toRealPath() + " is not a folder", refused.getMessage());
  }

  /**
   * An existing settings folder other accounts in its group, or every account, can write is
   * refused.
   */
  @Test
  void anExistingSettingsFolderOthersCanWriteIsRefused() throws Exception {
    for (String mode : List.of("rwxrwx---", "rwx---rwx")) {
      final Path dir = Files.createDirectories(temp.resolve(mode.replace('-', 'x')));
      assumeTrue(dir.getFileSystem().supportedFileAttributeViews().contains("posix"));
      Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString(mode));
      ForeignGroup.apply(dir);
      IOException refused =
          assertThrows(
              IOException.class,
              new Executable() {
                @Override
                public void execute() throws Throwable {
                  SafePaths.settingsDirectory(dir);
                }
              });
      assertTrue(
          refused.getMessage().contains("can write " + dir.toRealPath()), refused.getMessage());
    }
  }

  /** The folder check's reason, such as another owner, ends the validation with that reason. */
  @Test
  void aSettingsFolderUnderAParentOthersCanWriteFailsUntilAccepted() throws Exception {
    assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"), "no POSIX");
    Path parent = Files.createDirectory(temp.resolve("parent"));
    Files.setPosixFilePermissions(parent, PosixFilePermissions.fromString("rwxrwxrwx"));
    final Path dir = parent.resolve("settings");
    ParentFolderException refused =
        assertThrows(
            ParentFolderException.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                SafePaths.settingsDirectory(dir);
              }
            });
    assertEquals(
        "every account can rename entries in the parent folder " + parent.toRealPath(),
        refused.getMessage());
    assertEquals(
        "every account can rename entries in the parent folder " + parent.toRealPath(),
        SafePaths.parentRefusal(dir));
    SafePaths.acceptUntrusted(dir);
    assertEquals(dir.toRealPath(), SafePaths.settingsDirectory(dir));
    assertNull(SafePaths.parentRefusal(dir));
  }

  @Test
  void aRefusedSettingsFolderFailsWithTheReason() throws Exception {
    final Path dir = temp.resolve("settings");
    IOException refused =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                SafePaths.settingsDirectory(
                    dir,
                    new FolderTrust() {
                      @Override
                      public String refusal(Path folder) {
                        return folder + " belongs to another account, mock-other";
                      }

                      @Override
                      public String ancestorRefusal(Path path) {
                        return null;
                      }

                      @Override
                      public String linkRefusal(Path link) {
                        return null;
                      }

                      @Override
                      public String userLookupFailure() {

                        return null;
                      }
                    });
              }
            });
    assertEquals(
        dir.toRealPath() + " belongs to another account, mock-other", refused.getMessage());
  }

  /** An accepted folder skips the check with every folder under it, and only those. */
  @Test
  void anAcceptedFolderCoversItsSubfolders() throws Exception {
    final FolderTrust refusing =
        new FolderTrust() {
          @Override
          public String refusal(Path folder) {
            return "mock-other can write " + folder;
          }

          @Override
          public String ancestorRefusal(Path path) {
            return null;
          }

          @Override
          public String linkRefusal(Path link) {
            return null;
          }

          @Override
          public String userLookupFailure() {
            return null;
          }
        };
    Path portable = Files.createDirectory(temp.resolve("portable"));
    SafePaths.acceptUntrusted(portable);
    assertEquals(portable.toRealPath(), SafePaths.settingsDirectory(portable, refusing));
    Path nested =
        SafePaths.settingsDirectory(portable.resolve("cache").resolve("webview2"), refusing);
    assertTrue(Files.isDirectory(nested));
    final Path sibling = temp.resolve("portable-other");
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws Throwable {
            SafePaths.settingsDirectory(sibling, refusing);
          }
        });
  }

  @Test
  void childStaysInside() throws Exception {
    assertEquals(temp.resolve("qcaret.conf"), SafePaths.child(temp, "qcaret.conf"));
    for (final String name : List.of("..", "../x", "a/b", "", ".")) {
      assertThrows(
          IOException.class,
          new Executable() {
            @Override
            public void execute() throws Throwable {
              SafePaths.child(temp, name);
            }
          },
          name);
    }
  }

  /** The base may be a link itself; a name below it may not. */
  @Test
  void aLinkBelowTheBaseIsFound() throws Exception {
    Path base = Files.createDirectory(temp.resolve("base"));
    Path target = Files.createDirectory(temp.resolve("target"));
    Files.createDirectory(target.resolve("data"));
    Files.createDirectories(base.resolve("cache").resolve("data"));
    Path named = temp.resolve("named");
    try {
      Files.createSymbolicLink(named, base);
      Files.createSymbolicLink(base.resolve("logs"), target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links here");
    }
    assertFalse(SafePaths.passesLink(base, base.resolve("cache").resolve("data")));
    assertFalse(SafePaths.passesLink(named, named.resolve("cache").resolve("data")));
    assertTrue(SafePaths.passesLink(base, base.resolve("logs")));
    assertTrue(SafePaths.passesLink(named, named.resolve("logs").resolve("data")));
  }

  /** Regression: a relative settings folder ended the crash report with an unchecked exception. */
  @Test
  void aRelativeBaseIsTakenFromTheWorkingFolder() throws IOException {
    Path base = Path.of("target").resolve("relative-base");
    Path logs = Files.createDirectories(SafePaths.child(base, "logs"));
    try {
      assertFalse(SafePaths.passesLink(base, logs));
    } finally {
      Files.delete(logs);
      Files.delete(base);
    }
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aJunctionBelowTheBaseIsFound() throws Exception {
    Path base = Files.createDirectory(temp.resolve("base"));
    Path target = Files.createDirectories(temp.resolve("target").resolve("data"));
    Path junction = base.resolve("cache");
    Process mklink =
        new ProcessBuilder(
                "cmd", "/c", "mklink", "/J", junction.toString(), target.getParent().toString())
            .inheritIO()
            .start();
    assertEquals(0, mklink.waitFor());
    try {
      assertTrue(SafePaths.passesLink(base, junction));
      assertTrue(SafePaths.passesLink(base, junction.resolve("data")));
      assertFalse(SafePaths.passesLink(temp, target));
    } finally {
      Files.deleteIfExists(junction);
    }
  }
}
