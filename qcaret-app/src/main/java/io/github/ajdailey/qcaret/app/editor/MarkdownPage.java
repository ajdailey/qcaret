package io.github.ajdailey.qcaret.app.editor;

import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.Rgb;
import io.github.ajdailey.qcaret.app.theme.TokenRole;
import io.github.ajdailey.qcaret.app.theme.TokenStyle;
import java.util.Locale;

/**
 * The page around a Markdown HTML fragment: a content security policy that allows only inline
 * styles and {@code data:} images, and a stylesheet resembling GitLab's rendered Markdown in a
 * palette's colors. The Browser preview and File > Export as HTML use the same page.
 */
public final class MarkdownPage {
  /** The page's content security policy: nothing loads but inline styles and data images. */
  public static final String POLICY =
      "default-src 'none'; style-src 'unsafe-inline'; img-src data:";

  /** The body font size at zoom 100, in CSS pixels. */
  public static final int FONT_PIXELS = 14;

  private static final String SANS =
      "-apple-system, \"Segoe UI\", Roboto, \"Noto Sans\", Ubuntu, Cantarell, \"Helvetica Neue\","
          + " sans-serif";
  private static final String MONO =
      "Menlo, \"DejaVu Sans Mono\", \"Liberation Mono\", Consolas, \"Ubuntu Mono\", \"Courier"
          + " New\", monospace";

  private MarkdownPage() {}

  /**
   * Returns a page.
   *
   * @param title the page title, escaped here
   * @param body the HTML fragment; its {@code <meta>}, {@code <link>} and {@code <iframe>} tags
   *     become inert ({@link InertTags})
   * @param palette the colors
   * @return the page
   */
  public static String page(String title, String body, Palette palette) {
    return page(title, body, palette, 100);
  }

  /**
   * Returns a page whose text is zoomed.
   *
   * @param title the page title, escaped here
   * @param body the HTML fragment; its {@code <meta>}, {@code <link>} and {@code <iframe>} tags
   *     become inert ({@link InertTags})
   * @param palette the colors
   * @param zoom percent of the stylesheet's pixel lengths ({@link #stylesheet(Palette, int)})
   * @return the page
   */
  public static String page(String title, String body, Palette palette, int zoom) {
    String css = stylesheet(palette, zoom);
    StringBuilder out = new StringBuilder(body.length() + css.length() + 512);
    out.append("<!DOCTYPE html>\n<html>\n<head>\n<meta charset=\"utf-8\">\n")
        .append("<meta http-equiv=\"Content-Security-Policy\" content=\"")
        .append(POLICY)
        .append("\">\n<title>");
    escape(title, out);
    out.append("</title>\n<style>\n")
        .append(css)
        .append("</style>\n</head>\n<body>\n<article class=\"markdown-body\">\n")
        .append(InertTags.apply(body))
        .append("</article>\n</body>\n</html>\n");
    return out.toString();
  }

  /**
   * Returns the Browser preview's page, whose links and forms ask for no new window ({@link
   * SameFrameLinks}).
   *
   * @param body the HTML fragment, as for {@link #page(String, String, Palette, int)}
   * @param palette the colors
   * @param zoom percent of the stylesheet's pixel lengths
   * @return the page
   */
  public static String preview(String body, Palette palette, int zoom) {
    return page("", SameFrameLinks.apply(body), palette, zoom);
  }

  /**
   * Returns the stylesheet in a palette's colors.
   *
   * @param p the palette
   * @return CSS
   */
  public static String stylesheet(Palette p) {
    return stylesheet(p, 100);
  }

