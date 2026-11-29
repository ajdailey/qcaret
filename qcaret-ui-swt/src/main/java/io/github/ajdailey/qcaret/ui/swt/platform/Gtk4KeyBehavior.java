package io.github.ajdailey.qcaret.ui.swt.platform;

import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.KeyTarget;
import io.github.ajdailey.qcaret.app.command.Keymap;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;

/**
 * Keys on GTK 4: the filter runs the accelerators too, before the focused control, and Shift+F10
 * opens a context menu, which SWT connects only on GTK 3 ({@code popup-menu}).
 */
final class Gtk4KeyBehavior extends Gtk3KeyBehavior {
  @Override
  public KeyTarget windowTarget(Keymap keymap, KeyStroke stroke, Control focus) {
    return keymap.macros().windowBindingTarget(stroke);
  }

  @Override
  public void hookMenuKey(final Control control) {
    control.addListener(
        SWT.KeyDown,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (!event.doit
                || event.keyCode != SWT.F10
                || (event.stateMask & SWT.MODIFIER_MASK) != SWT.SHIFT) {
              return;
            }
            event.doit = false;
            Point at = control.toDisplay(0, 0);
            Event detect = new Event();
            detect.x = at.x;
            detect.y = at.y;
            detect.detail = SWT.MENU_KEYBOARD;
            control.notifyListeners(SWT.MenuDetect, detect);
            if (control.isDisposed() || !detect.doit) {
              return;
            }
            Menu menu = control.getMenu();
            if (menu != null && !menu.isDisposed()) {
              menu.setLocation(detect.x, detect.y);
              menu.setVisible(true);
            }
          }
        });
  }
}
