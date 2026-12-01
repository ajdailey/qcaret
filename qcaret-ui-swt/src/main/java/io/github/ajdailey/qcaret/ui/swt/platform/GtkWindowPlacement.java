package io.github.ajdailey.qcaret.ui.swt.platform;

import java.util.List;
import org.eclipse.swt.widgets.Shell;

/**
 * Placement on GTK 3: the computed trim; the position is skipped under Wayland ({@link
 * PlatformTraits#GDK_BACKEND}).
 */
final class GtkWindowPlacement extends NativeWindowPlacement {
  @Override
  public void afterOpen(Shell shell, boolean maximized) {}

  @Override
  boolean positioned() {
    return !"wayland".equals(System.getProperty(PlatformTraits.GDK_BACKEND));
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
