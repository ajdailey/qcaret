package io.github.ajdailey.qcaret.ui.swt.platform;

import org.eclipse.swt.program.Program;

/** Launches through SWT's {@link Program}. */
final class SwtSystemPrograms implements SystemPrograms {
  @Override
  public boolean launch(String target) {
    return Program.launch(target);
  }
}
