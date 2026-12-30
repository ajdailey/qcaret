package io.github.ajdailey.qcaret.core.markdown;

import java.util.List;
import org.commonmark.parser.SourceLine;

/**
 * Bounds the work of commonmark's emphasis matching in one block: the {@code *}, {@code _} and
 * {@code ~} chars that can close emphasis, times the chars that can start an inline node. For each
 * closer, {@code InlineParserImpl} walks back over the nodes before it, up to the block's start.
 *
 * <p>Both counts are upper bounds read from the text without parsing it. A marker after a space, a
 * tab or a line's start cannot close, nor can a {@code _} before a letter or digit, so opening
 * markers and {@code snake_case} names count only as nodes. A node starts at any char other than a
 * letter, a digit, a space and a tab, and at each line break.
 */
final class EmphasisCost {
  private EmphasisCost() {}

  /**
   * Returns a block's cost.
   *
   * @param lines the block's lines
   * @return closers times node starts
   */
  static long of(List<SourceLine> lines) {
    long closers = 0;
    long nodes = 0;
    for (SourceLine line : lines) {
      CharSequence text = line.getContent();
      nodes++;
      int i = 0;
      while (i < text.length()) {
        char c = text.charAt(i);
        int end = i + 1;
        if (c == '*' || c == '_' || c == '~') {
          while (end < text.length() && text.charAt(end) == c) {
            end++;
          }
          if (closes(text, i, end)) {
            closers += end - i;
          }
          nodes += end - i;
        } else if (c != ' ' && c != '\t' && !Character.isLetterOrDigit(c)) {
          nodes++;
        }
        i = end;
      }
    }
    return closers * nodes;
  }

  /** Reports whether the run of one marker from {@code start} to {@code end} may close emphasis. */
  private static boolean closes(CharSequence text, int start, int end) {
    if (start == 0 || text.charAt(start - 1) == ' ' || text.charAt(start - 1) == '\t') {
      return false;
    }
    return text.charAt(start) != '_'
        || end == text.length()
        || !Character.isLetterOrDigit(text.charAt(end));
  }
}
