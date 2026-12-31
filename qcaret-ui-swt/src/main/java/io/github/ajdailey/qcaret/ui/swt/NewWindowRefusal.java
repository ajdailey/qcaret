package io.github.ajdailey.qcaret.ui.swt;

import org.eclipse.swt.browser.OpenWindowListener;
import org.eclipse.swt.browser.WindowEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Refuses every window a page of the Browser preview asks for: a Ctrl, Shift or middle click, a
 * form or the engine's own context menu. SWT's Edge opens a WebView2 window, which no {@code
 * LocationListener} sees, unless a listener sets {@code required}. SWT gives no address, so none
 * can be asked about.
 */
final class NewWindowRefusal implements OpenWindowListener {
  private static final Logger LOG = LoggerFactory.getLogger(NewWindowRefusal.class);

  @Override
  public void open(WindowEvent event) {
    event.required = true;
    event.browser = null;
    LOG.debug("Markdown preview refused a new window");
  }
}
