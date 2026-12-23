package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.core.document.Document;
import java.nio.file.Path;

/**
 * The window title for the selected tab, which the view reads through {@link
 * CommandStates#windowTitle}. From a session restore that holds files named at the launch until
 * their open ends, the title stays plain {@link UiText#WINDOW_TITLE}, so it names no tab before the
 * launch's final one; {@link #catchUp} after {@link #release} has the view read the title again.
 * Confined to the UI thread.
 */
final class WindowTitle {
  private final MainView view;
  private boolean held;
  private boolean stale;

  WindowTitle(MainView view) {
    this.view = view;
  }

  /** Keeps the title plain until {@link #release}. */
  void hold() {
    held = true;
  }

  /** Ends the hold; the view shows the plain title until it next reads one. */
  void release() {
    held = false;
  }

  /**
   * Returns the title: the selected document's name with its dirty mark and its path.
   *
   * @param documents the window's documents
   * @return the title, the application's name alone without a document or while held
   */
  String show(DocumentController documents) {
    Document document = documents.activeDocument();
    if (held && document != null) {
      stale = true;
    }
    if (held || document == null) {
      return UiText.WINDOW_TITLE.text();
    }
    stale = false;
    String name =
        document.isDirty()
            ? UiText.TAB_DIRTY.format(documents.activeName())
            : documents.activeName();
    Path path = documents.activePath();
    return path == null
        ? UiText.WINDOW_TITLE_DOCUMENT.format(name)
        : UiText.WINDOW_TITLE_FILE.format(name, path);
  }

  /**
   * Has the view read a title the hold kept plain; does nothing when none was or the hold is on.
   */
  void catchUp() {
    if (stale && !held) {
      stale = false;
      view.documentStateChanged();
    }
  }
}
