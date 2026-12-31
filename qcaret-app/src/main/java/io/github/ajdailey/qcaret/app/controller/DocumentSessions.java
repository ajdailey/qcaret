package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.core.document.LoadOptions;
import io.github.ajdailey.qcaret.core.document.SelectionSet;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The session state of one {@link DocumentController}'s documents: a session's tabs and dirty
 * buffers read from the entries, a session tab or a remembered file state applied to an entry, a
 * closing file's state kept in the {@link DocumentController.FileMemory}, and the Reopen Closed Tab
 * list. Confined to the UI thread.
 */
final class DocumentSessions {
  private static final Logger LOG = LoggerFactory.getLogger(DocumentSessions.class);

  private final DocumentController owner;
  private final List<OpenDocument> documents;
  private final Supplier<OpenDocument> selected;
  private final MainView view;
  private final DocumentGrammars grammars;
  private final MarkdownPreviews markdown;
  private final Deque<Path> closedPaths;
  private final HexPanes hex;
  private DocumentController.FileMemory memory;

  DocumentSessions(
      DocumentController owner,
      List<OpenDocument> documents,
      Supplier<OpenDocument> selected,
      MainView view,
      DocumentGrammars grammars,
      MarkdownPreviews markdown,
      Deque<Path> closedPaths,
      HexPanes hex) {
    this.owner = owner;
    this.documents = documents;
    this.selected = selected;
    this.view = view;
    this.grammars = grammars;
    this.markdown = markdown;
    this.closedPaths = closedPaths;
    this.hex = hex;
  }

  /** {@link DocumentController#setFileMemory}. */
  void setMemory(DocumentController.FileMemory value) {
    memory = value;
  }

  /** Returns a file's remembered state, or null when none is kept or nothing keeps it. */
  Session.FileState state(Path path) {
    return memory == null ? null : memory.state(path);
  }

  /**
   * Gives a recovered buffer with no session tab the Markdown mode its file's memory keeps, else
   * {@code markdown.openMode}, as an open does.
   *
   * @param d the buffer's tab
   * @param path the buffer's file, or null for an untitled buffer
   */
  void applyRecovered(OpenDocument d, Path path) {
    Session.FileState state = path == null ? null : state(path);
    if (state == null || state.markdown().isEmpty()) {
      markdown.opened(d);
    } else {
      markdown.restore(d, state.markdown());
    }
  }

  /**
   * Applies a file's remembered state to a document that opened it. Without a remembered Markdown
   * mode the tab takes {@code markdown.openMode} ({@link MarkdownPreviews#opened}).
   */
  void applyFile(OpenDocument d, Path path) {
    Session.FileState state = state(path);
    if (state == null) {
      markdown.opened(d);
      return;
    }
    d.setTabSettings(state.tabWidth(), state.insertSpaces());
    grammars.restore(d, state.language());
    if (state.markdown().isEmpty()) {
      markdown.opened(d);
    } else {
      markdown.restore(d, state.markdown());
    }
    SelectionSet set = SessionText.selections(state.selections(), d.document.text().length());
    d.editor.restoreView(set, state.top(), new int[0]);
    hex.restore(d, state.hex());
    view.documentStateChanged();
  }

  /** Applies a session tab's state to its document: settings, grammar, marks, views, read-only. */
  void applyTab(OpenDocument d, Session.Tab tab) {
    applySettings(d, tab);
    applyMarks(d, tab);
    applySplit(d, tab);
    for (int i = 0; i < Math.min(tab.views().size(), d.editors.size()); i++) {
      Session.View saved = tab.views().get(i);
      SelectionSet set = SessionText.selections(saved.selections(), d.document.text().length());
      d.editors.get(i).restoreView(set, saved.top(), SessionText.numbers(saved.folds()));
    }
    if (d.editors.size() > 1) {
      d.editor = d.editors.get(Math.min(tab.focused(), d.editors.size() - 1));
      d.editor.view().focus();
    }
    applyModes(d, tab);
    view.documentStateChanged();
  }

  private void applySettings(OpenDocument d, Session.Tab tab) {
    d.setTabSettings(tab.tabWidth(), tab.insertSpaces());
    grammars.restore(d, tab.language());
    if (tab.markdown().isEmpty()) {
      markdown.opened(d);
    } else {
      markdown.restore(d, tab.markdown());
    }
  }

