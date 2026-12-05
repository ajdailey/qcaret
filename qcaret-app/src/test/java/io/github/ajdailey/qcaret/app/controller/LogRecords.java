package io.github.ajdailey.qcaret.app.controller;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

/** The records one class logs while open; close removes the capture. */
final class LogRecords implements AutoCloseable {
  private final List<LogRecord> records = Collections.synchronizedList(new ArrayList<LogRecord>());
  private final Logger logger;
  private final Handler capture =
      new Handler() {
        @Override
        public void publish(LogRecord entry) {
          records.add(entry);
        }

        @Override
        public void flush() {}

        @Override
        public void close() {}
      };

  LogRecords(Class<?> source) {
    logger = Logger.getLogger(source.getName());
    logger.addHandler(capture);
  }

  /**
   * Returns the messages logged at one level.
   *
   * @param level the level
   * @return in logging order
   */
  List<String> at(Level level) {
    List<String> messages = new ArrayList<String>();
    synchronized (records) {
      for (LogRecord entry : records) {
        if (entry.getLevel().equals(level)) {
          messages.add(entry.getMessage());
        }
      }
    }
    return messages;
  }

  @Override
  public void close() {
    logger.removeHandler(capture);
  }
}
