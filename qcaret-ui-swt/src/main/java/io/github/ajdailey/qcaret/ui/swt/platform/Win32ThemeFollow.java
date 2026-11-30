package io.github.ajdailey.qcaret.ui.swt.platform;

import io.github.ajdailey.qcaret.app.theme.ThemeController;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Link;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Slider;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Tree;

/**
 * The theme on win32: native controls read {@code setDarkThemePreferred} only when created, so it
 * is set before the first Shell, under the system theme from the system setting at start, and a
 * change of side sets it again, flushes the menu theme ({@link Win32MenuThemes}), turns every open
 * shell's title bar ({@link Win32TitleBars}), gives the main windows' sliders, trees, tables and
 * scrolled editors the new side's theme ({@link Win32FieldTheme#follow}), recolors or replaces each
 * open dialog of the other side ({@link Win32DialogColors#switched}) and rebuilds the main windows.
 * Scroll bars and dialogs change at once, so they match a window that waits for its rebuild.
 */
final class Win32ThemeFollow implements ThemeFollow {
  private final Display display;

  Win32ThemeFollow(Display display) {
    this.display = display;
  }

  @Override
  public boolean start(ThemeMode mode) {
    return NativeTheme.set(
        display, ThemeController.resolve(mode, Display.isSystemDarkTheme()).dark());
  }

  @Override
  public void watch(boolean dark, UiDispatcher timers, Runnable refresh) {
    NativeTheme.poll(display, timers, refresh);
  }

  @Override
  public void systemChanged(boolean dark) {}

  @Override
  public void preferDark(boolean dark) {}

  @Override
  public void showOnWindows(boolean dark, WindowRebuild windows) {
    if (dark != DialogColors.nativeDark(display)) {
      NativeTheme.set(display, dark);
      Win32MenuThemes.flush(display, dark);
      Win32TitleBars.follow(display, dark);
      for (Shell shell : display.getShells()) {
        if (!shell.isDisposed() && !Win32DialogColors.INSTANCE.dialog(shell)) {
          scrollBars(shell, dark);
        }
      }
      Win32DialogColors.INSTANCE.switched(display);
      windows.rebuild();
    }
  }

  /** Themes every slider, tree, table and scrolled {@link StyledText} under a control. */
  private static void scrollBars(Control control, boolean dark) {
    if (control instanceof Slider
        || control instanceof Tree
        || control instanceof Table
        || control instanceof StyledText
            && (control.getStyle() & (SWT.H_SCROLL | SWT.V_SCROLL)) != 0) {
      Win32FieldTheme.follow(control, dark);
    }
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        if (!(child instanceof Shell)) {
          scrollBars(child, dark);
        }
      }
    }
  }

  @Override
  public void settingsChanged() {}

  @Override
  public void colorLink(Link link) {}
}