  private void applySplit(OpenDocument d, Session.Tab tab) {
    if (tab.views().size() > 1) {
      owner.split(d, tab.sideBySide());
      int[] weights = SessionText.numbers(tab.weights());
      if (weights.length == 2 && weights[0] > 0 && weights[1] > 0) {
        d.tab.setSplitWeights(weights);
      }
    }
  }

  private void applyModes(OpenDocument d, Session.Tab tab) {
    hex.restore(d, tab.hex());
    applyReadOnly(d, tab);
  }

  private static void applyReadOnly(OpenDocument d, Session.Tab tab) {
    if (tab.readOnly() && !d.document.isReadOnly()) {
      d.document.clearPreedit();
      d.document.setReadOnly(true);
      d.updateTitle();
    }
  }

  /** Reports whether a session tab holds bookmarks, comments or folds. */
  private static boolean holdsMarks(Session.Tab tab) {
    for (Session.View saved : tab.views()) {
      if (!saved.folds().isEmpty()) {
        return true;
      }
    }
    return !tab.bookmarks().isEmpty() || !tab.comments().isEmpty();
  }

  /**
   * Applies a session tab to a tab the user opened for its file earlier: the tab settings, the
   * grammar and the read-only flag, and when it holds bookmarks, comments or folds, those, the
   * split and the Markdown and hex mode. The carets, the scroll and a split of the tab are the
   * user's. One with unsaved changes takes the bookmarks, comments and folds only.
   */
  void applyOver(OpenDocument d, Session.Tab tab) {
    boolean clean = !d.document.isDirty();
    if (clean) {
      d.setTabSettings(tab.tabWidth(), tab.insertSpaces());
      grammars.restore(d, tab.language());
      applyReadOnly(d, tab);
      view.documentStateChanged();
    }
    if (!holdsMarks(tab)) {
      return;
    }
    if (clean && !tab.markdown().isEmpty()) {
      markdown.restore(d, tab.markdown());
    }
    EditorController shown = d.editor;
    SelectionSet carets = shown.selections().selections();
    int top = shown.topLine();
    applyMarks(d, tab);
    boolean splits = clean && d.editors.size() == 1 && tab.views().size() > 1;
    if (splits) {
      applySplit(d, tab);
    }
    List<EditorController> editors = splits ? d.editors : List.of(shown);
    for (int i = 0; i < Math.min(tab.views().size(), editors.size()); i++) {
      Session.View saved = tab.views().get(i);
      int[] folds = SessionText.numbers(saved.folds());
      if (editors.get(i) == shown) {
        if (folds.length > 0) {
          shown.restoreView(carets, top, folds);
        }
      } else {
        SelectionSet set = SessionText.selections(saved.selections(), d.document.text().length());
        editors.get(i).restoreView(set, saved.top(), folds);
      }
    }
    d.editor = shown;
    if (splits) {
      // The split focused the view it added.
      shown.view().focus();
    }
    if (clean && !tab.hex().isEmpty()) {
      hex.restore(d, tab.hex());
    }
    view.documentStateChanged();
  }

  /** Adds a session tab's bookmarks and comments to a tab that has another entry's state. */
  void addMarks(OpenDocument d, Session.Tab tab) {
    applyMarks(d, tab);
  }

  private static boolean hasComment(OpenDocument d, int line) {
    String comment = d.bookmarks.comment(line);
    return comment != null && !comment.isEmpty();
  }

  private static void applyMarks(OpenDocument d, Session.Tab tab) {
    int lines = d.document.text().lineCount();
    for (int line : SessionText.numbers(tab.bookmarks())) {
      if (line < lines && !d.bookmarks.contains(line)) {
        d.bookmarks.toggle(line);
      }
    }
    for (Session.Comment comment : tab.comments()) {
      if (comment.line() < lines && !hasComment(d, comment.line())) {
        d.bookmarks.setComment(comment.line(), comment.text());
      }
    }
  }

  /** Returns a file being opened as the session tab a save writes until it answers. */
  Session.Tab unanswered(Path path, LoadOptions with, boolean readOnly) {
    Path file = path.toAbsolutePath().normalize();
    Session.FileState state = state(file);
    if (state == null) {
      state =
          new Session.FileState(
              "", "", "", owner.defaultTabWidth(), owner.defaultInsertSpaces(), "0,0", 0, "", "");
    }
    return new Session.Tab(
        file.toString(),
        "",
        "",
        with.forced() == null ? state.encoding() : with.forced().name(),
        state.language(),
        with.allowBinary(),
        state.tabWidth(),
        state.insertSpaces(),
        List.of(new Session.View(state.selections(), state.top(), "")),
        0,
        false,
        "",
        "",
        List.of(),
        readOnly,
        state.markdown(),
        state.hex());
  }

