package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.MainView;

/**
 * The notice that a saved Browser renderer that cannot run shows Basic ({@link
 * UiText#MARKDOWN_BROWSER_FALLBACK}), posted at most once per window. Confined to the UI thread.
 */
final class BrowserFallbackNotice {
  private final MainView view;
  private boolean posted;

  BrowserFallbackNotice(MainView view) {
    this.view = view;
  }

  /** Shows the notice at once, for the user's mode change, unless the window posted it already. */
  void show() {
    if (!posted) {
      posted = true;
      view.showNotice(UiText.MARKDOWN_BROWSER_FALLBACK.text());
    }
  }

  /** Queues the notice, for a render no user action asked for, unless the window posted it. */
  void queue() {
    if (!posted) {
      posted = true;
      view.queueNotice(UiText.MARKDOWN_BROWSER_FALLBACK.text());
    }
  }
}
