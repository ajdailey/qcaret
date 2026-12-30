package io.github.ajdailey.qcaret.core.markdown;

import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import java.util.List;
import org.commonmark.internal.InlineParserImpl;
import org.commonmark.node.Node;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.Text;
import org.commonmark.parser.InlineParserContext;
import org.commonmark.parser.SourceLine;
import org.commonmark.parser.SourceLines;

/**
 * commonmark's inline parser with guards per block (paragraph, heading, table cell): the
 * cancellation token is checked before each block, and a block over either limit is not parsed for
 * inlines, since commonmark's parse of one block cannot be canceled:
 *
 * <ul>
 *   <li>{@value #MAX_BLOCK_OPENERS} {@code [} and {@code {} chars. Bracket and image-attribute
 *       processing is superlinear in them ({@code [[a](b)} repeated 16,000 times in one paragraph
 *       parsed in 12.9 s).
 *   <li>An {@link EmphasisCost} of {@value #MAX_EMPHASIS_COST}. Each emphasis closer can scan every
 *       node before it ({@code a**b_c* } repeated 10,000 times parsed in 11.4 s).
 * </ul>
 *
 * <p>The skipped block keeps its text as written, one {@link Text} per line with soft breaks
 * between, so it shows no links or emphasis.
 *
 * <p>{@code InlineParserImpl} is in a package commonmark does not export; QCaret runs on the class
 * path, where it links. A commonmark upgrade that changes it fails the compile.
 */
final class GuardedInlineParser extends InlineParserImpl {
  /** The most {@code [} and {@code {} chars a block may hold and still be parsed for inlines. */
  static final int MAX_BLOCK_OPENERS = 1_000;

  /** The highest {@link EmphasisCost} of a block still parsed for inlines. */
  static final long MAX_EMPHASIS_COST = 50_000_000;

  private final CancellationToken cancel;

  GuardedInlineParser(InlineParserContext context, CancellationToken cancel) {
    super(context);
    this.cancel = cancel;
  }

  @Override
  public void parse(SourceLines lines, Node block) {
    cancel.check();
    if (openers(lines.getLines()) <= MAX_BLOCK_OPENERS
        && EmphasisCost.of(lines.getLines()) <= MAX_EMPHASIS_COST) {
      super.parse(lines, block);
      return;
    }
    List<SourceLine> list = lines.getLines();
    for (int i = 0; i < list.size(); i++) {
      if (i > 0) {
        block.appendChild(new SoftLineBreak());
      }
      block.appendChild(new Text(list.get(i).getContent().toString()));
    }
  }

  private static int openers(List<SourceLine> lines) {
    int count = 0;
    for (SourceLine line : lines) {
      CharSequence content = line.getContent();
      for (int i = 0; i < content.length(); i++) {
        char c = content.charAt(i);
        if (c == '[' || c == '{') {
          count++;
        }
      }
    }
    return count;
  }
}