  private Session.Tab tab(OpenDocument d, String buffer) {
    List<Session.View> views = new ArrayList<Session.View>(2);
    for (EditorController e : d.editors) {
      views.add(
          new Session.View(
              SessionText.selections(e.selections().selections()),
              e.topLine(),
              SessionText.numbers(e.projection().collapsedLines())));
    }
    List<Session.Comment> comments = new ArrayList<Session.Comment>();
    for (int line : d.bookmarks.commentedLines()) {
      comments.add(new Session.Comment(line, d.bookmarks.comment(line)));
    }
    Path file = d.file.target();
    return new Session.Tab(
        file == null ? "" : file.toString(),
        d.untitled == null ? "" : d.untitled,
        buffer,
        d.file.forced == null ? "" : d.file.forced.name(),
        d.manualGrammar ? d.grammar : "",
        d.binary,
        d.document.tabWidth(),
        d.document.insertSpaces(),
        views,
        Math.max(0, d.editors.indexOf(d.editor)),
        d.sideBySide,
        d.editors.size() > 1 ? SessionText.numbers(d.tab.splitWeights()) : "",
        SessionText.numbers(d.bookmarks.lines()),
        comments,
        d.document.isReadOnly(),
        MarkdownPreviews.saved(d),
        HexPanes.saved(d));
  }

  /** Keeps a closing file's state in the {@link DocumentController.FileMemory}. */
  void rememberClosed(OpenDocument d) {
    if (d.file.path == null) {
      return;
    }
    if (memory != null && !d.binary && !owner.disposing()) {
      EditorController e = d.editor;
      memory.remember(
          new Session.FileState(
              d.file.path.toString(),
              d.file.forced == null ? "" : d.file.forced.name(),
              d.manualGrammar ? d.grammar : "",
              d.document.tabWidth(),
              d.document.insertSpaces(),
              SessionText.selections(e.selections().selections()),
              e.topLine(),
              MarkdownPreviews.saved(d),
              HexPanes.saved(d)));
    }
  }

  /** {@link DocumentController#sessionTabs} and the shown tab's index in them. */
  UnrestoredTabs.Merged saved(boolean buffers, UnrestoredTabs unrestored) {
    List<OpenDocument> open = new ArrayList<OpenDocument>();
    List<Session.Tab> tabs = new ArrayList<Session.Tab>();
    for (OpenDocument d : documents) {
      boolean snapshot = buffers && d.document.isDirty() && !d.binary;
      if (d.file.path != null || snapshot) {
        open.add(d);
        tabs.add(tab(d, snapshot ? d.bufferId : ""));
      }
    }
    return unrestored.merge(open, tabs, open.indexOf(selected.get()));
  }

  /** {@link DocumentController#dirtyBuffers}. */
  List<DocumentController.Buffer> dirtyBuffers() {
    List<DocumentController.Buffer> buffers = new ArrayList<DocumentController.Buffer>();
    for (OpenDocument d : documents) {
      if (d.document.isDirty() && !d.binary) {
        Path file = d.file.target();
        buffers.add(
            new DocumentController.Buffer(
                d.bufferId,
                d.document.snapshot(),
                file,
                d.untitled,
                d.file.watch == null ? null : d.file.watch.baseline(),
                d.manualGrammar ? d.grammar : "",
                SessionText.selections(d.editor.selections().selections())));
      }
    }
    return buffers;
  }

  /** {@link DocumentController#closedFiles}. */
  List<String> closedFiles() {
    List<String> list = new ArrayList<String>();
    for (Path path : closedPaths) {
      list.add(path.toString());
    }
    return list;
  }

  /** {@link DocumentController#restoreClosed}. */
  void restoreClosed(List<String> files) {
    for (String file : files) {
      try {
        if (closedPaths.size() < DocumentController.REOPEN_LIMIT) {
          closedPaths.addLast(Path.of(file));
        }
      } catch (InvalidPathException e) {
        LOG.debug("A closed file's path does not parse");
      }
    }
  }
}
