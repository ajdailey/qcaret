package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.PictureMemory;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;

/**
 * Takes the pictures' heap from the documents' budget.
 *
 * @param budget the budget
 */
record PictureBudget(MemoryBudget budget) implements PictureMemory {
  @Override
  public boolean reserve(long bytes) {
    return budget.reserve(bytes);
  }

  @Override
  public void release(long bytes) {
    budget.release(bytes);
  }
}
