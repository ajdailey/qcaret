package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.config.Options;
import io.github.ajdailey.qcaret.app.config.UiState;
import io.github.ajdailey.qcaret.app.editor.Bookmarks;
import io.github.ajdailey.qcaret.app.editor.DisplayProjection;
import io.github.ajdailey.qcaret.app.editor.FoldRegionSource;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.print.MarkdownPrintSource;
import io.github.ajdailey.qcaret.app.print.PrintSource;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.session.Session;
import io.github.ajdailey.qcaret.app.session.SessionText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.BinaryChoice;
import io.github.ajdailey.qcaret.app.view.DocumentsView;
import io.github.ajdailey.qcaret.app.view.EditorInput;
import io.github.ajdailey.qcaret.app.view.HexMode;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewInput;
import io.github.ajdailey.qcaret.app.view.MarkdownViewMode;
import io.github.ajdailey.qcaret.app.view.TabInput;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.app.view.UnsavedChoice;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.document.Anchor;
import io.github.ajdailey.qcaret.core.document.Bias;
import io.github.ajdailey.qcaret.core.document.BinaryFileException;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.document.DocumentFiles;
import io.github.ajdailey.qcaret.core.document.DocumentSnapshot;
import io.github.ajdailey.qcaret.core.document.LoadCost;
import io.github.ajdailey.qcaret.core.document.LoadOptions;
import io.github.ajdailey.qcaret.core.document.LoadedFile;
import io.github.ajdailey.qcaret.core.document.Selection;
import io.github.ajdailey.qcaret.core.document.SelectionListener;
import io.github.ajdailey.qcaret.core.document.SelectionModel;
import io.github.ajdailey.qcaret.core.document.SelectionSet;
import io.github.ajdailey.qcaret.core.document.TextCodingException;
import io.github.ajdailey.qcaret.core.hex.HexRows;
import io.github.ajdailey.qcaret.core.io.FileBaseline;
import io.github.ajdailey.qcaret.core.io.FileStamp;
import io.github.ajdailey.qcaret.core.syntax.Grammar;
import io.github.ajdailey.qcaret.core.text.Charsets;
import io.github.ajdailey.qcaret.core.text.LineEnding;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.text.TextEncoding;
import io.github.ajdailey.qcaret.core.watch.CheckSlots;
import io.github.ajdailey.qcaret.core.watch.FileCheck;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The documents of one window, one tab each: New, Open, Save, Save As and Close, the
 * unsaved-changes prompt, split views and the window-wide word wrap setting. Confined to the UI
 * thread.
 *
 * <ul>
 *   <li>Open goes through {@link DocumentOpener}: the heap-budget check, the load and the rows on a
 *       worker. A missing file opens an empty document for its path; a file already open selects
 *       its tab. A document whose text does not encode back to the file's bytes opens read-only
 *       with a notice, and Save refuses it while it stays read-only. A binary file opens only after
 *       the user accepts a read-only ISO-8859-1 view; that document is never written: Save and Save
 *       As refuse it, whatever calls them.
 *   <li>Reopen with an encoding loads the file again with that charset, or with detection, and
 *       replaces the clean document in its tab once loaded; a failed load leaves the document open.
 *       Save with an encoding changes only what the next save writes. Converting the line endings
 *       computes the new text on a {@code qcaret-cpu-} worker and applies it as one undo step,
 *       dropped when the document changed meanwhile.
 *   <li>Save and reload run in {@link SaveAndReload}. Save writes a {@link DocumentSnapshot}
 *       through {@link DocumentFiles#save} on a {@code qcaret-io-} worker while editing goes on;
 *       the document is clean once the snapshot's state is current. A save while one runs for the
 *       same document shows a notice instead. Esc in the editor and closing the tab cancel a
 *       running save, which leaves the target unchanged when the cancel lands before the file is
 *       replaced; an in-place write that has begun runs to its end. Esc also cancels a running
 *       comparison. Save As onto a file another tab holds, in any window, closes that tab once the
 *       write succeeds, asking first when it has unsaved changes.
 *   <li>Each document with a file is checked through {@link ExternalChanges} on the path the user
 *       opened: a clean document reloads a changed file as one undo step, a dirty one asks Keep
 *       Mine, Reload or Compare, a deleted file leaves its buffer open, marked missing and dirty. A
 *       save that finds the file changed asks Overwrite, Reload, Compare or Cancel. Reload from
 *       Disk reads the file on demand, asking first when the document is dirty.
 *   <li>Closing a dirty document asks Save, Don't Save or Cancel; Save closes once the save
 *       succeeds. {@link #closeAll} asks for each dirty document in tab order and stops at Cancel.
 *       {@link TabUse} picks the tab shown after a close and closes the shown tab last in a bulk
 *       close.
 *   <li>A closed document releases its {@link MemoryBudget} reservation. The paths of the last
 *       {@value #REOPEN_LIMIT} closed files are kept for Reopen Closed Tab and File > Recently
 *       Closed, newest first; each file's caret, top line, tab settings, forced charset and chosen
 *       grammar go to the {@link FileMemory} and apply when the file opens again.
 *   <li>{@link #restore} opens a session's tab with its state; {@link #addRecovered} opens a
 *       recovered buffer dirty, and the original file is written only by a Save.
 *   <li>Tab width, indentation with spaces and read-only are per document; a binary file's view
 *       stays read-only. A document without saved state takes the width and the indentation of
 *       {@link #setTabDefaults}.
 *   <li>A tab shows its document in one view or two ({@link #split}); each view is an {@link
 *       EditorController} with its own selections and rows, and the focused one receives menu
 *       commands. Closing the tab disposes every view.
 *   <li>Each document has a {@link SyntaxHighlighter} its views paint from. Its grammar is detected
 *       on a {@code qcaret-cpu-} worker from the file name and the first line when the document
 *       opens, when a save gives it another name and when the grammars are read again, unless the
 *       user chose one ({@link #setSyntax}). The last {@value UiState#MAX_RECENT_GRAMMARS} grammars
 *       chosen, Plain Text included, are saved in {@code syntax.recent}.
 *   <li>Bookmarks are per document, shared by its views. Word completion ({@link WordCompletion})
 *       reads every open document. Show Whitespace, Show Line Endings and the completion trigger
 *       apply to every editor of the window.
 * </ul>
 *
 * <p>Loads, saves and conversions each count as one operation of the view's {@link
 * io.github.ajdailey.qcaret.app.view.ActivityIndicator} until their worker ends. A change of the
 * selected document or of its file, dirty, read-only, encoding or line-ending state calls {@link
 * MainView#documentStateChanged}.
 */
public final class DocumentController {
  private static final Logger LOG = LoggerFactory.getLogger(DocumentController.class);

  /** Closed files Reopen Closed Tab remembers. */
  static final int REOPEN_LIMIT = 20;

  private final Workers workers;
  private final UiDispatcher ui;
  private final MainView view;
  private final MemoryBudget budget;
  private LoadOptions options;
  private final DocumentOpener opener;
  private final List<OpenDocument> documents = new ArrayList<OpenDocument>();
  private final Deque<Path> closedPaths = new ArrayDeque<Path>();
  private boolean disposing;
  private OpenDocument active;
  private int nextUntitled = 1;
  private Elsewhere elsewhere;
  private boolean wrap;
  private final DocumentGrammars grammars;
  private final MarkdownPreviews markdown;
  private final GuideTab guide;
  private final HexViewers hexViewers;
  private final HexPanes hex;
  private final HeadingJumps headings;
  private final MarkdownExport htmlExport;
  private final DocumentEncodings encodings;
  private final TabClosing closing;
  private final DocumentSessions sessions;
  private final WordCompletion completion;
  private final SymbolCache symbols;
  private boolean showWhitespace;
  private boolean showLineEndings;
  private int completionChars;
  private boolean autoClose = true;
  private boolean overviewShown = true;
  private boolean lineNumbersShown = true;
  private OverviewSources overviewSources;
  private Consumer<Document> closeListener;
  private final TabUse use = new TabUse();
  private final ExternalChanges changes;
  private CompareController compare;
  private int defaultTabWidth = Document.DEFAULT_TAB_WIDTH;
  private boolean defaultInsertSpaces;
  private long opens;
  private final DocumentSettings declared;
  private final SaveAndReload files;
  private final SaveCopy copies;
  private final Supplier<OpenDocument> selected =
      new Supplier<OpenDocument>() {
        @Override
        public OpenDocument get() {
          return active;
        }
      };

  /**
   * One open on its way through the opener, created per {@link DocumentOpener#open} and holding
   * what that open is to do once it ends. It receives one terminal call, or none once the opener is
   * closed or the workers refuse the task; a session restore goes on in each of those calls, or
   * once the file is late. A retry without the remembered encoding reuses the object, so its
   * callback, restore and given path survive.
   */
  final class Open implements DocumentOpener.Listener {
    private final long number = ++opens;

    /** The request this open belongs to and the file's position in it. */
    private final Opening<OpenDocument> opening;

    private final int part;

    /** The tab the file landed in, or null. */
    private OpenDocument tab;

    /** True once another window shows the file. */
    private boolean shownElsewhere;

    /** Receives the tab's focused editor once the document shows, or null. */
    Consumer<EditorController> then;

    /** The session tab this open restores, or null; emptied as the restore ends. */
    Restoring restoring;

    /** The patience shared by the files of the request. */
    OpenTurns.Patience patience = opener.patience();

    /** The path the file was reported late as, or null. */
    private Path late;

    /** A file the user opens as the session keeps it until it answers, or null. */
    private UnrestoredTabs.Entry unanswered;

    /** The document a reopen replaces, or null for an open of a file. */
    OpenDocument reopened;

    /** The revision a reopen replaces; an edit since then keeps the document. */
    long revision;

    /** Cancels a reopen's load. */
    CancellationToken load;

    /** Skips the charset remembered for the file. */
    boolean detect;

    private Path given;
    private Charset forced;
    private boolean remembered;

    /** Creates a single open, which shows its tab. */
    Open() {
      this(new Opening<OpenDocument>(1, Opening.Source.COMMAND, active));
    }

    /**
     * Creates the next open of a request.
     *
     * @param opening the request
     */
    Open(Opening<OpenDocument> opening) {
      this(opening, opening.add());
    }

    private Open(Opening<OpenDocument> opening, int part) {
      this.opening = opening;
      this.part = part;
    }

    /**
     * Ends the open unread at the document already open at the real path: in this window as a
     * landed tab, in another by selecting it there. A reopen always reads.
     */
    @Override
    public boolean resolved(Path requested, Path path) {
      OpenDocument d = reopened == null ? find(path) : null;
      if (d != null) {
        restoreOnto(DocumentController.this, d);
        landed(path, d);
        ended();
        return true;
      }
      if (openElsewhere(path)) {
        ended();
        return true;
      }
      if (given == null) {
        given = requested.toAbsolutePath().normalize();
      }
      return false;
    }

    /**
     * Ends the open at the tab another window has, which shows it. A late file and a session's
     * leave that window as it is.
     */
    private boolean openElsewhere(Path path) {
      if (reopened != null || elsewhere == null) {
        return false;
      }
      if (restoring == null && !opening.isLate(part)) {
        shownElsewhere = elsewhere.show(DocumentController.this, path, then);
      } else {
        Document document = elsewhere.documentAt(path);
        DocumentController holder = document == null ? null : elsewhere.holderOf(document);
        if (holder != null) {
          restoreOnto(holder, holder.entry(document));
          shownElsewhere = true;
        }
      }
      return shownElsewhere;
    }

    /** Gives a session tab's state to the tab the user opened for the file meanwhile. */
    private void restoreOnto(DocumentController holder, OpenDocument d) {
      if (restoring == null) {
        return;
      }
      if (holder.unrestored.restored(d)) {
        // Two entries of one file: the second one's state holds, with the marks of both.
        if (holder == DocumentController.this && !opening.isLate(part) && !d.document.isDirty()) {
          sessions.applyTab(d, restoring.entry().tab());
        } else {
          holder.sessions.addMarks(d, restoring.entry().tab());
        }
      } else if (restoring.entry().waits()) {
        takeOver(holder, d, restoring.entry(), false);
      }
    }

    /**
     * Gives a tab an entry's state. An entry whose state does not apply stays in the session, with
     * a notice.
     *
     * @param fresh true for a tab this open adds, which takes what a restore gives; an open tab
     *     keeps its carets and scroll
     */
    private void takeOver(
        DocumentController holder, OpenDocument d, UnrestoredTabs.Entry from, boolean fresh) {
      boolean taken = false;
      try {
        if (fresh) {
          holder.sessions.applyTab(d, from.tab());
        } else {
          holder.sessions.applyOver(d, from.tab());
        }
        from.opened(d);
        taken = true;
      } finally {
        if (!taken) {
          from.keep();
          view.queueNotice(UiText.OPEN_MARKS_NOT_ADDED.format(d.name()));
        }
      }
    }

    /** Chooses the charset: the open's, the session's or the remembered one. */
    @Override
    public LoadOptions options(Path path, LoadOptions requested) {
      if (requested.allowBinary()) {
        return requested;
      }
      if (requested.forced() != null) {
        forced = requested.forced();
        return requested;
      }
      if (detect) {
        return requested;
      }
      Session.Tab saved = restoring == null ? savedTab(path) : restoring.entry().tab();
      Session.FileState state = sessions.state(path);
      String name = saved != null ? saved.encoding() : state == null ? "" : state.encoding();
      if (name.isEmpty()) {
        return requested;
      }
      Charset charset = SessionText.charset(name);
      if (charset == null) {
        LOG.warn("The remembered encoding {} is not available; detecting", LogText.oneLine(name));
        return requested;
      }
      forced = charset;
      remembered = true;
      return requested.withForced(charset);
    }

    @Override
    public void opened(Path path, LoadedFile file, DisplayProjection.Layout layout, long reserved) {
      endReopen();
      try {
        loaded(path, file, layout, reserved);
      } finally {
        ended();
      }
    }

    private void loaded(
        Path path, LoadedFile file, DisplayProjection.Layout layout, long reserved) {
      int index = opening.index(part, documents);
      if (reopened != null) {
        if (!path.equals(reopened.file.path) || !documents.contains(reopened)) {
          budget.release(reserved);
          return;
        }
        if (reopened.document.revision() != revision || reopened.document.isDirty()) {
          budget.release(reserved);
          landed(path, reopened);
          return;
        }
        index = documents.indexOf(reopened);
        discard(reopened);
      } else {
        for (OpenDocument d : documents) {
          if (path.equals(d.file.path)) {
            budget.release(reserved);
            restoreOnto(DocumentController.this, d);
            landed(path, d);
            return;
          }
        }
        if (openElsewhere(path)) {
          budget.release(reserved);
          return;
        }
      }
      Document document = file.document();
      OpenDocument d = add(document, path, file.stamp(), reserved, layout, index, file.binary());
      if (reopened == null) {
        added(d);
      }
      d.file.forced = forced;
      files.watch(d, given == null ? path : given, file.baseline());
      if (reopened != null || restoring != null) {
        placed(path, d, file);
        return;
      }
      UnrestoredTabs.Entry kept = keptEntry(path);
      if (kept == null) {
        sessions.applyFile(d, path);
        placed(path, d, file);
        return;
      }
      try {
        // Before the tab lands: the request's line and flags hold over the entry's.
        takeOver(DocumentController.this, d, kept, true);
      } finally {
        placed(path, d, file);
      }
    }

    /** Lands a new tab, guards its bytes and applies what its session tab and its file say. */
    private void placed(Path path, OpenDocument d, LoadedFile file) {
      Document document = d.document;
      landed(path, d);
      if (file.binary()) {
        document.setReadOnly(true);
        d.updateTitle();
        view.documentStateChanged();
      } else if (!file.roundTrips()) {
        files.guardBytes(d);
        String readOnly =
            UiText.OPEN_READ_ONLY.format(
                d.name(), file.detection().encoding().charset().displayName());
        if (restoring == null) {
          view.showInfo(UiText.OPEN_TITLE.text(), readOnly);
        } else {
          if (LOG.isInfoEnabled()) {
            LOG.info("{}", LogText.oneLine(readOnly));
          }
          view.queueNotice(readOnly);
        }
        d.updateTitle();
        view.documentStateChanged();
      }
      if (restoring != null) {
        sessions.applyTab(d, restoring.entry().tab());
      }
      if (file.settings().any()) {
        declared.apply(d, file.settings());
      }
    }

    /**
     * The file has a tab, which shows as {@link Opening} chooses. The callback runs unless a later
     * open's already reached the tab, so an older open ending last does not move the caret back.
     */
    private void landed(Path path, OpenDocument d) {
      land(d);
      if (restoring == null) {
        fileOpened(path);
      }
      if (then != null && number > d.landed) {
        d.landed = number;
        then.accept(d.editor);
      }
    }

    @Override
    public void tooLarge(Path path, LoadCost cost, long available, long maxHeap) {
      endReopen();
      try {
        if (!skipRestore(path)) {
          view.showTooLarge(
              TooLargeText.of(path, cost, available, maxHeap),
              new Runnable() {
                @Override
                public void run() {
                  hexViewers.open(path);
                }
              });
        }
      } finally {
        ended();
      }
    }

    /** A session's tab counts as skipped. */
    @Override
    public void canceled(Path path) {
      endReopen();
      ended();
    }

    /** The request goes on without the file; a reopen has its tab already. */
    @Override
    public void late(Path path) {
      if (reopened != null || late != null) {
        return;
      }
      late = path;
      waiting.add(path);
      showLanded(opening.late(part));
      reportEnd();
      if (restoring != null) {
        restoring.late().run();
      }
      sessionChanged();
    }

    @Override
    public void failed(Path path, IOException error, boolean gone) {
      forced = null;
      if (remembered && error instanceof TextCodingException) {
        LOG.warn("A remembered encoding does not decode a file; detecting");
        remembered = false;
        detect = true;
        opener.open(path, options, patience, this);
        return;
      }
      endReopen();
      try {
        OpenDocument opened = restoring == null ? null : find(path);
        if (opened != null) {
          // The user opened the file while the entry waited.
          restoreOnto(DocumentController.this, opened);
          land(opened);
        } else {
          if (!gone && !(error instanceof BinaryFileException)) {
            keep();
          }
          boolean counted = restoring != null && error instanceof DocumentOpener.NotTriedException;
          if (!counted && !skipRestore(path)) {
            report(path, error);
          }
        }
      } finally {
        ended();
      }
    }

    private void report(final Path path, IOException error) {
      if (reopened == null && error instanceof BinaryFileException) {
        view.askBinaryOpen(
            String.valueOf(path.getFileName()),
            new Consumer<BinaryChoice>() {
              @Override
              public void accept(BinaryChoice choice) {
                if (choice == BinaryChoice.HEX_VIEWER) {
                  hexViewers.open(path);
                } else if (choice == BinaryChoice.TEXT) {
                  open(path, options.asBinary());
                }
              }
            });
        return;
      }
      if (reopened == null
          && error instanceof NoSuchFileException
          && path.isAbsolute()
          && path.getParent() != null) {
        Document document = Document.of("", newFileEncoding(), options.empty(), options.limits());
        OpenDocument d =
            add(
                document,
                path,
                null,
                0,
                DisplayProjection.Layout.empty(document.text()),
                opening.index(part, documents),
                false);
        added(d);
        files.watch(d, path.normalize(), null);
        declared.readForNewFile(d, path);
        land(d);
        if (then != null) {
          then.accept(d.editor);
        }
        return;
      }
      LOG.debug("Open failed: {}", LogText.oneLine(String.valueOf(path)));
      // Files not tried come in numbers: no message box each.
      boolean box = !(error instanceof DocumentOpener.NotTriedException);
      if (box && opening.mayShow(part, active)) {
        view.showInfo(UiText.OPEN_TITLE.text(), OpenFailure.text(path, error));
      } else {
        view.queueNotice(OpenFailure.text(path, error));
      }
    }

    private void endReopen() {
      if (reopened != null && reopened.reopen == this) {
        reopened.reopen = null;
      }
    }

    private void land(OpenDocument d) {
      tab = d;
      OpenDocument shows = opening.landed(part, d, active);
      showLanded(shows);
      if (restoring != null) {
        if (restoring.entry().waits()) {
          restoring.entry().opened(d);
        }
        if (shows != null) {
          unrestored.shown(d);
        }
      }
      reportEnd();
    }

    /** Records the new tab's place and closes the pristine Untitled it replaces, if any. */
    private void added(OpenDocument d) {
      opening.placed(part, d);
      OpenDocument replaced = restoring == null ? PristineUntitled.replacedBy(documents, d) : null;
      if (replaced != null) {
        discard(replaced);
      }
    }

    /** The open ended: a file without a tab may leave another file's tab to show. */
    private void ended() {
      if (late != null) {
        waiting.remove(late);
      }
      endEntry();
      if (shownElsewhere) {
        showLanded(opening.shownElsewhere(part));
        reportEnd();
      } else if (tab == null) {
        showLanded(opening.unopened(part));
        reportEnd();
      }
      Restoring restored = restoring;
      restoring = null;
      if (restored != null) {
        restored.done().run();
      }
    }

    /**
     * Keeps the file's entry in the session: its drive failed. A file the user opened that failed
     * in time showed the user why and leaves none.
     */
    private void keep() {
      if (restoring != null) {
        restoring.entry().keep();
        view.documentStateChanged();
      } else if (unanswered != null && late != null) {
        unanswered.keep();
        view.documentStateChanged();
      }
    }

    /** Ends the entry of a file that got no tab and is not kept, and of one the user opened. */
    private void endEntry() {
      UnrestoredTabs.Entry entry = restoring == null ? unanswered : restoring.entry();
      if (entry != null && entry.waits()) {
        entry.end();
        unrestored.ended(entry);
      }
      if (late != null || (tab == null && restoring != null)) {
        sessionChanged();
      }
    }

    /** Opens a file the user names; until it answers the session holds it as a tab. */
    private void start(Path path, LoadOptions with, boolean readOnly) {
      Path file = path.toAbsolutePath().normalize();
      boolean held = elsewhere == null ? unrestored.holds(file) : elsewhere.holdsEntry(file);
      if (!held) {
        unanswered = unrestored.opening(sessions.unanswered(file, with, readOnly), opening, part);
      }
      opener.open(path, with, patience, this);
    }

    /**
     * Returns the kept entry of a file the user opens, this window's before another's, or null. The
     * entry's own open failed; one that still waits takes its tab itself.
     */
    private UnrestoredTabs.Entry keptEntry(Path path) {
      Path requested = given == null ? path : given;
      UnrestoredTabs.Entry own = unrestored.kept(requested, path);
      return own != null || elsewhere == null ? own : elsewhere.keptEntry(requested, path);
    }

    /** Returns the session tab whose encoding the file loads with, or null; takes nothing. */
    private Session.Tab savedTab(Path path) {
      if (reopened != null) {
        return null;
      }
      Path requested = given == null ? path : given;
      Session.Tab own = unrestored.saved(requested, path);
      return own != null || elsewhere == null ? own : elsewhere.savedTab(requested, path);
    }

    /** Tells {@link #setOpenEnded}'s listener when this file ended its request. */
    private void reportEnd() {
      if (opening.takeEnd()) {
        OpenDocument shown = opening.lastLanded();
        openEnded.openEnded(shown == null ? null : shown.file.path, opening.source());
      }
    }

    /** Reports a restored file that did not open; false for any other open. */
    private boolean skipRestore(Path path) {
      if (restoring == null) {
        return false;
      }
      Path name = path.getFileName();
      restoring.failed().accept(name == null ? path.toString() : name.toString());
      return true;
    }
  }

  /**
   * Creates the controller.
   *
   * @param workers runs loads, saves and rewraps
   * @param ui receives worker results
   * @param view the window
   * @param budget the documents' heap share
   * @param options how files load
   */
  public DocumentController(
      Workers workers, UiDispatcher ui, MainView view, MemoryBudget budget, LoadOptions options) {
    this.workers = workers;
    this.ui = ui;
    this.view = view;
    this.budget = budget;
    this.options = options;
    this.declared = new DocumentSettings(workers, ui, view);
    this.grammars = new DocumentGrammars(workers, ui, view, documents);
    this.headings =
        new HeadingJumps(
            workers,
            ui,
            view,
            grammars,
            new BiConsumer<Path, String>() {
              @Override
              public void accept(Path path, String heading) {
                openAtHeading(path, heading);
              }
            });
    this.markdown =
        new MarkdownPreviews(
            workers,
            ui,
            grammars,
            view,
            new BiConsumer<Path, String>() {
              @Override
              public void accept(Path path, String heading) {
                headings.openLink(path, heading);
              }
            },
            budget);
    this.guide = new GuideTab(this, workers, ui, view, documents, grammars, markdown);
    this.encodings = new DocumentEncodings(workers, ui, view);
    this.hexViewers = new HexViewers(workers, ui, view, HexRows.WIDTHS.get(1));
    this.hex = new HexPanes(workers, ui, view, hexViewers, HexRows.WIDTHS.get(1));
    this.sessions =
        new DocumentSessions(this, documents, selected, view, grammars, markdown, closedPaths, hex);
    grammars.setMarkdownOpening(
        new Consumer<OpenDocument>() {
          @Override
          public void accept(OpenDocument d) {
            markdown.grammarApplied(d);
          }
        });
    grammars.setHeadingWaiting(
        new Consumer<OpenDocument>() {
          @Override
          public void accept(OpenDocument d) {
            headings.grammarApplied(d);
          }
        });
    this.changes =
        new ExternalChanges(
            workers,
            ui,
            TimeUnit.SECONDS.toMillis(Options.DEFAULTS.pollSeconds()),
            view.system(),
            new ExternalChanges.Listener() {
              @Override
              public void found(ExternalChanges.Watch watch, FileCheck.Result result) {
                for (OpenDocument d : documents) {
                  if (d.file.watch == watch) {
                    files.externalChange(d, result);
                  }
                }
              }
            });
    this.files =
        new SaveAndReload(
            workers,
            ui,
            view,
            budget,
            options,
            changes,
            declared,
            new SaveAndReload.Window() {
              @Override
              public void renamed(OpenDocument d) {
                grammars.detect(d);
              }

              @Override
              public OpenDocument holderOfFile(OpenDocument d, Path real) {
                return DocumentController.this.holderOfFile(d, real);
              }

              @Override
              public void closeHeld(Document held, boolean ask, Runnable ended) {
                DocumentController holder = holderOf(held);
                if (holder == null) {
                  ended.run();
                } else if (ask) {
                  holder.closing.close(holder.entry(held), ended, ended);
                } else {
                  holder.discard(holder.entry(held));
                  ended.run();
                }
              }

              @Override
              public DocumentsUnder under() {
                return DocumentController.this.under();
              }

              @Override
              public void cleaned(String bufferId) {
                if (bufferCleaned != null) {
                  bufferCleaned.accept(bufferId);
                }
              }

              @Override
              public RunningWrites writes() {
                return DocumentController.this.writes();
              }
            });
    this.closing = new TabClosing(this, documents, selected, view, files);
    this.waiting = new WaitingFiles(view);
    SaveCopy.Window writing =
        new SaveCopy.Window() {
          @Override
          public void copied(OpenDocument d, Path real) {
            checkWritten(real);
            fileOpened(real);
          }

          @Override
          public DocumentsUnder under() {
            return DocumentController.this.under();
          }

          @Override
          public MainView report() {
            return elsewhere == null ? view : elsewhere.copies().live(DocumentController.this).view;
          }

          @Override
          public RunningCopies copies() {
            return elsewhere == null ? null : elsewhere.copies();
          }

          @Override
          public RunningWrites writes() {
            return DocumentController.this.writes();
          }
        };
    this.copies = new SaveCopy(workers, ui, view, files, writing);
    this.htmlExport =
        new MarkdownExport(workers, ui, view, grammars, markdown::imageReads, writing);
    this.completion =
        new WordCompletion(
            workers,
            ui,
            new Supplier<List<Document>>() {
              @Override
              public List<Document> get() {
                return openDocuments();
              }
            });
    this.symbols = new SymbolCache(workers, ui, budget);
    this.opener =
        new DocumentOpener(
            workers,
            ui,
            budget,
            view,
            new DocumentOpener.Progress() {
              @Override
              public void progress(Path path, int files, int percent) {
                view.showLoadProgress(
                    path == null
                        ? UiText.LOAD_PROGRESS_FILES.format(files)
                        : UiText.LOAD_PROGRESS.format(path.getFileName()),
                    percent,
                    opener::cancelLoads);
              }

              @Override
              public void progressEnded() {
                view.hideLoadProgress();
              }

              private String preparing;

              @Override
              public void paneStarting(Path path, int lines) {
                preparing = UiText.LOAD_PREPARING.format(path.getFileName(), lines);
                view.showNotice(preparing);
              }

              @Override
              public void paneBuilt() {
                view.endNotice(preparing);
              }
            });
  }

  /**
   * Returns the number of open documents.
   *
   * @return the tab count
   */
  public int count() {
    return documents.size();
  }

  /**
   * Returns the editor of the selected tab.
   *
   * @return the editor, or null without a document
   */
  public EditorController activeEditor() {
    return active == null ? null : active.editor;
  }

  /**
   * Returns the path of the selected tab's document.
   *
   * @return the path, or null for an untitled document or no document
   */
  public Path activePath() {
    return active == null ? null : active.file.path;
  }

  /** Returns the selected document's state, or null without a document. */
  Document activeDocument() {
    return active == null ? null : active.document;
  }

  /** Reports whether the selected document is a binary file's read-only view. */
  boolean activeBinary() {
    return active != null && active.binary;
  }

  /** Returns the charset the user chose for the selected document, or null when it is detected. */
  Charset activeForced() {
    return active == null ? null : active.file.forced;
  }

  /** Returns the tab labels in tab order: each path, or the title of an untitled document. */
  List<String> labels() {
    List<String> labels = new ArrayList<String>();
    for (OpenDocument d : documents) {
      labels.add(d.file.path == null ? d.untitled : d.file.path.toString());
    }
    return labels;
  }

  /** Returns the selected document's tab index, or -1 without a document. */
  int activeIndex() {
    return documents.indexOf(active);
  }

  /** Returns the index of the document behind a tab's input, or -1 when it is closed. */
  int indexOf(TabInput input) {
    for (int i = 0; i < documents.size(); i++) {
      if (documents.get(i).input == input) {
        return i;
      }
    }
    return -1;
  }

  /** Returns the file of the document behind a tab's input, or null without one. */
  Path pathOf(TabInput input) {
    int index = indexOf(input);
    return index < 0 ? null : documents.get(index).file.path;
  }

  /** Reports whether the document at a tab index has a file. */
  boolean hasFile(int index) {
    return index >= 0 && index < documents.size() && documents.get(index).file.path != null;
  }

  /**
   * Reports whether word wrap is on for the window's editors.
   *
   * @return true when on
   */
  public boolean wrap() {
    return wrap;
  }

  /** Turns word wrap on or off in every editor of the window. */
  public void toggleWrap() {
    wrap = !wrap;
    for (OpenDocument d : documents) {
      for (EditorController e : d.editors) {
        e.setWrap(wrap);
      }
    }
    sessionChanged();
  }

  // Whitespace marks, word completion and bookmarks.

  /** Reports whether the window's editors mark spaces and tabs. */
  boolean whitespaceShown() {
    return showWhitespace;
  }

  /** Reports whether the window's editors mark line breaks. */
  boolean lineEndingsShown() {
    return showLineEndings;
  }

  /**
   * Turns the whitespace or the line-ending marks on or off in every editor of the window.
   *
   * @param lineEndings true for the line-ending marks, false for the whitespace marks
   */
  public void toggleMarks(boolean lineEndings) {
    if (lineEndings) {
      showLineEndings = !showLineEndings;
    } else {
      showWhitespace = !showWhitespace;
    }
    for (OpenDocument d : documents) {
      for (EditorController e : d.editors) {
        e.setMarks(showWhitespace, showLineEndings);
      }
    }
    sessionChanged();
  }

  /**
   * Sets how many word chars typed open the completion list on their own, in every editor.
   *
   * @param chars the count, 0 for never
   */
  public void setCompletionChars(int chars) {
    completionChars = chars;
    for (OpenDocument d : documents) {
      for (EditorController e : d.editors) {
        e.setCompletionChars(chars);
      }
    }
  }

  /**
   * Turns auto-close on or off in every editor ({@code editor.autoClose}).
   *
   * @param on true when typing an opener also inserts its closer
   */
  public void setAutoClose(boolean on) {
    autoClose = on;
    for (OpenDocument d : documents) {
      for (EditorController e : d.editors) {
        e.setAutoClose(on);
      }
    }
  }

  /**
   * Sets the longest line colored; every document highlights again.
   *
   * @param chars lines longer than this stay plain ({@code editor.maxHighlightLineChars})
   */
  public void setMaxHighlightLineChars(int chars) {
    grammars.setMaxLineChars(chars);
  }

  /**
   * Sets the interval between checks of every open file ({@code file.pollSeconds}).
   *
   * @param seconds the interval
   */
  public void setPollSeconds(int seconds) {
    changes.setPollMillis(TimeUnit.SECONDS.toMillis(seconds));
  }

  /**
   * Sets whether a changed file reloads a clean buffer without a prompt ({@code
   * file.autoReloadClean}).
   *
   * @param on false to prompt for every change
   */
  public void setAutoReloadClean(boolean on) {
    files.setAutoReloadClean(on);
  }

  /**
   * Sets whether closing the shown tab shows the most recently used tab ({@code
   * tabs.closeShowsLastUsed}) instead of the tab after it, else the one before.
   *
   * @param on true for the most recently used tab
   */
  public void setCloseShowsLastUsed(boolean on) {
    use.setLastUsed(on);
  }

  /** Sets what receives a grammar's id when the user chooses it with {@link #setSyntax}. */
  void setGrammarChosen(Consumer<String> listener) {
    grammars.setChosen(listener);
  }

  /** Returns the open documents in tab order. */
  List<Document> openDocuments() {
    List<Document> list = new ArrayList<Document>(documents.size());
    for (OpenDocument d : documents) {
      list.add(d.document);
    }
    return list;
  }

  /** Returns the selected document's bookmarked lines, empty without a document. */
  int[] activeBookmarks() {
    return active == null ? new int[0] : active.bookmarks.lines();
  }

  /** Returns an open document's bookmarks; null when closed. */
  Bookmarks bookmarksOf(Document document) {
    OpenDocument d = entry(document);
    return d == null ? null : d.bookmarks;
  }

  /**
   * Asks for the comment of a line's bookmark and sets it, bookmarking the line when it is not; an
   * empty answer keeps the bookmark without a comment. The line is followed through edits made
   * while the prompt shows. A refused comment shows a notice and changes nothing.
   *
   * @param document an open document
   * @param line a zero-based line of it
   */
  void editBookmarkComment(Document document, int line) {
    final OpenDocument d = entry(document);
    if (d == null) {
      return;
    }
    TextSnapshot text = document.text();
    final Anchor at =
        document.anchor(text.offsetOfLine(Math.min(line, text.lineCount() - 1)), Bias.AFTER);
    String current = d.bookmarks.comment(line);
    view.askBookmarkComment(
        line,
        current == null ? "" : current,
        Bookmarks.MAX_COMMENT_LENGTH,
        new Consumer<String>() {
          @Override
          public void accept(String answer) {
            if (d.closed || at.isDisposed()) {
              return;
            }
            int target = d.document.text().lineAt(at.offset());
            at.dispose();
            if (answer == null) {
              return;
            }
            switch (d.bookmarks.setComment(target, answer)) {
              case TOO_LONG ->
                  view.showNotice(
                      UiText.BOOKMARK_COMMENT_TOO_LONG.format(Bookmarks.MAX_COMMENT_LENGTH));
              case TOO_MANY ->
                  view.showNotice(UiText.BOOKMARK_COMMENT_TOO_MANY.format(Bookmarks.MAX_COMMENTS));
              case DONE -> view.documentStateChanged();
            }
          }
        });
  }

  // New and Open.

  /** Opens an empty untitled document in the new-file encoding and line ending, and selects it. */
  public void newDocument() {
    Document document = Document.of("", newFileEncoding(), options.empty(), options.limits());
    add(
            document,
            null,
            null,
            0,
            DisplayProjection.Layout.empty(document.text()),
            documents.size(),
            false)
        .tab
        .select();
  }

  /**
   * Shows the user guide in its tab ({@link GuideTab}).
   *
   * @param heading the GitLab id of the heading to show, or null
   */
  public void showGuide(String heading) {
    guide.show(heading);
  }

  /** Adds an untitled tab with a given name at the end of the row, unselected; {@link GuideTab}. */
  OpenDocument addGuide(Document document, DisplayProjection.Layout layout, String name) {
    return add(document, null, null, 0, layout, documents.size(), false, name);
  }

  /** Returns the window's Browser fallback notice; for {@link MarkdownCommands}. */
  BrowserFallbackNotice browserFallbackNotice() {
    return markdown.fallbackNotice();
  }

  /** Reports whether the selected tab is the user guide's; for {@link CommandStates}. */
  boolean activeGuide() {
    return active != null && active.guide;
  }

  /** Asks for files and opens them. */
  public void open() {
    Path directory =
        active == null || active.file.path == null ? null : active.file.path.getParent();
    view.chooseFilesToOpen(
        directory,
        new Consumer<List<Path>>() {
          @Override
          public void accept(List<Path> paths) {
            open(paths);
          }
        });
  }

  /**
   * Opens files, each in its own tab once loaded, as one request ({@link Opening}).
   *
   * @param paths the files as the user named them
   */
  public void open(List<Path> paths) {
    open(paths, null);
  }

  /**
   * Opens files as one request ({@link Opening}).
   *
   * @param paths the files, in request order
   * @param opened receives each file once its tab lands, or null
   */
  void open(List<Path> paths, final Consumer<Path> opened) {
    Opening<OpenDocument> opening =
        new Opening<OpenDocument>(paths.size(), Opening.Source.COMMAND, active);
    OpenTurns.Patience patience = opener.patience();
    for (final Path path : paths) {
      Open open = new Open(opening);
      open.patience = patience;
      if (opened != null) {
        open.then =
            new Consumer<EditorController>() {
              @Override
              public void accept(EditorController editor) {
                opened.accept(path);
              }
            };
      }
      open.start(path, options, false);
    }
  }

  /** Selects a tab {@link Opening} chose, unless it closed meanwhile; null selects nothing. */
  private void showLanded(OpenDocument d) {
    if (d != null && !d.closed && documents.contains(d)) {
      d.tab.select();
    }
  }

  private void open(Path path, LoadOptions with) {
    new Open().start(path, with, false);
  }

  /**
   * Counts the loads still running.
   *
   * @return loads whose worker has not ended
   */
  public int loading() {
    return opener.running();
  }

  private OpenDocument add(
      Document document,
      Path path,
      FileStamp baseline,
      long reserved,
      DisplayProjection.Layout layout,
      int index,
      boolean binary) {
    return add(
        document,
        path,
        baseline,
        reserved,
        layout,
        index,
        binary,
        path == null ? UiText.TAB_UNTITLED.format(untitledNumber()) : null);
  }

  private OpenDocument add(
      Document document,
      Path path,
      FileStamp baseline,
      long reserved,
      DisplayProjection.Layout layout,
      int index,
      boolean binary,
      String untitled) {
    document.setTabWidth(defaultTabWidth);
    document.setInsertSpaces(defaultInsertSpaces);
    final OpenDocument d =
        new OpenDocument(
            document,
            new OpenFile(path, baseline),
            reserved,
            untitled,
            "b" + bufferNumber(),
            view,
            selected);
    d.binary = binary;
    d.syntax = grammars.highlighter(d);
    d.syntax.setRegionsListener(
        new Runnable() {
          @Override
          public void run() {
            for (EditorController e : d.editors) {
              e.syntaxRegionsChanged();
            }
          }
        });
    d.input = tabInput(d);
    d.bookmarks = new Bookmarks(document);
    SelectionModel selections = document.newSelectionModel();
    DisplayProjection projection = new DisplayProjection(document, layout);
    d.editor = newEditor(d, projection, selections);
    d.tab = view.addTab(projection, selections, d.editor, d.input, index);
    d.editor.attach(d.tab.firstView());
    d.tab.firstView().setSyntax(d.syntax);
    document.addListener(d);
    documents.add(index, d);
    d.updateTitle();
    if (wrap) {
      d.editor.setWrap(true);
    }
    view.documentStateChanged();
    viewsChanged();
    grammars.detect(d);
    return d;
  }

  private EditorController newEditor(
      OpenDocument d, DisplayProjection projection, SelectionModel selections) {
    EditorController editor =
        new EditorController(projection, selections, view, workers, ui, cancelSaveOf(d));
    connect(d, editor);
    d.editors.add(editor);
    editor.setSyntax(d.syntax);
    editor.setGrammar(grammars.editorGrammar(d));
    return editor;
  }

  private Runnable cancelSaveOf(final OpenDocument d) {
    return new Runnable() {
      @Override
      public void run() {
        files.cancelSave(d);
        SaveCopy.cancel(d);
        if (compare != null) {
          compare.cancelRunning();
        }
      }
    };
  }

  /** Routes an editor's callbacks to this window and gives it this window's editor settings. */
  private void connect(final OpenDocument d, final EditorController editor) {
    editor.selections().addListener(sessionSelections);
    hex.connect(d, editor);
    editor.setViewportListener(
        new Runnable() {
          @Override
          public void run() {
            sessionChanged();
            d.syntax.viewportChanged(editor, editor.visibleStart(), editor.visibleEnd());
            markdown.sourceScrolled(d, editor);
            if (viewListener != null && active == d) {
              viewListener.viewportChanged(editor);
            }
          }
        });
    editor.setIdleEscape(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return d.file.inFlight().isEmpty()
                && d.converting == null
                && d.reopen == null
                && (compare == null || !compare.isRunning())
                && stopWaiting();
          }
        });
    editor.setEscapeListener(
        new Runnable() {
          @Override
          public void run() {
            if (viewListener != null && active == d) {
              viewListener.escapePressed();
            }
          }
        });
    editor.setBookmarks(d.bookmarks);
    editor.setCommentRequest(
        new IntConsumer() {
          @Override
          public void accept(int line) {
            editBookmarkComment(d.document, line);
          }
        });
    editor.setOverview(
        new OverviewUpdater(
            editor,
            d.bookmarks,
            workers,
            ui,
            new Supplier<OverviewSources>() {
              @Override
              public OverviewSources get() {
                return overviewSources;
              }
            }),
        overviewShown);
    editor.setCompletion(completion);
    editor.setCompletionChars(completionChars);
    editor.setAutoClose(autoClose);
    editor.setMarks(showWhitespace, showLineEndings);
    editor.setNoticeListener(
        new Consumer<String>() {
          @Override
          public void accept(String message) {
            view.showNotice(message);
          }
        });
    editor.setJumpListener(
        new Runnable() {
          @Override
          public void run() {
            if (jumpListener != null) {
              jumpListener.accept(editor);
            }
          }
        });
    editor.macros().setHooks(macros);
  }

  private TabInput tabInput(final OpenDocument d) {
    return new TabInput() {
      @Override
      public void closeRequested() {
        closing.closeByUser(d);
      }

      @Override
      public void activated() {
        if (!d.closed && active != d) {
          active = d;
          view.documentStateChanged();
          viewsChanged();
        }
      }

      @Override
      public void moved(int index) {
        documents.remove(d);
        documents.add(Math.max(0, Math.min(index, documents.size())), d);
      }

      @Override
      public void closeOthersRequested() {
        closing.closeOthers(d);
      }

      @Override
      public void closeSideRequested(boolean left) {
        closing.closeSide(d, left);
      }

      @Override
      public void copyPathRequested(boolean nameOnly) {
        if (d.file.path != null) {
          Path name = d.file.path.getFileName();
          view.setText(nameOnly && name != null ? name.toString() : d.file.path.toString());
        }
      }

      @Override
      public void viewFocused(EditorInput editor) {
        for (EditorController e : d.editors) {
          if (e == StagedInput.editor(editor) && d.editor != e) {
            d.editor = e;
            view.documentStateChanged();
            viewsChanged();
          }
        }
      }
    };
  }

  // Save.

  /** Saves the selected document; an untitled one asks for a file. */
  public void save() {
    if (active != null) {
      files.save(active, SaveAndReload.SaveEnd.NONE);
    }
  }

  /** Saves the selected document to a file the user picks. */
  public void saveAs() {
    if (active != null) {
      files.saveAs(active, SaveAndReload.SaveEnd.NONE);
    }
  }

  /** Writes the selected document's text to a file the user picks; the document stays as it is. */
  public void saveCopyAs() {
    if (active != null) {
      copies.saveCopy(active);
    }
  }

  /** Cancels a running save, reload and Save a Copy As of the selected document, as Esc does. */
  public void cancelSave() {
    if (active != null) {
      files.cancelSave(active);
      files.cancelReload(active);
      SaveCopy.cancel(active);
    }
  }

  /**
   * Checks the tab holding a file that Save a Copy As or a checksum list wrote, in any window, now,
   * as a change by another program.
   *
   * @param real the file's real path
   */
  void checkWritten(Path real) {
    OpenDocument holder = holderOfFile(null, real);
    if (holder != null) {
      holderOf(holder.document).checkFile(real);
    }
  }

  /** Returns the tab of a file other than {@code d} (null for none), this window first, or null. */
  private OpenDocument holderOfFile(OpenDocument d, Path real) {
    for (OpenDocument o : documents) {
      if (o != d && o.file.path != null && o.file.path.equals(real)) {
        return o;
      }
    }
    Document document = elsewhere == null ? null : elsewhere.documentAt(real);
    if (document == null || d != null && document == d.document) {
      return null;
    }
    return holderOf(document).entry(document);
  }

  // Close.

  /** Closes the selected document, asking first when it has unsaved changes. */
  public void closeActive() {
    if (active != null) {
      closing.closeByUser(active);
    }
  }

  /** Close All: {@link #closeAll} as a user's close, so the last tab follows {@link LastTab}. */
  public void closeAllTabs() {
    closing.closeAllTabs();
  }

  /**
   * Closes every document in tab order, asking for each dirty one, then runs {@code then}. A Cancel
   * stops there and {@code then} does not run.
   *
   * @param then runs once every document is closed
   */
  public void closeAll(Runnable then) {
    closing.closeAll(then);
  }

  /** Closes every document but the selected one, asking for each dirty one; Cancel stops. */
  public void closeOthers() {
    if (active != null) {
      closing.closeOthers(active);
    }
  }

  /**
   * Closes the tabs on one side of the selected one in tab order, asking for each dirty one; Cancel
   * stops.
   *
   * @param left true for the tabs to its left
   */
  public void closeSide(boolean left) {
    if (active != null) {
      closing.closeSide(active, left);
    }
  }

  /**
   * Selects the tab after (or before) the selected one, wrapping around.
   *
   * @param forward true for the next tab
   */
  public void selectNext(boolean forward) {
    if (documents.size() < 2 || active == null) {
      return;
    }
    int at = documents.indexOf(active);
    int next = (at + (forward ? 1 : documents.size() - 1)) % documents.size();
    select(next);
  }

  /**
   * Selects a tab.
   *
   * @param index the tab index; out of range does nothing
   */
  public void select(int index) {
    if (index >= 0 && index < documents.size()) {
      documents.get(index).tab.select();
    }
  }

  /** Cancels running loads and closes every document without asking. */
  public void dispose() {
    disposing = true;
    hexViewers.dispose();
    grammars.close();
    opener.close();
    changes.close();
    completion.cancel();
    for (OpenDocument d : new ArrayList<OpenDocument>(documents)) {
      discard(d);
    }
  }

  /** Reports whether {@link #dispose} has begun. */
  boolean disposing() {
    return disposing;
  }

  /** Closes an entry without asking; its unsaved changes are lost. */
  void discard(final OpenDocument d) {
    if (d.closed) {
      return;
    }
    sessions.rememberClosed(d);
    d.closed = true;
    if (closeListener != null) {
      closeListener.accept(d.document);
    }
    if (elsewhere != null) {
      elsewhere.closed(this, d.document);
    }
    files.cancelSave(d);
    if (d.reopen != null) {
      opener.cancel(d.reopen.load);
      d.reopen = null;
    }
    if (d.file.reloading != null) {
      d.file.reloading.cancel();
    }
    if (d.converting != null) {
      d.converting.cancel();
    }
    detach(
        d,
        new Runnable() {
          @Override
          public void run() {
            if (d.file.path != null && !d.binary && !disposing) {
              closedPaths.remove(d.file.path);
              closedPaths.addFirst(d.file.path);
              if (closedPaths.size() > REOPEN_LIMIT) {
                closedPaths.removeLast();
              }
            }
            for (EditorController e : d.editors) {
              e.dispose();
            }
            d.syntax.dispose();
            d.bookmarks.dispose();
            budget.release(d.reserved);
            if (bufferCleaned != null && !disposing) {
              bufferCleaned.accept(d.bufferId);
            }
          }
        });
  }

  /**
   * Takes a closed entry out of this window, for {@link #discard} and {@link #moveTo}.
   *
   * @param d the entry
   * @param release ends the document or hands it on, after the entry stops listening to it
   */
  private void detach(OpenDocument d, Runnable release) {
    completion.documentClosed(d.document);
    symbols.documentClosed(d.document);
    if (d.file.watch != null) {
      changes.unwatch(d.file.watch);
    }
    d.document.removeListener(d);
    markdown.closed(d);
    hex.closed(d);
    headings.closed(d);
    release.run();
    int index = documents.indexOf(d);
    documents.remove(d);
    use.removed(d);
    boolean shown = active == d;
    if (shown) {
      active = use.successor(documents, index);
    }
    d.tab.close();
    if (shown && active != null) {
      active.tab.select();
    }
    view.documentStateChanged();
    viewsChanged();
  }

  // HyperSearch and the overview strip.

  /**
   * Opens a file, or selects its tab, and then passes the tab's focused editor to {@code then}; a
   * load that fails, is refused or is canceled does not call it.
   *
   * @param path the file
   * @param then runs on the UI thread once the document shows
   */
  public void open(Path path, Consumer<EditorController> then) {
    OpenDocument d = find(path);
    if (d != null) {
      d.tab.select();
      then.accept(d.editor);
      return;
    }
    Open open = new Open();
    open.then = then;
    open.start(path, options, false);
  }

  // Navigation history and Recent Files.

  private Consumer<EditorController> jumpListener;
  private Consumer<Path> openListener;

  /** Sets what runs before an editor's caret jumps; it receives that editor. */
  void setJumpListener(Consumer<EditorController> listener) {
    jumpListener = listener;
  }

  /**
   * Sets what runs when a file opens, an open one is selected by opening it or Save a Copy As
   * writes one; it gets the path.
   */
  void setOpenListener(Consumer<Path> listener) {
    openListener = listener;
  }

  private void fileOpened(Path path) {
    if (openListener != null) {
      openListener.accept(path);
    }
  }

  /** Returns the open document of a file, comparing absolute normalized paths; null when none. */
  private OpenDocument find(Path path) {
    Path wanted = path.toAbsolutePath().normalize();
    for (OpenDocument d : documents) {
      if (d.file.path != null && d.file.path.toAbsolutePath().normalize().equals(wanted)) {
        return d;
      }
    }
    return null;
  }

  /** Returns the open document of a file, or null. */
  Document documentAt(Path path) {
    OpenDocument d = find(path);
    return d == null ? null : d.document;
  }

  private OpenDocument entry(Document document) {
    for (OpenDocument d : documents) {
      if (d.document == document) {
        return d;
      }
    }
    return null;
  }

  /** Reports whether a document is open in this window. */
  boolean isOpen(Document document) {
    return entry(document) != null;
  }

  /** Returns an open document's real path, or null when untitled or closed. */
  Path pathOf(Document document) {
    OpenDocument d = entry(document);
    return d == null ? null : d.file.path;
  }

  /** Returns an open document's tab name, or null when closed. */
  String nameOf(Document document) {
    OpenDocument d = entry(document);
    return d == null ? null : d.name();
  }

  /** Reports whether an open document is a binary file's read-only view. */
  boolean binary(Document document) {
    OpenDocument d = entry(document);
    return d != null && d.binary;
  }

  /** Returns an open document's focused editor without selecting its tab; null when closed. */
  EditorController editorOf(Document document) {
    OpenDocument d = entry(document);
    return d == null ? null : d.editor;
  }

  /** Returns the window's Go to Symbol scans. */
  SymbolCache symbolCache() {
    return symbols;
  }

  /** Selects an open document's tab and returns its focused editor; null when closed. */
  EditorController show(Document document) {
    OpenDocument d = entry(document);
    if (d == null) {
      return null;
    }
    d.tab.select();
    return d.editor;
  }

  /** Sets what a user's close of the last tab does; without one the window stays empty. */
  void setLastTab(LastTab rule) {
    closing.setLastTab(rule);
  }

  /** Applies the {@link #setLastTab} rule after a tab move took the last tab; nothing otherwise. */
  void lastTabMovedOut() {
    closing.lastTabMovedOut();
  }

  /** Sets what runs as each document closes, before it releases its text. */
  void setCloseListener(Consumer<Document> listener) {
    closeListener = listener;
  }

  /** Sets where the overview strips read the find and HyperSearch matches. */
  void setOverviewSources(OverviewSources sources) {
    overviewSources = sources;
  }

  /** Recomputes every overview strip's marks, after the find query or the results changed. */
  void refreshOverview() {
    for (OpenDocument d : documents) {
      for (EditorController e : d.editors) {
        e.overview().request();
      }
    }
  }

  /** Reports whether the editors show the overview strip. */
  boolean overviewShown() {
    return overviewShown;
  }

  /** Shows or hides the overview strip in every editor of the window. */
  public void toggleOverview() {
    overviewShown = !overviewShown;
    for (OpenDocument d : documents) {
      for (EditorController e : d.editors) {
        e.setOverviewShown(overviewShown);
      }
    }
    sessionChanged();
  }

  /** Reports whether the window's editors show line numbers. */
  boolean lineNumbersShown() {
    return lineNumbersShown;
  }

  /** Shows or hides the line numbers in every editor of the window. */
  public void toggleLineNumbers() {
    lineNumbersShown = !lineNumbersShown;
    view.setLineNumbersShown(lineNumbersShown);
    sessionChanged();
  }

  // Split views.

  /** How the selected document's views are arranged. */
  enum Split {
    /** One view. */
    NONE,
    /** Two views, one above the other. */
    HORIZONTAL,
    /** Two views side by side. */
    VERTICAL
  }

  /** Receives changes of the views a find highlights in, and Esc in those views. */
  interface ViewListener {
    /** The selected document, its focused view or its set of views changed. */
    void viewsChanged();

    /**
     * A view of the selected document scrolled or resized.
     *
     * @param editor the view's controller
     */
    void viewportChanged(EditorController editor);

    /** Esc in a view of the selected document, with one caret and no block. */
    void escapePressed();
  }

  private ViewListener viewListener;
  private MacroHooks macros = new MacroHooks();

  /** Sets the window set's macro hooks; call before the first document opens. */
  void setMacroHooks(MacroHooks hooks) {
    macros = hooks;
  }

  /** Returns the macro hooks the window's controllers report to. */
  MacroHooks macroHooks() {
    return macros;
  }

  private final List<Runnable> activeListeners = new ArrayList<Runnable>();

  /** Sets the one listener for view changes. */
  void setViewListener(ViewListener listener) {
    viewListener = listener;
  }

  /** Adds what runs when the selected document, its focused view or its set of views changed. */
  void addActiveListener(Runnable listener) {
    activeListeners.add(listener);
  }

  /** Removes a listener {@link #addActiveListener} added. */
  void removeActiveListener(Runnable listener) {
    activeListeners.remove(listener);
  }

  private void viewsChanged() {
    if (active != null) {
      use.shown(active);
    }
    sessionChanged();
    if (viewListener != null) {
      viewListener.viewsChanged();
    }
    for (Runnable listener : new ArrayList<Runnable>(activeListeners)) {
      listener.run();
    }
  }

  /** Returns the selected document's arrangement; {@link Split#NONE} without a document. */
  Split activeSplit() {
    if (active == null || active.editors.size() < 2) {
      return Split.NONE;
    }
    return active.sideBySide ? Split.VERTICAL : Split.HORIZONTAL;
  }

  /** Returns the views of the selected document, the focused one first; empty without one. */
  List<EditorController> activeEditors() {
    List<EditorController> list = new ArrayList<EditorController>();
    if (active != null) {
      list.add(active.editor);
      for (EditorController e : active.editors) {
        if (e != active.editor) {
          list.add(e);
        }
      }
    }
    return list;
  }

  /**
   * Shows the selected document in two views, side by side or one above the other; an existing
   * split takes the new arrangement. The new view starts with the focused view's selections and
   * rows and keeps its own selections, scroll position and rows from then on.
   *
   * @param sideBySide true for side by side
   */
  public void split(boolean sideBySide) {
    if (active != null) {
      split(active, sideBySide);
    }
  }

  /** {@link #split(boolean)} for a document. */
  void split(OpenDocument d, boolean sideBySide) {
    d.sideBySide = sideBySide;
    if (d.editors.size() > 1) {
      d.tab.setSideBySide(sideBySide);
      view.documentStateChanged();
      return;
    }
    EditorController from = d.editor;
    SelectionModel selections = d.document.newSelectionModel();
    selections.set(from.selections().selections());
    DisplayProjection projection =
        new DisplayProjection(d.document, from.projection().currentLayout());
    EditorController editor = newEditor(d, projection, selections);
    editor.attach(d.tab.split(projection, selections, editor, sideBySide));
    editor.view().setSyntax(d.syntax);
    d.editor = editor;
    editor.setWrap(wrap);
    view.documentStateChanged();
    viewsChanged();
  }

  /** Closes every view of the selected document but the focused one. */
  public void unsplit() {
    OpenDocument d = active;
    if (d == null || d.editors.size() < 2) {
      return;
    }
    for (EditorController e : new ArrayList<EditorController>(d.editors)) {
      if (e != d.editor) {
        d.editors.remove(e);
        d.syntax.removeView(e);
        e.dispose();
      }
    }
    d.tab.unsplit(d.editor.view());
    view.documentStateChanged();
    viewsChanged();
  }

  /** Focuses the selected document's other view. */
  public void focusOtherView() {
    OpenDocument d = active;
    if (d == null || d.editors.size() < 2) {
      return;
    }
    d.editor = d.editors.get((d.editors.indexOf(d.editor) + 1) % d.editors.size());
    d.editor.view().focus();
    view.documentStateChanged();
    viewsChanged();
  }

  // Encodings and line endings.

  /**
   * Loads the selected document's file again, decoded with a charset, and replaces the document in
   * its tab. Does nothing for an untitled, dirty or binary document, or during another reopen of
   * it. Closing the tab cancels the load; an edit or a Save As during the load keeps the document
   * and drops the load; a failed load shows a notice and keeps the document.
   *
   * @param charset the charset
   */
  public void reopenWithEncoding(Charset charset) {
    if (canReopen()) {
      reopen(options.withForced(charset), false);
    }
  }

  /**
   * Loads the selected document's file again with encoding detection and replaces the document in
   * its tab, past a charset forced or remembered for the file. Does nothing where {@link
   * #reopenWithEncoding} does nothing, and a running reopen ends the same way.
   */
  public void reopenWithDetection() {
    if (canReopen()) {
      reopen(options, true);
    }
  }

  private void reopen(LoadOptions with, boolean detect) {
    Open open = new Open();
    open.reopened = active;
    open.given = active.file.given;
    open.revision = active.document.revision();
    open.detect = detect;
    active.reopen = open;
    open.load = opener.open(active.file.path, with, open);
  }

  private boolean canReopen() {
    return active != null
        && active.file.path != null
        && !active.binary
        && !active.document.isDirty()
        && active.reopen == null;
  }

  /**
   * Sets the charset the selected document's next save writes; the document is dirty until then.
   * The byte order mark is kept for the same charset and dropped for another. Does nothing for a
   * binary file's view.
   *
   * @param charset the charset
   */
  public void saveWithEncoding(Charset charset) {
    if (active != null) {
      encodings.saveWith(active, charset);
    }
  }

  /**
   * Converts every line break of the selected document to one ending, as one undo step, and makes
   * it the ending Enter inserts. The new text is computed on a {@code qcaret-cpu-} worker and
   * applied on the UI thread, with every view of the document busy until the apply; the result is
   * dropped when the document changed or closed meanwhile. Does nothing for a read-only document.
   *
   * @param ending the ending
   */
  public void convertLineEndings(LineEnding ending) {
    if (active != null) {
      encodings.convert(active, ending);
    }
  }

  // Editing settings and commands.

  /** Saves every document with unsaved changes in tab order; an untitled one asks for a file. */
  public void saveAll() {
    for (OpenDocument d : new ArrayList<OpenDocument>(documents)) {
      if (d.document.isDirty() && !d.binary && !d.closed) {
        files.save(d, SaveAndReload.SaveEnd.NONE);
      }
    }
  }

  /** Reports whether Save refuses the selected document; for {@link CommandStates}. */
  boolean activeRefusesSave() {
    return active != null && SaveAndReload.refusesSave(active);
  }

  /** Reports whether a document has unsaved changes; for {@link CommandStates}. */
  boolean anyDirty() {
    for (OpenDocument d : documents) {
      if (d.document.isDirty() && !d.binary) {
        return true;
      }
    }
    return false;
  }

  /** Opens the file closed last again; a file still open selects its tab. */
  public void reopenClosed() {
    Path path = closedPaths.pollFirst();
    if (path != null) {
      open(path, options);
    }
  }

  /**
   * Opens a file of File > Recently Closed; a file still open selects its tab.
   *
   * @param index the entry, newest first; out of range does nothing
   */
  public void reopenClosed(int index) {
    List<Path> paths = new ArrayList<Path>(closedPaths);
    if (index >= 0 && index < paths.size()) {
      closedPaths.remove(paths.get(index));
      open(paths.get(index), options);
    }
  }

  /**
   * Opens every readable file of a list, in list order, and names the others in a notice.
   *
   * @param paths the files
   * @param opened receives the files opened, or null
   */
  void openAll(List<Path> paths, Consumer<Path> opened) {
    OpenAll.open(workers, ui, view, this, paths, opened);
  }

  /** Opens every file of File > Recently Closed; each leaves the list once its tab lands. */
  public void openAllClosed() {
    openAll(
        new ArrayList<Path>(closedPaths),
        new Consumer<Path>() {
          @Override
          public void accept(Path opened) {
            closedPaths.remove(opened);
            view.documentStateChanged();
            sessionChanged();
          }
        });
  }

  /** Empties File > Recently Closed. */
  public void clearClosed() {
    closedPaths.clear();
    view.documentStateChanged();
    sessionChanged();
  }

  /** Reports whether Reopen Closed Tab has a file; for {@link CommandStates}. */
  boolean canReopenClosed() {
    return !closedPaths.isEmpty();
  }

  /**
   * Refuses or allows edits to the selected document; a binary file's view and the user guide stay
   * read-only.
   */
  public void toggleReadOnly() {
    if (active == null || active.binary || active.guide) {
      return;
    }
    Document document = active.document;
    if (!document.isReadOnly()) {
      document.clearPreedit();
    }
    document.setReadOnly(!document.isReadOnly());
    active.file.readOnlyByGuard = false;
    active.updateTitle();
    view.documentStateChanged();
    sessionChanged();
  }

  /**
   * Sets the selected document's columns per tab stop.
   *
   * @param columns from 1 to {@link Document#MAX_TAB_WIDTH}
   */
  public void setTabWidth(int columns) {
    if (active != null && active.document.tabWidth() != columns) {
      active.document.setTabWidth(columns);
      for (EditorController e : active.editors) {
        e.tabWidthChanged();
      }
      view.documentStateChanged();
    }
  }

  /** Asks for the selected document's columns per tab stop, from 1 to the largest accepted. */
  public void askTabWidth() {
    final OpenDocument d = active;
    if (d == null) {
      return;
    }
    view.askTabWidth(
        d.document.tabWidth(),
        Document.MAX_TAB_WIDTH,
        new IntConsumer() {
          @Override
          public void accept(int columns) {
            if (active == d) {
              macros.tabWidthChosen(DocumentController.this, columns);
              setTabWidth(columns);
            }
          }
        });
  }

  /**
   * Sets what a document without saved state starts with; open documents keep theirs.
   *
   * @param columns the columns per tab stop, from 1 to {@link Document#MAX_TAB_WIDTH}
   * @param insertSpaces true to indent with spaces
   */
  public void setTabDefaults(int columns, boolean insertSpaces) {
    defaultTabWidth = columns;
    defaultInsertSpaces = insertSpaces;
  }

  /** Switches the selected document between indenting with tabs and with spaces. */
  public void toggleInsertSpaces() {
    if (active != null) {
      active.document.setInsertSpaces(!active.document.insertSpaces());
      view.documentStateChanged();
    }
  }

  /**
   * Asks for a line, or {@code line:column} (also {@code line,column}), both from 1, and moves the
   * selected editor's caret there. The dialog submits only such input; other input shows a notice.
   */
  public void goToLine() {
    final OpenDocument d = active;
    if (d == null) {
      return;
    }
    view.askGoToLine(
        d.document.text().lineCount(),
        new Predicate<String>() {
          @Override
          public boolean test(String input) {
            return parsePosition(input).length > 0;
          }
        },
        new Consumer<String>() {
          @Override
          public void accept(String input) {
            if (d.closed) {
              return;
            }
            int[] position = parsePosition(input);
            if (position.length == 0) {
              view.showNotice(UiText.GO_TO_INVALID.format(input.strip()));
            } else {
              macros.lineChosen(DocumentController.this, position[0], position[1]);
              d.editor.goTo(position[0] - 1, position[1] - 1);
            }
          }
        });
  }

  /** Parses {@code line}, {@code line:column} or {@code line,column}; empty when invalid. */
  static int[] parsePosition(String input) {
    String[] parts = input.strip().split("[:,]", -1);
    if (parts.length > 2) {
      return new int[0];
    }
    try {
      int line = Integer.parseInt(parts[0].strip());
      int column = parts.length == 2 ? Integer.parseInt(parts[1].strip()) : 1;
      return line >= 1 && column >= 1 ? new int[] {line, column} : new int[0];
    } catch (NumberFormatException e) {
      return new int[0];
    }
  }

  /**
   * Returns the input of the selected editor, for menu commands.
   *
   * @return the input, or null without a document
   */
  public EditorInput activeInput() {
    return active == null ? null : active.editor;
  }

  // Syntax.

  /**
   * Connects the grammars: every document's grammar is detected again whenever they are read; a
   * grammar the user chose stays while the new grammars have it.
   *
   * @param library the grammars
   */
  public void setGrammars(GrammarLibrary library) {
    grammars.setLibrary(library);
  }

  /**
   * Uses a grammar for the selected document from now on, whatever its file name.
   *
   * @param id the grammar's id; an unknown id does nothing
   */
  public void setSyntax(String id) {
    if (active != null) {
      grammars.choose(active, id);
    }
  }

  /**
   * Returns the selected tab's hex mode.
   *
   * @return Text without a document
   */
  public HexMode hexMode() {
    return HexPanes.mode(active);
  }

  /**
   * Switches the selected tab's hex mode as the user's pick, which the tab then keeps.
   *
   * @param mode the mode
   * @return false, changing nothing, without a document or when the tab shows the mode already
   */
  public boolean setHexMode(HexMode mode) {
    return active != null && hex.pick(active, mode);
  }

  /**
   * Returns the controller of the selected tab's hex pane while it shows and holds the focus.
   *
   * @return the controller, or null
   */
  HexController hexFocused() {
    return HexPanes.focused(active);
  }

  /**
   * Returns the controller of the selected tab's hex pane while it shows.
   *
   * @return the controller, or null in Text
   */
  HexController hexShown() {
    return HexPanes.shown(active);
  }

  /** Returns the window's Hex Viewer windows. */
  HexViewers hexViewers() {
    return hexViewers;
  }

  /**
   * File > Open Bytes in Hex Viewer: asks for files, starting in the selected document's folder.
   */
  public void openInHexViewer() {
    hexViewers.choose(
        active == null || active.file.path == null ? null : active.file.path.getParent());
  }

  /**
   * Sets the bytes per row of every hex pane and Hex Viewer ({@code hex.bytesPerRow}).
   *
   * @param bytesPerRow one of {@link HexRows#WIDTHS}
   */
  void setHexBytesPerRow(int bytesPerRow) {
    hex.setBytesPerRow(documents, bytesPerRow);
    hexViewers.setBytesPerRow(bytesPerRow);
  }

  /**
   * Returns the selected tab's Markdown view mode.
   *
   * @return Source without a document or for a tab that is not Markdown
   */
  public MarkdownViewMode markdownMode() {
    return active == null || active.markdown == null
        ? MarkdownViewMode.SOURCE
        : active.markdown.mode();
  }

  /**
   * Switches the selected tab's Markdown view mode as the user's pick, which the tab then keeps
   * ({@link MarkdownPreviews#saved}); leaving Source renders under the busy cursor.
   *
   * @param mode the mode
   * @return false, changing nothing, without a document or for Split or Preview on a tab whose
   *     grammar is not {@code markdown}
   */
  public boolean setMarkdownMode(MarkdownViewMode mode) {
    if (active == null || !markdown.of(active).setMode(mode)) {
      return false;
    }
    if (mode != MarkdownViewMode.SOURCE) {
      hex.markdownShown(active);
    }
    active.markdownPicked = true;
    return true;
  }

  /**
   * Reports whether the selected tab is a Markdown tab.
   *
   * @return true when its grammar is {@code markdown}
   */
  public boolean activeMarkdown() {
    return active != null && MarkdownPreviews.MARKDOWN.equals(active.grammar);
  }

  /**
   * Returns the selected tab's Markdown preview, for its pane.
   *
   * @return the preview, or null without a document
   */
  public MarkdownPreviewInput markdownPreview() {
    return active == null ? null : markdown.of(active);
  }

  /**
   * Sets whether Split scrolls a Markdown tab's editor and preview together.
   *
   * @param on true to sync
   */
  void setMarkdownSyncScroll(boolean on) {
    markdown.setSyncScroll(on);
  }

  /**
   * Sets the mode of a Markdown file opened with no saved mode.
   *
   * @param mode the mode
   */
  void setMarkdownOpenMode(MarkdownViewMode mode) {
    markdown.setOpenMode(mode);
  }

  /**
   * Sets the Markdown preview renderer; a change renders every shown preview again.
   *
   * @param browser true for Browser
   */
  void setMarkdownBrowser(boolean browser) {
    if (markdown.setBrowserChosen(browser)) {
      for (OpenDocument d : documents) {
        if (d.markdown != null) {
          d.markdown.rendererChanged();
        }
      }
    }
  }

  /**
   * Sets the palette of Browser preview pages; a change rebuilds every shown page.
   *
   * @param palette the window's palette
   */
  void setMarkdownPalette(Palette palette) {
    if (markdown.setPalette(palette)) {
      for (OpenDocument d : documents) {
        if (d.markdown != null) {
          d.markdown.paletteChanged();
        }
      }
    }
  }

  /**
   * Sets the Markdown previews' text size; a change resizes every preview and rebuilds every shown
   * Browser page.
   *
   * @param percent {@code markdown.previewZoom}
   */
  void setMarkdownZoom(int percent) {
    if (markdown.setZoom(percent)) {
      for (OpenDocument d : documents) {
        if (d.markdown != null) {
          d.markdown.zoomChanged();
        }
      }
    }
  }

  /** File > Export as HTML of the selected Markdown tab. */
  public void exportHtml() {
    if (active != null && MarkdownPreviews.MARKDOWN.equals(active.grammar)) {
      htmlExport.export(active);
    }
  }

  /** Sets what runs after any document's grammar is applied, or null for nothing. */
  void setGrammarListener(Runnable listener) {
    grammars.setApplied(listener);
  }

  /** Scrolls the selected tab's preview to a source line in Split and Preview. */
  void revealMarkdownSource(int line) {
    if (active != null && active.markdown != null) {
      active.markdown.revealSource(line);
    }
  }

  /**
   * Shows a find match of a document in its window's preview ({@link MarkdownPreview#revealMatch}).
   *
   * @param document the document searched, in any window
   * @param start the match's start
   * @param end the match's end
   */
  void revealMarkdownMatch(Document document, int start, int end) {
    DocumentController holder = holderOf(document);
    OpenDocument d = holder == null ? null : holder.entry(document);
    if (d != null && d.markdown != null) {
      d.markdown.revealMatch(start, end);
    }
  }

  /** Returns the selected document's grammar, or null without a document or before the read. */
  Grammar activeGrammar() {
    return active == null ? null : grammars.grammarOf(active);
  }

  /** Returns the grammars, plain text first, then by name; empty before they are read. */
  List<Grammar> grammarChoices() {
    return grammars.choices();
  }

  /**
   * Returns the fold regions of the selected document's grammar.
   *
   * @return the source, or null without a document
   */
  public FoldRegionSource activeFoldRegions() {
    return active == null ? null : active.syntax;
  }

  // External changes.

  /** Sets the controller that shows the prompt's Compare. */
  void setCompare(CompareController value) {
    compare = value;
    files.setCompare(value);
  }

  /** Returns the options files load with. */
  LoadOptions loadOptions() {
    return options;
  }

  /**
   * Sets the line ending and charset of a new document, of a text without breaks and of an empty
   * file.
   *
   * @param ending the line ending
   * @param charset the charset
   */
  public void setNewFile(LineEnding ending, Charset charset) {
    options = options.withNewFile(ending, charset);
    files.setLoadOptions(options);
  }

  private TextEncoding newFileEncoding() {
    Charset charset = options.emptyCharset();
    return TextEncoding.of(charset == null ? StandardCharsets.UTF_8 : charset, false);
  }

  /** Returns the path the user opened the selected document by, or null without a file. */
  Path activeOpenedPath() {
    return active == null || active.file.path == null ? null : active.file.given;
  }

  /** Checks every open file for changes by other programs now, as on window activation. */
  public void checkFiles() {
    changes.checkAll();
  }

  /**
   * Checks the file of an open document now; a file not open is ignored.
   *
   * @param path the file's real path
   */
  void checkFile(Path path) {
    OpenDocument d = find(path);
    if (d != null && d.file.watch != null) {
      changes.check(d.file.watch);
    }
  }

  /** Reports whether the monitor's thread runs; for tests. */
  boolean watching() {
    return changes.running();
  }

  /** Counts the directories registered for change events; for tests. */
  int watchedDirectories() {
    return changes.watchedDirectories();
  }

  /** Counts the finished checks of every due file; for tests. */
  long checkPasses() {
    return changes.passes();
  }

  /**
   * Reads the selected document's file again, as an external change does; a dirty document asks
   * first, and undo returns to the text before the reload. A file known to be deleted shows a
   * notice.
   */
  public void reloadFromDisk() {
    if (active != null) {
      files.reloadFromDisk(active);
    }
  }

  // Multiple windows and the command line.

  /** What a window's documents reach of the other windows. */
  interface Elsewhere {
    /**
     * Selects a file's tab in another window and raises it.
     *
     * @param asking the window opening the file
     * @param path the file's real path
     * @param then receives the tab's focused editor, or null
     * @return false when no other window holds the file
     */
    boolean show(DocumentController asking, Path path, Consumer<EditorController> then);

    /** Returns the window holding a document, or null when it is closed. */
    DocumentController holderOf(Document document);

    /** Returns the document of a file in any window, or null. */
    Document documentAt(Path path);

    /** Reports whether a save of any window writes an entry of a file. */
    boolean holdsEntry(Path file);

    /** Returns the kept entry of a file in any window ({@link UnrestoredTabs#kept}), or null. */
    UnrestoredTabs.Entry keptEntry(Path requested, Path real);

    /** Returns the session tab of a file in any window ({@link UnrestoredTabs#saved}), or null. */
    Session.Tab savedTab(Path requested, Path real);

    /** Returns a saved tab's entry in the window restoring it, or null. */
    UnrestoredTabs.Entry entryOf(Session.Tab tab);

    /** Returns the open documents of every window, {@code asking}'s first. */
    List<Document> documents(DocumentController asking);

    /** Raises a window. */
    void raise(DocumentController holder);

    /** A document closed in a window. */
    void closed(DocumentController holder, Document document);

    /** Returns the number of the next untitled document of the instance. */
    int nextUntitled();

    /** Returns the number of the next buffer of the instance; a recovery file is named by it. */
    int nextBuffer();

    /** Returns the Save a Copy As writes running in every window. */
    RunningCopies copies();

    /** Returns the targets of the writes running in every window. */
    RunningWrites writes();
  }

  /** Connects this window to the other windows of its instance. */
  void setElsewhere(Elsewhere value) {
    elsewhere = value;
  }

  /** Returns what reads image files past a drive that does not answer. */
  ImageReads imageReads() {
    return markdown.imageReads();
  }

  /** Shares the bounded reads of image files and of watched files with the other windows. */
  void setBoundedReads(ImageReads images, CheckSlots checks) {
    markdown.setImageReads(images);
    changes.setSlots(checks);
  }

  private int untitledNumber() {
    return elsewhere == null ? nextUntitled++ : elsewhere.nextUntitled();
  }

  private int bufferNumber() {
    return elsewhere == null ? nextBuffer++ : elsewhere.nextBuffer();
  }

  private final RunningWrites writes = new RunningWrites();

  /** Returns the targets of the writes running in every window, or in this one outside a set. */
  RunningWrites writes() {
    return elsewhere == null ? writes : elsewhere.writes();
  }

  /**
   * Opens a file with its command-line options. {@code +<line>[:<column>]}, a heading and {@code
   * -r} also apply to a file already open; {@code -e} applies only to a file read now.
   *
   * @param file the file and its options
   */
  public void open(FileRequest file) {
    open(file, new Opening<OpenDocument>(1, Opening.Source.COMMAND, active), opener.patience());
  }

  /**
   * Opens the files of a command line or a handoff as one request ({@link Opening}), each as {@link
   * #open(FileRequest)} does.
   *
   * @param files the files, in request order
   * @param source {@link Opening.Source#LAUNCH} or {@link Opening.Source#HANDOFF}
   * @param patience the patience the files share, also with what the caller read before
   */
  void openFiles(List<FileRequest> files, Opening.Source source, OpenTurns.Patience patience) {
    Opening<OpenDocument> opening = new Opening<OpenDocument>(files.size(), source, active);
    for (FileRequest file : files) {
      open(file, opening, patience);
    }
  }

  private void open(
      final FileRequest file, Opening<OpenDocument> opening, OpenTurns.Patience patience) {
    final boolean fresh = documentAnywhere(file.path()) == null;
    Consumer<EditorController> then =
        new Consumer<EditorController>() {
          @Override
          public void accept(EditorController editor) {
            placed(editor, file, fresh);
          }
        };
    Open open = new Open(opening);
    open.patience = patience;
    open.then = then;
    OpenDocument d = find(file.path());
    if (d != null) {
      open.land(d);
      then.accept(d.editor);
      return;
    }
    open.start(
        file.path(),
        file.encoding() == null ? options : options.withForced(Charsets.forName(file.encoding())),
        file.readOnly());
  }

  private void placed(EditorController editor, FileRequest file, boolean fresh) {
    if (file.readOnly()) {
      setReadOnly(editor.document());
    }
    if (file.line() > 0) {
      editor.goTo(file.line() - 1, Math.max(0, file.column() - 1));
    } else if (file.heading() != null) {
      jumpToHeading(editor, file.heading(), fresh);
    }
  }

  /**
   * Opens a file, or selects its tab, with the caret at a Markdown heading.
   *
   * @param path the file
   * @param heading the heading's GitLab id ({@link HeadingJumps}), or null to leave the caret
   */
  void openAtHeading(Path path, final String heading) {
    final boolean fresh = documentAnywhere(path) == null;
    open(
        path,
        new Consumer<EditorController>() {
          @Override
          public void accept(EditorController editor) {
            if (heading != null) {
              jumpToHeading(editor, heading, fresh);
            }
          }
        });
  }

  /**
   * Moves an editor's caret to a Markdown heading of its document, in the window holding it.
   *
   * @param editor the editor
   * @param heading the heading's GitLab id ({@link HeadingJumps})
   * @param fresh true when the open that ends here read the file: an unknown id then puts the caret
   *     on the first line, where a file already open keeps its caret
   */
  void jumpToHeading(EditorController editor, String heading, boolean fresh) {
    DocumentController holder = holderOf(editor.document());
    OpenDocument d = holder == null ? null : holder.entry(editor.document());
    if (d != null) {
      holder.headings.jump(d, editor, heading, fresh);
    }
  }

  /** Refuses edits to a document in any window. */
  private void setReadOnly(Document document) {
    DocumentController holder = holderOf(document);
    if (holder != null && !document.isReadOnly()) {
      document.clearPreedit();
      document.setReadOnly(true);
      holder.entry(document).updateTitle();
      holder.view.documentStateChanged();
      holder.sessionChanged();
    }
  }

  /**
   * Selects the tab of a file this window holds, as an open that found it open does.
   *
   * @param path the file's real path
   * @param then receives the tab's focused editor, or null
   * @return false when this window does not hold the file
   */
  boolean showOpen(Path path, Consumer<EditorController> then) {
    OpenDocument d = find(path);
    if (d == null) {
      return false;
    }
    d.tab.select();
    fileOpened(path);
    if (then != null) {
      then.accept(d.editor);
    }
    return true;
  }

  /** Returns the window holding a document, this one first; null when it is closed. */
  DocumentController holderOf(Document document) {
    if (isOpen(document)) {
      return this;
    }
    return elsewhere == null ? null : elsewhere.holderOf(document);
  }

  /** Returns the document of a file in this window or another, or null. */
  Document documentAnywhere(Path path) {
    Document document = documentAt(path);
    return document != null || elsewhere == null ? document : elsewhere.documentAt(path);
  }

  /** Returns the open documents of every window, this window's first, each in tab order. */
  List<Document> documentsAnywhere() {
    return elsewhere == null ? openDocuments() : elsewhere.documents(this);
  }

  // Workspace browser file operations.

  private DocumentsUnder under;
  private Consumer<String> bufferMoved;

  /** Returns this window's documents as the workspace browser's Rename and Delete reach them. */
  DocumentsUnder under() {
    if (under == null) {
      under =
          new DocumentsUnder(
              changes,
              closedPaths,
              view,
              documents,
              new DocumentsUnder.Moved() {
                @Override
                public void moved(OpenDocument d, boolean renamed) {
                  if (renamed) {
                    grammars.detect(d);
                  }
                  declared.readForMove(d);
                  if (bufferMoved != null) {
                    bufferMoved.accept(d.bufferId);
                  }
                  d.updateTitle();
                }
              },
              new Runnable() {
                @Override
                public void run() {
                  sessionChanged();
                }
              });
    }
    return under;
  }

  /** Sets what receives a buffer's id when a rename moved its file. */
  void setBufferMoved(Consumer<String> listener) {
    bufferMoved = listener;
  }

  /** Selects a document's tab in the window holding it, raises that window, returns the editor. */
  EditorController showAnywhere(Document document) {
    DocumentController holder = holderOf(document);
    if (holder == null) {
      return null;
    }
    if (holder != this && elsewhere != null) {
      elsewhere.raise(holder);
    }
    return holder.show(document);
  }

  /**
   * Captures what printing the selected document reads: a text snapshot, so later edits do not
   * reach the job, and the selections of the active view. Word wrap and folds are view state and
   * stay out of it. Line numbers follow the window's setting.
   *
   * @return the source, or null without a document
   */
  PrintSource printSource() {
    if (active == null) {
      return null;
    }
    List<Selection> selections = active.editor.selections().selections().selections();
    int[] ranges = new int[selections.size() * 2];
    int count = 0;
    for (Selection selection : selections) {
      if (!selection.isEmpty()) {
        ranges[count++] = selection.start();
        ranges[count++] = selection.end();
      }
    }
    return new PrintSource(
        active.name(),
        active.document.text(),
        Arrays.copyOf(ranges, count),
        active.document.tabWidth(),
        lineNumbersShown,
        active.syntax == null ? null : active.syntax.syntax(),
        grammars.maxLineChars());
  }

  /**
   * Captures what printing the selected Markdown tab's rendering reads.
   *
   * @return the source, or null unless the selected tab is a Markdown tab
   */
  MarkdownPrintSource markdownPrintSource() {
    if (!activeMarkdown()) {
      return null;
    }
    return new MarkdownPrintSource(
        active.name(),
        active.document.text(),
        active.file.path == null ? null : active.file.path.getParent(),
        grammars.current(),
        grammars.maxLineChars());
  }

  /** Returns the selected document's tab name, or null without a document. */
  String activeName() {
    return active == null ? null : active.name();
  }

  /** Returns the document behind a tab's input, or null when it is closed. */
  Document documentOf(TabInput input) {
    int index = indexOf(input);
    return index < 0 ? null : documents.get(index).document;
  }

  /**
   * Reports whether an open document's tab can move: no {@link OpenFile.Work} is in flight on its
   * file and no conversion or reopen runs. Their results and a change prompt's answer deliver to
   * this window, and a rename's pause of the file check holds only here.
   */
  boolean canMove(Document document) {
    OpenDocument d = entry(document);
    return d != null && d.file.inFlight().isEmpty() && d.converting == null && d.reopen == null;
  }

  /**
   * Moves a tab to another window with its live document: text, undo history, dirty state, carets,
   * scroll, folds, bookmarks, grammar, read-only state and file watch. Nothing is read again. This
   * window's entry ends as closed, so a prompt or a worker result still holding it drops out.
   *
   * @param document a document for which {@link #canMove} holds
   * @param target the receiving window's documents
   * @param index the tab position there, clamped to the tabs
   */
  void moveTo(Document document, DocumentController target, int index) {
    final OpenDocument from = entry(document);
    int[] rows = topRows(from);
    FileBaseline baseline = from.file.watch == null ? null : from.file.watch.baseline();
    from.closed = true;
    detach(
        from,
        new Runnable() {
          @Override
          public void run() {
            for (EditorController e : from.editors) {
              e.selections().removeListener(sessionSelections);
              e.releaseView();
            }
          }
        });
    target.adopt(from, baseline, rows, Math.max(0, Math.min(index, target.documents.size())));
  }

  private void adopt(OpenDocument from, FileBaseline baseline, final int[] rows, int index) {
    final OpenDocument d = new OpenDocument(from, view, selected);
    d.input = tabInput(d);
    for (EditorController e : d.editors) {
      e.rebind(view, cancelSaveOf(d));
      connect(d, e);
    }
    bindViews(d, index);
    d.document.addListener(d);
    documents.add(index, d);
    if (d.file.given != null) {
      d.file.watch = changes.watch(d.file.given, baseline);
      d.file.watch.setMissing(d.file.missing);
    }
    d.updateTitle();
    d.tab.select();
    d.editor.view().focus();
    view.documentStateChanged();
    viewsChanged();
    if (from.detecting > 0) {
      grammars.detect(d);
    }
    markdown.adopt(d, from);
    hex.adopt(d, from);
    scrollLater(d, rows);
  }

  /**
   * Starts building every tab's views in a replacement view, one tab per {@link StagedTabs#step},
   * for {@link #rebindViews}.
   *
   * @param target the replacement view
   * @return the staging
   */
  public StagedTabs stageViews(DocumentsView target) {
    return new StagedTabs(target, documents);
  }

  /**
   * Moves every tab to its views in the staging's view, in tab order: the editor panes with their
   * split arrangement and weights, the Markdown preview with its content, each pane's top row, an
   * open completion list and the focused pane. A tab without staged views gets new ones there. An
   * input method composition is first kept as typed text, and the old tab closes before the editors
   * attach, so its panes stop following the document. The selected tab stays selected.
   *
   * @param staged the staging, from {@link #stageViews}
   */
  public void rebindViews(StagedTabs staged) {
    staged.prune();
    OpenDocument shown = active;
    for (int i = 0; i < documents.size(); i++) {
      OpenDocument d = documents.get(i);
      int[] rows = topRows(d);
      int[] weights = d.editors.size() > 1 ? d.tab.splitWeights() : null;
      d.editor.commitComposition();
      d.tab.close();
      if (staged.bind(d)) {
        viewSettings(d);
      } else {
        bindViews(staged.target(), d, i);
      }
      if (weights != null) {
        d.tab.setSplitWeights(weights);
      }
      d.updateTitle();
      if (d.markdown != null) {
        d.markdown.attach(d.tab.markdownView(d.markdown));
      }
      hex.rebind(d);
      scrollLater(d, rows);
    }
    hexViewers.rebind();
    active = shown;
    if (shown != null) {
      shown.tab.select();
      shown.editor.view().focus();
    }
    view.documentStateChanged();
    viewsChanged();
  }

  /** Adds a tab for an entry's editors at an index and attaches each editor to its pane. */
  private void bindViews(OpenDocument d, int index) {
    bindViews(view, d, index);
  }

  private void bindViews(DocumentsView into, OpenDocument d, int index) {
    EditorController focused = d.editor;
    EditorController first = d.editors.get(0);
    d.tab = into.addTab(first.projection(), first.selections(), first, d.input, index);
    first.attach(d.tab.firstView());
    for (int i = 1; i < d.editors.size(); i++) {
      EditorController e = d.editors.get(i);
      e.attach(d.tab.split(e.projection(), e.selections(), e, d.sideBySide));
    }
    viewSettings(d);
    d.editor = focused;
  }

  /** Gives an entry's attached panes the grammar and the wrap setting. */
  private void viewSettings(OpenDocument d) {
    for (EditorController e : d.editors) {
      e.view().setSyntax(d.syntax);
      e.setWrap(wrap);
    }
  }

  private static int[] topRows(OpenDocument d) {
    int[] rows = new int[d.editors.size()];
    for (int i = 0; i < rows.length; i++) {
      EditorController e = d.editors.get(i);
      rows[i] = e.view() == null ? 0 : e.view().topRow();
    }
    return rows;
  }

  /** Scrolls each pane to its row on the next UI turn, once the new panes have a size. */
  private void scrollLater(final OpenDocument d, final int[] rows) {
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            if (!d.closed) {
              for (int i = 0; i < Math.min(rows.length, d.editors.size()); i++) {
                d.editors.get(i).view().scrollToRow(rows[i]);
              }
            }
          }
        });
  }

  // Session and recovery.

  /** Where a closed file's state goes and where an opening file's comes from. */
  interface FileMemory {
    /**
     * Returns a file's state.
     *
     * @param path the file's real path
     * @return the state, or null when none is kept
     */
    Session.FileState state(Path path);

    /**
     * Keeps a closing file's state.
     *
     * @param state the state
     */
    void remember(Session.FileState state);
  }

  /**
   * An open buffer as recovery writes it.
   *
   * @param id the buffer's id
   * @param snapshot its text and encoding
   * @param path the path the user opened, or null for an untitled document
   * @param title the untitled title, or null
   * @param base what the buffer last matched on disk, or null
   * @param language the grammar the user chose, empty for detection
   * @param selections the focused view's selections
   */
  record Buffer(
      String id,
      DocumentSnapshot snapshot,
      Path path,
      String title,
      FileBaseline base,
      String language,
      String selections) {}

  /**
   * A recovered buffer read on a worker.
   *
   * @param header the file's header
   * @param document the document, clean and not yet bound to a thread
   * @param layout its rows without wrap
   * @param real the file's real path, the path as given while the file does not answer, or null for
   *     an untitled buffer
   * @param given the path the user opened, or null for an untitled buffer
   * @param base what the buffer matched on disk; null for a missing file
   * @param reserved bytes reserved for the document
   */
  record Recovered(
      RecoveryFile.Header header,
      Document document,
      DisplayProjection.Layout layout,
      Path real,
      Path given,
      FileBaseline base,
      long reserved) {
    /** Returns the buffer with its file's real path and baseline. */
    Recovered withFile(Path file, FileBaseline baseline) {
      return new Recovered(header, document, layout, file, given, baseline, reserved);
    }
  }

  /** A session's tab on its way through the opener. */
  private record Restoring(
      UnrestoredTabs.Entry entry, Consumer<String> failed, Runnable late, Runnable done) {}

  private int nextBuffer = 1;
  private Consumer<String> bufferCleaned;
  private Runnable sessionListener;

  private Opening.Ended openEnded =
      new Opening.Ended() {
        @Override
        public void openEnded(Path path, Opening.Source source) {
          // A controller outside a window has no title to release.
        }
      };
  private final SelectionListener sessionSelections =
      new SelectionListener() {
        @Override
        public void selectionsChanged(SelectionModel model) {
          sessionChanged();
        }
      };

  /** Sets where file state is kept. */
  void setFileMemory(FileMemory value) {
    sessions.setMemory(value);
  }

  /** Sets what receives a buffer's id when it has no unsaved changes left or it closes. */
  void setBufferCleaned(Consumer<String> listener) {
    bufferCleaned = listener;
  }

  /** Sets what receives the end of each open request. */
  void setOpenEnded(Opening.Ended listener) {
    openEnded = listener;
  }

  /** Sets what runs when something the session holds changed. */
  void setSessionListener(Runnable listener) {
    sessionListener = listener;
  }

  /** Reports a change of something the session holds. */
  void sessionChanged() {
    if (sessionListener != null) {
      sessionListener.run();
    }
  }

  private final UnrestoredTabs unrestored = new UnrestoredTabs();
  private final WaitingFiles waiting;

  /** Returns the saved tabs this window restores. */
  UnrestoredTabs unrestored() {
    return unrestored;
  }

  /** Shares the turns of every window's files. */
  void setTurns(OpenTurns turns) {
    opener.setTurns(turns);
  }

  /** Returns {@code editor.tabWidth}. */
  int defaultTabWidth() {
    return defaultTabWidth;
  }

  /** Returns {@code editor.insertSpaces}. */
  boolean defaultInsertSpaces() {
    return defaultInsertSpaces;
  }

  /**
   * Gives up the late files, as Esc does; their late answers are dropped. A saved tab among them
   * leaves the session, except one with an unsaved buffer, which never is among them.
   *
   * @return false when no file is late
   */
  boolean stopWaiting() {
    if (waiting.isEmpty()) {
      return false;
    }
    waiting.stop();
    opener.cancelLate();
    return true;
  }

  /** Reports whether a file is still to open in this window. */
  boolean filesToOpen() {
    return opener.opening() || !unrestored.waiting().isEmpty();
  }

  /** Returns what opens files; for tests. */
  DocumentOpener opener() {
    return opener;
  }

  /**
   * Takes a window's saved tabs before {@link #restore} opens the first one.
   *
   * @param tabs the tabs in saved order
   * @param saved the saved active tab's index, or -1
   */
  void beginRestore(List<Session.Tab> tabs, int saved) {
    unrestored.begin(tabs, saved);
    unrestored.shown(active);
  }

  /**
   * Ends the window's session restore: selects the saved active tab, else the last tab restored,
   * unless the user chose another one meanwhile. A late tab still opens afterwards.
   */
  void restoreEnded() {
    showLanded(unrestored.finish(active));
  }

  /**
   * Opens a session's tab at its place in the saved order, with its state. The tab shows only in a
   * window that shows none; {@link #restoreEnded} selects one at the end.
   *
   * @param tab the tab, which names a file
   * @param patience the patience the restore's files share
   * @param failed receives the file's name when it does not open
   * @param late runs on the UI thread when the file does not answer in time; the tab opens later
   * @param done runs on the UI thread once the tab is open or was skipped, also after {@code late}
   */
  void restore(
      Session.Tab tab,
      OpenTurns.Patience patience,
      Consumer<String> failed,
      Runnable late,
      Runnable done) {
    UnrestoredTabs.Entry entry = unrestored.entry(tab);
    Path path;
    try {
      path = Path.of(tab.path());
    } catch (InvalidPathException e) {
      entry.end();
      failed.accept(tab.path());
      done.run();
      return;
    }
    Open open = new Open(unrestored.opening(), entry.part());
    open.patience = patience;
    open.restoring = new Restoring(entry, failed, late, done);
    opener.open(path, tab.binary() ? options.asBinary() : options, patience, open);
  }

  /**
   * Reads the settings files declare from these sources from now on; the first call turns the
   * reading on. Open documents keep theirs.
   *
   * @param editorConfig true to read {@code .editorconfig} files
   * @param modelines true to read modelines
   */
  void setFileSettings(boolean editorConfig, boolean modelines) {
    FileSettingsReader created = declared.setSources(editorConfig, modelines);
    if (created != null) {
      opener.setSettings(created);
    }
  }

  /** Returns the documents with unsaved changes, in tab order. */
  List<Document> dirtyDocuments() {
    List<Document> list = new ArrayList<Document>();
    for (OpenDocument d : documents) {
      if (d.document.isDirty()) {
        list.add(d.document);
      }
    }
    return list;
  }

  /** Selects an open document's tab and asks about its unsaved changes; closes nothing. */
  void askBeforeQuit(Document document, Consumer<UnsavedChoice> answer) {
    OpenDocument d = entry(document);
    d.tab.select();
    view.askUnsaved(d.name(), answer);
  }

  /**
   * Selects an open document's tab and saves it, in place of a save that runs. A document closed
   * before the save ends runs {@code saved}: the close that ended it asked about its changes, or
   * saved them through a window close's save that ran past this save's cancel.
   *
   * @param document the document
   * @param access receives the token of each access to the target, or null for none
   * @param saved runs once the file is written, or once the document closed
   * @param stopped runs when no file was written: a failure, or a canceled chooser or prompt
   */
  void saveForQuit(
      Document document,
      Consumer<CancellationToken> access,
      final Runnable saved,
      final Runnable stopped) {
    final OpenDocument d = entry(document);
    files.cancelSave(d);
    d.file.saveAccess = access;
    d.tab.select();
    files.save(
        d,
        new SaveAndReload.SaveEnd(
            saved,
            new Runnable() {
              @Override
              public void run() {
                (d.closed ? saved : stopped).run();
              }
            }));
  }

  /** Returns an open document's buffer as recovery writes it; null for a clean or closed one. */
  Buffer dirtyBuffer(Document document) {
    OpenDocument d = entry(document);
    if (d != null) {
      for (Buffer buffer : dirtyBuffers()) {
        if (buffer.id().equals(d.bufferId)) {
          return buffer;
        }
      }
    }
    return null;
  }

  /** Selects an open document's tab; a closed document selects nothing. */
  void reselect(Document document) {
    OpenDocument d = entry(document);
    if (d != null) {
      d.tab.select();
    }
  }

  /** Closes every document without asking; each file's state goes to the {@link FileMemory}. */
  void closeForQuit() {
    for (OpenDocument d : new ArrayList<OpenDocument>(documents)) {
      discard(d);
    }
  }

  /**
   * Returns the tabs a session holds: every document with a file. With {@code buffers} true, each
   * dirty document also holds its snapshot buffer and an untitled one is included. A saved tab that
   * has not opened yet stands in its place as it was ({@link UnrestoredTabs}).
   *
   * @param buffers true when the dirty buffers were written as snapshots
   * @return the tabs
   */
  List<Session.Tab> sessionTabs(boolean buffers) {
    return sessions.saved(buffers, unrestored).tabs();
  }

  /** Returns the selected tab's index in {@link #sessionTabs}, -1 when it is not there. */
  int sessionActive(boolean buffers) {
    return sessions.saved(buffers, unrestored).active();
  }

  /** Returns the window's display state; the Bookmarks list is {@link BookmarkList}'s. */
  Session.Display sessionDisplay(boolean bookmarks) {
    return new Session.Display(
        wrap, showWhitespace, showLineEndings, overviewShown, bookmarks, lineNumbersShown);
  }

  /** Sets word wrap, the whitespace and line-ending marks, the overview strip and line numbers. */
  void restoreDisplay(Session.Display display) {
    if (display.wrap() != wrap) {
      toggleWrap();
    }
    if (display.whitespace() != showWhitespace) {
      toggleMarks(false);
    }
    if (display.lineEndings() != showLineEndings) {
      toggleMarks(true);
    }
    if (display.overview() != overviewShown) {
      toggleOverview();
    }
    if (display.lineNumbers() != lineNumbersShown) {
      toggleLineNumbers();
    }
  }

  /** Returns Reopen Closed Tab's files, newest first. */
  List<String> closedFiles() {
    return sessions.closedFiles();
  }

  /** Sets Reopen Closed Tab's files, newest first; a path that does not parse is left out. */
  void restoreClosed(List<String> files) {
    sessions.restoreClosed(files);
  }

  /**
   * Returns every buffer with unsaved changes, a binary file's view aside.
   *
   * @return the buffers, each with a snapshot taken now
   */
  List<Buffer> dirtyBuffers() {
    return sessions.dirtyBuffers();
  }

  /**
   * Opens a recovered buffer dirty; the original file is not written. The file on disk becomes its
   * modified-line baseline ({@link RecoveredBaseline}). Its watch baseline is the one the buffer
   * was based on, so a file that changed since shows the change prompt and a save asks first. A
   * clean tab of the file gives way to the buffer. A recovery offer's buffer is selected; a
   * session's takes its saved place and shows as a restored tab does ({@link #restore}), or when
   * the clean tab it replaces was shown.
   *
   * @param r the buffer
   * @param tab the session's tab, or null to take the selections from the header
   * @return the new buffer, or null when a tab of the file has unsaved changes
   */
  Buffer addRecovered(Recovered r, Session.Tab tab) {
    int index = documents.size();
    OpenDocument open = r.real() == null ? null : find(r.real());
    if (disposing || (open != null && open.document.isDirty())) {
      return null;
    }
    boolean replacesShown = open != null && open == active;
    UnrestoredTabs.Entry own = tab == null ? null : unrestored.find(tab);
    if (open != null) {
      index = documents.indexOf(open);
      discard(open);
    } else if (own != null) {
      index = unrestored.opening().index(own.part(), documents);
    }
    Document document = r.document();
    OpenDocument d =
        add(
            document,
            r.real(),
            r.base() == null ? null : r.base().stamp(),
            r.reserved(),
            r.layout(),
            index,
            false);
    if (own != null) {
      unrestored.opening().placed(own.part(), d);
      OpenDocument shows = unrestored.opening().landed(own.part(), d, active);
      if (shows != null || replacesShown) {
        d.tab.select();
        unrestored.shown(d);
      }
    } else if (tab == null || replacesShown || active == null) {
      d.tab.select();
    }
    UnrestoredTabs.Entry entry =
        own != null || tab == null || elsewhere == null ? own : elsewhere.entryOf(tab);
    if (entry != null) {
      entry.opened(d);
    }
    RecoveryFile.Header header = r.header();
    if (r.real() == null) {
      d.untitled = header.title().isEmpty() ? d.untitled : header.title();
    } else {
      files.watch(d, r.given(), r.base());
      RecoveredBaseline.read(d, r.real(), workers, ui, budget, options);
    }
    document.setLineEnding(lineEnding(header.lineEnding()));
    document.markUnsaved();
    d.updateTitle();
    if (tab != null) {
      sessions.applyTab(d, tab);
      d.file.forced = tab.encoding().isEmpty() ? null : document.encoding().charset();
    } else {
      grammars.restore(d, header.language());
      sessions.applyRecovered(d, r.real());
      SelectionSet set = SessionText.selections(header.selection(), document.text().length());
      d.editor.restoreView(set, 0, new int[0]);
      d.tab.showCaret();
    }
    view.documentStateChanged();
    return dirtyBuffer(document);
  }

  private static LineEnding lineEnding(String name) {
    try {
      return LineEnding.valueOf(name);
    } catch (IllegalArgumentException e) {
      return LineEnding.LF;
    }
  }
}
