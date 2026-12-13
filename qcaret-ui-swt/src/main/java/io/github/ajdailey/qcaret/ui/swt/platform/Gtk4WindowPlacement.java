package io.github.ajdailey.qcaret.ui.swt.platform;

import java.util.List;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Shell;

/**
 * Placement on GTK 4: the computed trim with no position, which SWT cannot set there, and a
 * maximize repeated after {@code open}, since GTK 4 drops one requested before the shell maps.
 */
final class Gtk4WindowPlacement extends NativeWindowPlacement {
  @Override
  public void afterOpen(Shell shell, boolean maximized, Point size) {
    if (maximized && !shell.getMaximized()) {
      shell.setMaximized(true);
    }
  }

  @Override
  boolean positioned() {
    return false;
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
