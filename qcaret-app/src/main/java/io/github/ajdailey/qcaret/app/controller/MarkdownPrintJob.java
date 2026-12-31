package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.editor.MarkdownSpans;
import io.github.ajdailey.qcaret.app.print.MarkdownPageLayout;
import io.github.ajdailey.qcaret.app.print.MarkdownPrintSource;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewContent;
import io.github.ajdailey.qcaret.app.view.MarkdownPrintSheet;
import io.github.ajdailey.qcaret.app.view.PictureMemory;
import io.github.ajdailey.qcaret.app.view.PrintTarget;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.markdown.MarkdownRenderer;
import io.github.ajdailey.qcaret.core.markdown.RenderedMarkdown;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * The pages of File > Print Rendered Markdown: the source rendered as the Basic preview renders it,
 * code blocks colored, and, on the job's thread, the pages laid out by {@link MarkdownPageLayout}
 * with the images {@link MarkdownPrintPreparation} read before. Image files follow the preview's
 * rules: an SVG, a file over {@link MarkdownImages#MAX_FILE_BYTES}, a picture too large to unpack
 * and a file that cannot be read print as a placeholder.
 */
final class MarkdownPrintJob implements PrintController.Pages {
  private final MarkdownPrintSheet sheet;
  private final MarkdownPageLayout layout;

  private MarkdownPrintJob(MarkdownPrintSheet sheet, MarkdownPageLayout layout) {
    this.sheet = sheet;
    this.layout = layout;
  }

  /**
   * A rendered source and the image files it draws.
   *
   * @param content the rendering
   * @param files the images to read, each once
   */
  record Rendering(MarkdownPreviewContent content, List<Path> files) {}

  /**
   * Renders a source. Reads no file.
   *
   * @param source the document
   * @param cancel checked per block and line
   * @return the rendering
   * @throws java.util.concurrent.CancellationException when canceled
   */
  @WorkerThread
  static Rendering render(MarkdownPrintSource source, CancellationToken cancel) {
    RenderedMarkdown rendered =
        new MarkdownRenderer().render(source.text(), source.folder(), cancel);
    List<int[]> tokens =
        MarkdownCodeTokens.of(rendered, source.grammars(), source.maxLineChars(), cancel);
    List<MarkdownImageRequest> images = MarkdownImages.requests(rendered);
    Set<Path> files = new LinkedHashSet<Path>();
    for (MarkdownImageRequest image : images) {
      if (!svg(image.path())) {
        files.add(image.path());
      }
    }
    MarkdownPreviewContent content =
        new MarkdownPreviewContent(rendered, tokens, MarkdownSpans.of(rendered, tokens), images);
    cancel.check();
    return new Rendering(content, new ArrayList<Path>(files));
  }

  /**
   * Starts the job and lays out its pages.
   *
   * @param name the document's name
   * @param rendering the rendered document
   * @param files its images, read before; any other prints as a placeholder
   * @param target the job
   * @param memory refuses a picture too large to unpack
   * @param cancel checked per image and line
   * @return the pages
   * @throws java.util.concurrent.CancellationException when canceled
   */
  @WorkerThread
  static MarkdownPrintJob start(
      String name,
      Rendering rendering,
      EmbeddedImages files,
      PrintTarget target,
      PictureMemory memory,
      CancellationToken cancel) {
    cancel.check();
    MarkdownPreviewContent content = rendering.content();
    MarkdownPrintSheet sheet = target.startMarkdown(name, content, memory);
    for (MarkdownImageRequest image : content.images()) {
      cancel.check();
      sheet.image(image, bytes(files, image.path()));
    }
    return new MarkdownPrintJob(sheet, MarkdownPageLayout.of(content.rendered(), sheet, cancel));
  }

  private static boolean svg(Path path) {
    Path file = path.getFileName();
    return file == null || file.toString().toLowerCase(Locale.ROOT).endsWith(".svg");
  }

  /** Returns an image's bytes, empty for one that was not read. */
  private static byte[] bytes(EmbeddedImages files, Path path) {
    try {
      return files.read(path);
    } catch (IOException e) {
      return new byte[0];
    }
  }

  @Override
  public int count() {
    return layout.pageCount();
  }

  @Override
  @WorkerThread
  public void print(int number, CancellationToken cancel) {
    cancel.check();
    sheet.page(layout.page(number));
  }
}