  /**
   * Returns the stylesheet in a palette's colors with every pixel length zoomed: the body font,
   * margins, padding, borders and the content width. Every other font size is relative to the
   * body's.
   *
   * @param p the palette
   * @param zoom percent of the lengths at 100, where the body font is {@value #FONT_PIXELS} px
   * @return CSS
   */
  public static String stylesheet(Palette p, int zoom) {
    String text = hex(p.text());
    String border = hex(p.lineNumbers());
    String shade = hex(p.gutter());
    String link = hex(p.style(TokenRole.LINK).foreground());
    StringBuilder css = new StringBuilder(4096);
    css.append(":root { color-scheme: ")
        .append(p.dark() ? "dark" : "light")
        .append("; }\n")
        .append("html, body { margin: 0; background: ")
        .append(hex(p.background()))
        .append("; color: ")
        .append(text)
        .append("; }\n")
        .append("body { font-family: ")
        .append(SANS)
        .append("; font-size: ")
        .append(px(FONT_PIXELS, zoom))
        .append("; line-height: 1.5; }\n")
        .append(
            ".markdown-body { max-width: "
                + px(980, zoom)
                + "; padding: "
                + px(16, zoom)
                + " "
                + px(24, zoom)
                + "; overflow-wrap: break-word;")
        .append(" }\n")
        .append("h1, h2, h3, h4, h5, h6 { font-weight: 600; line-height: 1.25;")
        .append(" margin: " + px(24, zoom) + " 0 " + px(16, zoom) + "; }\n")
        .append("h1 { font-size: 1.75em; } h2 { font-size: 1.5em; } h3 { font-size: 1.3em; }")
        .append(" h4 { font-size: 1.1em; } h5, h6 { font-size: 1em; }\n")
        .append("h1, h2 { padding-bottom: 0.3em; border-bottom: " + px(1, zoom) + " solid ")
        .append(border)
        .append("; }\n")
        .append("p, blockquote, ul, ol, dl, table, pre, details, .markdown-alert")
        .append(" { margin: 0 0 " + px(16, zoom) + "; }\n")
        .append("a { color: ")
        .append(link)
        .append("; text-decoration: none; } a:hover { text-decoration: underline; }\n")
        .append("code, pre { font-family: ")
        .append(MONO)
        .append("; font-size: 90%; }\n")
        .append("code { background: ")
        .append(shade)
        .append(
            "; border-radius: "
                + px(4, zoom)
                + "; padding: "
                + px(2, zoom)
                + " "
                + px(4, zoom)
                + "; }\n")
        .append("pre { background: ")
        .append(shade)
        .append("; border: " + px(1, zoom) + " solid ")
        .append(border)
        .append(
            "; border-radius: "
                + px(4, zoom)
                + "; padding: "
                + px(8, zoom)
                + " "
                + px(12, zoom)
                + "; overflow: auto; line-height: 1.45; }\n")
        .append("pre code { background: none; padding: 0; font-size: 100%; }\n")
        .append(
            "blockquote { margin-left: 0; padding: 0 "
                + px(16, zoom)
                + "; border-left: "
                + px(3, zoom)
                + " solid ")
        .append(border)
        .append("; }\n")
        .append("hr { border: 0; border-top: " + px(1, zoom) + " solid ")
        .append(border)
        .append("; margin: " + px(24, zoom) + " 0; }\n")
        .append("table { border-collapse: collapse; display: block; overflow: auto; }\n")
        .append("th, td { border: " + px(1, zoom) + " solid ")
        .append(border)
        .append("; padding: " + px(6, zoom) + " " + px(13, zoom) + "; }\n")
        .append("th { background: ")
        .append(shade)
        .append("; font-weight: 600; }\n")
        .append("img { max-width: 100%; }\n")
        .append("li > input[type=checkbox] { margin: 0 0.4em 0 -1.3em; }\n")
        .append("li:has(> input[type=checkbox]) { list-style: none; }\n")
        .append(
            ".markdown-alert { padding: "
                + px(8, zoom)
                + " "
                + px(16, zoom)
                + "; border-left: "
                + px(4, zoom)
                + " solid ")
        .append(link)
        .append("; }\n")
        .append(
            ".markdown-alert-title { font-weight: 600; margin-bottom: " + px(4, zoom) + "; }\n");
    alert(css, "note", p.style(TokenRole.LINK));
    alert(css, "tip", p.style(TokenRole.TYPE));
    alert(css, "important", p.style(TokenRole.NUMBER));
    alert(css, "warning", p.style(TokenRole.STRING));
    alert(css, "caution", p.style(TokenRole.INVALID));
    css.append(".footnotes { font-size: 90%; border-top: " + px(1, zoom) + " solid ")
        .append(border)
        .append("; margin-top: " + px(24, zoom) + "; }\n")
        .append(".front-matter { border-style: dashed; }\n")
        .append(".image-missing { font-style: italic; }\n");
    for (TokenRole role : TokenRole.values()) {
      TokenStyle style = p.style(role);
      css.append(".tk-")
          .append(role.name().toLowerCase(Locale.ROOT))
          .append(" { color: ")
          .append(hex(style.foreground()));
      if (style.bold()) {
        css.append("; font-weight: 600");
      }
      if (style.italic()) {
        css.append("; font-style: italic");
      }
      if (style.underline()) {
        css.append("; text-decoration: underline");
      }
      css.append("; }\n");
    }
    return css.toString();
  }

  /** A CSS length of some pixels at a zoom, at least 1 px. */
  private static String px(int pixels, int zoom) {
    return Math.max(1, Math.round(pixels * zoom / 100f)) + "px";
  }

  private static void alert(StringBuilder css, String kind, TokenStyle style) {
    String color = hex(style.foreground());
    css.append(".markdown-alert-")
        .append(kind)
        .append(" { border-left-color: ")
        .append(color)
        .append("; } .markdown-alert-")
        .append(kind)
        .append(" .markdown-alert-title { color: ")
        .append(color)
        .append("; }\n");
  }

  private static String hex(Rgb rgb) {
    return String.format(Locale.ROOT, "#%02x%02x%02x", rgb.red(), rgb.green(), rgb.blue());
  }

  private static void escape(String text, StringBuilder out) {
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      switch (c) {
        case '&' -> out.append("&amp;");
        case '<' -> out.append("&lt;");
        case '>' -> out.append("&gt;");
        case '"' -> out.append("&quot;");
        default -> out.append(c);
      }
    }
  }
}
