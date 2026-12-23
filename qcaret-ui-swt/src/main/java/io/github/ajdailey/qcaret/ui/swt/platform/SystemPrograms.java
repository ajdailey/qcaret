package io.github.ajdailey.qcaret.ui.swt.platform;

/**
 * Starts desktop programs: the application the system associates with a file, folder or web
 * address. Every desktop launch in the views goes through the instance the window is built with.
 */
public interface SystemPrograms {
  /** The desktop's programs, through SWT's program registry. */
  SystemPrograms DESKTOP = new SwtSystemPrograms();

  /**
   * Opens a file, folder or web address in the application the system associates with it.
   *
   * @param target the path or address
   * @return false when no application took it
   */
  boolean launch(String target);
}
