package io.github.ajdailey.qcaret.launcher;

import io.github.ajdailey.qcaret.ui.swt.MainWindow;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Passes a browser failure from {@link UiFailures} to the user guide window of every open main
 * window ({@link MainWindow#failGuide}). Confined to the UI thread.
 */
final class GuideFailures implements UiFailures.BrowserFailures {
  private final List<MainWindow> windows = new ArrayList<MainWindow>();

  /**
   * Adds a main window, dropping disposed ones.
   *
   * @param window the window
   */
  void add(MainWindow window) {
    for (Iterator<MainWindow> i = windows.iterator(); i.hasNext(); ) {
      if (i.next().shell().isDisposed()) {
        i.remove();
      }
    }
    windows.add(window);
  }

  @Override
  public void fail(String reason) {
    for (MainWindow window : new ArrayList<MainWindow>(windows)) {
      if (!window.shell().isDisposed()) {
        window.failGuide(reason);
      }
    }
  }
}
