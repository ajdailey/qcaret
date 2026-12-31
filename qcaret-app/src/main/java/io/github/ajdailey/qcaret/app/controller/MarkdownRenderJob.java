package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.editor.MarkdownPage;
import io.github.ajdailey.qcaret.app.editor.MarkdownSpans;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.MarkdownHtml;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewContent;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.markdown.MarkdownRenderer;
import io.github.ajdailey.qcaret.core.markdown.MarkdownTree;
import io.github.ajdailey.qcaret.core.markdown.RenderedMarkdown;
import io.github.ajdailey.qcaret.core.syntax.GrammarSet;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;

/**
 * One preview render: what it reads, and its result once {@link #run} returns. The text parses
 * once; Basic content takes the render, its code colors, spans and image requests, and Browser
 * content adds the HTML and its page in {@link #palette} and {@link #zoom}, and leaves image
 * decoding to the browser. A Browser render with image files stops before its page: {@link #embeds}
 * lists them, and {@link #page} ends the render once they are read. Both steps run on the CPU pool
 * and read no file.
 */
final class MarkdownRenderJob {
  final long generation;
  final long revision;
  final CancellationToken cancel;
  final long charge;

  /** The palette of a Browser page; null for Basic content. */
  final Palette palette;

  /** The text size of a Browser page, in percent. */
  final int zoom;

  private final TextSnapshot text;
  private final MarkdownRenderer renderer;
  private final Path folder;
  private final GrammarSet grammars;
  private final int maxLineChars;
  private volatile MarkdownPreviewContent result;
  private MarkdownTree tree;
  private RenderedMarkdown rendered;
  private List<int[]> tokens;
  private volatile List<Path> embeds = List.of();

  MarkdownRenderJob(
      long generation,
      long revision,
      TextSnapshot text,
      MarkdownRenderer renderer,
      Path folder,
      GrammarSet grammars,
      int maxLineChars,
      Palette palette,
      int zoom,
      CancellationToken cancel,
      long charge) {
    this.generation = generation;
    this.revision = revision;
    this.text = text;
    this.renderer = renderer;
    this.folder = folder;
    this.grammars = grammars;
    this.maxLineChars = maxLineChars;
    this.palette = palette;
    this.zoom = zoom;
    this.cancel = cancel;
    this.charge = charge;
  }

  /** Returns the content, or null before {@link #run} returned or after a cancel. */
  MarkdownPreviewContent result() {
    return result;
  }

  /** Returns the image files {@link #page} waits for; empty when {@link #run} did it all. */
  List<Path> embeds() {
    return embeds;
  }

  @WorkerThread
  void run() {
    try {
      tree = renderer.parse(text, cancel);
      rendered = renderer.render(tree, folder, cancel);
      tokens = MarkdownCodeTokens.of(rendered, grammars, maxLineChars, cancel);
      List<Path> files =
          palette == null ? List.<Path>of() : MarkdownHtmlWriter.images(tree, folder);
      if (files.isEmpty()) {
        finish(new EmbeddedImages());
      } else {
        cancel.check();
        embeds = files;
      }
    } catch (CancellationException e) {
      result = null;
    }
  }

  /**
   * Writes the page of a Browser render that named {@link #embeds}.
   *
   * @param images the files that were read
   */
  @WorkerThread
  void page(EmbeddedImages images) {
    try {
      finish(images);
    } catch (CancellationException e) {
      result = null;
    }
  }

  @WorkerThread
  private void finish(EmbeddedImages files) {
    MarkdownHtml html = null;
    if (palette != null) {
      html = MarkdownHtmlWriter.preview(tree, folder, grammars, maxLineChars, files, cancel);
      cancel.check();
      html = html.withPage(MarkdownPage.page("", html.body(), palette, zoom));
    }
    List<MarkdownImageRequest> images =
        palette != null ? List.<MarkdownImageRequest>of() : MarkdownImages.requests(rendered);
    cancel.check();
    result =
        new MarkdownPreviewContent(
            rendered, tokens, MarkdownSpans.of(rendered, tokens), images, html);
  }
}
