package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.document.Document;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Tab moves between the windows of a {@link WindowSet} and the listeners that run after each one.
 * The contract is on {@link WindowSet#moveDocument}. Confined to the UI thread.
 */
final class TabTransfer {
  private final WindowSet set;
  private final UiDispatcher ui;
  private final List<Runnable> moveListeners = new ArrayList<Runnable>();

  /**
   * Creates the moves over a set.
   *
   * @param set the windows
   * @param ui the route onto the UI thread
   */
  TabTransfer(WindowSet set, UiDispatcher ui) {
    this.set = set;
    this.ui = ui;
  }

  /**
   * See {@link WindowSet#moveDocument}.
   *
   * @param lastTabRule true to apply {@link LastTab} to a source the move leaves without a tab;
   *     false for a source that is closing
   */
  ApplicationController moveDocument(
      final ApplicationController source,
      Document document,
      ApplicationController target,
      WindowSet.Placement placement,
      boolean lastTabRule) {
    List<ApplicationController> windows = set.windows();
    if (set.isQuitting()
        || target == source
        || !windows.contains(source)
        || !source.documents().isOpen(document)
        || (target != null && !windows.contains(target))) {
      return null;
    }
    String name = source.documents().nameOf(document);
    if (!source.documents().canMove(document)) {
      source.showNotice(UiText.NOTICE_MOVE_BUSY.format(name));
      return null;
    }
    Path path = source.documents().pathOf(document);
    if (target != null && path != null && target.documents().documentAt(path) != null) {
      source.showNotice(UiText.NOTICE_MOVE_SHOWN.format(name));
      return null;
    }
    ApplicationController destination = target;
    if (destination == null) {
      destination = openFor(source, placement, lastTabRule);
      if (destination == null) {
        return null;
      }
    }
    source.documents().moveTo(document, destination.documents(), placement.index());
    if (target != null) {
      set.activated(target);
      target.toFront();
    }
    for (Runnable listener : new ArrayList<Runnable>(moveListeners)) {
      listener.run();
    }
    if (lastTabRule && source.documents().count() == 0) {
      ui.asyncExec(
          new Runnable() {
            @Override
            public void run() {
              if (set.windows().contains(source)) {
                source.documents().lastTabMovedOut();
              }
            }
          });
    }
    return destination;
  }

  /**
   * Opens the new window of a move. A window that replaces a source the move closes, with no corner
   * given, takes the source's bounds and maximized state.
   */
  private ApplicationController openFor(
      ApplicationController source, WindowSet.Placement placement, boolean lastTabRule) {
    if (lastTabRule
        && placement.x() == null
        && placement.y() == null
        && source.documents().count() == 1
        && set.settings().current().options().closeWindowWithLastTab()) {
      return set.openWindow(source.windowBounds(), source.windowMaximized());
    }
    return set.openWindow(
        new WindowGeometry.Request(placement.x(), placement.y(), null, null), false);
  }

  /** See {@link WindowSet#addMoveListener}. */
  void addMoveListener(Runnable listener) {
    moveListeners.add(listener);
  }
}
