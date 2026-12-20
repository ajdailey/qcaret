package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.StatusFields;
import io.github.ajdailey.qcaret.app.view.TabInput;
import io.github.ajdailey.qcaret.core.document.Document;
import io.github.ajdailey.qcaret.core.syntax.Grammar;
import io.github.ajdailey.qcaret.core.text.LineEnding;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * The checked and enabled state of each command's menu item, the entries of the menus filled from
 * the controllers, and the status bar's fields, read from an {@link ApplicationController} on every
 * call. Views read this state here and never from controller getters. Call on the UI thread.
 *
 * <p>A command that acts on the selected document is disabled without one. A binary file's view
 * disables every command that would write or edit it, and the user guide tab Save, Save As and
 * Read-Only; a read-only document disables the edits and the line-ending conversions, and Save too
 * while its file's bytes do not encode back. Undo and Redo need a step in the document's history,
 * Cut and Copy a selection, which a read-only document keeps for Copy. Print Selection needs a
 * selection too. Reopen Closed Tab and Clear Recently Closed need a closed file, not a document.
 * The fold commands need fold regions in the focused view, the unfold commands a collapsed one.
 * Next, Previous and Clear Bookmarks need a bookmark; the Bookmarks list shows without a document.
 * HyperSearch runs without a document; Next and Previous Result and Replace in Results need a match
 * in a retained set. Go Back and Go Forward need a position that way, Clear Recent Files a file.
 * Compare Documents needs a second document, Compare with File on Disk and Reload from Disk a file.
 * Close to the Left and Close to the Right need a tab on that side of the selected one. Undo
 * Selection and Redo Selection need an entry in the focused view's selection history. A disabled
 * menu item's accelerator does not fire; the keys of Undo, Redo, Cut and Copy are editor bindings,
 * not accelerators, so they stay live in the editor and in text fields whatever the items show.
 *
 * <p>Open All in Recent Files and in Recently Closed needs a listed file. The Markdown View modes
 * and Cycle Markdown View need a tab whose grammar is {@code markdown}; Markdown View's Browser
 * needs the platform's browser control, and {@link #unavailable} gives the reason it is missing.
 * Print Rendered Markdown needs a Markdown tab. Copy is also enabled while a focused hex pane has
 * bytes selected.
 */
public final class CommandStates {
  /** Commands that run without a document. */
  public static final Set<CommandId> WINDOW_COMMANDS =
      EnumSet.of(
          CommandId.NEW,
          CommandId.OPEN,
          CommandId.OPEN_IN_HEX_VIEWER,
          CommandId.QUIT,
          CommandId.WORD_WRAP,
          CommandId.ZOOM_IN,
          CommandId.ZOOM_OUT,
          CommandId.ZOOM_RESET,
          CommandId.THEME_LIGHT,
          CommandId.THEME_DARK,
          CommandId.THEME_SYSTEM,
          CommandId.RELOAD_GRAMMARS,
          CommandId.SHOW_WHITESPACE,
          CommandId.SHOW_LINE_ENDINGS,
          CommandId.COMMAND_PALETTE,
          CommandId.SET_WORKSPACE,
          CommandId.HYPERSEARCH,
          CommandId.NEXT_RESULT,
          CommandId.PREVIOUS_RESULT,
          CommandId.SEARCH_RESULTS,
          CommandId.REPLACE_IN_RESULTS,
          CommandId.RESTORE_REPLACE_RUN,
          CommandId.OVERVIEW_STRIP,
          CommandId.LINE_NUMBERS,
          CommandId.RIGHT_MARGIN,
          CommandId.INDENT_GUIDES,
          CommandId.LINE_CHANGES,
          CommandId.TOOLBAR,
          CommandId.MEMORY_INDICATOR,
          CommandId.ALWAYS_ON_TOP,
          CommandId.BOOKMARKS_LIST,
          CommandId.QUICK_OPEN,
          CommandId.OPEN_ALL_RECENT,
          CommandId.CLEAR_RECENT_FILES,
          CommandId.CLEAN_UP_RECENT,
          CommandId.NEW_WINDOW,
          CommandId.WORKSPACE_BROWSER,
          CommandId.GO_BACK,
          CommandId.GO_FORWARD,
          CommandId.PREFERENCES,
          CommandId.FULL_SCREEN,
          CommandId.PREVIEW_BASIC,
          CommandId.PREVIEW_BROWSER,
          CommandId.MARKDOWN_OUTLINE,
          CommandId.MARKDOWN_SYNC_SCROLL,
          CommandId.MINIMIZE,
          CommandId.ZOOM_WINDOW,
          CommandId.FOCUS_NEXT_REGION,
          CommandId.FOCUS_PREVIOUS_REGION);

