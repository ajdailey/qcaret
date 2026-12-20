package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.about.UserGuide;
import io.github.ajdailey.qcaret.app.editor.DisplayProjection;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.document.LoadOptions;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.text.TextEncoding;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The user guide tab of one window. {@link #show} reads the guide's Markdown from the jar on a
 * {@code qcaret-io-} worker under the busy cursor into an untitled document named {@link
 * UiText#GUIDE_TITLE}, opened read-only in Preview at the end of the tab row; {@link
 * MarkdownPreviews} renders it with Basic and reads its images from the jar, so nothing is written
 * to disk. The document never turns dirty, so no session or recovery file holds it, and Save, Save
 * As and Read-Only refuse it. While the tab is open, {@link #show} selects it. A heading id moves
 * the caret and the preview to that heading ({@link HeadingJumps}). Confined to the UI thread.
 */
final class GuideTab {
  private static final Logger LOG = LoggerFactory.getLogger(GuideTab.class);

  private final DocumentController owner;
  private final Workers workers;
  private final UiDispatcher ui;
  private final MainView view;
  private final List<OpenDocument> documents;
  private final DocumentGrammars grammars;
  private final MarkdownPreviews markdown;
  private boolean reading;
  private String heading;

  GuideTab(
      DocumentController owner,
      Workers workers,
      UiDispatcher ui,
      MainView view,
      List<OpenDocument> documents,
      DocumentGrammars grammars,
      MarkdownPreviews markdown) {
    this.owner = owner;
    this.workers = workers;
    this.ui = ui;
    this.view = view;
    this.documents = documents;
    this.grammars = grammars;
    this.markdown = markdown;
  }

  /**
   * Selects the guide tab, opening it first when the window has none.
   *
   * @param at the GitLab id of the heading to show, or null to keep the tab's place (the top for a
   *     new tab)
   */
  void show(String at) {
    OpenDocument open = find();
    if (open != null) {
      open.tab.select();
      jump(open, at, false);
      return;
    }
    heading = at;
    if (reading) {
      return;
    }
    final LoadOptions options = owner.loadOptions();
    BusyWork read =
        new BusyWork(ui, view) {
          private Document document;
          private DisplayProjection.Layout layout;
          private String failure;

          @Override
          @WorkerThread
          void work() {
            try {
              document =
                  Document.of(
                      UserGuide.text(),
                      TextEncoding.of(StandardCharsets.UTF_8, false),
                      options.empty(),
                      options.limits());
              layout = DisplayProjection.layout(document.text(), 0, new CancellationToken());
            } catch (IOException e) {
              failure = LogText.oneLine(e.getMessage());
              LOG.warn("Cannot read the user guide: {}", LogText.oneLine(e.getMessage()));
            }
          }

          @Override
          void finished(boolean completed) {
            reading = false;
            if (owner.disposing()) {
              return;
            }
            if (layout == null) {
              if (failure != null) {
                view.showNotice(UiText.NOTICE_GUIDE_READ_FAILED.format(failure));
              }
              return;
            }
            OpenDocument d = find();
            boolean fresh = d == null;
            if (fresh) {
              d = add(document, layout);
            }
            d.tab.select();
            jump(d, heading, fresh);
          }
        };
    reading = read.start(workers, Workers.Kind.IO);
  }

  /** Returns the window's guide tab, or null. */
  private OpenDocument find() {
    for (OpenDocument d : documents) {
      if (d.guide && !d.closed) {
        return d;
      }
    }
    return null;
  }

  private OpenDocument add(Document document, DisplayProjection.Layout layout) {
    OpenDocument d = owner.addGuide(document, layout, UiText.GUIDE_TITLE.text());
    d.guide = true;
    document.setReadOnly(true);
    d.updateTitle();
    grammars.restore(d, MarkdownPreviews.MARKDOWN);
    markdown.restore(d, MarkdownPreviews.PREVIEW);
    return d;
  }

  private void jump(OpenDocument d, String at, boolean fresh) {
    if (at != null) {
      owner.jumpToHeading(d.editor, at, fresh);
    }
  }
}
