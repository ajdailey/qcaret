package io.github.ajdailey.qcaret.app.view;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Finds the folder a file or folder dialog can start in without blocking the UI thread. */
public interface StartFolders {
  /** What a dialog asks for. */
  enum Kind {
    /** Files to read. */
    OPEN,
    /** A file to write for the selected tab: no dialog opens once another tab is selected. */
    SAVE,
    /** A folder. */
    FOLDER
  }

  /**
   * Opens a dialog once its folder answered. A folder that is gone gives the home folder, one that
   * does not answer too, after a notice. Call on the UI thread.
   *
   * @param folder the dialog's own folder, or null for the last one of its kind, the shown file's,
   *     the last one files were opened from, the last one of a save or the home folder, in this
   *     order
   * @param kind what the dialog asks for
   * @param covered reports whether another dialog has opened since the call, and with it that the
   *     user went on: this one then does not open
   * @param notice shows a line in the window that asks; called before {@code open} or {@code
   *     dropped}
   * @param open opens the dialog in the folder given
   * @param dropped runs instead when no dialog opens: another one waits or shows, the tab was left
   *     or the window closes
   */
  void ask(
      Path folder,
      Kind kind,
      BooleanSupplier covered,
      Consumer<String> notice,
      Consumer<Path> open,
      Runnable dropped);
}