  /** Commands that change the text. */
  public static final Set<CommandId> EDITS =
      EnumSet.of(
          CommandId.UNDO,
          CommandId.REDO,
          CommandId.CUT,
          CommandId.PASTE,
          CommandId.NEWLINE,
          CommandId.DELETE_BACK,
          CommandId.DELETE_FORWARD,
          CommandId.LINE_ENDING_CRLF,
          CommandId.LINE_ENDING_LF,
          CommandId.LINE_ENDING_CR,
          CommandId.DUPLICATE,
          CommandId.DELETE_LINE,
          CommandId.MOVE_LINES_UP,
          CommandId.MOVE_LINES_DOWN,
          CommandId.JOIN_LINES,
          CommandId.UPPER_CASE,
          CommandId.LOWER_CASE,
          CommandId.INDENT,
          CommandId.OUTDENT,
          CommandId.TOGGLE_LINE_COMMENT,
          CommandId.TOGGLE_BLOCK_COMMENT,
          CommandId.INSERT_TAB,
          CommandId.REPLACE,
          CommandId.SORT_LINES_ASCENDING,
          CommandId.SORT_LINES_DESCENDING,
          CommandId.SORT_LINES_IGNORE_CASE,
          CommandId.REMOVE_DUPLICATE_LINES,
          CommandId.TRIM_TRAILING_WHITESPACE,
          CommandId.COMPLETE_WORD,
          CommandId.INSERT_DATE_TIME,
          CommandId.DELETE_WORD_BACK,
          CommandId.DELETE_WORD_FORWARD,
          CommandId.TITLE_CASE,
          CommandId.SWAP_CASE,
          CommandId.TRANSPOSE,
          CommandId.WRAP_PARAGRAPH,
          CommandId.SORT_LINES_NUMERIC,
          CommandId.REVERSE_LINES,
          CommandId.REMOVE_BLANK_LINES,
          CommandId.TRIM_LEADING_WHITESPACE,
          CommandId.INDENT_TO_SPACES,
          CommandId.INDENT_TO_TABS,
          CommandId.BASE64_ENCODE,
          CommandId.BASE64_DECODE,
          CommandId.URL_ENCODE,
          CommandId.URL_DECODE,
          CommandId.XML_ESCAPE,
          CommandId.XML_UNESCAPE,
          CommandId.JSON_ESCAPE,
          CommandId.JSON_UNESCAPE,
          CommandId.PRETTY_PRINT_XML,
          CommandId.MINIFY_XML,
          CommandId.PRETTY_PRINT_JSON,
          CommandId.MINIFY_JSON,
          CommandId.INSERT_NUMBER_SEQUENCE);

  /**
   * Commands whose state follows the text and the selection. A view reads them on every status
   * turn: {@link #enabled} costs each one a look at the history or the carets, never at the text.
   */
  public static final Set<CommandId> EDIT_STATE =
      EnumSet.of(
          CommandId.UNDO, CommandId.REDO, CommandId.CUT, CommandId.COPY, CommandId.PRINT_SELECTION);

  /**
   * A grammar as the Syntax menu lists it.
   *
   * @param id the grammar's id
   * @param name its name
   * @param checked true for the selected document's grammar
   */
  public record SyntaxChoice(String id, String name, boolean checked) {}

  /**
   * An open document as the Window menu lists it.
   *
   * @param text its path, or its title when it has no file
   * @param shown true for the selected document
   */
  public record OpenedDocument(String text, boolean shown) {}

  /**
   * The enabled items of a tab's context menu; Close and Close All are always enabled.
   *
   * @param closeOthers another tab is open
   * @param closeLeft a tab is open to the left
   * @param closeRight a tab is open to the right
   * @param file the tab has a file: the path items
   */
  public record TabItems(
      boolean closeOthers, boolean closeLeft, boolean closeRight, boolean file) {}

  private final ApplicationController application;

  private static boolean selected(DocumentController documents) {
    EditorController editor = documents.activeEditor();
    return editor != null && editor.hasSelection();
  }

  /**
   * Reads state from a controller.
   *
   * @param application the window's controller
   */
  public CommandStates(ApplicationController application) {
    this.application = application;
  }

