package io.github.ajdailey.qcaret.app.controller;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * A session window's workspace folder, shown folder, expanded directories and browser visibility
 * while a worker resolves the folders. {@link #current} gives the session file the saved values
 * until then, so a folder on a drive that does not answer stays in the session. What the user chose
 * meanwhile wins. Confined to the UI thread.
 */
final class FolderRestore {
  /**
   * The folder values of a session window.
   *
   * @param workspace the workspace folder, empty for none
   * @param browsed the folder the browser shows instead, empty for none
   * @param browser true when the browser shows
   * @param expanded the expanded directories, parents first
   */
  record Folders(String workspace, String browsed, boolean browser, List<String> expanded) {}

  private final WorkspaceController workspace;
  private final Folders saved;
  private final boolean shownBefore;

  /**
   * Starts the restore.
   *
   * @param workspace the window's workspace
   * @param saved the session's values
   */
  FolderRestore(WorkspaceController workspace, Folders saved) {
    this.workspace = workspace;
    this.saved = saved;
    this.shownBefore = workspace.shown();
  }

  /** Returns a window's values as they stand, without a restore. */
  static Folders live(WorkspaceController workspace) {
    Path root = workspace.root();
    Path browsed = workspace.listings().browsed();
    return new Folders(
        root == null ? "" : root.toString(),
        browsed == null ? "" : browsed.toString(),
        workspace.shown(),
        workspace.listings().expandedDirectories());
  }

  /** Returns the values the session file keeps while the folders are not resolved. */
  Folders current() {
    Folders live = live(workspace);
    if (!live.workspace().isEmpty()) {
      return live;
    }
    if (!live.browsed().isEmpty()) {
      return new Folders(saved.workspace(), live.browsed(), browser(), live.expanded());
    }
    return new Folders(saved.workspace(), saved.browsed(), browser(), saved.expanded());
  }

  /** The saved visibility, or the one the user switched to. */
  private boolean browser() {
    return workspace.shown() == shownBefore ? saved.browser() : workspace.shown();
  }

  /**
   * Puts the resolved folders back, apart from what the user chose meanwhile.
   *
   * @param real the workspace folder's real path, or null when it is gone
   * @param browsed the real path of the folder the browser showed instead, or null
   */
  void resolved(Path real, Path browsed) {
    if (workspace.root() != null) {
      return;
    }
    Path chosen = workspace.listings().browsed();
    if (chosen != null) {
      workspace.restored(real, chosen, browser(), List.of());
      return;
    }
    List<Path> expanded = new ArrayList<Path>();
    for (String directory : saved.expanded()) {
      expanded.add(Path.of(directory));
    }
    workspace.restored(real, browsed, browser(), expanded);
  }
}
