package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.Rgb;
import io.github.ajdailey.qcaret.app.theme.TokenRole;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.custom.StyleRange;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.RGB;

/** States a screenshot test polls for before it captures the main window. */
final class ShotStates {
  private ShotStates() {}

  /**
   * Returns a condition that holds once the grammars are loaded and a visible row of the active
   * editor carries a token role's color from the window's palette, so a capture shows the file's
   * grammar and its highlighting rather than Plain Text.
   *
   * @param controller loads the grammars
   * @param window shows the active editor
   * @return the condition, to poll on the UI thread
   */
  static BooleanSupplier highlighted(
      final ApplicationController controller, final MainWindow window) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return controller.grammars().set() != null && painted(window);
      }
    };
  }

  private static boolean painted(MainWindow window) {
    EditorPane pane = window.activeEditor();
    if (pane == null) {
      return false;
    }
    Palette palette = window.palette();
    Set<RGB> roles = new HashSet<RGB>();
    for (TokenRole role : TokenRole.values()) {
      Rgb color = palette.style(role).foreground();
      if (!color.equals(palette.text())) {
        roles.add(new RGB(color.red(), color.green(), color.blue()));
      }
    }
    StyledText text = pane.text();
    int top = text.getTopIndex();
    int last =
        Math.min(text.getLineCount() - 1, top + text.getClientArea().height / text.getLineHeight());
    for (int row = top; row <= last; row++) {
      for (StyleRange style : pane.rowStyles(row)) {
        if (style.foreground != null && roles.contains(style.foreground.getRGB())) {
          return true;
        }
      }
    }
    return false;
  }
}
