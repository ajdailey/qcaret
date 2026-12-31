package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.core.text.BidiControls;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.util.ArrayList;
import java.util.List;

/**
 * File > Forget Unreachable Files: removes the session entries of every window whose file could not
 * be opened, after a question. An entry that names an unsaved buffer is never among them. Confined
 * to the UI thread.
 */
final class UnreachableFiles {
  /** Most files the question names. */
  static final int MAX_NAMED = 10;

  private final WindowSet set;
  private final MainView view;

  UnreachableFiles(WindowSet set, MainView view) {
    this.set = set;
    this.view = view;
  }

  /** Reports whether the saved session keeps files that could not be opened. */
  boolean any() {
    return !entries().isEmpty();
  }

  private List<UnrestoredTabs.Entry> entries() {
    List<UnrestoredTabs.Entry> entries = new ArrayList<UnrestoredTabs.Entry>();
    for (ApplicationController window : set.windows()) {
      entries.addAll(window.documents().unrestored().unreachable());
    }
    return entries;
  }

  /** Asks, naming the files, and removes the ones asked about; does nothing without any. */
  void forget() {
    final List<UnrestoredTabs.Entry> asked = entries();
    if (asked.isEmpty()) {
      return;
    }
    StringBuilder names = new StringBuilder();
    for (int i = 0; i < Math.min(asked.size(), MAX_NAMED); i++) {
      if (i > 0) {
        names.append('\n');
      }
      names.append(BidiControls.visible(LogText.oneLine(asked.get(i).tab().path())));
    }
    if (asked.size() > MAX_NAMED) {
      names.append('\n').append(UiText.FORGET_MORE.format(asked.size() - MAX_NAMED));
    }
    view.confirm(
        UiText.FORGET_TITLE.text(),
        UiText.FORGET_MESSAGE.format(names),
        UiText.FORGET_BUTTON.text(),
        new Runnable() {
          @Override
          public void run() {
            remove(asked);
          }
        });
  }

  private void remove(List<UnrestoredTabs.Entry> asked) {
    List<UnrestoredTabs.Entry> now = entries();
    for (UnrestoredTabs.Entry entry : asked) {
      // One a tab took over while the question showed is that tab's.
      if (now.contains(entry)) {
        entry.end();
      }
    }
    set.session().saveNow();
    for (ApplicationController window : set.windows()) {
      window.view().documentStateChanged();
    }
  }
}