  /**
   * Reports whether a command's item is checked.
   *
   * @param command any command
   * @return false for a command that is not {@link CommandId#check()}
   */
  public boolean checked(CommandId command) {
    ThemeMode theme = application.theme().mode();
    return switch (command) {
      case WORD_WRAP -> application.documents().wrap();
      case THEME_LIGHT -> theme == ThemeMode.LIGHT;
      case THEME_DARK -> theme == ThemeMode.DARK;
      case THEME_SYSTEM -> theme == ThemeMode.SYSTEM;
      case DEBUG_LOG_FILE -> application.debugLogFile();
      case SPLIT_HORIZONTAL ->
          application.documents().activeSplit() == DocumentController.Split.HORIZONTAL;
      case SPLIT_VERTICAL ->
          application.documents().activeSplit() == DocumentController.Split.VERTICAL;
      case LINE_ENDING_CRLF -> uniformEnding() == LineEnding.CRLF;
      case LINE_ENDING_LF -> uniformEnding() == LineEnding.LF;
      case LINE_ENDING_CR -> uniformEnding() == LineEnding.CR;
      case TAB_WIDTH_2, TAB_WIDTH_4, TAB_WIDTH_8, TAB_WIDTH_OTHER -> tabWidthChecked(command);
      case INDENT_WITH_SPACES -> document() != null && document().insertSpaces();
      case READ_ONLY -> document() != null && document().isReadOnly();
      case COLUMN_MODE ->
          application.documents().activeEditor() != null
              && application.documents().activeEditor().columnMode();
      case SHOW_WHITESPACE -> application.documents().whitespaceShown();
      case SHOW_LINE_ENDINGS -> application.documents().lineEndingsShown();
      case SEARCH_RESULTS -> application.search().resultsShown();
      case OVERVIEW_STRIP -> application.documents().overviewShown();
      case LINE_NUMBERS -> application.documents().lineNumbersShown();
      case RIGHT_MARGIN -> application.rightMarginShown();
      case INDENT_GUIDES -> application.preferences().state().indentGuides();
      case LINE_CHANGES -> application.preferences().state().lineChanges();
      case TOOLBAR -> application.toolbarShown();
      case MEMORY_INDICATOR -> application.preferences().state().memoryIndicator();
      case ALWAYS_ON_TOP -> application.alwaysOnTop().shown();
      case FULL_SCREEN -> application.fullScreen();
      case BOOKMARKS_LIST -> application.bookmarkList().shown();
      case WORKSPACE_BROWSER -> application.workspace().shown();
      case MARKDOWN_SOURCE,
          MARKDOWN_SPLIT,
          MARKDOWN_PREVIEW,
          PREVIEW_BASIC,
          PREVIEW_BROWSER,
          MARKDOWN_SYNC_SCROLL ->
          application.markdown().checked(command);
      case MARKDOWN_OUTLINE -> application.outline().shown();
      case HEX_TEXT, HEX_SPLIT, HEX_HEX -> application.hex().checked(command);
      case RECORD_MACRO -> application.windowSet().macros().recording(application);
      default -> false;
    };
  }

  /**
   * Reports whether a saved macro's menu item, palette row and key run.
   *
   * @return true with an editable document selected and no macro recording or running here
   */
  public boolean savedMacroEnabled() {
    return application.windowSet().macros().savedEnabled(application);
  }

