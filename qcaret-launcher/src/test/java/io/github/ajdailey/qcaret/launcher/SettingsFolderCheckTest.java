package io.github.ajdailey.qcaret.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.io.SettingsLinks;
import io.github.ajdailey.qcaret.core.util.os.FolderTrust;
import io.github.ajdailey.qcaret.core.util.os.ForeignGroup;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class SettingsFolderCheckTest {
  @TempDir Path temp;

  private final ByteArrayOutputStream err = new ByteArrayOutputStream();

  private final PrintStream errStream = new PrintStream(err, true, StandardCharsets.UTF_8);

  private final List<String> records = new ArrayList<String>();

  private final List<String> notices = new ArrayList<String>();

  private final StartNotice notice =
      new StartNotice() {
        @Override
        public void show(String text) {
          notices.add(text);
        }
      };

  private final Handler capture =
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

  private final Logger logger = Logger.getLogger(SettingsFolderCheck.class.getName());

  private Level savedLevel;

  /**
   * Sets the logger's own level: the surefire run plants a configuration with the root at SEVERE,
   * which drops WARNING records until another test installs {@link LogConfigurator}.
   */
  @BeforeEach
  void listen() {
    savedLevel = logger.getLevel();
    logger.setLevel(Level.INFO);
    logger.addHandler(capture);
  }

  @AfterEach
  void stopListening() {
    logger.removeHandler(capture);
    logger.setLevel(savedLevel);
  }

  private boolean check(SettingsMode mode, Path dir) {
    return SettingsFolderCheck.check(new SettingsLocation(mode, dir), errStream, notice);
  }

  private Path shared(String name) throws IOException {
    assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"), "no POSIX");
    Path dir = Files.createDirectory(temp.resolve(name));
    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwxrwxrwx"));
    return dir;
  }

  private static void assertRefused(final Path dir) {
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            SafePaths.settingsDirectory(dir);
          }
        });
  }

  /** The reason goes to standard error and, in the message box text, to the notice. */
  @Test
  void aPerUserFolderOthersCanWriteEndsTheLaunch() throws Exception {
    Path dir = shared("per-user");
    assertFalse(check(SettingsMode.PER_USER, dir));
    assertEquals(
        "qcaret: every account can write " + dir.toRealPath() + System.lineSeparator(),
        err.toString(StandardCharsets.UTF_8));
    assertEquals(
        List.of(
            "QCaret did not start because it cannot use its settings folder:\n"
                + "every account can write "
                + dir.toRealPath()
                + "\n\nThe folder must belong to your account, and no other account may write to"
                + " it."),
        notices);
    Path group = shared("group");
    Files.setPosixFilePermissions(group, PosixFilePermissions.fromString("rwxrwxr-x"));
    ForeignGroup.apply(group);
    assertFalse(check(SettingsMode.PER_USER, group));
    assertTrue(
        err.toString(StandardCharsets.UTF_8)
            .contains("qcaret: other accounts in its group can write " + group.toRealPath()));
    assertEquals(List.of(), records);
  }

  @Test
  void aPortableFolderOthersCanWriteStartsWithOneWarnAndItsTreeIsAccepted() throws IOException {
    Path dir = shared("portable");
    assertTrue(check(SettingsMode.PORTABLE, dir));
    assertEquals(
        List.of(
            "WARNING Portable folder in use although every account can write "
                + dir.toRealPath()
                + "; symbolic links in it are not followed"),
        records);
    assertEquals(dir.toRealPath(), SafePaths.settingsDirectory(dir));
    Path cache = shared("portable/cache");
    assertEquals(cache.toRealPath(), SafePaths.settingsDirectory(cache));
    assertRefused(shared("other"));
    assertEquals(List.of(), notices);
  }

  /**
   * A --settings folder others can write is accepted as a portable folder is, and a link in it is
   * still refused.
   */
  @Test
  void aSettingsFolderOthersCanWriteStartsWithOneWarn() throws IOException {
    Path dir = shared("explicit");
    assertEquals(dir.toRealPath(), SettingsFolderCheck.explicit(dir, errStream));
    assertEquals("", err.toString(StandardCharsets.UTF_8));
    assertEquals(
        List.of(
            "WARNING --settings folder in use although every account can write "
                + dir.toRealPath()
                + "; symbolic links in it are not followed"),
        records);
    Path logs = shared("explicit/logs");
    assertEquals(logs.toRealPath(), SafePaths.settingsDirectory(logs));
    assertRefused(shared("elsewhere"));
    Path target = Files.createDirectory(temp.resolve("dotfiles")).resolve("qcaret.conf");
    final Path link = dir.resolve("qcaret.conf");
    try {
      Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    IOException refused =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                SettingsLinks.resolve(link);
              }
            });
    assertTrue(
        refused.getMessage().contains("can write " + dir.toRealPath()), refused.getMessage());
  }

  /**
   * A per-user folder whose parent others can rename entries in starts with one WARN naming the
   * parent, since its permissions are often outside the user's control, and its tree is accepted as
   * a portable folder's is.
   */
  @Test
  void aPerUserFolderUnderAParentOthersCanWriteStartsWithOneWarn() throws IOException {
    Path parent = shared("parent");
    Path dir = Files.createDirectory(parent.resolve("qcaret"));
    Files.setPosixFilePermissions(dir, PosixFilePermissions.fromString("rwx------"));
    assertTrue(check(SettingsMode.PER_USER, dir));
    assertEquals("", err.toString(StandardCharsets.UTF_8));
    assertEquals(
        List.of(
            "WARNING Settings folder in use although every account can rename entries in the"
                + " parent folder "
                + parent.toRealPath()
                + "; symbolic links in it are not followed"),
        records);
    assertEquals(dir.toRealPath(), SafePaths.settingsDirectory(dir));
    assertEquals(1, records.size());
  }

  /** A missing per-user folder under such a parent is created and accepted with one WARN. */
  @Test
  void aMissingPerUserFolderUnderAParentOthersCanWriteIsCreatedWithOneWarn() throws IOException {
    Path parent = shared("parent");
    Path dir = parent.resolve("qcaret");
    assertTrue(check(SettingsMode.PER_USER, dir));
    assertEquals(1, records.size());
    assertTrue(
        records.get(0).startsWith("WARNING Settings folder in use although"), records.get(0));
    assertTrue(Files.isDirectory(dir));
    assertEquals(dir.toRealPath(), SafePaths.settingsDirectory(dir.resolve("macros")).getParent());
  }

  @Test
  void aMissingSettingsFolderIsCreatedOwnerOnlyWithoutAWarn() throws IOException {
    Path dir = temp.resolve("new-settings");
    Path created = SettingsFolderCheck.explicit(dir, errStream);
    assertEquals(dir.toRealPath(), created);
    assertEquals(List.of(), records);
    assertEquals("", err.toString(StandardCharsets.UTF_8));
    if (dir.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      assertEquals(
          PosixFilePermissions.fromString("rwx------"), Files.getPosixFilePermissions(dir));
    }
  }

  @Test
  void aSettingsPathThatIsAFileEndsTheLaunch() throws IOException {
    Path file = Files.createFile(temp.resolve("file"));
    assertNull(SettingsFolderCheck.explicit(file, errStream));
    assertEquals(
        "qcaret: --settings: " + file.toRealPath() + " is not a folder" + System.lineSeparator(),
        err.toString(StandardCharsets.UTF_8));
    assertEquals(List.of(), records);
  }

  @Test
  void aTrustedOrMissingFolderPasses() {
    assertTrue(check(SettingsMode.PER_USER, temp));
    assertTrue(check(SettingsMode.PER_USER, temp.resolve("missing")));
    assertEquals(List.of(), records);
    assertEquals(List.of(), notices);
  }

  @Test
  void aUserLookupFailureLogsOneWarn() {
    FolderTrust failing =
        new FolderTrust() {
          @Override
          public String refusal(Path folder) {
            return null;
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
            return "the user name mock does not resolve";
          }
        };
    SettingsFolderCheck.warnOnLookupFailure(failing);
    assertEquals(
        List.of(
            "WARNING Settings folder owners not checked: the user name mock does not resolve;"
                + " only other accounts' write access is"),
        records);
  }
}
