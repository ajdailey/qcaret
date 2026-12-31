package io.github.ajdailey.qcaret.app.controller;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** A hook that holds each worker reaching it until {@link #release}: a drive without an answer. */
final class HeldReads implements Runnable {
  private final CountDownLatch reached = new CountDownLatch(1);
  private final CountDownLatch released = new CountDownLatch(1);

  @Override
  public void run() {
    reached.countDown();
    try {
      released.await(120, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Reports whether a worker reached the hook. */
  boolean holding() {
    return reached.getCount() == 0;
  }

  /** Lets every held and later read go on. */
  void release() {
    released.countDown();
  }
}
