package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.config.Options;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.view.StartFolders;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.Map;

/**
 * Picks the folder a file or folder dialog of any window is to start in; {@link StartFolder} then
 * looks at it. The last folder of save dialogs is the setting {@code save.directory}, the others
 * last for the run. Reads no disk. Confined to the UI thread.
 */
final class DialogFolders {
  private final Settings settings;
  private final Map<StartFolders.Kind, Path> last =
      new EnumMap<StartFolders.Kind, Path>(StartFolders.Kind.class);

  DialogFolders(Settings settings) {
    this.settings = settings;
  }

  /**
   * Returns the first there is of the dialog's own folder, the last one of its kind, the shown
   * file's and the last one an open dialog ended in.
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
    Path same = kind == StartFolders.Kind.SAVE ? saved() : last.get(kind);
    if (same != null) {
      return same;
    }
    return shown == null ? last.get(StartFolders.Kind.OPEN) : shown;
  }

  /** Records the folder a dialog ended in; null records nothing. */
  void chose(StartFolders.Kind kind, Path folder) {
    if (folder == null) {
      return;
    }
    if (kind != StartFolders.Kind.SAVE) {
      last.put(kind, folder);
      return;
    }
    String text = folder.toString();
    Preferences current = settings.current();
    if (Options.validFolder(text) && !text.equals(current.state().saveDirectory())) {
      settings.set(current.withState(current.state().withSaveDirectory(text)));
    }
  }

  private Path saved() {
    String text = settings.current().state().saveDirectory();
    try {
      return text.isEmpty() ? null : Path.of(text);
    } catch (InvalidPathException e) {
      return null;
    }
  }
}
