package io.github.ajdailey.qcaret.app.view;

/** What the prompt for a file another program changed says about the document. */
public enum ChangeQuestion {
  /** A check found the change; the document has no unsaved changes. */
  CLEAN,
  /** A check found the change; the document has unsaved changes. */
  EDITED,
  /** A save found the change. */
  SAVE
}
