package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.session.Session;
import java.util.function.Consumer;

/** Restores one session tab of a window whose file answers in time. */
final class Restores {
  private Restores() {}

  static void restore(
      DocumentController documents, Session.Tab tab, Consumer<String> failed, Runnable done) {
    documents.restore(
        tab,
        documents.opener().patience(),
        failed,
        new Runnable() {
          @Override
          public void run() {
            throw new AssertionError("late");
          }
        },
        done);
  }
}