  /**
   * Reports whether a command's item is enabled.
   *
   * @param command any command
   * @return true unless the command needs a document, a file or a state the document lacks
   */
  public boolean enabled(CommandId command) {
    if (command.group() == CommandGroup.TOOLS
        && command != CommandId.DOCUMENT_STATISTICS
        && command != CommandId.PREFERENCES) {
      return application.checksums().enabled(command);
    }
    if (command == CommandId.REOPEN_CLOSED
        || command == CommandId.CLEAR_CLOSED_FILES
        || command == CommandId.OPEN_ALL_CLOSED) {
      return application.documents().canReopenClosed();
    }
    if (WINDOW_COMMANDS.contains(command) || command.group() == CommandGroup.HELP) {
      return switch (command) {
        case ZOOM_IN, ZOOM_OUT -> application.zooms().enabled(command);
        case NEXT_RESULT, PREVIOUS_RESULT, REPLACE_IN_RESULTS -> application.search().hasResults();
        case OPEN_ALL_RECENT, CLEAR_RECENT_FILES, CLEAN_UP_RECENT ->
            !application.recentFiles().paths().isEmpty();
        case GO_BACK -> application.history().canBack();
        case GO_FORWARD -> application.history().canForward();
        case ALWAYS_ON_TOP -> application.alwaysOnTop().supported();
        case MINIMIZE -> application.minimizeSupported();
        case PREVIEW_BASIC, PREVIEW_BROWSER -> application.markdown().enabled(command);
        default -> true;
      };
    }
    if (command.group() == CommandGroup.MACROS) {
      return application.windowSet().macros().enabled(application, command);
    }
    DocumentController documents = application.documents();
    Document document = documents.activeDocument();
    if (document == null) {
      return false;
    }
    boolean binary = documents.activeBinary();
    if (command == CommandId.TOGGLE_LINE_COMMENT || command == CommandId.TOGGLE_BLOCK_COMMENT) {
      Grammar.Comments comments = documents.activeEditor().comments();
      boolean block = comments.hasBlock();
      return !document.isReadOnly()
          && (command == CommandId.TOGGLE_BLOCK_COMMENT ? block : block || comments.line() != null);
    }
    if (EDITS.contains(command)) {
      return !document.isReadOnly()
          && switch (command) {
            case UNDO -> document.canUndo();
            case REDO -> document.canRedo();
            case CUT -> selected(documents);
            default -> true;
          };
    }
    return switch (command) {
      case COPY -> selected(documents) || application.hex().copyEnabled();
      case PRINT_SELECTION -> selected(documents);
      case PRINT_MARKDOWN -> documents.activeMarkdown();
      case SAVE -> !binary && !documents.activeGuide() && !documents.activeRefusesSave();
      case SAVE_AS, READ_ONLY -> !binary && !documents.activeGuide();
      case SAVE_COPY_AS -> !binary;
      case SAVE_ALL -> documents.anyDirty();
      case NEXT_TAB, PREVIOUS_TAB, CLOSE_OTHERS, COMPARE_DOCUMENTS -> documents.count() > 1;
      case CLOSE_LEFT -> documents.activeIndex() > 0;
      case CLOSE_RIGHT -> documents.activeIndex() < documents.count() - 1;
      case UNSPLIT, FOCUS_OTHER_VIEW -> documents.activeSplit() != DocumentController.Split.NONE;
      case FOLD, TOGGLE_FOLD, FOLD_ALL ->
          documents.activeEditor() != null
              && documents.activeEditor().projection().foldRegionCount() > 0;
      case UNFOLD, UNFOLD_ALL ->
          documents.activeEditor() != null
              && documents.activeEditor().projection().collapsedCount() > 0;
      case NEXT_BOOKMARK, PREVIOUS_BOOKMARK, CLEAR_BOOKMARKS ->
          documents.activeBookmarks().length > 0;
      case COMPARE_WITH_DISK, RELOAD -> documents.activeOpenedPath() != null;
      case UNDO_SELECTION ->
          documents.activeEditor() != null && documents.activeEditor().selectionHistory().canUndo();
      case REDO_SELECTION ->
          documents.activeEditor() != null && documents.activeEditor().selectionHistory().canRedo();
      case MARKDOWN_SOURCE, MARKDOWN_SPLIT, MARKDOWN_PREVIEW, MARKDOWN_CYCLE ->
          application.markdown().enabled(command);
      case EXPORT_HTML -> documents.activeMarkdown();
      default -> true;
    };
  }

  /**
   * Returns why a Tools command's algorithm is disabled, for its cascade's tool tip.
   *
   * @param command any command
   * @return the reason, or null when the command's algorithm is available or it has none
   */
  public String unavailable(CommandId command) {
    String markdown = application.markdown().unavailable(command);
    return markdown != null ? markdown : application.checksums().unavailable(command);
  }

  /**
   * Returns the entries of View > Syntax and the status bar's language popup.
   *
   * @return the menu; {@link SyntaxMenu#EMPTY} without a document or before the grammars load
   */
  public SyntaxMenu syntaxMenu() {
    DocumentController documents = application.documents();
    List<Grammar> grammars = documents.grammarChoices();
    if (documents.activeDocument() == null || grammars.isEmpty()) {
      return SyntaxMenu.EMPTY;
    }
    Grammar active = documents.activeGrammar();
    List<String> recent = application.settings().current().state().recentGrammars();
    return SyntaxMenu.of(grammars, recent, active == null ? null : active.id());
  }

