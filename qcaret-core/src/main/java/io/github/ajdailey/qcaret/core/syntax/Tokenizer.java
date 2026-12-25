package io.github.ajdailey.qcaret.core.syntax;

import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.text.BoundedChars;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * Tokenizes one line at a time from a start state to an end state. A state is a context stack,
 * interned to an int: equal stacks have equal ids, and {@link #INITIAL} is the grammar's main
 * context. Not thread-safe; one tokenizer per thread.
 *
 * <ul>
 *   <li>A line longer than the limit gets no tokens and ends in its start state.
 *   <li>Each regex search reads the line through a {@link BoundedChars} that ends it after a read
 *       count proportional to the rest of the line and the context's rule count, and checks the
 *       cancellation token. All searches of one line share {@value #LINE_READS_PER_CHAR} reads per
 *       char plus {@link BoundedChars#BASE_READS}, so a line that makes every position retry a long
 *       search costs time linear in its length. A search that reaches either count or overflows the
 *       stack leaves the rest of the line plain; a cancel throws {@link
 *       java.util.concurrent.CancellationException}.
 *   <li>At a line's end, spans that do not continue past it are closed.
 *   <li>A {@code bodyNextLine} span's begin pushes a pending context. Until the line's end the
 *       rules of the context below it apply, and a pop removes that context; at the line's end each
 *       pending context becomes its span's body, the first pushed on top, and single-line contexts
 *       below it close.
 *   <li>A push that would make the stack deeper than {@value #MAX_DEPTH} is skipped, so a file
 *       opening nested comments without end does not grow the states without bound.
 * </ul>
 */
public final class Tokenizer {
  /** The state of a file's first line. */
  public static final int INITIAL = 0;

  /** Context changes allowed at one position without consuming a char. */
  private static final int ZERO_WIDTH_STEPS = 16;

  /** Regex reads per char that all searches of one line share. */
  static final int LINE_READS_PER_CHAR = 256;

  /** Deepest context stack; a push beyond it is skipped. */
  static final int MAX_DEPTH = 256;

  /** Set in a state's span key when any span is open. */
  private static final int IN_SPAN = 1 << 30;

  private final Syntax syntax;
  private final int maxLineChars;
  private final BoundedChars chars = new BoundedChars();
  private final Map<Syntax.Combined, Matcher> matchers =
      new IdentityHashMap<Syntax.Combined, Matcher>();
  private final Map<Stack, Integer> ids = new HashMap<Stack, Integer>();
  private final List<Stack> stacks = new ArrayList<Stack>();
  private int[] foldSpans = new int[16];
  private int[] work = new int[8];
  private Syntax.Combined[] plain = new Syntax.Combined[16];
  private int depth;
  private boolean failed;

  /** An interned context stack. */
  private record Stack(int[] contexts) {
    @Override
    public boolean equals(Object other) {
      return other instanceof Stack s && Arrays.equals(contexts, s.contexts);
    }

    @Override
    public int hashCode() {
      return Arrays.hashCode(contexts);
    }
  }

  Tokenizer(Syntax syntax, int maxLineChars) {
    this.syntax = syntax;
    this.maxLineChars = maxLineChars;
    work[0] = 0;
    depth = 1;
    intern();
  }

  /**
   * Returns the line length above which a line gets no tokens.
   *
   * @return chars
   */
  public int maxLineChars() {
    return maxLineChars;
  }

  /**
   * Reports whether the last {@link #tokenize} stopped early on its read count or a stack overflow.
   *
   * @return true when part of the line was left plain
   */
  public boolean failed() {
    return failed;
  }

  /**
   * Tokenizes a line.
   *
   * @param line the line without its break
   * @param state the start state, {@link #INITIAL} or one this tokenizer returned
   * @param out receives the tokens, cleared first
   * @param token checked while reading
   * @return the end state
   * @throws java.util.concurrent.CancellationException when canceled
   */
  @WorkerThread
  public int tokenize(CharSequence line, int state, TokenList out, CancellationToken token) {
    out.clear();
    failed = false;
    if (line.length() > maxLineChars) {
      return state;
    }
    load(state);
    int length = line.length();
    chars.reset(line, Long.MAX_VALUE, token);
    long lineReads = (long) LINE_READS_PER_CHAR * (length + 1) + BoundedChars.BASE_READS;
    int pos = 0;
    int zeroWidth = 0;
    try {
      while (pos <= length) {
        Syntax.Context context = syntax.context(work[effective()]);
        Syntax.Combined combined = combined(context.id, embedFrame());
        Matcher m = null;
        Syntax.Combined used = null;
        int start = pos;
        for (int at = pos; at <= length && m == null; at++) {
          Syntax.Combined subset =
              at < length
                  ? combined.forChar(line.charAt(at), at > 0 && word(line.charAt(at - 1)))
                  : combined.atEnd();
          if (subset != null) {
            Matcher candidate = matcher(subset);
            chars.allow(
                Math.min(
                    4L * (subset.alts().length + 2) * (length - at + 1) + BoundedChars.BASE_READS,
                    lineReads - chars.used()));
            candidate.region(at, length);
            if (candidate.lookingAt()) {
              m = candidate;
              used = subset;
              // Matcher.start() can report an earlier offset after a lookbehind at the region
              // start (JDK 21); a lookingAt match starts at the region start.
              start = at;
            }
          }
        }
        if (m == null) {
          out.add(pos, length, context.content);
          break;
        }
        int end = m.end();
        out.add(pos, start, context.content);
        int index = matched(m, used);
        Syntax.Alt alt = used.alts()[index];
        int before = depth;
        int top = work[depth - 1];
        int target = alt.target();
        if (alt.kind() == Syntax.Kind.SPAN_BEGIN && syntax.context(target).template != null) {
          int group = used.groups()[index] + 1;
          String captured =
              m.start(group) < 0 ? "" : line.subSequence(m.start(group), m.end(group)).toString();
          target = syntax.derive(target, captured);
        }
        if (alt.kind() == Syntax.Kind.SPAN_BEGIN
            && target >= 0
            && syntax.context(target).nextLine) {
          target = syntax.pending(target);
        }
        apply(alt, target, out, start, end);
        if (alt.kind() == Syntax.Kind.EMBED_END) {
          end = start;
        }
        if (end > start) {
          pos = end;
          zeroWidth = 0;
        } else if (depth != before || work[depth - 1] != top) {
          pos = start;
          if (++zeroWidth > ZERO_WIDTH_STEPS) {
            out.add(start, Math.min(start + 1, length), syntax.context(work[effective()]).content);
            pos = start + 1;
            zeroWidth = 0;
          }
        } else {
          out.add(start, Math.min(start + 1, length), context.content);
          pos = start + 1;
        }
      }
    } catch (BoundedChars.LimitReached | StackOverflowError e) {
      failed = true;
    }
    lineEnd();
    return intern();
  }

  /** Applies a matched rule; {@code target} is its context, or a derived one, or -1. */
  private void apply(Syntax.Alt alt, int target, TokenList out, int start, int end) {
    switch (alt.kind()) {
      case MATCH -> {
        out.add(start, end, alt.token());
        if (alt.pop()) {
          pop();
        }
        if (target >= 0) {
          push(target);
        }
      }
      case SPAN_BEGIN, EMBED_BEGIN -> {
        out.add(start, end, alt.token());
        if (target >= 0) {
          push(target);
        }
      }
      case SPAN_END -> {
        out.add(start, end, alt.token());
        pop();
      }
      case ESCAPE -> out.add(start, end, TokenType.ESCAPE);
      case EMBED_END -> {
        int frame = embedFrame();
        while (depth > 1 && work[depth - 1] != frame) {
          depth--;
        }
        if (depth > 1) {
          depth--;
        }
      }
    }
  }

  /** Returns the work-stack index of the context whose rules apply: the top one not pending. */
  private int effective() {
    int i = depth - 1;
    while (i > 0 && syntax.context(work[i]).body >= 0) {
      i--;
    }
    return i;
  }

  /** Removes the context whose rules apply, keeping the pending contexts above it. */
  private void pop() {
    int at = effective();
    if (at > 0) {
      System.arraycopy(work, at + 1, work, at, depth - at - 1);
      depth--;
    }
  }

  /** Closes single-line contexts and turns pending contexts into their span bodies. */
  private void lineEnd() {
    int[] bodies = null;
    int count = 0;
    while (depth > 1) {
      Syntax.Context top = syntax.context(work[depth - 1]);
      if (top.body >= 0) {
        if (bodies == null) {
          bodies = new int[depth];
        }
        bodies[count++] = top.body;
      } else if (!top.lineEnd) {
        break;
      }
      depth--;
    }
    for (int i = 0; i < count; i++) {
      push(bodies[i]);
    }
  }

  private static boolean word(char c) {
    return (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_';
  }

  /** Returns the index of the alternative that matched. */
  private static int matched(Matcher m, Syntax.Combined combined) {
    int[] groups = combined.groups();
    for (int i = 0; i < groups.length; i++) {
      if (m.start(groups[i]) >= 0) {
        return i;
      }
    }
    throw new IllegalStateException("no alternative matched");
  }

  /** Returns a context's alternatives, cached per tokenizer outside an embed. */
  private Syntax.Combined combined(int context, int embed) {
    if (embed >= 0) {
      return syntax.combined(context, embed);
    }
    if (context >= plain.length) {
      plain = Arrays.copyOf(plain, Math.max(context + 1, plain.length * 2));
    }
    Syntax.Combined found = plain[context];
    if (found == null) {
      found = syntax.combined(context, -1);
      plain[context] = found;
    }
    return found;
  }

  private Matcher matcher(Syntax.Combined combined) {
    Matcher m = matchers.get(combined);
    if (m == null) {
      m = combined.pattern().matcher(chars);
      m.useTransparentBounds(true);
      m.useAnchoringBounds(false);
      matchers.put(combined, m);
    }
    return m;
  }

  /** Returns the context id of the innermost embed frame on the work stack, or -1. */
  private int embedFrame() {
    for (int i = depth - 1; i > 0; i--) {
      if (syntax.context(work[i]).embedEnd != null) {
        return work[i];
      }
    }
    return -1;
  }

  private void push(int context) {
    if (depth >= MAX_DEPTH) {
      return;
    }
    if (depth == work.length) {
      work = Arrays.copyOf(work, depth * 2);
    }
    work[depth++] = context;
  }

  private void load(int state) {
    int[] contexts = stacks.get(state).contexts();
    if (work.length < contexts.length) {
      work = Arrays.copyOf(contexts, contexts.length * 2);
    } else {
      System.arraycopy(contexts, 0, work, 0, contexts.length);
    }
    depth = contexts.length;
  }

  private int intern() {
    Stack key = new Stack(Arrays.copyOf(work, depth));
    Integer id = ids.get(key);
    if (id == null) {
      id = stacks.size();
      ids.put(key, id);
      stacks.add(key);
      if (id == foldSpans.length) {
        foldSpans = Arrays.copyOf(foldSpans, id * 2);
      }
      foldSpans[id] = spans(key.contexts());
    }
    return id;
  }

  /**
   * Packs a stack's outermost folding span as {@code depth << 20 | context + 1}, or 0, with {@link
   * #IN_SPAN} set when any span is open.
   */
  private int spans(int[] contexts) {
    int out = 0;
    for (int i = contexts.length - 1; i > 0; i--) {
      Syntax.Context c = syntax.context(contexts[i]);
      if (c.content != null) {
        out |= IN_SPAN;
        if (c.fold) {
          out = IN_SPAN | (i << 20) | (c.id + 1);
        }
      }
    }
    return out;
  }

  /**
   * Returns the outermost open span of a state whose lines fold, as a key that differs between
   * spans at different stack depths or of different rules.
   *
   * @param state a state this tokenizer returned
   * @return the key, or 0 when no such span is open
   */
  public int foldSpan(int state) {
    return foldSpans[state] & ~IN_SPAN;
  }

  /**
   * Reports whether a state is inside a span, such as a comment or a string.
   *
   * @param state a state this tokenizer returned
   * @return true when a span is open
   */
  public boolean inSpan(int state) {
    return (foldSpans[state] & IN_SPAN) != 0;
  }

  /**
   * Returns the depth of a state's context stack.
   *
   * @param state a state this tokenizer returned
   * @return 1 for the main context
   */
  public int depth(int state) {
    return stacks.get(state).contexts().length;
  }
}
