package io.github.ajdailey.qcaret.app.view;

import java.nio.file.Path;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Finds the folder a file or folder dialog can start in without blocking the UI thread. */
public interface StartFolders {
  /**
   * Opens a dialog once its folder answered, else in the home folder after a notice. Call on the UI
   * thread.
   *
   * @param folder the folder, or null for none, which opens at once
   * @param forTab true when the dialog acts on the selected tab: it does not open once another tab
   *     is selected
   * @param covered reports whether another dialog has opened since the call, and with it that the
   *     user went on: this one then does not open
   * @param notice shows a line in the window that asks; called before {@code open}
   * @param open opens the dialog in the folder given
   * @param dropped runs instead when no dialog opens: another one waits or shows, the tab was left
   *     or the window closes
   */
  void ask(
      Path folder,
      boolean forTab,
      BooleanSupplier covered,
      Consumer<String> notice,
      Consumer<Path> open,
      Runnable dropped);
}
