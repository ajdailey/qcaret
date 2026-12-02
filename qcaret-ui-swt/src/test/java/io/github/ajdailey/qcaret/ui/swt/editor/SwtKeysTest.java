package io.github.ajdailey.qcaret.ui.swt.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.ShortcutOverrides;
import java.util.List;
import org.eclipse.swt.SWT;
import org.junit.jupiter.api.Test;

/** {@link SwtKeys} against a keymap off macOS, where Ctrl is {@code SWT.MOD1}. */
class SwtKeysTest {
  /**
   * A {@code Control+S} key in {@code qcaret.conf}, as macOS writes it, read off macOS: Ctrl+S
   * pressed there is {@code Mod+S}, which must run the command, and the menu accelerator must hold
   * Ctrl. {@code SWT.MOD4} is 0 off macOS, so an unfolded {@code CONTROL} gives the bare key.
   */
  @Test
  void aControlKeyReadOffMacOsRunsOnCtrlAndKeepsCtrlInTheAccelerator() {
    Keymap keymap =
        Keymap.defaults(false)
            .withOverrides(
                ShortcutOverrides.NONE.with(CommandId.SAVE, List.of(KeyStroke.parse("Control+S"))));
    KeyStroke pressed = SwtKeys.stroke(SWT.MOD1, 's', (char) 0x13);
    assertEquals(new KeyStroke(KeyStroke.PRIMARY, 's'), pressed);
    assertEquals(CommandId.SAVE, keymap.windowBinding(pressed));
    assertEquals(SWT.MOD1 | 'S', SwtKeys.accelerator(keymap.accelerator(CommandId.SAVE)));
  }
}
