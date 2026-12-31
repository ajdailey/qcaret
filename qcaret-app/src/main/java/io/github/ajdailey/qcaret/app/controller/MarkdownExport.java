package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.editor.MarkdownPage;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.ContentWriter;
import io.github.ajdailey.qcaret.core.io.SafeSave;
import io.github.ajdailey.qcaret.core.markdown.MarkdownRenderer;
import io.github.ajdailey.qcaret.core.markdown.MarkdownTree;
import io.github.ajdailey.qcaret.core.syntax.GrammarSet;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * File > Export as HTML: writes a Markdown tab's text, unsaved edits included, as one HTML page
 * that opens offline, with the Light palette's stylesheet inline and local images as {@code data:}
 * URIs; remote images are links and links stay as written. Three steps run under the busy cursor: a
 * {@code qcaret-io-} worker parses the text and refuses a target that is the document's own file
 * under any path ({@link #sameFile}); {@link ImageReads} reads the images, past those that do not
 * answer; a worker writes the page through {@link SafeSave}. A quit waits for an export as for a
 * Save a Copy As ({@link RunningCopies}). Confined to the UI thread.
 */
final class MarkdownExport {
  private final Workers workers;
  private final UiDispatcher ui;
  private final MainView view;
  private final DocumentGrammars grammars;
  private final Supplier<ImageReads> reads;
  private final SaveCopy.Window window;
  private final MarkdownRenderer renderer = new MarkdownRenderer();

  /**
   * Creates the export of one window.
   *
   * @param workers runs the first and the last step
   * @param ui receives the steps' results
   * @param view asks for the file
   * @param grammars the grammars code is colored with
   * @param reads gives what reads the images
   * @param window counts the running export and shows its result
   */
  MarkdownExport(
      Workers workers,
      UiDispatcher ui,
      MainView view,
      DocumentGrammars grammars,
      Supplier<ImageReads> reads,
      SaveCopy.Window window) {
    this.workers = workers;
    this.ui = ui;
    this.view = view;
    this.grammars = grammars;
    this.reads = reads;
    this.window = window;
  }

  /** Asks for a file and writes the tab's page to it. */
  void export(final OpenDocument d) {
    Path directory = d.file.path == null ? null : d.file.path.getParent();
    view.chooseSaveTarget(
        directory,
        htmlName(d.name()),
        new Consumer<Path>() {
          @Override
          public void accept(Path target) {
            if (target != null && !d.closed) {
              write(d, target);
            }
          }
        });
  }

  /**
   * Returns the proposed file name: the document's name with {@code .html} in place of its
   * extension.
   */
  static String htmlName(String name) {
    int dot = name.lastIndexOf('.');
    return (dot > 0 ? name.substring(0, dot) : name) + ".html";
  }

  /** Checks the target and lists the images; the rest follows on the UI thread. */
  private void write(final OpenDocument d, final Path target) {
    final Path own = d.file.path;
    final Page page =
        new Page(
            d.name(),
            own == null ? null : own.getParent(),
            grammars.current(),
            grammars.maxLineChars(),
            target);
    final TextSnapshot text = d.document.text();
    boolean started =
        new BusyWork(ui, view) {
          private IOException error;
          private boolean refused;

          @Override
          @WorkerThread
          void work() {
            try {
              PathFormText.check(target.toString());
              if (own != null && sameFile(target, own)) {
                refused = true;
                return;
              }
              page.tree = renderer.parse(text, new CancellationToken());
              page.images = MarkdownHtmlWriter.images(page.tree, page.folder);
            } catch (IOException e) {
              error = e;
            }
          }

          @Override
          void finished(boolean completed) {
            if (refused) {
              ended(page, false);
              window
                  .report()
                  .showInfo(
                      UiText.EXPORT_HTML_TITLE.text(),
                      UiText.EXPORT_HTML_SOURCE.format(page.title));
            } else if (error != null || !completed) {
              failed(page, error);
            } else {
              readImages(page);
            }
          }
        }.start(workers, Workers.Kind.IO);
    if (started) {
      window.writes().started(target);
      if (window.copies() != null) {
        window.copies().started(target);
      }
    }
  }

  /** One export on its way through the steps; each step sets what the next reads. */
  private static final class Page {
    final String title;
    final Path folder;
    final GrammarSet grammars;
    final int maxLineChars;
    final Path target;
    final EmbeddedImages files = new EmbeddedImages();
    MarkdownTree tree;
    List<Path> images;

    Page(String title, Path folder, GrammarSet grammars, int maxLineChars, Path target) {
      this.title = title;
      this.folder = folder;
      this.grammars = grammars;
      this.maxLineChars = maxLineChars;
      this.target = target;
    }

    /** Builds the page in UTF-8. */
    @WorkerThread
    byte[] bytes() {
      String body =
          MarkdownHtmlWriter.export(
                  tree, folder, grammars, maxLineChars, files, new CancellationToken())
              .body();
      return MarkdownPage.page(title, body, Palette.LIGHT).getBytes(StandardCharsets.UTF_8);
    }
  }

  /** Reads the page's images under the busy cursor, past those that do not answer. */
  private void readImages(final Page page) {
    view.setActive();
    page.files.loadOnce(
        page.images,
        reads.get(),
        new Runnable() {
          @Override
          public void run() {
            save(page);
            view.setIdle();
          }
        });
  }

  private void save(final Page page) {
    final WriteLocks locks = window.writes().locks();
    boolean started =
        new BusyWork(ui, view) {
          private IOException error;

          @Override
          @WorkerThread
          void work() {
            try (WriteLocks.Held held = locks.take(page.target)) {
              SafeSave.save(
                  page.target, null, MarkdownExport.bytes(page.bytes()), new CancellationToken());
            } catch (IOException e) {
              error = e;
            }
          }

          @Override
          void finished(boolean completed) {
            if (error != null || !completed) {
              failed(page, error);
              return;
            }
            UiText done =
                page.files.incomplete() ? UiText.EXPORT_HTML_DONE_WITHOUT : UiText.EXPORT_HTML_DONE;
            MainView shown = window.report();
            ended(page, false);
            shown.showNotice(done.format(page.title, page.target));
          }
        }.start(workers, Workers.Kind.IO);
    if (!started) {
      ended(page, true);
    }
  }

  /** Ends an export; {@code error} is null after an unchecked failure, which the log has. */
  private void failed(Page page, IOException error) {
    MainView shown = window.report();
    if (error != null) {
      shown.showInfo(
          UiText.EXPORT_HTML_TITLE.text(),
          UiText.EXPORT_HTML_FAILED.format(
              String.valueOf(page.target.getFileName()), PathFormText.message(error)));
    }
    ended(page, true);
  }

  private void ended(Page page, boolean failure) {
    window.writes().ended(page.target);
    if (window.copies() != null) {
      window.copies().ended(page.target, failure);
    }
  }

  /**
   * Reports whether a target names the document's file: the same normalized path, or an existing
   * file {@link Files#isSameFile} matches through a link or another spelling of the path.
   *
   * @param target the chosen file
   * @param own the document's file
   * @return true when writing the target would replace the document's file
   * @throws IOException when the files cannot be compared
   */
  @WorkerThread
  static boolean sameFile(Path target, Path own) throws IOException {
    if (target.toAbsolutePath().normalize().equals(own.toAbsolutePath().normalize())) {
      return true;
    }
    return Files.exists(target) && Files.exists(own) && Files.isSameFile(target, own);
  }

  private static ContentWriter bytes(final byte[] page) {
    return new ContentWriter() {
      @Override
      public void write(OutputStream out) throws IOException {
        out.write(page);
      }
    };
  }
}
