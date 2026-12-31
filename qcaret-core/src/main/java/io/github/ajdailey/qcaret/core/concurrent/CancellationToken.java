package io.github.ajdailey.qcaret.core.concurrent;

import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Cancellation flag for one operation. Workers check it at their own granularity. {@link #step}
 * counts what the operation got done, so a waiter can tell a slow one from one that hangs.
 */
public final class CancellationToken {
  private final AtomicLong steps = new AtomicLong();
  private volatile boolean canceled;

  /** Sets the flag; later checks fail. */
  public void cancel() {
    canceled = true;
  }

  /**
   * Reports the flag.
   *
   * @return true once {@link #cancel} has run
   */
  public boolean isCanceled() {
    return canceled;
  }

  /** Counts a step of the operation, such as one write to a file. */
  public void step() {
    steps.incrementAndGet();
  }

  /**
   * Returns the steps counted.
   *
   * @return the count
   */
  public long steps() {
    return steps.get();
  }

  /**
   * Throws once canceled.
   *
   * @throws CancellationException after {@link #cancel}
   */
  public void check() {
    if (canceled) {
      throw new CancellationException("Operation canceled");
    }
  }
}
