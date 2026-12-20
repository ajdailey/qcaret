package io.github.ajdailey.qcaret.core.util.os;

import java.io.IOException;
import java.nio.file.Path;

/**
 * Where the toolkit and the embedded browser keep their files, one implementation per system from
 * {@link OsTraits#fileConfinement}. Call before the Display exists.
 *
 * <table>
 *   <caption>Implementation per system</caption>
 *   <tr><th>System</th><th>Class</th><th>Home</th><th>Browser data</th></tr>
 *   <tr><td>Linux</td><td>{@link LinuxFileConfinement}</td><td>the settings directory in
 *       explicit and portable mode</td><td>not placed</td></tr>
 *   <tr><td>Windows</td><td>{@link WindowsFileConfinement}</td><td>kept</td>
 *       <td>{@code <settings>\cache\webview2}, granted to the user</td></tr>
 *   <tr><td>macOS</td><td>{@link MacFileConfinement}</td><td>kept</td><td>not placed</td></tr>
 * </table>
 */
public interface FileConfinement {
  /** The SWT property naming the WebView2 user data folder. */
  String EDGE_DATA_DIR = "org.eclipse.swt.browser.EdgeDataDir";

  /** System property keeping the user's home folder once {@code user.home} moves. */
  String HOME_FOLDER = "qcaret.userHome";

  /**
   * Keeps the files the toolkit writes under {@code user.home} in the settings directory: on Linux,
   * in explicit and portable mode, {@code user.home} becomes the settings directory, so GTK SWT
   * writes its {@code .swt/trims.prefs} there, and {@link #HOME_FOLDER} keeps the first value for
   * the workspace browser's Home.
   *
   * @param perUser true in per-user mode
   * @param settings the settings directory
   */
  void confineHome(boolean perUser, Path settings);

  /**
   * Prepares the WebView2 data folder on Windows, in every mode: sets {@link #EDGE_DATA_DIR} to it
   * and grants the user running QCaret full access to it, inherited by everything inside. WebView2
   * writes the folder as that user even when QCaret runs elevated. Returns true elsewhere without
   * touching {@code data}.
   *
   * @param data names and creates the folder, and receives a clear or a failure
   * @return true when the embedded browser may use the folder; false after {@link
   *     BrowserData#failed}
   */
  boolean placeBrowserData(BrowserData data);

  /** Names the WebView2 data folder and receives a clear of it or a failure to prepare it. */
  interface BrowserData {
    /**
     * Returns the folder, created.
     *
     * @return {@code <settings>/cache/webview2}
     * @throws IOException when the folder cannot be named or created
     */
    Path folder() throws IOException;

    /**
     * Receives notice that the folder's contents were deleted, so WebView2 recreates them writable
     * by the user; called at most once per {@link #placeBrowserData}, and not for an empty folder.
     *
     * @param folder the folder
     */
    void cleared(Path folder);

    /**
     * Receives the reason the folder cannot be used; called at most once per {@link
     * #placeBrowserData}.
     *
     * @param reason the failure, possibly multi-line
     */
    void failed(String reason);
  }
}