  /**
   * Reports whether Encoding > Reopen with Encoding is enabled.
   *
   * @return true for a clean text document with a file
   */
  public boolean reopenEnabled() {
    DocumentController documents = application.documents();
    Document document = documents.activeDocument();
    return document != null
        && documents.activePath() != null
        && !documents.activeBinary()
        && !document.isDirty();
  }

  /**
   * Reports whether Encoding > Save with Encoding is enabled.
   *
   * @return true for a document that is not a binary file's view
   */
  public boolean saveEncodingEnabled() {
    DocumentController documents = application.documents();
    return documents.activeDocument() != null && !documents.activeBinary();
  }

  /**
   * Returns the charset name Save with Encoding checks.
   *
   * @return the charset the selected document's next save writes, or empty without a document
   */
  public String saveEncoding() {
    Document document = application.documents().activeDocument();
    return document == null ? "" : document.encoding().charset().name();
  }

  /**
   * Lists the open documents in tab order.
   *
   * @return one entry per tab
   */
  public List<OpenedDocument> openedDocuments() {
    DocumentController documents = application.documents();
    int shown = documents.activeIndex();
    List<String> labels = documents.labels();
    List<OpenedDocument> list = new ArrayList<OpenedDocument>(labels.size());
    for (int i = 0; i < labels.size(); i++) {
      list.add(new OpenedDocument(labels.get(i), i == shown));
    }
    return list;
  }

  /**
   * Lists the windows of the instance.
   *
   * @return one entry per window, in creation order
   */
  public List<OpenedDocument> openedWindows() {
    int shown = application.windowIndex();
    List<String> labels = application.windowLabels();
    List<OpenedDocument> list = new ArrayList<OpenedDocument>(labels.size());
    for (int i = 0; i < labels.size(); i++) {
      list.add(new OpenedDocument(labels.get(i), i == shown));
    }
    return list;
  }

  /**
   * Lists File > Recent Files.
   *
   * @return each file's path, newest first
   */
  public List<String> recentFiles() {
    List<String> list = new ArrayList<String>();
    for (Path path : application.recentFiles().paths()) {
      list.add(path.toString());
    }
    return list;
  }

  /**
   * Lists File > Recently Closed.
   *
   * @return each file's path, newest first
   */
  public List<String> closedFiles() {
    return application.documents().closedFiles();
  }

  /**
   * Returns the window's title: the selected document's name with its dirty mark and its path.
   *
   * @return the title, the application's name alone without a document
   */
  public String windowTitle() {
    DocumentController documents = application.documents();
    Document document = documents.activeDocument();
    if (document == null) {
      return UiText.WINDOW_TITLE.text();
    }
    String name =
        document.isDirty()
            ? UiText.TAB_DIRTY.format(documents.activeName())
            : documents.activeName();
    Path path = documents.activePath();
    return path == null
        ? UiText.WINDOW_TITLE_DOCUMENT.format(name)
        : UiText.WINDOW_TITLE_FILE.format(name, path);
  }

  /**
   * Returns the enabled items of a tab's context menu.
   *
   * @param tab the tab's input
   * @return the state
   */
  public TabItems tabItems(TabInput tab) {
    DocumentController documents = application.documents();
    int index = documents.indexOf(tab);
    return new TabItems(
        documents.count() > 1,
        index > 0,
        index >= 0 && index < documents.count() - 1,
        documents.hasFile(index));
  }

  /**
   * Returns the status bar's fields for the selected document. Costs O(column) for the caret's line
   * and O(selections) for the selection count.
   *
   * @return the fields, {@link StatusFields#NONE} without a document
   */
  public StatusFields status() {
    return StatusBarText.read(application.documents(), application.markdown().status());
  }

  private Document document() {
    return application.documents().activeDocument();
  }

  private boolean tabWidthChecked(CommandId command) {
    if (document() == null) {
      return false;
    }
    int width = document().tabWidth();
    return switch (command) {
      case TAB_WIDTH_2 -> width == 2;
      case TAB_WIDTH_4 -> width == 4;
      case TAB_WIDTH_8 -> width == 8;
      default -> width != 2 && width != 4 && width != 8;
    };
  }

  /** Returns the ending every break has, the inserted one without breaks, or null when mixed. */
  private LineEnding uniformEnding() {
    Document document = application.documents().activeDocument();
    if (document == null || document.lineEndings().isMixed()) {
      return null;
    }
    return document.lineEndings().dominant(document.lineEnding());
  }
}
