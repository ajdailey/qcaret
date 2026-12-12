package io.github.ajdailey.qcaret.app.controller;

import java.util.List;

/**
 * The untitled document an opened file replaces: when a tab from an open request lands in a window
 * whose only other tab is pristine (untitled, empty and not dirty), that tab closes. A restore, a
 * tab move and New leave it open.
 */
final class PristineUntitled {
  private PristineUntitled() {}

  /**
   * Reports whether a document is untitled, has no text and has no unsaved changes.
   *
   * @param d the document
   * @return true for a pristine untitled document
   */
  static boolean pristine(OpenDocument d) {
    return d.file.path == null && !d.document.isDirty() && d.document.text().length() == 0;
  }

  /**
   * Returns the tab a landed tab replaces.
   *
   * @param documents the window's tabs, the landed one included
   * @param landed the tab an open request landed in
   * @return the window's only other tab when it is pristine, else null
   */
  static OpenDocument replacedBy(List<OpenDocument> documents, OpenDocument landed) {
    if (documents.size() != 2 || !documents.contains(landed)) {
      return null;
    }
    OpenDocument other = documents.get(0) == landed ? documents.get(1) : documents.get(0);
    return pristine(other) ? other : null;
  }
}
