package io.github.ajdailey.qcaret.app.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import io.github.ajdailey.qcaret.app.theme.Palette;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Meta, link and frame tags in a Markdown fragment renamed, every other tag kept. */
class InertTagsTest {
  @Test
  void everyMetaOpenerBecomesWbr() {
    assertEquals(
        "<p>a</p><wbr http-equiv=\"refresh\" content=\"0; url=http://127.0.0.1/r\">",
        InertTags.apply(
            "<p>a</p><meta http-equiv=\"refresh\" content=\"0; url=http://127.0.0.1/r\">"));
    assertEquals("<wbr\thttp-equiv=refresh>", InertTags.apply("<MeTa\thttp-equiv=refresh>"));
    assertEquals("<wbr\nx><wbr/><wbr>", InertTags.apply("<meta\nx><meta/><META>"));
    assertEquals("<wbr\fa><wbr\rb>x<wbr", InertTags.apply("<meta\fa><meta\rb>x<meta"));
  }

  @Test
  void otherTagsAndTextStay() {
    String html =
        "<metadata><metab>x</metab><p>meta</p><linked>x</linked><li>nk</li><a>&lt;meta x&gt;</a>< meta>";
    assertSame(html, InertTags.apply(html));
    assertEquals("", InertTags.apply(""));
    assertEquals("<", InertTags.apply("<"));
  }

  @Test
  void thePageKeepsItsOwnMetasAndDisarmsTheBodys() {
    String page =
        MarkdownPage.page("", "<meta http-equiv=\"refresh\" content=\"0\">", Palette.LIGHT);
    assertEquals(2, count(page, "<meta "));
    assertFalse(page.contains("<meta http-equiv=\"refresh\""), page);
    assertEquals(1, count(page, "<wbr http-equiv=\"refresh\""));
  }

  @Test
  void thePageHoldsNoLinkTagOfTheBody() {
    String page =
        MarkdownPage.page(
            "",
            "<link rel=\"preconnect\" href=\"http://mockhost\">"
                + "<LINK\nrel=dns-prefetch href=//mockhost><link/rel=stylesheet>",
            Palette.LIGHT);
    assertEquals(0, count(page.toLowerCase(Locale.ROOT), "<link"));
    assertEquals(3, count(page, "<wbr"));
  }

  /** A frame's {@code srcdoc} holds its page's tags escaped, out of reach of the match. */
  @Test
  void thePageHoldsNoFrameOfTheBody() {
    String page =
        MarkdownPage.page(
            "",
            "<IFrame srcdoc=\"&lt;link rel=preconnect href=http://mockhost&gt;\"></iframe>",
            Palette.LIGHT);
    assertEquals(0, count(page.toLowerCase(Locale.ROOT), "<iframe"));
    assertEquals(1, count(page, "<wbr srcdoc="));
  }

  private static int count(String text, String part) {
    int found = 0;
    int at = text.indexOf(part);
    while (at >= 0) {
      found++;
      at = text.indexOf(part, at + 1);
    }
    return found;
  }
}
