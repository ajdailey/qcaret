package io.github.ajdailey.qcaret.app.editor;

/**
 * Makes the links and forms of an HTML fragment navigate the preview's own frame, where a click
 * meets the prompt with the full address: renames each {@code target}, {@code formtarget} and
 * {@code download} attribute to {@code data-<name>}. SWT does not give the address of a request for
 * a new window, which the preview can only refuse.
 *
 * <p>Attributes are read as a browser reads those of a start tag, each char once. An open quote or
 * comment takes the rest of the fragment, as in a browser. Raw text is read as tags too; one that
 * hides a tag from this class leads to a refused window.
 */
final class SameFrameLinks {
  private static final String[] NAMES = {"target", "formtarget", "download"};
  private static final String PREFIX = "data-";

  private final String html;
  private final StringBuilder out = new StringBuilder();
  private int copied;

  private SameFrameLinks(String html) {
    this.html = html;
  }

  /**
   * Returns the fragment with the attributes renamed.
   *
   * @param html an HTML fragment
   * @return the fragment, the same instance when it holds none of the attributes
   */
  static String apply(String html) {
    return new SameFrameLinks(html).run();
  }

  private String run() {
    int open = html.indexOf('<');
    while (open >= 0) {
      int next = open + 1;
      if (html.startsWith("!--", next)) {
        next = end(html.indexOf("-->", next + 1), 3);
      } else if (next < html.length() && Character.isLetter(html.charAt(next))) {
        next = tag(next);
      }
      open = html.indexOf('<', next);
    }
    return copied == 0 ? html : out.append(html, copied, html.length()).toString();
  }

  /** Reads the start tag whose name starts at {@code at}; returns the index to go on from. */
  private int tag(int at) {
    int i = name(at);
    while (i < html.length() && html.charAt(i) != '>') {
      if (space(html.charAt(i)) || html.charAt(i) == '/') {
        i++;
        continue;
      }
      int start = i;
      // A '=' that starts a name belongs to it.
      i = name(i + 1);
      rename(start, i);
      i = value(i);
    }
    return i;
  }

  /** Returns the end of a tag or attribute name. */
  private int name(int from) {
    int i = from;
    while (i < html.length() && "/>=".indexOf(html.charAt(i)) < 0 && !space(html.charAt(i))) {
      i++;
    }
    return i;
  }

  /** Returns the end of the value after a name ending at {@code from}. */
  private int value(int from) {
    int i = spaces(from);
    if (i == html.length() || html.charAt(i) != '=') {
      return from;
    }
    i = spaces(i + 1);
    if (i == html.length()) {
      return i;
    }
    char quote = html.charAt(i);
    if (quote == '"' || quote == '\'') {
      return end(html.indexOf(quote, i + 1), 1);
    }
    while (i < html.length() && html.charAt(i) != '>' && !space(html.charAt(i))) {
      i++;
    }
    return i;
  }

  /** Returns the index after a mark that was looked for; the fragment's end when there is none. */
  private int end(int found, int length) {
    return found < 0 ? html.length() : found + length;
  }

  private void rename(int start, int end) {
    for (String name : NAMES) {
      if (end - start == name.length() && html.regionMatches(true, start, name, 0, end - start)) {
        out.append(html, copied, start).append(PREFIX);
        copied = start;
      }
    }
  }

  private int spaces(int from) {
    int i = from;
    while (i < html.length() && space(html.charAt(i))) {
      i++;
    }
    return i;
  }

  private static boolean space(char c) {
    return c == ' ' || c == '\t' || c == '\n' || c == '\f' || c == '\r';
  }
}
