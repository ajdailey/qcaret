package io.github.ajdailey.qcaret.app.ipc;

import java.io.IOException;

/**
 * A handoff failure no successor can fix: the user name does not resolve, {@code USERPROFILE} is
 * not an absolute path, or the profile directory's ACL cannot be read. The endpoint check fails the
 * same way on every attempt, so neither the client nor the launcher waits after it. The message
 * names the failed step.
 */
public final class HandoffConfigurationException extends IOException {
  private static final long serialVersionUID = 1L;

  /**
   * Creates the failure.
   *
   * @param message the failed step and its exception
   */
  HandoffConfigurationException(String message) {
    super(message);
  }
}
