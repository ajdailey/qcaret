package io.github.ajdailey.qcaret.app.search;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.nio.file.AccessDeniedException;
import org.junit.jupiter.api.Test;

/** The reason a failed replace or restore row shows. */
class ReplaceRunReasonTest {
  // Regression: a failure without a message showed "failed: null".
  @Test
  void aFailureWithoutAMessageShowsItsClassName() {
    assertEquals("IOException", ReplaceRun.reason(new IOException()));
  }

  @Test
  void aFailureShowsItsMessageOnOneLine() {
    assertEquals("mock_reason", ReplaceRun.reason(new IOException("mock\nreason")));
    assertEquals("/mock/a.txt", ReplaceRun.reason(new AccessDeniedException("/mock/a.txt")));
  }
}
