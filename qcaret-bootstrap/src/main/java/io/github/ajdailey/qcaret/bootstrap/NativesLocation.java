package io.github.ajdailey.qcaret.bootstrap;

import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Map;

/**
 * The directory SWT's natives load from, in order of precedence:
 *
 * <ol>
 *   <li>a bundle's {@code <qcaret.home>/lib/swt}, verified and never written;
 *   <li>{@code <settings>/cache/swt/<swt version>-<target>} for {@code --settings <dir>}, or with
 *       the portable settings directory: {@code <qcaret.home>} when it holds {@code portable.txt}
 *       or {@code qcaret.conf}, else on Linux {@code <qcaret.home>/bin} when that holds either. A
 *       folder {@link FolderCheck} refuses is passed over, since another account could replace a
 *       library in it;
 *   <li>the per-user cache: {@code ${XDG_CACHE_HOME:-~/.cache}/qcaret/swt} on Linux, {@code
 *       %LOCALAPPDATA%\QCaret\cache\swt} on Windows, {@code
 *       ~/Library/Caches/io.github.ajdailey.qcaret/swt} on macOS, each with a {@code <swt
 *       version>-<target>} child.
 * </ol>
 *
 * @param dir the natives directory
 * @param writable false for a bundle directory
 */
record NativesLocation(Path dir, boolean writable) {
  /**
   * Resolves the location.
   *
   * @param home {@code qcaret.home}
   * @param settings the validated {@code --settings} directory, or null
   * @param target the running target
   * @param swtVersion the SWT version from the index
   * @param env the process environment
   * @param userHome the {@code user.home} property
   * @param check checks the {@code --settings} or portable folder
   * @return the location
   * @throws ReflectiveOperationException when the check cannot run
   */
  static NativesLocation resolve(
      Path home,
      Path settings,
      Target target,
      String swtVersion,
      Map<String, String> env,
      String userHome,
      FolderCheck check)
      throws ReflectiveOperationException {
    Path bundled = home.resolve("lib").resolve("swt");
    if (Files.isDirectory(bundled)) {
      return new NativesLocation(bundled, false);
    }
    String leaf = swtVersion + "-" + target.id();
    Path folder = settings != null ? settings : portable(home, target);
    if (folder != null && check.accepts(folder)) {
      return new NativesLocation(folder.resolve("cache").resolve("swt").resolve(leaf), true);
    }
    return new NativesLocation(userCache(target, env, userHome).resolve(leaf), true);
  }

  /**
   * Returns the portable settings directory: {@code <home>} when it holds {@code portable.txt} or
   * {@code qcaret.conf}, else on Linux {@code <home>/bin} when that holds either; null otherwise.
   * Follows {@code SettingsLocation}, which this module does not depend on.
   */
  private static Path portable(Path home, Target target) {
    if (marks(home)) {
      return home;
    }
    if (!target.isWindows() && !target.isMac()) {
      Path bin = home.resolve("bin");
      if (marks(bin)) {
        return bin;
      }
    }
    return null;
  }

  private static boolean marks(Path dir) {
    return Files.isRegularFile(dir.resolve("portable.txt"))
        || Files.isRegularFile(dir.resolve("qcaret.conf"));
  }

  private static Path userCache(Target target, Map<String, String> env, String userHome) {
    Path home = Path.of(userHome);
    if (target.isWindows()) {
      Path local = absolute(windowsVariable(env, "LOCALAPPDATA"));
      if (local == null) {
        local = home.resolve("AppData").resolve("Local");
      }
      return local.resolve("QCaret").resolve("cache").resolve("swt");
    }
    if (target.isMac()) {
      return home.resolve("Library")
          .resolve("Caches")
          .resolve("io.github.ajdailey.qcaret")
          .resolve("swt");
    }
    Path xdg = absolute(env.get("XDG_CACHE_HOME"));
    if (xdg == null) {
      xdg = home.resolve(".cache");
    }
    return xdg.resolve("qcaret").resolve("swt");
  }

  /**
   * Returns a Windows environment variable, matching its name ignoring case as Windows does; the
   * {@link System#getenv()} map compares names exactly. Follows {@code EnvPaths.windows}.
   */
  private static String windowsVariable(Map<String, String> env, String name) {
    String value = env.get(name);
    if (value != null) {
      return value;
    }
    for (Map.Entry<String, String> entry : env.entrySet()) {
      String key = entry.getKey();
      if (key.length() == name.length() && key.regionMatches(true, 0, name, 0, name.length())) {
        return entry.getValue();
      }
    }
    return null;
  }

  /** Returns the value as a path when it is a non-empty absolute path, else null. */
  private static Path absolute(String value) {
    if (value == null || value.isEmpty() || value.indexOf('\0') >= 0) {
      return null;
    }
    try {
      Path path = Path.of(value);
      return path.isAbsolute() ? path.normalize() : null;
    } catch (InvalidPathException e) {
      return null;
    }
  }
}
