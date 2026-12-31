package io.github.ajdailey.qcaret.core.util.os;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.DosFileAttributes;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Windows. */
final class WindowsTraits implements OsTraits {
  static final WindowsTraits INSTANCE = new WindowsTraits();

  private WindowsTraits() {}

  @Override
  public boolean fileNamesIgnoreCase() {
    return true;
  }

  @Override
  public LockKind fileLock() {
    return LockKind.CHANNEL;
  }

  @Override
  public FileUrls fileUrls() {
    return WindowsFileUrls.INSTANCE;
  }

  @Override
  public DeviceNames deviceNames() {
    return WindowsDeviceNames.INSTANCE;
  }

  @Override
  public Path userSettings(Map<String, String> env, Path userHome) {
    Path appData = EnvPaths.absolute(EnvPaths.windows(env, "APPDATA"));
    if (appData == null) {
      appData = userHome.resolve("AppData").resolve("Roaming");
    }
    return appData.resolve("QCaret");
  }

  @Override
  public Path launcherDirectory(Path home) {
    return null;
  }

  @Override
  public FileConfinement fileConfinement() {
    return WindowsFileConfinement.INSTANCE;
  }

  @Override
  public ForegroundRights foregroundRights() {
    return WindowsForegroundRights.INSTANCE;
  }

  @Override
  public DialogMemory dialogMemory() {
    return NoDialogMemory.INSTANCE;
  }

  @Override
  public FolderTrust folderTrust() {
    return WindowsFolderTrust.INSTANCE;
  }

  @Override
  public List<Path> fontDirectories(Map<String, String> env, String home) {
    List<Path> folders = new ArrayList<Path>();
    EnvPaths.addFolder(folders, EnvPaths.windows(env, "WINDIR"), "Fonts");
    EnvPaths.addFolder(folders, EnvPaths.windows(env, "LOCALAPPDATA"), "Microsoft/Windows/Fonts");
    return folders;
  }

  /** Reads the entry's own DOS attributes: {@link Files#isHidden} follows a junction. */
  @Override
  public boolean hidden(Path path) throws IOException {
    return Files.readAttributes(path, DosFileAttributes.class, LinkOption.NOFOLLOW_LINKS)
        .isHidden();
  }

  @Override
  public boolean watchServiceByDefault() {
    return true;
  }

  @Override
  public boolean runsInsteadOfOpening(Path file) {
    Path name = file.getFileName();
    return name != null && RunnableTypes.windows(name.toString(), System.getenv("PATHEXT"));
  }

  @Override
  public RegularOpen regularOpen() {
    return WindowsRegularOpen.INSTANCE;
  }
}
