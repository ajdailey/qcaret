package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.ui.swt.platform.SystemPrograms;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Records each launch and starts no program: {@link #launch} returns false, so the callers' failure
 * notices run.
 */
public final class RecordingPrograms implements SystemPrograms {
  /** The targets in call order. */
  public final List<String> launched = new CopyOnWriteArrayList<String>();

  @Override
  public boolean launch(String target) {
    launched.add(target);
    return false;
  }
}
