package io.github.ajdailey.qcaret.app.search;

import io.github.ajdailey.qcaret.core.text.LogText;
import java.io.IOException;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Logs a replace backup or run that could not be read or deleted, while the others go on. */
public final class BackupsLeftOut implements Consumer<IOException> {
  private static final Logger LOG = LoggerFactory.getLogger(BackupsLeftOut.class);

  @Override
  public void accept(IOException failure) {
    LOG.warn("A replace backup is left out: {}", LogText.reason(failure));
  }
}
