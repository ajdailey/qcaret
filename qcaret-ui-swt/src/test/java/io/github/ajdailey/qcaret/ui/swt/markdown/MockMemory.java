package io.github.ajdailey.qcaret.ui.swt.markdown;

import io.github.ajdailey.qcaret.app.view.PictureMemory;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Heap for pictures up to a limit.
 *
 * @param limit bytes
 * @param reserved what is reserved now
 */
record MockMemory(long limit, AtomicLong reserved) implements PictureMemory {
  MockMemory(long limit) {
    this(limit, new AtomicLong());
  }

  @Override
  public boolean reserve(long bytes) {
    if (reserved.get() + bytes > limit) {
      return false;
    }
    reserved.addAndGet(bytes);
    return true;
  }

  @Override
  public void release(long bytes) {
    reserved.addAndGet(-bytes);
  }
}
