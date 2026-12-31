package io.github.ajdailey.qcaret.launcher;

import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.os.FileConfinement;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Process-wide settings applied before the Display exists. */
final class PlatformSetup {
  /** The settings directory's cache folder. */
  static final String CACHE = "cache";

  /** The WebView2 folder's name in the cache folder. */
  static final String WEBVIEW2 = "webview2";

  private static final Logger LOG = LoggerFactory.getLogger(PlatformSetup.class);

  private PlatformSetup() {}

  /**
   * Applies the system's {@link FileConfinement}: in explicit and portable mode on Linux, moves
   * {@code user.home} to the settings directory; on Windows, in every mode, creates WebView2's data
   * folder {@code <settings>/cache/webview2} and grants it to the user. A cleared folder logs one
   * INFO line, and a folder that cannot be prepared one WARN. Runs on the main thread before the
   * Display exists.
   *
   * @param os the system
   * @param settings the settings directory
   * @return false when the Browser preview must not use the embedded browser, because its data
   *     folder could not be prepared
   */
  static boolean apply(OsTraits os, SettingsLocation settings) {
    return apply(os.fileConfinement(), settings);
  }

  /**
   * Applies a given confinement as {@link #apply(OsTraits, SettingsLocation)} does.
   *
   * @param confinement the confinement
   * @param settings the settings directory
   * @return the result of {@link FileConfinement#placeBrowserData}
   */
  static boolean apply(FileConfinement confinement, final SettingsLocation settings) {
    confinement.confineHome(settings.perUser(), settings.directory());
    return confinement.placeBrowserData(
        new FileConfinement.BrowserData() {
          @Override
          public Path folder() throws IOException {
            Path folder = SafePaths.child(SafePaths.child(settings.directory(), CACHE), WEBVIEW2);
            SafePaths.settingsDirectory(folder);
            if (SafePaths.passesLink(settings.directory(), folder)) {
              throw new IOException(folder + " leads through a link");
            }
            return folder;
          }

          @Override
          public void cleared(Path folder) {
            LOG.info(
                "Cleared WebView2 data folder {} to give the user write access",
                LogText.oneLine(folder));
          }

          @Override
          public void failed(String reason) {
            LOG.warn("No WebView2 data folder: {}", LogText.oneLine(reason));
          }
        });
  }
}
