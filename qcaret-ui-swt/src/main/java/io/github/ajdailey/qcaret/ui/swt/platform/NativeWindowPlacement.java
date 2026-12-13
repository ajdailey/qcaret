package io.github.ajdailey.qcaret.ui.swt.platform;

import java.util.List;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Shell;

/** Placement on cocoa: the computed trim, and the position applied. */
class NativeWindowPlacement implements WindowPlacement {
  @Override
  public void place(Shell shell, Placer placer) {
    Rectangle trim = shell.computeTrim(0, 0, 100, 100);
    placer.place(trim.width - 100, trim.height - 100, positioned());
  }

  @Override
  public void afterOpen(Shell shell, boolean maximized, Point size) {}

  /**
   * Reports whether the window system takes a position; read at each placement.
   *
   * @return true
   */
  boolean positioned() {
    return true;
  }

  @Override
  public void restore(Shell shell, Shell source) {
    shell.setBounds(source.getBounds());
  }

  @Override
  public void openInPlace(Shell shell, Shell source) {
    shell.open();
  }

  @Override
  public void restack(List<Shell> topFirst) {}

  @Override
  public void redrawFrame(Shell shell) {}
}
