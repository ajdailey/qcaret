package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.config.MarkdownOpenMode;
import io.github.ajdailey.qcaret.app.config.Options;
import io.github.ajdailey.qcaret.app.config.PreviewRenderer;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.view.MarkdownViewMode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Browser fallback notice on a preview no mode change asked for: a restored tab, a tab opened
 * into {@code markdown.openMode}, and the user guide tab, which never posts it.
 */
class BrowserFallbackNoticeTest {
  @TempDir Path temp;

  private Harness harness;
  private DocumentController documents;

  @BeforeEach
  void create() throws InterruptedException {
    harness = new Harness(temp);
    documents = harness.application.documents();
    final GrammarLibrary library = harness.application.grammars();
    harness.application.loadGrammars();
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return library.set() != null;
          }
        },
        "grammars read");
  }

  @AfterEach
  void close() throws InterruptedException {
    documents.dispose();
    harness.close();
  }

  @Test
  void aRestoredPreviewPostsTheNoticeOnceWhileASavedBrowserCannotRun() throws Exception {
    harness.view.browserUnavailable = "mock reason";
    setRenderer(PreviewRenderer.BROWSER);
    restore(write("a.md"), "preview");
    awaitMode(MarkdownViewMode.PREVIEW);
    assertEquals(1, fallbackNotices());
    harness.application.execute(CommandId.MARKDOWN_SOURCE);
    awaitMode(MarkdownViewMode.SOURCE);
    harness.application.execute(CommandId.MARKDOWN_SPLIT);
    awaitMode(MarkdownViewMode.SPLIT);
    restore(write("b.md"), "preview");
    awaitMode(MarkdownViewMode.PREVIEW);
    assertEquals(1, fallbackNotices());
  }

  @Test
  void aTabOpenedIntoPreviewPostsTheNoticeWhileASavedBrowserCannotRun() throws Exception {
    harness.view.browserUnavailable = "mock reason";
    setRenderer(PreviewRenderer.BROWSER);
    setOpenMode(MarkdownOpenMode.PREVIEW);
    harness.open(write("a.md"));
    awaitMode(MarkdownViewMode.PREVIEW);
    assertEquals(1, fallbackNotices());
  }

  @Test
  void aRestoredPreviewPostsNoNoticeWhereBrowserRuns() throws Exception {
    setRenderer(PreviewRenderer.BROWSER);
    restore(write("a.md"), "preview");
    awaitMode(MarkdownViewMode.PREVIEW);
    assertEquals(0, fallbackNotices());
  }

  @Test
  void aRestoredPreviewPostsNoNoticeWithBasicSaved() throws Exception {
    harness.view.browserUnavailable = "mock reason";
    setRenderer(PreviewRenderer.BASIC);
    restore(write("a.md"), "preview");
    awaitMode(MarkdownViewMode.PREVIEW);
    assertEquals(0, fallbackNotices());
  }

  @Test
  void theUserGuideTabPostsNoNotice() throws Exception {
    harness.view.browserUnavailable = "mock reason";
    setRenderer(PreviewRenderer.BROWSER);
    harness.application.execute(CommandId.USER_GUIDE);
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.activeGuide()
                && ((MarkdownPreview) documents.markdownPreview()).shown() != null
                && harness.view.active.get() == 0;
          }
        },
        "guide tab rendered");
    harness.application.execute(CommandId.MARKDOWN_SPLIT);
    awaitMode(MarkdownViewMode.SPLIT);
    assertEquals(0, fallbackNotices());
  }

  private Path write(String name) throws Exception {
    return Files.writeString(temp.resolve(name), "# Mock\n", StandardCharsets.UTF_8);
  }

  private void setRenderer(PreviewRenderer renderer) {
    Settings settings = harness.application.settings();
    Options options = settings.current().options();
    settings.set(settings.current().withOptions(options.withPreviewRenderer(renderer)));
  }

  private void setOpenMode(MarkdownOpenMode mode) {
    Settings settings = harness.application.settings();
    Options options = settings.current().options();
    settings.set(settings.current().withOptions(options.withMarkdownOpenMode(mode)));
  }

  private void awaitMode(final MarkdownViewMode mode) throws InterruptedException {
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.markdownMode() == mode && harness.view.active.get() == 0;
          }
        },
        "mode " + mode + ", was " + documents.markdownMode());
    harness.awaitIdle("mode " + mode);
  }

  private int fallbackNotices() {
    int n = 0;
    for (String shown : harness.view.notices) {
      n += shown.equals(UiText.MARKDOWN_BROWSER_FALLBACK.text()) ? 1 : 0;
    }
    return n;
  }

  private void restore(Path file, String markdown) throws InterruptedException {
    final int before = documents.count();
    final Session.Tab tab =
        new Session.Tab(
            file.toString(),
            "",
            "",
            "",
            "",
            false,
            4,
            false,
            List.of(new Session.View("0,0", 0, "")),
            0,
            false,
            "",
            "",
            List.of(),
            false,
            markdown);
    documents.beginRestore(List.of(tab), -1);
    Restores.restore(
        documents,
        tab,
        new Consumer<String>() {
          @Override
          public void accept(String name) {
            throw new AssertionError("not restored: " + name);
          }
        },
        new Runnable() {
          @Override
          public void run() {
            documents.restoreEnded();
          }
        });
    harness.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return documents.count() == before + 1;
          }
        },
        "restored " + file.getFileName());
    harness.awaitIdle("restore");
  }
}
