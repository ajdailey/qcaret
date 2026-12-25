package io.github.ajdailey.qcaret.app.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Literal text for mnemonic-reading widgets: every {@code &} doubled and each bidirectional control
 * written out, nothing else changed; {@code plain} reverses the doubling.
 */
class MnemonicsTest {
  @Test
  void doublesEveryAmpersand() {
    assertEquals("R&&D.txt", Mnemonics.literal("R&D.txt"));
    assertEquals("&&&&a&&", Mnemonics.literal("&&a&"));
    assertEquals("plain", Mnemonics.literal("plain"));
    assertEquals("", Mnemonics.literal(""));
  }

  /** Regression: a right-to-left override in a file name reordered the tab title after it. */
  @Test
  void writesOutBidirectionalControls() {
    assertEquals("a<U+202E>fdp.exe && b", Mnemonics.literal("a\u202Efdp.exe & b"));
  }

  @Test
  void aTextWithAnAmpersandRoundTrips() {
    String[] texts = {"R&D.txt", "/mock/a&b/x.txt", "&&", "Tom & Jerry&", ""};
    for (String text : texts) {
      assertEquals(text, Mnemonics.plain(Mnemonics.literal(text)));
    }
  }

  @Test
  void plainRemovesMarkersAndKeepsAnEllipsis() {
    assertEquals("Open...", Mnemonics.plain("&Open..."));
    assertEquals("x&y.txt...", Mnemonics.plain("x&&y.txt..."));
    assertEquals("&&", Mnemonics.plain("&&&&"));
    assertEquals(null, Mnemonics.plain(null));
  }
}
