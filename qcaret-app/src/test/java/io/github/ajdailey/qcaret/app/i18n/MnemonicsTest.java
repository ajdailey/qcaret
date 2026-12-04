package io.github.ajdailey.qcaret.app.i18n;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * Literal text for mnemonic-reading widgets: every {@code &} doubled, nothing else changed; {@code
 * plain} reverses it.
 */
class MnemonicsTest {
  @Test
  void doublesEveryAmpersand() {
    assertEquals("R&&D.txt", Mnemonics.literal("R&D.txt"));
    assertEquals("&&&&a&&", Mnemonics.literal("&&a&"));
    assertEquals("plain", Mnemonics.literal("plain"));
    assertEquals("", Mnemonics.literal(""));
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
