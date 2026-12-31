package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import java.util.function.Consumer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;

/**
 * Shows a line in a dialog's message label. A dialog too low for the wrapped line grows to the
 * height it needs. A closed dialog shows nothing.
 */
record MessageLine(Label label) implements Consumer<String> {
  @Override
  public void accept(String text) {
    if (label.isDisposed()) {
      return;
    }
    label.setText(Mnemonics.literal(text));
    Shell shell = label.getShell();
    Point size = shell.getSize();
    int needed = shell.computeSize(size.x, SWT.DEFAULT).y;
    if (!text.isEmpty() && needed > size.y) {
      shell.setSize(size.x, needed);
    }
    shell.layout(true, true);
  }
}
