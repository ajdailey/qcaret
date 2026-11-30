package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.platform.AccessibleName;
import java.util.List;

/**
 * The accessible names of a tab's editor views: the tab title for one view, and for a split the
 * title with the view's place, top and bottom or left and right, so a screen reader tells the
 * halves apart. Call on the UI thread.
 */
final class ViewNames {
  private ViewNames() {}

  /**
   * Names each view whose {@code StyledText} carries an {@link AccessibleName}.
   *
   * @param panes the tab's views in sash order
   * @param title the tab title
   * @param sideBySide true when the views sit side by side
   */
  static void apply(List<EditorPane> panes, String title, boolean sideBySide) {
    for (int i = 0; i < panes.size(); i++) {
      EditorPane pane = panes.get(i);
      AccessibleName name = pane.text().isDisposed() ? null : AccessibleName.of(pane.text());
      if (name != null) {
        name.set(name(title, panes.size(), i, sideBySide));
      }
    }
  }

  /**
   * Returns a view's accessible name.
   *
   * @param title the tab title
   * @param count the tab's view count
   * @param index the view's index in sash order
   * @param sideBySide true when the views sit side by side
   * @return the title alone for one view, else the title and the view's place
   */
  static String name(String title, int count, int index, boolean sideBySide) {
    if (count < 2) {
      return title;
    }
    UiText place;
    if (sideBySide) {
      place = index == 0 ? UiText.ACCESSIBLE_VIEW_LEFT : UiText.ACCESSIBLE_VIEW_RIGHT;
    } else {
      place = index == 0 ? UiText.ACCESSIBLE_VIEW_TOP : UiText.ACCESSIBLE_VIEW_BOTTOM;
    }
    return place.format(title);
  }
}
