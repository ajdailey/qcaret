package io.github.ajdailey.qcaret.app.editor;

/**
 * Makes every {@code <meta>}, {@code <link>} and {@code <iframe>} tag in an HTML fragment inert by
 * renaming it to {@code <wbr>}, a void element that renders nothing. The attributes stay, so the
 * tag ends where the browser would end it. The content security policy covers neither a meta
 * refresh nor the connection of {@code <link rel="preconnect">} and {@code <link
 * rel="dns-prefetch">}. It blocks a frame's {@code src} but not its {@code srcdoc}, whose escaped
 * HTML can hold either tag.
 *
 * <p>The match is textual: a tag opener in any letter case, followed by whitespace, {@code /},
 * {@code >} or the end. Text inside an attribute value, a {@code <textarea>} or a {@code <script>}
 * changes too.
 */
final class InertTags {
  private static final String[] OPENERS = {"<meta", "<link", "<iframe"};
  private static final String WBR = "<wbr";

  private InertTags() {}

  /**
   * Returns the fragment with each of its {@link #OPENERS} replaced by {@code <wbr}.
   *
   * @param html an HTML fragment
   * @return the fragment, the same instance when it holds none of the tags
   */
  static String apply(String html) {
    StringBuilder out = null;
    int copied = 0;
    int at = 0;
    while (true) {
      int open = html.indexOf('<', at);
      if (open < 0) {
        break;
      }
      at = open + 1;
      int end = openerEnd(html, open);
      if (end >= 0) {
        if (out == null) {
          out = new StringBuilder(html.length());
        }
        out.append(html, copied, open).append(WBR);
        copied = end;
        at = end;
      }
    }
    if (out == null) {
      return html;
    }
    return out.append(html, copied, html.length()).toString();
  }

  /**
   * Returns the end of the tag opener at {@code open} when it is one of {@link #OPENERS}, or -1.
   */
  private static int openerEnd(String html, int open) {
    for (String opener : OPENERS) {
      int end = open + opener.length();
      if (html.regionMatches(true, open, opener, 0, opener.length())
          && (end == html.length() || endsName(html.charAt(end)))) {
        return end;
      }
    }
    return -1;
  }

  private static boolean endsName(char next) {
    return next == ' '
        || next == '\t'
        || next == '\n'
        || next == '\f'
        || next == '\r'
        || next == '/'
        || next == '>';
  }
}
