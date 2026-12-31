package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.MainView;
import java.nio.file.Path;
import java.util.function.Consumer;

/** Asks for the file that Save As, Save a Copy As or Export as HTML writes a document to. */
final class SaveTargets {
  private SaveTargets() {}

  /**
   * Asks for a file in the document's folder. The save takes the text the tab holds afterwards; a
   * notice says so when a reload replaced it while the dialog was open.
   *
   * @param view shows the dialog
   * @param d the document
   * @param name the proposed name
   * @param chosen receives the file, or null when none was chosen
   */
  static void ask(
      final MainView view, final OpenDocument d, String name, final Consumer<Path> chosen) {
    final int reloads = d.file.textReloads;
    view.chooseSaveTarget(
        d.file.path == null ? null : d.file.path.getParent(),
        name,
        new Consumer<Path>() {
          @Override
          public void accept(Path target) {
            if (target != null && !d.closed && d.file.textReloads != reloads) {
              view.queueNotice(UiText.SAVE_RELOADED.format(d.name()));
            }
            chosen.accept(target);
          }
        });
  }
}
