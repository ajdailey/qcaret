package io.github.ajdailey.qcaret.app.editor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.theme.Palette;
import org.junit.jupiter.api.Test;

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

  @Test
  void anOpenQuoteHidesNoLaterTag() {
    assertEquals("<a x=\"<b><a data-target=t>", SameFrameLinks.apply("<a x=\"<b><a target=t>"));
  }

  /** An exported page opens in a browser, where a link can have its window. */
  @Test
  void onlyThePreviewsPageIsChanged() {
    String body = "<a target=\"_blank\" href=\"x\">a</a>";
    assertTrue(MarkdownPage.page("", body, Palette.LIGHT).contains(body));
    assertFalse(MarkdownPage.preview(body, Palette.LIGHT, 100).contains(" target="));
  }
}
