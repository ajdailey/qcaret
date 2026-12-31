package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.eclipse.swt.browser.WindowEvent;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** SWT's Edge refuses the window for {@code required} with no browser. */
@Tag("swt")
class NewWindowRefusalTest {
  @Test
  void theWindowIsRefused() {
    Display display = new Display();
    try {
      WindowEvent event = new WindowEvent(new Shell(display));
      new NewWindowRefusal().open(event);
      assertTrue(event.required);
      assertNull(event.browser);
    } finally {
      display.dispose();
    }
  }
}
