package io.github.ajdailey.qcaret.ui.swt;

import org.eclipse.swt.SWT;
import org.eclipse.swt.browser.Browser;
import org.eclipse.swt.widgets.Composite;

/** Creates a browser control. */
interface BrowserFactory {
  /** Creates an SWT {@link Browser} with no style bits. */
  BrowserFactory BROWSER =
      new BrowserFactory() {
        @Override
        public Browser create(Composite parent) {
          return new Browser(parent, SWT.NONE);
        }
      };

  /**
   * Creates the control.
   *
   * @param parent the control's parent
   * @return the control
   */
  Browser create(Composite parent);
}
