package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.view.MarkdownHtml;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.markdown.MarkdownRenderer;
import io.github.ajdailey.qcaret.core.markdown.MarkdownTree;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The images a Browser preview page leaves out. */
class PagePicturesTest {
  @Test
  void aPageHoldsItsPixelsAndNoPictureThatCannotBeRead() {
    PagePictures pictures = new PagePictures();
    byte[] half = MockPng.of(1 << 13, 1 << 14);
    assertTrue(pictures.take(Path.of("half.png"), half));
    assertFalse(
        pictures.take(Path.of("big.png"), MockPng.of(1 << 14, 1 << 14)), "one picture's limit");
    assertFalse(pictures.take(Path.of("damaged.png"), new byte[] {1, 2, 3}));
    assertTrue(pictures.take(Path.of("half.png"), half));
    assertFalse(pictures.take(Path.of("small.png"), MockPng.of(1, 1)), "the page's limit");
    assertTrue(pictures.take(Path.of("a.svg"), "<svg/>".getBytes(StandardCharsets.UTF_8)));
  }

  /** Regression: thousands of references to a refused file kept a core busy for minutes. */
  @Test
  void aRefusedFileIsCheckedOnce() {
    PagePictures pictures = new PagePictures();
    Path file = Path.of("a.png");
    assertFalse(pictures.take(file, new byte[] {1, 2, 3}));
    assertFalse(pictures.take(file, MockPng.of(1, 1)), "not read again");
    assertTrue(pictures.take(Path.of("b.png"), MockPng.of(1, 1)));
  }

  /** Regression: the browser control, in QCaret's process on macOS, unpacked any picture. */
  @Test
  void theBrowserPreviewLeavesAGiganticPictureOutAndTheExportKeepsIt(@TempDir Path temp)
      throws Exception {
    Files.write(temp.resolve("small.png"), MockPng.of(2, 2));
    Files.write(temp.resolve("big.png"), MockPng.of(60000, 60000));
    EmbeddedImages files = new EmbeddedImages();
    files.load(temp.resolve("small.png"));
    files.load(temp.resolve("big.png"));
    MarkdownTree tree =
        new MarkdownRenderer()
            .parse("![one](small.png)\n\n![two](big.png)\n", new CancellationToken());
    MarkdownHtml preview =
        MarkdownHtmlWriter.preview(tree, temp, null, 1000, files, new CancellationToken());
    assertTrue(preview.body().contains("alt=\"one\""), preview.body());
    assertFalse(preview.body().contains("alt=\"two\""), preview.body());
    assertTrue(preview.body().contains("two"), preview.body());
    MarkdownHtml export =
        MarkdownHtmlWriter.export(tree, temp, null, 1000, files, new CancellationToken());
    assertTrue(export.body().contains("alt=\"two\""), export.body());
  }
}
