package io.github.ajdailey.qcaret.app.controller;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

/** A PNG's header without image data, which the check of a size accepts. */
final class MockPng {
  private MockPng() {}

  static byte[] of(int width, int height) {
    return ByteBuffer.allocate(45)
        .put(new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10})
        .putInt(13)
        .put("IHDR".getBytes(StandardCharsets.US_ASCII))
        .putInt(width)
        .putInt(height)
        .put(new byte[] {8, 2, 0, 0, 0, 0, 0, 0, 0})
        .putInt(0)
        .put("IEND".getBytes(StandardCharsets.US_ASCII))
        .putInt(0)
        .array();
  }
}
