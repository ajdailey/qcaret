package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.config.Options;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.UiState;
import io.github.ajdailey.qcaret.app.view.StartFolders;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Picks the folder a file or folder dialog of any window is to start in; {@link StartFolder} then
 * looks at it. The last folders of open and save dialogs are the settings {@code open.directory}
 * and {@code save.directory}; the last one a folder dialog chose lasts for the run. Reads no disk.
 * Confined to the UI thread.
 */
final class DialogFolders {
  private final Settings settings;
  private Path chosen;

  DialogFolders(Settings settings) {
    this.settings = settings;
  }

  /**
   * Returns the first there is of the dialog's own folder, the last one of its kind, the shown
   * file's, the last one of an open dialog and the last one of a save dialog.
   *
   * @param kind the dialog's kind
   * @param own the dialog's own folder, or null
   * @param shown the folder of the shown file, or null
   * @return the folder, or null for the home folder
   */
  Path start(StartFolders.Kind kind, Path own, Path shown) {
    if (own != null) {
      return own;
    }
    UiState state = settings.current().state();
    Path opened = path(state.openDirectory());
    Path saved = path(state.saveDirectory());
    Path same =
        switch (kind) {
          case OPEN -> opened;
          case SAVE -> saved;
          case FOLDER -> chosen;
        };
    if (same != null) {
      return same;
    }
    if (shown != null) {
      return shown;
    }
    return opened == null ? saved : opened;
  }

  /** Records the folder a dialog ended in; null records nothing. */
  void chose(StartFolders.Kind kind, Path folder) {
    if (folder == null) {
      return;
    }
    if (kind == StartFolders.Kind.FOLDER) {
      chosen = folder;
      return;
    }
    String text = folder.toString();
    if (!Options.validFolder(text)) {
      return;
    }
    Preferences current = settings.current();
    UiState state = current.state();
    UiState next =
        kind == StartFolders.Kind.SAVE
            ? state.withSaveDirectory(text)
            : state.withOpenDirectory(text);
    if (!next.equals(state)) {
      settings.set(current.withState(next));
    }
  }

  private static Path path(String text) {
    try {
      return text.isEmpty() ? null : Path.of(text);
    } catch (InvalidPathException e) {
      return null;
    }
  }
}
