package io.github.ajdailey.qcaret.app.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.theme.Palette;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/** The attributes that ask for a new window or a download renamed, everything else kept. */
class SameFrameLinksTest {
  @Test
  void eachAttributeIsRenamedInEveryFormABrowserReads() {
    assertEquals(
        "<a data-target=\"_blank\" href=\"x\">a</a>",
        SameFrameLinks.apply("<a target=\"_blank\" href=\"x\">a</a>"));
    assertEquals(
        "<A href='x'data-TARGET = _blank>a</A>",
        SameFrameLinks.apply("<A href='x'TARGET = _blank>a</A>"));
    assertEquals(
        "<form\ndata-target='y'><button/data-formtarget=z>b</button></form>",
        SameFrameLinks.apply("<form\ntarget='y'><button/formtarget=z>b</button></form>"));
    assertEquals(
        "<a data-download href=x><a href=a>",
        SameFrameLinks.apply("<a download href=x><a href=a>"));
    assertEquals("<a title=\">\" data-target=t>", SameFrameLinks.apply("<a title=\">\" target=t>"));
  }

  @Test
  void valuesTextAndOtherNamesStay() {
    String html =
        "<a title=\"x target=_blank\" href=\"?target=1\" targets=1 data-target=2>target=_blank"
            + "</a> a < b target=c";
    assertSame(html, SameFrameLinks.apply(html));
    assertSame("", SameFrameLinks.apply(""));
    assertEquals("<", SameFrameLinks.apply("<"));
    assertEquals("<a", SameFrameLinks.apply("<a"));
    assertEquals("<a x=", SameFrameLinks.apply("<a x="));
  }

  /** As in a browser, which drops the unfinished tag. */
  @Test
  void anOpenQuoteOrCommentTakesTheRest() {
    String quote = "<a x=\"<b><a target=t>";
    assertSame(quote, SameFrameLinks.apply(quote));
    String comment = "<!-- <a href=\" --><a target=t><!-- <a target=t>";
    assertEquals(
        "<!-- <a href=\" --><a data-target=t><!-- <a target=t>", SameFrameLinks.apply(comment));
    assertEquals("<!--><a data-target=t>", SameFrameLinks.apply("<!--><a target=t>"));
    // Regression: this threw.
    assertEquals(
        "<a <a data-target=x data-target=x y=\"",
        SameFrameLinks.apply("<a <a target=x target=x y=\""));
  }

  /** Regression: 256 KB of this took over 20 s. */
  @Test
  void aMegabyteOfNestedTagsIsReadOnce() {
    for (final String part : List.of("<a ", "<a target=x ", "<!--", "<a x='<b y=\"", "<a =")) {
      assertTimeoutPreemptively(
          Duration.ofSeconds(30),
          new Executable() {
            @Override
            public void execute() {
              SameFrameLinks.apply(part.repeat((1 << 20) / part.length()) + "y=\"");
            }
          });
    }
  }

  /** An exported page opens in a browser, where a link can have its window. */
  @Test
  void onlyThePreviewsPageIsChanged() {
    String body = "<a target=\"_blank\" href=\"x\">a</a>";
    assertTrue(MarkdownPage.page("", body, Palette.LIGHT).contains(body));
    assertFalse(MarkdownPage.preview(body, Palette.LIGHT, 100).contains(" target="));
  }
}
