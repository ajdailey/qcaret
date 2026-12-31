package io.github.ajdailey.qcaret.core.util.os;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Linux, and any system {@link OsTraits#of} does not name. */
final class LinuxTraits implements OsTraits {
  static final LinuxTraits INSTANCE = new LinuxTraits();

  private static final String DATA_DIRS = "/usr/local/share:/usr/share";

  /** True on arm64, whose {@code open(2)} flag values differ from x86_64's. */
  static final boolean ARM64 = arm64(System.getProperty("os.arch"));

  private LinuxTraits() {}

  @Override
  public boolean fileNamesIgnoreCase() {
    return false;
  }

  @Override
  public LockKind fileLock() {
    return ARM64 ? LockKind.FLOCK_LINUX_ARM64 : LockKind.FLOCK_LINUX;
  }

  /**
   * Reports whether an {@code os.arch} value names arm64.
   *
   * @param arch the value, or null
   * @return true for {@code aarch64} or {@code arm64}
   */
  static boolean arm64(String arch) {
    return "aarch64".equals(arch) || "arm64".equals(arch);
  }

  @Override
  public FileUrls fileUrls() {
    return PosixFileUrls.INSTANCE;
  }

  @Override
  public DeviceNames deviceNames() {
    return FileNames.INSTANCE;
  }

  @Override
  public Path userSettings(Map<String, String> env, Path userHome) {
    Path xdg = EnvPaths.absolute(env.get("XDG_CONFIG_HOME"));
    if (xdg == null) {
      xdg = userHome.resolve(".config");
    }
    return xdg.resolve("qcaret");
  }

  @Override
  public Path launcherDirectory(Path home) {
    return home.resolve("bin");
  }

  @Override
  public FileConfinement fileConfinement() {
    return LinuxFileConfinement.INSTANCE;
  }

  @Override
  public ForegroundRights foregroundRights() {
    return NoForegroundRights.INSTANCE;
  }

  @Override
  public DialogMemory dialogMemory() {
    return NoDialogMemory.INSTANCE;
  }

  @Override
  public FolderTrust folderTrust() {
    return PosixFolderTrust.INSTANCE;
  }

  @Override
  public List<Path> fontDirectories(Map<String, String> env, String home) {
    List<Path> folders = new ArrayList<Path>();
    EnvPaths.addFolder(folders, home, ".fonts");
    String dataHome = env.get("XDG_DATA_HOME");
    if (dataHome == null || dataHome.isEmpty()) {
      EnvPaths.addFolder(folders, home, ".local/share/fonts");
    } else {
      EnvPaths.addFolder(folders, dataHome, "fonts");
    }
    String dataDirs = env.get("XDG_DATA_DIRS");
    if (dataDirs == null || dataDirs.isEmpty()) {
      dataDirs = DATA_DIRS;
    }
    for (String dir : dataDirs.split(":")) {
      EnvPaths.addFolder(folders, dir, "fonts");
    }
    return folders;
  }

  @Override
  public boolean hidden(Path path) throws IOException {
    return Files.isHidden(path);
  }

  @Override
  public boolean watchServiceByDefault() {
    return true;
  }

  @Override
  public boolean runsInsteadOfOpening(Path file) {
    return Files.isExecutable(file);
  }

  @Override
  public RegularOpen regularOpen() {
    return PosixRegularOpen.Linux.INSTANCE;
  }
}
