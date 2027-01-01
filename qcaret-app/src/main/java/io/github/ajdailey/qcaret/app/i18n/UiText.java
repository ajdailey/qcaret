package io.github.ajdailey.qcaret.app.i18n;

import java.util.Locale;
import java.util.ResourceBundle;

/**
 * Every string the UI shows, keyed by constant name in the {@code messages} resource bundle of this
 * package. English is the only bundle shipped. A pattern takes {@link String#format} arguments,
 * formatted in {@link Locale#ROOT}; a label marks its mnemonic with {@code &}.
 */
public enum UiText {
  /** Window title. */
  WINDOW_TITLE,
  /** Window title with a document without a file: the name with its dirty mark. */
  WINDOW_TITLE_DOCUMENT,
  /** Window title with a file: the name with its dirty mark, the path. */
  WINDOW_TITLE_FILE,
  /** A running load: the file's name. */
  LOAD_PROGRESS,
  /** Several running loads: the count. */
  LOAD_PROGRESS_FILES,
  /** A file that does not answer: its name. */
  OPEN_WAITING,
  /** Several files that do not answer: the first one's name and how many more. */
  OPEN_WAITING_MORE,
  /** Esc gave up a file that did not answer: its name. */
  OPEN_WAITING_STOPPED,
  /** Esc gave up several files: the first one's name and how many more. */
  OPEN_WAITING_STOPPED_MORE,
  /** Command label. */
  COMMAND_CLEAR_CLOSED_FILES,
  /** Command label. */
  COMMAND_FORGET_UNREACHABLE,
  /** Title of its question. */
  FORGET_TITLE,
  /** Its question: the paths, each on a line. */
  FORGET_MESSAGE,
  /** The line after the first paths: the count of the others. */
  FORGET_MORE,
  /** The button that removes them. */
  FORGET_BUTTON,
  /** Notice: the name of a file whose saved marks reached no tab. */
  OPEN_MARKS_NOT_ADDED,
  /** File menu cascade of closed files. */
  MENU_RECENTLY_CLOSED,
  /** Command label. */
  COMMAND_RELOAD,
  /** Title of the Reload from Disk prompt. */
  RELOAD_TITLE,
  /** The Reload from Disk prompt on a dirty document: its name. */
  RELOAD_MESSAGE,
  /** Command label. */
  COMMAND_TAB_WIDTH_OTHER,
  /** Title of the tab width prompt. */
  TAB_WIDTH_TITLE,
  /** The tab width prompt: the largest width. */
  TAB_WIDTH_MESSAGE,
  /** Reopen with Encoding entry returning a file to detection. */
  MENU_ENCODING_AUTO,
  /** Preferences field. */
  PREFERENCES_TAB_WIDTH,
  /** Preferences field. */
  PREFERENCES_INSERT_SPACES,
  /** Command label. */
  COMMAND_RIGHT_MARGIN,
  /** Command label. */
  COMMAND_INSERT_DATE_TIME,
  /** Command label. */
  COMMAND_DOCUMENT_STATISTICS,
  /** Command label. */
  COMMAND_DELETE_WORD_BACK,
  /** Command label. */
  COMMAND_DELETE_WORD_FORWARD,
  /** Command label. */
  COMMAND_TITLE_CASE,
  /** Command label. */
  COMMAND_SWAP_CASE,
  /** Cascade label. */
  MENU_FORMAT,
  /** Command label. */
  COMMAND_PRETTY_PRINT_XML,
  /** Command label. */
  COMMAND_MINIFY_XML,
  /** Command label. */
  COMMAND_CHECK_XML,
  /** Command label. */
  COMMAND_PRETTY_PRINT_JSON,
  /** Command label. */
  COMMAND_MINIFY_JSON,
  /** Command label. */
  COMMAND_CHECK_JSON,
  /** Notice: a format run failed; format name, line, column, reason. */
  FORMAT_ERROR,
  /** Notice: Check passed; format name. */
  FORMAT_WELL_FORMED,
  /** Notice: JSON Check passed on text holding comments. */
  FORMAT_WELL_FORMED_COMMENTS,
  /** Notice: XML Check passed on a selection parsed as a fragment. */
  FORMAT_WELL_FORMED_FRAGMENT,
  /** Notice: a format run dropped its result because the document changed. */
  FORMAT_STALE,
  /** Notice: Pretty Print changed nothing and no XML content stays as written. */
  FORMAT_ALREADY_FORMATTED,
  /** Notice: Minify changed nothing and no XML content stays as written. */
  FORMAT_ALREADY_MINIFIED,
  /** Notice: a format run changed nothing; the kept content's subject and line; it holds text. */
  FORMAT_KEPT_TEXT,
  /** Notice: as {@link #FORMAT_KEPT_TEXT}, holding CDATA. */
  FORMAT_KEPT_CDATA,
  /** Notice: as {@link #FORMAT_KEPT_TEXT}, its only text an invisible char; that char. */
  FORMAT_KEPT_CHARACTER,
  /** Notice: as {@link #FORMAT_KEPT_TEXT}, under {@code xml:space="preserve"}. */
  FORMAT_KEPT_PRESERVE,
  /** A kept element in those notices; its name. */
  FORMAT_KEPT_ELEMENT,
  /** A selection's top level in those notices. */
  FORMAT_KEPT_SELECTION,
  /** Preferences field. */
  PREFERENCES_STRICT_JSON,
  /** Command label. */
  COMMAND_COPY_XML_PATH,
  /** Command label. */
  COMMAND_COPY_JSON_PATH,
  /** Notice: Copy XML or JSON Path copied a path; the path. */
  PATH_COPIED,
  /** Notice: Copy XML or JSON Path dropped its result because the document changed. */
  PATH_STALE,
  /** Command label. */
  COMMAND_INSERT_NUMBER_SEQUENCE,
  /** Dialog title. */
  NUMBER_SEQUENCE_TITLE,
  /** Dialog note: the numbers the start and step fields take. */
  NUMBER_SEQUENCE_NOTE,
  /** Dialog field. */
  NUMBER_SEQUENCE_START,
  /** Dialog field. */
  NUMBER_SEQUENCE_STEP,
  /** Dialog field. */
  NUMBER_SEQUENCE_WIDTH,
  /** Dialog field. */
  NUMBER_SEQUENCE_BASE,
  /** Base choice. */
  NUMBER_SEQUENCE_DECIMAL,
  /** Base choice. */
  NUMBER_SEQUENCE_HEX_UPPER,
  /** Base choice. */
  NUMBER_SEQUENCE_HEX_LOWER,
  /** Notice: a number of the sequence lies outside 64 bits. */
  NUMBER_SEQUENCE_OVERFLOW,
  /** Command label. */
  COMMAND_OPEN_PATH_AT_CARET,
  /** Notice: Open Path at Caret found no path. */
  OPEN_PATH_NONE,
  /** Notice: Open Path at Caret found a URL; the URL. */
  OPEN_PATH_URL,
  /** Notice: Open Path at Caret found no file; the path. */
  OPEN_PATH_MISSING,
  /** Command label. */
  COMMAND_FULL_SCREEN,
  /** Command label. */
  COMMAND_TRANSPOSE,
  /** Command label. */
  COMMAND_SELECT_ALL_OCCURRENCES,
  /** Command label. */
  COMMAND_SKIP_OCCURRENCE,
  /** Command label. */
  COMMAND_EXPAND_SELECTION,
  /** Command label. */
  COMMAND_SELECT_LINE,
  /** Command label. */
  COMMAND_UNDO_SELECTION,
  /** Command label. */
  COMMAND_REDO_SELECTION,
  /** Select All Occurrences found too many: the limit. */
  OCCURRENCES_LIMIT,
  /** A selection search's result arrived after an edit. */
  OCCURRENCES_STALE,
  /** Preferences field. */
  PREFERENCES_RIGHT_MARGIN,
  /** Preferences field. */
  PREFERENCES_DATE_FORMAT,
  /** Refusal of a date format: the field's label. */
  PREFERENCES_BAD_DATE_FORMAT,
  /** Title of the date format chooser. */
  DATE_FORMAT_TITLE,
  /** The date format chooser's prompt. */
  DATE_FORMAT_LABEL,
  /** A date format chooser row: the formatted time and the pattern. */
  DATE_FORMAT_ROW,
  /** Button inserting the chosen format. */
  BUTTON_INSERT,
  /** Title of the Document Statistics dialog. */
  STATISTICS_TITLE,
  /** Document Statistics heading: the document's name and the charset name. */
  STATISTICS_HEADING,
  /** Document Statistics column. */
  STATISTICS_DOCUMENT,
  /** Document Statistics column. */
  STATISTICS_SELECTION,
  /** Document Statistics row. */
  STATISTICS_LINES,
  /** Document Statistics row. */
  STATISTICS_WORDS,
  /** Document Statistics row. */
  STATISTICS_CHARS,
  /** Document Statistics row. */
  STATISTICS_NON_SPACE_CHARS,
  /** Document Statistics row. */
  STATISTICS_BYTES,
  /** Document Statistics while counting: the percent read. */
  STATISTICS_COUNTING,
  /** Document Statistics after an edit during the count. */
  STATISTICS_CHANGED,
  /** Document Statistics without a document. */
  STATISTICS_NO_DOCUMENT,
  /** Document Statistics byte count in a charset with no encoder. */
  STATISTICS_BYTES_UNKNOWN,
  /** Tools menu. */
  GROUP_TOOLS,
  /** Tools cascade. */
  MENU_MD5,
  /** Tools cascade. */
  MENU_SHA_1,
  /** Tools cascade. */
  MENU_SHA_256,
  /** Tools cascade. */
  MENU_SHA_512,
  /** Command label, in each algorithm's cascade. */
  COMMAND_CHECKSUM_TEXT,
  /** Command label, in each algorithm's cascade. */
  COMMAND_CHECKSUM_FILES,
  /** Command label, in each algorithm's cascade. */
  COMMAND_CHECKSUM_SELECTION,
  /** Command label. */
  COMMAND_VERIFY_CHECKSUMS,
  /** Tool tip of a disabled algorithm cascade: the algorithm. */
  CHECKSUM_UNAVAILABLE,
  /** Note for MD5 and SHA-1: the algorithm. */
  CHECKSUM_WEAK,
  /** Generate dialog title: the algorithm. */
  CHECKSUM_TEXT_TITLE,
  /** Generate dialog note on what is hashed. */
  CHECKSUM_TEXT_NOTE,
  /** Generate from Files dialog title: the algorithm. */
  CHECKSUM_FILES_TITLE,
  /** Verify Checksums dialog title. */
  CHECKSUM_VERIFY_TITLE,
  /** Running hash: the file name, the percent of all bytes read. */
  CHECKSUM_HASHING,
  /** Generate from Files totals: files hashed, files not read. */
  CHECKSUM_FILES_DONE,
  /** Generate from Files, a file not read: the name, the reason. */
  CHECKSUM_NOT_READ,
  /** Verify Checksums source line: the list's path. */
  CHECKSUM_LIST,
  /** Verify line: the name. */
  CHECKSUM_OK,
  /** Verify line: the name. */
  CHECKSUM_FAILED,
  /** Verify line: the name. */
  CHECKSUM_MISSING,
  /** Verify line: the name, the reason. */
  CHECKSUM_UNREADABLE,
  /** Verify line for a list line whose algorithm is unavailable: the name, the algorithm. */
  CHECKSUM_NO_ALGORITHM,
  /** Verify line for a list line that does not parse: the line number. */
  CHECKSUM_BAD_LINE,
  /** Verify line after the listed bad lines: the count of bad lines not listed. */
  CHECKSUM_MORE_BAD_LINES,
  /** Verify totals: OK, FAILED, MISSING, unreadable, lines not parsed. */
  CHECKSUM_VERIFY_DONE,
  /** Status after Cancel. */
  CHECKSUM_CANCELED,
  /** Status after a run ended on an unexpected exception. */
  CHECKSUM_RUN_FAILED,
  /** Verify Checksums without a saved document. */
  CHECKSUM_NO_LIST,
  /** The chosen list could not be read: the reason. */
  CHECKSUM_LIST_UNREADABLE,
  /** Notice: the algorithm, the charset, the line ending, the digest. */
  CHECKSUM_SELECTION_COPIED,
  /** Notice: the charset. */
  CHECKSUM_SELECTION_UNENCODABLE,
  /** Generate from Selection in a charset with no encoder: the charset name. */
  CHECKSUM_SELECTION_NO_ENCODER,
  /** Notice: the reason. */
  CHECKSUM_SAVE_FAILED,
  /** Notice: Save As into a folder a workspace browser rename holds. */
  CHECKSUM_SAVE_RENAMING,
  /** Button choosing files to hash. */
  BUTTON_CHOOSE_FILES,
  /** Button choosing a list to verify. */
  BUTTON_CHOOSE_LIST,
  /** Button saving to a chosen file. */
  BUTTON_SAVE_AS,
  /** Button counting again. */
  BUTTON_REFRESH,
  /** Command label. */
  COMMAND_WRAP_PARAGRAPH,
  /** Command label. */
  COMMAND_INDENT_GUIDES,
  /** Command label. */
  COMMAND_LINE_CHANGES,
  /** Gutter tooltip of a document too large for modified-line marks: the line and char limits. */
  LINE_CHANGES_OVER_LIMIT,
  /** Title of a document without a file: its number. */
  TAB_UNTITLED,
  /** File menu. */
  GROUP_FILE,
  /** Edit menu. */
  GROUP_EDIT,
  /** View menu. */
  GROUP_VIEW,
  /** Help menu. */
  GROUP_HELP,
  /** Command label. */
  COMMAND_NEW,
  /** Command label. */
  COMMAND_OPEN,
  /** Command label. */
  COMMAND_SAVE,
  /** Command label. */
  COMMAND_SAVE_AS,
  /** Command label. */
  COMMAND_CLOSE,
  /** Command label. */
  COMMAND_QUIT,
  /** Command label. */
  COMMAND_UNDO,
  /** Command label. */
  COMMAND_REDO,
  /** Command label. */
  COMMAND_CUT,
  /** Command label. */
  COMMAND_COPY,
  /** Command label. */
  COMMAND_PASTE,
  /** Command label. */
  COMMAND_SELECT_ALL,
  /** Command label. */
  COMMAND_WORD_WRAP,
  /** View submenu of the light, dark and system themes. */
  MENU_THEME,
  /** Command label. */
  COMMAND_THEME_LIGHT,
  /** Command label. */
  COMMAND_THEME_DARK,
  /** Command label. */
  COMMAND_THEME_SYSTEM,
  /** Command label. */
  COMMAND_ABOUT,
  /** Encoding menu. */
  GROUP_ENCODING,
  /** Window menu. */
  GROUP_WINDOW,
  /** Editor keys, in Keyboard Shortcuts. */
  GROUP_EDITOR,
  /** Command label. */
  COMMAND_CLOSE_ALL,
  /** Command label. */
  COMMAND_ZOOM_IN,
  /** Command label. */
  COMMAND_ZOOM_OUT,
  /** Command label. */
  COMMAND_ZOOM_RESET,
  /** Encoding submenu of the line-ending conversions. */
  MENU_LINE_ENDINGS,
  /** Command label. */
  COMMAND_LINE_ENDING_CRLF,
  /** Command label. */
  COMMAND_LINE_ENDING_LF,
  /** Command label. */
  COMMAND_LINE_ENDING_CR,
  /** Command label. */
  COMMAND_NEXT_TAB,
  /** Command label. */
  COMMAND_PREVIOUS_TAB,
  /** Command label. */
  COMMAND_CLOSE_OTHERS,
  /** Command label. */
  COMMAND_PREFERENCES,
  /** Heading of the conflict list in the shortcut reference. */
  SHORTCUTS_CONFLICTS,
  /** Two commands on one key: the key and their names. */
  SHORTCUTS_CONFLICT_LINE,
  /** Preferences dialog title. */
  PREFERENCES_TITLE,
  /** Preferences group. */
  PREFERENCES_TAB_EDITOR,
  /** Preferences group. */
  PREFERENCES_TAB_FILES,
  /** Preferences group. */
  PREFERENCES_TAB_SEARCH,
  /** Preferences group. */
  PREFERENCES_TAB_APPEARANCE,
  /** Preferences group. */
  PREFERENCES_TAB_SHORTCUTS,
  /** Preferences field. */
  PREFERENCES_COMPLETION_CHARS,
  /** Preferences field. */
  PREFERENCES_AUTO_CLOSE,
  /** Preferences field. */
  PREFERENCES_HIGHLIGHT_CHARS,
  /** Preferences field. */
  PREFERENCES_POLL_SECONDS,
  /** Preferences field. */
  PREFERENCES_AUTO_RELOAD,
  /** Preferences field: seconds between recovery file writes. */
  PREFERENCES_RECOVERY_SECONDS,
  /** Preferences field: days a dead instance's recovery files are kept. */
  PREFERENCES_RECOVERY_DAYS,
  /** Preferences box: quit without asking and restore unsaved buffers. */
  PREFERENCES_SESSION_SNAPSHOT,
  /** Preferences box: a start that owns the session opens its windows. */
  PREFERENCES_SESSION_RESTORE,
  /** Files of the last session that did not open: their names. */
  SESSION_SKIPPED,
  /** The names the skipped-files notice lists and how many more it left out. */
  SESSION_SKIPPED_MORE,
  /** The count of session files not tried, since too many files do not answer. */
  SESSION_NOT_TRIED,
  /** Comments the last save left out and how many a session holds. */
  SESSION_COMMENTS_DROPPED,
  /** Snapshot write failed; the quit asks about each buffer. */
  SESSION_SNAPSHOT_FAILED,
  /** A session save past its limits: the joined counts left out. */
  SESSION_LIMITS,
  /** Windows a session save left out. */
  SESSION_LIMIT_WINDOWS,
  /** Tabs a session save left out. */
  SESSION_LIMIT_TABS,
  /** Retained searches a session save left out. */
  SESSION_LIMIT_SEARCHES,
  /** Expanded folders a session save left out. */
  SESSION_LIMIT_EXPANDED,
  /** Recent Files entries a session save left out. */
  SESSION_LIMIT_RECENT,
  /** Closed files a session save left out. */
  SESSION_LIMIT_CLOSED,
  /** Notice: the last run quit for UI-thread failures and the session's windows were skipped. */
  SESSION_ERROR_EXIT,
  /** Notice: the last run quit for UI-thread failures; this launch restored no session. */
  SESSION_ERROR_EXIT_LOG,
  /** {@link #SESSION_ERROR_EXIT} naming the crash file; file path. */
  SESSION_ERROR_EXIT_FILE,
  /** {@link #SESSION_ERROR_EXIT_LOG} naming the crash file; file path. */
  SESSION_ERROR_EXIT_LOG_FILE,
  /** The copy of the session a start after an internal error skipped; file path. */
  SESSION_KEPT,
  /** The session a start after an internal error skipped could not be copied, so it stays. */
  SESSION_NOT_KEPT,
  /** Message box after a quit for UI-thread failures; error line, crash file path. */
  ERROR_EXIT_BOX,
  /** Message box after a quit for UI-thread failures with no crash file; error line. */
  ERROR_EXIT_BOX_NO_FILE,
  /** Message box when the per-user settings folder is refused at start; the reason. */
  SETTINGS_FOLDER_REFUSED,
  /** Note on a restored search set. */
  SEARCH_RESTORED,
  /** Recovery dialog title. */
  RECOVERY_TITLE,
  /** Recovery dialog message. */
  RECOVERY_MESSAGE,
  /** Recovery dialog column. */
  RECOVERY_COLUMN_FILE,
  /** Recovery dialog column. */
  RECOVERY_COLUMN_TIME,
  /** Recovery dialog column. */
  RECOVERY_COLUMN_STATE,
  /** Recovery dialog button. */
  RECOVERY_RESTORE,
  /** Recovery dialog button. */
  RECOVERY_DISCARD,
  /** Recovery dialog button. */
  RECOVERY_LATER,
  /** Recovery row: an untitled buffer. */
  RECOVERY_NO_FILE,
  /** Recovery row: the original file holds the bytes the buffer started from. */
  RECOVERY_UNCHANGED,
  /** Recovery row: the original file changed since. */
  RECOVERY_CHANGED,
  /** Recovery row: the original file is gone. */
  RECOVERY_MISSING,
  /** Recovery dialog state: the original file exists and cannot be read. */
  RECOVERY_UNREADABLE,
  /** Recovery row: the original's path names a device, another computer or no regular file. */
  RECOVERY_NOT_CHECKED,
  /** Recovery row: the original file's drive does not answer. */
  RECOVERY_UNANSWERED,
  /** Recovery row: the recovery file is damaged. */
  RECOVERY_DAMAGED,
  /** Recovery row: the recovery file cannot be read. */
  RECOVERY_FILE_UNREADABLE,
  /** Notice: one line a line command left unchanged to keep two line breaks apart. */
  LINES_UNCHANGED_ONE,
  /** Notice: lines a line command left unchanged to keep two line breaks apart. */
  LINES_UNCHANGED,
  /** A damaged recovery file was not restored. */
  RECOVERY_DAMAGED_KEPT,
  /** A recovered buffer does not fit the heap budget: the file's name. */
  RECOVERY_TOO_LARGE,
  /** A recovery file could not be read: its name. */
  RECOVERY_READ_FAILED,
  /** A tab of the file has unsaved changes: the file. */
  RECOVERY_TAB_DIRTY,
  /** A recovery file could not be written. */
  RECOVERY_WRITE_FAILED,
  /** Notice: this run writes no recovery files; the reason and the folder. */
  RECOVERY_OFF,
  /** Notice: unsaved text of an earlier run could not be read or moved; the settings folder. */
  RECOVERY_NOT_OFFERED,
  /** Preferences field. */
  PREFERENCES_BACKUP_DAYS,
  /** Preferences field. */
  PREFERENCES_SEARCH_LINE_CHARS,
  /** Preferences field. */
  PREFERENCES_EXCLUDED_DIRECTORIES,
  /** Preferences field. */
  PREFERENCES_THEME,
  /** Theme choice. */
  PREFERENCES_THEME_LIGHT,
  /** Theme choice. */
  PREFERENCES_THEME_DARK,
  /** Theme choice. */
  PREFERENCES_THEME_SYSTEM,
  /** Preferences field. */
  PREFERENCES_EDITOR_COLORS,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_FOLLOW,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_LIGHT,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_DARK,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_SANDSTONE,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_NIGHTWATER,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_GARDEN_LIGHT,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_GARDEN_DARK,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_LEGAL_PAD,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_PAPER,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_MIDNIGHT,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_PHOSPHOR,
  /** Editor colors choice. */
  PREFERENCES_EDITOR_COLORS_GRAPHITE,
  /** Preferences field. */
  PREFERENCES_FONT_SIZE,
  /** Preferences field. */
  PREFERENCES_FONT_FAMILY,
  /** Font family choice: the platform's monospace font. */
  PREFERENCES_FONT_FAMILY_DEFAULT,
  /** Refused field: its label, the smallest and the largest value. */
  PREFERENCES_BAD_NUMBER,
  /** Refused field: its label. */
  PREFERENCES_BAD_DIRECTORIES,
  /** Notice after a failed save. */
  PREFERENCES_NOT_SAVED,
  /** Hint in the key field. */
  PREFERENCES_KEY_CAPTURE,
  /** Add refused: the key and the command holding it. */
  PREFERENCES_KEY_TAKEN,
  /** Add refused: the key. */
  PREFERENCES_KEY_TYPES,
  /** A row with keys set by the user: the command's name. */
  PREFERENCES_KEY_CHANGED,
  /** Add refused: no command selected. */
  PREFERENCES_KEY_NO_COMMAND,
  /** Add refused: the key field is empty. */
  PREFERENCES_KEY_NO_KEY,
  /** Add refused: the key and the selected command, which already has it. */
  PREFERENCES_KEY_ALREADY,
  /** Add refused: the command's name and the most keys a command keeps. */
  PREFERENCES_KEY_FULL,
  /** Title of the prompt before the search histories are cleared. */
  PREFERENCES_CLEAR_HISTORY_TITLE,
  /** Message of the prompt before the search histories are cleared. */
  PREFERENCES_CLEAR_HISTORY_MESSAGE,
  /** Notice when the search histories stay in the settings file. */
  PREFERENCES_HISTORY_NOT_REMOVED,
  /** Clear History in an instance beside the one that owns the session. */
  PREFERENCES_HISTORY_SESSION_OWNED,
  /** Notice, once per run, when a refresh finds the settings file unreadable or malformed. */
  PREFERENCES_FILE_UNREADABLE,
  /** Button. */
  BUTTON_CLEAR_HISTORY,
  /** Button. */
  BUTTON_APPLY,
  /** Button. */
  BUTTON_RESTORE_DEFAULTS,
  /** Button. */
  BUTTON_ADD_KEY,
  /** Button. */
  BUTTON_REMOVE_KEY,
  /** Button. */
  BUTTON_RESET_KEY,
  /** Shortcuts tab button: drops every key override. */
  BUTTON_RESET_ALL_KEYS,
  /** Shortcuts tab button: empties the key field. */
  BUTTON_CLEAR_KEY,
  /** Command label. */
  COMMAND_KEYBOARD_SHORTCUTS,
  /** Command label. */
  COMMAND_COMMAND_LINE_OPTIONS,
  /** Command label. */
  COMMAND_USER_GUIDE,
  /** Command label. */
  COMMAND_USER_GUIDE_IN_BROWSER,
  /** Command label. */
  COMMAND_TIP_OF_THE_DAY,
  /** Tip of the Day dialog title. */
  TIP_TITLE,
  /** Tip of the Day heading above the tip. */
  TIP_HEADING,
  /** Tip of the Day check box: {@code help.tipsOnStartup}. */
  TIP_ON_STARTUP,
  /** Button: shows the next tip. */
  BUTTON_NEXT_TIP,
  /** A tip's key after its menu path: the key text. */
  TIP_KEY,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_QUICK_OPEN,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_GO_TO_SYMBOL,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_QUICK_OPEN_SYMBOL,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_SWITCH_DOCUMENT,
  /** A tip without a key. */
  TIP_TAB_LIST,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_COMMAND_PALETTE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_HYPERSEARCH,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_REPLACE_IN_RESULTS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_ADD_NEXT_OCCURRENCE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_SELECT_ALL_OCCURRENCES,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_ADD_CARET,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_SPLIT_INTO_LINES,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_COLUMN_MODE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_EXPAND_SELECTION,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_UNDO_SELECTION,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_FOLD_ALL,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_TOGGLE_BOOKMARK,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_BOOKMARKS_LIST,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_COMPARE_DOCUMENTS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_COMPARE_WITH_DISK,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_CHECKSUM_FILES,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_VERIFY_CHECKSUMS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_EDITOR_COLORS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_ALWAYS_ON_TOP,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_SAVE_COPY_AS,
  /** A tip without a key. */
  TIP_PER_FILE_SETTINGS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_WORKSPACE_BROWSER,
  /** A tip without a key. */
  TIP_BROWSER_DRAG,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_MOVE_TAB,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_SPLIT,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_GO_BACK,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_REOPEN_CLOSED,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_TOGGLE_LINE_COMMENT,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_COMPLETE_WORD,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_KEYBOARD_SHORTCUTS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_FORMAT_JSON,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_ENCODE_DECODE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_LINE_CLEANUP,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_SORT_NUMERIC,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_NUMBER_SEQUENCE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_OPEN_PATH_AT_CARET,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_COPY_JSON_PATH,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_FULL_SCREEN,
  /** A tip without a key. */
  TIP_RESULTS_COPY,
  /** A tip without a key. */
  TIP_STATUS_MENUS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_MARKDOWN_CYCLE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_MARKDOWN_OUTLINE,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_EXPORT_HTML,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_PRINT_MARKDOWN,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_HEX_VIEW,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_MACROS,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_FOCUS_REGION,
  /** A tip without a key. */
  TIP_KEYBOARD_MENU,
  /** A tip; takes {@link #TIP_KEY} formatted, or empty. */
  TIP_THEME,
  /** A tip without a key. */
  TIP_SESSION_FILES,
  /** A tip without a key. */
  TIP_CONTROL_CHARS,
  /** Command label. */
  COMMAND_SHOW_LOG,
  /** Command label. */
  COMMAND_DEBUG_LOG_FILE,
  /** Command label. */
  COMMAND_OPEN_LOG_FOLDER,
  /** Command label. */
  COMMAND_OPEN_SETTINGS_FOLDER,
  /** Command label. */
  COMMAND_REPORT_ISSUE,
  /** Command label. */
  COMMAND_CHECK_FOR_UPDATES,
  /** Editor key, in Keyboard Shortcuts. */
  COMMAND_NEWLINE,
  /** Editor key, in Keyboard Shortcuts. */
  COMMAND_DELETE_BACK,
  /** Editor key, in Keyboard Shortcuts. */
  COMMAND_DELETE_FORWARD,
  /** Editor key, in Keyboard Shortcuts. */
  COMMAND_CANCEL,
  /** Command label. */
  COMMAND_SAVE_ALL,
  /** Command label. */
  COMMAND_REOPEN_CLOSED,
  /** Command label. */
  COMMAND_DUPLICATE,
  /** Command label. */
  COMMAND_DELETE_LINE,
  /** Command label. */
  COMMAND_MOVE_LINES_UP,
  /** Command label. */
  COMMAND_MOVE_LINES_DOWN,
  /** Command label. */
  COMMAND_JOIN_LINES,
  /** Command label. */
  COMMAND_UPPER_CASE,
  /** Command label. */
  COMMAND_LOWER_CASE,
  /** Command label. */
  COMMAND_INDENT,
  /** Command label. */
  COMMAND_OUTDENT,
  /** Command label. */
  COMMAND_TAB_WIDTH_2,
  /** Command label. */
  COMMAND_TAB_WIDTH_4,
  /** Command label. */
  COMMAND_TAB_WIDTH_8,
  /** Command label. */
  COMMAND_INDENT_WITH_SPACES,
  /** Command label. */
  COMMAND_GO_TO_LINE,
  /** Command label. */
  COMMAND_READ_ONLY,
  /** Command label. */
  COMMAND_ADD_CARET_ABOVE,
  /** Command label. */
  COMMAND_ADD_CARET_BELOW,
  /** Command label. */
  COMMAND_ADD_NEXT_OCCURRENCE,
  /** Command label. */
  COMMAND_SPLIT_INTO_LINES,
  /** Command label. */
  COMMAND_COLUMN_MODE,
  /** Command label. */
  COMMAND_CARET_LEFT,
  /** Command label. */
  COMMAND_CARET_RIGHT,
  /** Command label. */
  COMMAND_CARET_UP,
  /** Command label. */
  COMMAND_CARET_DOWN,
  /** Command label. */
  COMMAND_WORD_LEFT,
  /** Command label. */
  COMMAND_WORD_RIGHT,
  /** Command label. */
  COMMAND_LINE_START,
  /** Command label. */
  COMMAND_LINE_END,
  /** Command label. */
  COMMAND_PAGE_UP,
  /** Command label. */
  COMMAND_PAGE_DOWN,
  /** Command label. */
  COMMAND_DOCUMENT_START,
  /** Command label. */
  COMMAND_DOCUMENT_END,
  /** Command label. */
  COMMAND_SELECT_LEFT,
  /** Command label. */
  COMMAND_SELECT_RIGHT,
  /** Command label. */
  COMMAND_SELECT_UP,
  /** Command label. */
  COMMAND_SELECT_DOWN,
  /** Command label. */
  COMMAND_SELECT_WORD_LEFT,
  /** Command label. */
  COMMAND_SELECT_WORD_RIGHT,
  /** Command label. */
  COMMAND_SELECT_LINE_START,
  /** Command label. */
  COMMAND_SELECT_LINE_END,
  /** Command label. */
  COMMAND_SELECT_PAGE_UP,
  /** Command label. */
  COMMAND_SELECT_PAGE_DOWN,
  /** Command label. */
  COMMAND_SELECT_DOCUMENT_START,
  /** Command label. */
  COMMAND_SELECT_DOCUMENT_END,
  /** Command label. */
  COMMAND_BLOCK_LEFT,
  /** Command label. */
  COMMAND_BLOCK_RIGHT,
  /** Command label. */
  COMMAND_BLOCK_UP,
  /** Command label. */
  COMMAND_BLOCK_DOWN,
  /** Command label. */
  COMMAND_INSERT_TAB,
  /** Selection menu. */
  GROUP_SELECTION,
  /** Edit menu cascade of tab widths. */
  MENU_TAB_WIDTH,
  /** Title of the Go to Line prompt. */
  GO_TO_TITLE,
  /** The Go to Line prompt: the line count. */
  GO_TO_MESSAGE,
  /** Go to Line input that is not a line, or a line and a column: the input. */
  GO_TO_INVALID,
  /** Keyboard Shortcuts filter hint. */
  SHORTCUTS_FILTER,
  /** Keyboard Shortcuts column. */
  SHORTCUTS_GROUP,
  /** Keyboard Shortcuts column. */
  SHORTCUTS_COMMAND,
  /** Keyboard Shortcuts column. */
  SHORTCUTS_KEYS,
  /** Encoding submenu: load the file again with a charset. */
  MENU_REOPEN_ENCODING,
  /** Encoding submenu: the charset the next save writes. */
  MENU_SAVE_ENCODING,
  /** Encoding cascade of every other charset. */
  MENU_ENCODING_OTHER,
  /** Tab title of a read-only document. */
  TAB_READ_ONLY,
  /** Tab title of a binary file's read-only view. */
  TAB_BINARY,
  /** A document's name with unsaved changes, in its tab and the window title. */
  TAB_DIRTY,
  /** Tab menu item. */
  TAB_COPY_PATH,

  /** Window > New Window. */
  COMMAND_NEW_WINDOW,

  /** Window > Move to New Window and the tab menu's item. */
  COMMAND_MOVE_TO_NEW_WINDOW,

  /** Window menu entry of a window with no document. */
  WINDOW_EMPTY,

  /** A tab that cannot move; takes the tab's name. */
  NOTICE_MOVE_BUSY,

  /** A tab whose file the target window holds; takes the tab's name. */
  NOTICE_MOVE_SHOWN,
  /** Tab menu item. */
  TAB_COPY_FILE_NAME,
  /** Save refused for a binary file's view. */
  SAVE_BINARY,
  /** Title of the binary file prompt. */
  BINARY_TITLE,
  /** Binary file prompt. */
  BINARY_HEX_MESSAGE,
  /** Binary file prompt button. */
  BUTTON_OPEN_AS_TEXT,
  /** Binary file prompt and too-large notice button. */
  BUTTON_OPEN_IN_HEX_VIEWER,
  /** View > Hex View. */
  MENU_HEX_VIEW,
  /** Menu item. */
  COMMAND_HEX_CYCLE,
  /** Menu item. */
  COMMAND_HEX_TEXT,
  /** Menu item. */
  COMMAND_HEX_SPLIT,
  /** Menu item. */
  COMMAND_HEX_HEX,
  /** Menu item. */
  COMMAND_OPEN_IN_HEX_VIEWER,
  /** Title of a Hex Viewer window. */
  HEX_VIEWER_TITLE,
  /** Hex view status line. */
  HEX_STATUS,
  /** Hex view status line with a selection. */
  HEX_STATUS_SELECTION,
  /** A hex view offset: hex, then decimal. */
  HEX_OFFSET,
  /** Hex Viewer notice. */
  HEX_CHANGED_ON_DISK,
  /** Hex Viewer notice button. */
  HEX_RELOAD,
  /** Hex pane notice of a document opened read-only because its bytes do not round-trip. */
  HEX_BYTES_DIFFER,
  /** Hex view message. */
  HEX_READ_FAILED,
  /** Hex view message. */
  HEX_COPY_TOO_LARGE,
  /** Hex view message. */
  HEX_FIND_NOT_FOUND,
  /** Hex view message. */
  HEX_FIND_WRAPPED,
  /** Hex view message. */
  HEX_FIND_PROGRESS,
  /** Hex view message. */
  HEX_FIND_FAILED,
  /** Hex find pattern refused. */
  HEX_PATTERN_EMPTY,
  /** Hex find pattern refused. */
  HEX_PATTERN_ODD_DIGITS,
  /** Hex find pattern refused. */
  HEX_PATTERN_NOT_HEX,
  /** Hex find pattern refused. */
  HEX_PATTERN_WILDCARDS_ONLY,
  /** Hex find pattern refused. */
  HEX_PATTERN_TOO_LONG,
  /** Hex find pattern refused. */
  HEX_PATTERN_UNMAPPABLE,
  /** Hex pane refusal for a charset without an encoder. */
  HEX_NO_ENCODER,
  /** Title of the Go to Offset prompt. */
  HEX_GO_TO_OFFSET_TITLE,
  /** Go to Offset prompt. */
  HEX_GO_TO_OFFSET_LABEL,
  /** Preferences label. */
  PREFERENCES_HEX_BYTES_PER_ROW,
  /** Hex view header over the offset column. */
  HEX_HEADER_OFFSET,
  /** Hex view menu item. */
  HEX_MENU_COPY_HEX,
  /** Hex view menu item. */
  HEX_MENU_COPY_TEXT,
  /** Hex view menu item. */
  HEX_MENU_COPY_OFFSET,
  /** Hex view menu item. */
  HEX_MENU_GO_TO_OFFSET,
  /** Hex view menu item. */
  HEX_MENU_FIND,
  /** Hex find bar box: the pattern is hex pairs. */
  HEX_FIND_AS_HEX,
  /** Accessible name of a hex view's rows. */
  ACCESSIBLE_HEX_VIEW,
  /** Workspace browser menu item. */
  WORKSPACE_OPEN_HEX,
  /** Title of the key binding list. */
  SHORTCUTS_TITLE,
  /** Title of the command-line usage. */
  COMMAND_LINE_TITLE,
  /** Title of the log window. */
  SHOW_LOG_TITLE,
  /** Log window text when nothing was logged. */
  SHOW_LOG_EMPTY,
  /** Notice after Debug Log File opens the file. */
  NOTICE_LOG_FILE_ON,
  /** Notice after Debug Log File closes the file. */
  NOTICE_LOG_FILE_OFF,
  /** Notice when the debug log file does not open. */
  NOTICE_LOG_FILE_FAILED,
  /** Notice when a folder cannot be created. */
  NOTICE_FOLDER_FAILED,
  /** Notice when no application opened a file, folder or page. */
  NOTICE_LAUNCH_FAILED,
  /** Notice after Report an Issue. */
  NOTICE_ISSUE_DETAILS,
  /** User guide tab title. */
  GUIDE_TITLE,
  /** Notice when the user guide cannot be read for its tab. */
  NOTICE_GUIDE_READ_FAILED,
  /** Notice when the user guide cannot be written for the system browser. */
  NOTICE_GUIDE_FAILED,
  /** Notice naming the user guide when no application opened it. */
  NOTICE_GUIDE_AT,
  /** Status bar: line and column. */
  STATUS_POSITION,
  /** Status bar: selected chars. */
  STATUS_SELECTION,
  /** Status bar: selected chars and carets. */
  STATUS_SELECTION_CARETS,
  /** Status bar: a charset written with a byte order mark. */
  STATUS_BOM,
  /** Status bar line endings. */
  STATUS_CRLF,
  /** Status bar line endings. */
  STATUS_LF,
  /** Status bar line endings. */
  STATUS_CR,
  /** Status bar line endings: more than one kind. */
  STATUS_MIXED,
  /** Status bar language without a syntax. */
  STATUS_PLAIN_TEXT,
  /** Status bar marker of a read-only document. */
  STATUS_READ_ONLY,
  /** Status bar marker of a binary file's view. */
  STATUS_BINARY,
  /** Status bar link to Show Log after a warning. */
  STATUS_WARNINGS,
  /** Tooltip of the warnings link. */
  STATUS_WARNINGS_TIP,
  /** About heading: the version. */
  ABOUT_NAME,
  /** About tagline. */
  ABOUT_TAGLINE,
  /** About copyright. */
  ABOUT_COPYRIGHT,
  /** About license line. */
  ABOUT_LICENSE,
  /** Button. */
  BUTTON_LICENSES,
  /** Button. */
  BUTTON_COPY_DETAILS,
  /** Button. */
  BUTTON_OK,
  /** Button. */
  BUTTON_COPY,
  /** Button. */
  BUTTON_CLOSE,
  /** Details line: the version. */
  DETAILS_VERSION,
  /** Details line: Java version and vendor. */
  DETAILS_JAVA,
  /** Details line: OS. */
  DETAILS_OS,
  /** Details line: toolkit. */
  DETAILS_TOOLKIT,
  /** Details line: settings directory and mode. */
  DETAILS_SETTINGS,
  /** Settings mode. */
  SETTINGS_EXPLICIT,
  /** Settings mode. */
  SETTINGS_PORTABLE,
  /** Settings mode. */
  SETTINGS_PER_USER,
  /** Licenses heading: the file name. */
  LICENSES_HEADING,
  /** Licenses: a notice file missing from the build. */
  LICENSES_MISSING,
  /** Licenses window title. */
  LICENSES_TITLE,
  /** Licenses read error: the reason. */
  LICENSES_READ_FAILED,
  /** Title of open notices. */
  OPEN_TITLE,
  /** Open failure: the file name and the reason. */
  OPEN_FAILED,
  /** Open failure reason: access denied. */
  OPEN_REASON_DENIED,
  /** Open failure reason: the file is missing. */
  OPEN_REASON_MISSING,
  /** Path refusal reason: the path names a Windows device. */
  OPEN_REASON_DEVICE,
  /** Path refusal reason: the path is empty. */
  OPEN_REASON_EMPTY,
  /** Path refusal reason: the path contains a NUL character. */
  OPEN_REASON_NUL,
  /** Path refusal reason: the file system does not accept the path. */
  OPEN_REASON_INVALID,
  /** A search folder whose text is rejected: the folder and the reason. */
  SEARCH_DIRECTORY_REFUSED,
  /** A Workspace Browser path whose text is rejected: the path and the reason. */
  BROWSE_REFUSED,
  /** Reason of an open ended by an internal failure, such as running out of memory. */
  OPEN_STOPPED,
  /** Reason of an open not tried, since too many files do not answer. */
  OPEN_TOO_MANY_SILENT,
  /** The file is the running instance's lock. */
  INSTANCE_LOCK_REFUSED,
  /** The file is a recovery directory's lock, held by this process. */
  RECOVERY_LOCK_REFUSED,
  /** The file is the session file's lock, held by this process. */
  SESSION_LOCK_REFUSED,
  /** Opened read-only: the file name and the charset. */
  OPEN_READ_ONLY,
  /**
   * Open refused by the heap budget: the file name, its MiB, the MiB needed, the MiB available, the
   * maximum heap in MiB and a suggested {@code -Xmx} in GiB.
   */
  OPEN_TOO_LARGE,
  /** Open refused since the file is over 2 GiB, whatever the heap: the file name and its MiB. */
  OPEN_OVER_LIMIT,
  /** Title of save notices. */
  SAVE_TITLE,
  /** Save refused while one runs: the document name. */
  SAVE_RUNNING,
  /** Save failure: the document name and the reason. */
  SAVE_FAILED,
  /** Title of the unsaved-changes prompt. */
  UNSAVED_TITLE,
  /** The unsaved-changes prompt: the document name. */
  UNSAVED_MESSAGE,
  /** Button. */
  BUTTON_SAVE,
  /** Button. */
  BUTTON_DONT_SAVE,
  /** Button. */
  BUTTON_CANCEL,
  /** Search menu. */
  GROUP_SEARCH,
  /** View submenu of the split commands. */
  MENU_SPLIT,
  /** Command label. */
  COMMAND_SPLIT_HORIZONTAL,
  /** Command label. */
  COMMAND_SPLIT_VERTICAL,
  /** Command label. */
  COMMAND_UNSPLIT,
  /** Command label. */
  COMMAND_FOCUS_OTHER_VIEW,
  /** Command label. */
  COMMAND_FIND,
  /** Command label. */
  COMMAND_FIND_NEXT,
  /** Command label. */
  COMMAND_FIND_PREVIOUS,
  /** Command label. */
  COMMAND_REPLACE,
  /** Find bar label of the search field. */
  FIND_LABEL,
  /** Find bar label of the replacement field. */
  FIND_REPLACE_LABEL,
  /** Accessible name of a search field's history arrow. */
  FIND_HISTORY,
  /** Find bar check box. */
  FIND_MATCH_CASE,
  /** Find bar check box. */
  FIND_WHOLE_WORD,
  /** Find bar check box. */
  FIND_REGEX,
  /** Button. */
  BUTTON_PREVIOUS,
  /** Button. */
  BUTTON_NEXT,
  /** Button. */
  BUTTON_REPLACE,
  /** Button. */
  BUTTON_REPLACE_ALL,
  /** Find bar notice while a search runs. */
  FIND_SEARCHING,
  /** Find bar notice. */
  FIND_NOT_FOUND,
  /** Find bar notice: a forward search continued from the top. */
  FIND_WRAPPED_TOP,
  /** Find bar notice: a backward search continued from the bottom. */
  FIND_WRAPPED_BOTTOM,
  /** Find bar notice: the regex error and its column. */
  FIND_BAD_PATTERN,
  /** Find bar notice: the replacement error. */
  FIND_BAD_REPLACEMENT,
  /** Find bar notice: the regex overflowed the stack. */
  FIND_TOO_COMPLEX,
  /** Find bar notice: the number of matches Replace All replaced. */
  FIND_REPLACED,
  /** Find bar notice: Replace All dropped its result because the document changed. */
  FIND_REPLACE_ALL_STALE,
  FIND_REPLACE_STALE,
  /** Find bar notice: the search stopped on an unchecked failure. */
  FIND_FAILED,
  /** Command label. */
  COMMAND_TOGGLE_LINE_COMMENT,
  /** Command label. */
  COMMAND_TOGGLE_BLOCK_COMMENT,
  /** Command label. */
  COMMAND_RELOAD_GRAMMARS,
  /** View menu cascade of the languages. */
  MENU_SYNTAX,
  /** Status bar language field's tip. */
  STATUS_LANGUAGE_TIP,
  /** Notice: grammar files skipped, the first with its reason. */
  NOTICE_GRAMMARS_SKIPPED,
  /** Syntax submenu of the programming languages A to M. */
  MENU_SYNTAX_PROGRAMMING_A_M,
  /** Syntax submenu of the programming languages N to Z. */
  MENU_SYNTAX_PROGRAMMING_N_Z,
  /** Syntax submenu of the markup and data formats. */
  MENU_SYNTAX_MARKUP,
  /** Syntax submenu of the build, configuration and log formats. */
  MENU_SYNTAX_BUILD,
  /** Syntax submenu of the user grammars without a known category. */
  MENU_SYNTAX_USER,
  /** View > Syntax entry of the Plain Text grammar. */
  MENU_SYNTAX_PLAIN,
  /** View submenu of the fold commands. */
  MENU_FOLDING,
  /** Command label. */
  COMMAND_FOLD,
  /** Command label. */
  COMMAND_UNFOLD,
  /** Command label. */
  COMMAND_TOGGLE_FOLD,
  /** Command label. */
  COMMAND_FOLD_ALL,
  /** Command label. */
  COMMAND_UNFOLD_ALL,
  /** Edit submenu of the sort commands. */
  MENU_SORT_LINES,
  /** Command label. */
  COMMAND_SORT_LINES_ASCENDING,
  /** Command label. */
  COMMAND_SORT_LINES_DESCENDING,
  /** Command label. */
  COMMAND_SORT_LINES_IGNORE_CASE,
  /** Command label. */
  COMMAND_REMOVE_DUPLICATE_LINES,
  /** Command label. */
  COMMAND_TRIM_TRAILING_WHITESPACE,
  /** Command label. */
  COMMAND_COMPLETE_WORD,
  /** Command label. */
  COMMAND_SELECT_TO_MATCHING_BRACKET,
  /** Command label. */
  COMMAND_GO_TO_MATCHING_BRACKET,
  /** Search submenu of the bookmark commands. */
  MENU_BOOKMARKS,
  /** Command label. */
  COMMAND_TOGGLE_BOOKMARK,
  /** Command label. */
  COMMAND_NEXT_BOOKMARK,
  /** Command label. */
  COMMAND_PREVIOUS_BOOKMARK,
  /** Command label. */
  COMMAND_CLEAR_BOOKMARKS,
  /** Command label. */
  COMMAND_BOOKMARKS_LIST,
  /** Command label. */
  COMMAND_EDIT_BOOKMARK_COMMENT,
  /** Bookmark comment prompt title. */
  BOOKMARK_COMMENT_TITLE,
  /** Bookmark comment prompt: the line, from 1. */
  BOOKMARK_COMMENT_MESSAGE,
  /** Notice: a comment longer than the limit. */
  BOOKMARK_COMMENT_TOO_LONG,
  /** Notice: a document at its comment limit. */
  BOOKMARK_COMMENT_TOO_MANY,
  /** Bookmarks list button. */
  BOOKMARKS_GO_TO,
  /** Bookmarks list button. */
  BOOKMARKS_EDIT,
  /** Bookmarks list button. */
  BOOKMARKS_REMOVE,
  /** Bookmarks list button. */
  BOOKMARKS_HIDE,
  /** Bookmarks list column. */
  BOOKMARKS_LINE,
  /** Bookmarks list column. */
  BOOKMARKS_COMMENT,
  /** Bookmarks list column. */
  BOOKMARKS_TEXT,
  /** Bookmarks list summary: the document's name and its bookmark count. */
  BOOKMARKS_SUMMARY,
  /** Bookmarks list summary when rows were left out: name, rows, bookmarks. */
  BOOKMARKS_SUMMARY_CUT,
  /** Bookmarks list summary without a document. */
  BOOKMARKS_NO_DOCUMENT,
  /** Bookmarks list context menu item. */
  BOOKMARKS_MENU_GO_TO,
  /** Bookmarks list context menu item. */
  BOOKMARKS_MENU_EDIT,
  /** Bookmarks list context menu item. */
  BOOKMARKS_MENU_COPY_LINE,
  /** Bookmarks list context menu item. */
  BOOKMARKS_MENU_REMOVE,
  /** Bookmarks list context menu item. */
  BOOKMARKS_MENU_CLEAR_ALL,
  /** Results dock context menu item. */
  RESULTS_MENU_OPEN,
  /** Results dock context menu item. */
  RESULTS_MENU_COPY,
  /** Results dock context menu item. */
  RESULTS_MENU_COPY_ALL,
  /** Results dock context menu item. */
  RESULTS_MENU_RERUN,
  /** Results dock context menu item. */
  RESULTS_MENU_PIN,
  /** Results dock context menu item. */
  RESULTS_MENU_REMOVE_SET,
  /** Results dock context menu item. */
  RESULTS_MENU_EXPAND_ALL,
  /** Results dock context menu item. */
  RESULTS_MENU_COLLAPSE_ALL,
  /** Notice when the memory budget refuses a results copy; {@code %,d} is the match count. */
  RESULTS_COPY_NO_MEMORY,
  /** Tool tip of the status bar's encoding field. */
  STATUS_ENCODING_TIP,
  /** Tool tip of the status bar's line-ending field. */
  STATUS_LINE_ENDING_TIP,
  /** Command label. */
  COMMAND_SHOW_WHITESPACE,
  /** Command label. */
  COMMAND_SHOW_LINE_ENDINGS,
  /** Command label. */
  COMMAND_COMMAND_PALETTE,
  /** Command palette title. */
  PALETTE_TITLE,
  /** Command palette filter field hint. */
  PALETTE_FILTER,
  /** Command label. */
  COMMAND_QUICK_OPEN,
  /** Command label. */
  COMMAND_SWITCH_DOCUMENT,
  /** File cascade of the recent files. */
  MENU_RECENT_FILES,
  /** Command label. */
  COMMAND_CLEAR_RECENT_FILES,
  /** Command label. */
  COMMAND_CLEAN_UP_RECENT,
  /** Notice: Clean Up removed files; takes the count with its noun. */
  RECENT_CLEANED,
  /** Notice: Clean Up found every file. */
  RECENT_CLEAN_NONE,
  /** Recent Files entry: its number and path. */
  RECENT_FILE,
  /** Command label. */
  COMMAND_SAVE_COPY_AS,
  /** Notice: a copy was written; takes the document's name and the copy's path. */
  SAVE_COPY_DONE,
  /** Title of the prompt when a quit's wait for Save a Copy As writes runs out. */
  SAVE_COPY_UNFINISHED_TITLE,
  /** That prompt's message; the files follow it. */
  SAVE_COPY_UNFINISHED,
  /** Button label: quit without waiting for the copies. */
  BUTTON_QUIT,
  /** Button label: keep waiting for the copies. */
  BUTTON_WAIT,
  /** Command label. */
  COMMAND_OPEN_ALL_RECENT,
  /** Command label. */
  COMMAND_OPEN_ALL_CLOSED,
  /** Notice: Open All skipped files; takes their names. */
  OPEN_ALL_SKIPPED,
  /** Command label. */
  COMMAND_WORKSPACE_BROWSER,
  /** Command label. */
  COMMAND_GO_BACK,
  /** Command label. */
  COMMAND_GO_FORWARD,
  /** Notice: a history position's file is gone. */
  HISTORY_MISSING,
  /** Quick Open title. */
  QUICK_OPEN_TITLE,
  /** Switch Document title. */
  SWITCH_DOCUMENT_TITLE,
  /** Quick Open filter hint. */
  QUICK_OPEN_FILTER,
  /** Quick Open column. */
  QUICK_OPEN_NAME,
  /** Quick Open column. */
  QUICK_OPEN_PATH,
  /** Quick Open summary: matched and indexed files. */
  QUICK_OPEN_FILES,
  /** Quick Open summary for an empty query: indexed files. */
  QUICK_OPEN_INDEXED,
  /** Quick Open summary after the index stopped at its file limit. */
  QUICK_OPEN_CUT_LIMIT,
  /** Quick Open summary after the index stopped for memory. */
  QUICK_OPEN_CUT_MEMORY,
  /** Quick Open summary while the index builds. */
  QUICK_OPEN_INDEXING,
  /** Quick Open summary while a worker matches. */
  QUICK_OPEN_MATCHING,
  /** Quick Open summary without a workspace folder. */
  QUICK_OPEN_NO_WORKSPACE,
  /** Switch Document summary. */
  QUICK_OPEN_DOCUMENTS,
  /** Workspace browser title without a folder. */
  WORKSPACE_NONE,
  /** Workspace browser row while a directory is listed. */
  WORKSPACE_LOADING,
  /** Workspace browser row of an empty directory. */
  WORKSPACE_EMPTY,
  /** Workspace browser row of an unreadable directory. */
  WORKSPACE_UNREADABLE,
  /** Workspace browser row after the entry limit. */
  WORKSPACE_TRUNCATED,
  /** Workspace browser row: entries the next activation adds and entries not shown. */
  WORKSPACE_MORE,
  /** Workspace browser button. */
  WORKSPACE_REFRESH,
  /** Workspace browser button. */
  WORKSPACE_REVEAL,
  /** Workspace browser button. */
  WORKSPACE_HIDE,
  /** Workspace browser menu item. */
  WORKSPACE_OPEN,
  /** Workspace browser menu item. */
  WORKSPACE_OPEN_DEFAULT,
  /** Workspace browser menu item. */
  WORKSPACE_SET_FOLDER,
  /** Workspace browser menu item. */
  WORKSPACE_COPY_PATH,
  /** Notice: the selected document is not below the workspace folder. */
  WORKSPACE_OUTSIDE,
  /** Notice: the selected document is hidden or in an excluded directory. */
  WORKSPACE_NOT_LISTED,
  /** Notice: Open in Default Application refused a file the system would run. */
  WORKSPACE_RUNS,
  /** Notice: no application opened the file. */
  WORKSPACE_LAUNCH_FAILED,
  /** Workspace browser menu item. */
  WORKSPACE_SEARCH_FOLDER,
  /** Workspace browser menu item. */
  WORKSPACE_NEW_FILE,
  /** Workspace browser menu item. */
  WORKSPACE_NEW_FOLDER,
  /** Workspace browser menu item. */
  WORKSPACE_RENAME,
  /** Workspace browser menu item. */
  WORKSPACE_DELETE,
  /** Workspace browser row tool tip line; the file's size. */
  WORKSPACE_TIP_SIZE,
  /** Workspace browser row tool tip line; the modified date and time. */
  WORKSPACE_TIP_MODIFIED,
  /** New File window title. */
  NEW_FILE_TITLE,
  /** New Folder window title. */
  NEW_FOLDER_TITLE,
  /** New File and New Folder field label; the directory. */
  NEW_ENTRY_MESSAGE,
  /** Rename window title. */
  RENAME_TITLE,
  /** Rename field label; the old name. */
  RENAME_MESSAGE,
  /** Refusal: not a single file name; the name. */
  FILE_NAME_INVALID,
  /** Refusal: the name is taken; the name. */
  FILE_EXISTS,
  /** Refusal: work is in flight on an open document under the entry, or a write targets it. */
  FILE_BUSY,
  /** Create failed; the name, then the reason. */
  CREATE_FAILED,
  /** Rename failed; the name, then the reason. */
  RENAME_FAILED,
  /** Delete window title. */
  DELETE_TITLE,
  /** Delete prompt for a file; the name. */
  DELETE_FILE_MESSAGE,
  /** Delete prompt for a link; the name. */
  DELETE_LINK_MESSAGE,
  /** Delete prompt for a folder; the name, its files, its folders. */
  DELETE_FOLDER_MESSAGE,
  /** Delete prompt line: open documents with unsaved changes; their names. */
  DELETE_UNSAVED,
  /** Delete stopped; the name, the entry that failed, the reason, files and folders left. */
  DELETE_FAILED,
  /** Delete refused: the entry cannot be read; the name, then the reason. */
  DELETE_UNREADABLE,
  /** Delete prompt for several entries; the count. */
  DELETE_MANY_MESSAGE,
  /** Delete prompt line for several entries: the folder count, then their contents. */
  DELETE_MANY_FOLDERS,
  /** Delete prompt line for several entries with one folder: its name, then its contents. */
  DELETE_MANY_ONE_FOLDER,
  /** Delete prompt line for several entries: links go as links. */
  DELETE_MANY_LINKS,
  /** Two counts joined, such as {@code 3 files and 1 folder}. */
  COUNT_AND,
  /** A count of one folder, for {@link #count}. */
  COUNT_FOLDER,
  /** A count of folders other than one, for {@link #count}. */
  COUNT_FOLDERS,
  /** Open in Default Application prompt title. */
  OPEN_MANY_TITLE,
  /** Open in Default Application prompt for many files; the count. */
  OPEN_MANY_MESSAGE,
  /** Button label. */
  BUTTON_OPEN,
  /** Save or reload refused while a browser rename of the file or a folder above it runs. */
  RENAME_RUNNING,
  /** Button label. */
  BUTTON_DELETE,
  /** Notice: a line command dropped its result because the document changed. */
  LINES_STALE,
  /** Command label. */
  COMMAND_SORT_LINES_NUMERIC,
  /** Command label. */
  COMMAND_REVERSE_LINES,
  /** Command label. */
  COMMAND_REMOVE_BLANK_LINES,
  /** Command label. */
  COMMAND_TRIM_LEADING_WHITESPACE,
  /** Command label. */
  COMMAND_INDENT_TO_SPACES,
  /** Command label. */
  COMMAND_INDENT_TO_TABS,
  /** Edit menu cascade of the encode and decode commands. */
  MENU_ENCODE_DECODE,
  /** Command label. */
  COMMAND_BASE64_ENCODE,
  /** Command label. */
  COMMAND_BASE64_DECODE,
  /** Command label. */
  COMMAND_URL_ENCODE,
  /** Command label. */
  COMMAND_URL_DECODE,
  /** Command label. */
  COMMAND_XML_ESCAPE,
  /** Command label. */
  COMMAND_XML_UNESCAPE,
  /** Command label. */
  COMMAND_JSON_ESCAPE,
  /** Command label. */
  COMMAND_JSON_UNESCAPE,
  /** Notice: an Encode/Decode command found no selected text. */
  CODEC_NO_SELECTION,
  /** Notice: an Encode/Decode command dropped its result because the document changed. */
  CODEC_STALE,
  /** Notice: a selection is not Base64: its number. */
  CODEC_NOT_BASE64,
  /** Notice: a selection's decoded bytes are not UTF-8: its number. */
  CODEC_NOT_UTF8,
  /** Notice: a selection to encode holds an unpaired surrogate: its number. */
  CODEC_UNPAIRED_SURROGATE,
  /** Notice: a selection holds a malformed escape: its number. */
  CODEC_MALFORMED_ESCAPE,
  /** Notice: a selection holds a JSON escape of an unpaired surrogate: its number. */
  CODEC_LONE_SURROGATE_ESCAPE,
  /** Command label. */
  COMMAND_SET_WORKSPACE,
  /** Command label. */
  COMMAND_HYPERSEARCH,
  /** Command label. */
  COMMAND_NEXT_RESULT,
  /** Command label. */
  COMMAND_PREVIOUS_RESULT,
  /** Command label. */
  COMMAND_SEARCH_RESULTS,
  /** Command label. */
  COMMAND_OVERVIEW_STRIP,
  /** Command label. */
  COMMAND_LINE_NUMBERS,
  /** Command label. */
  COMMAND_TOOLBAR,
  /** Command label. */
  COMMAND_ALWAYS_ON_TOP,
  /** Tool tip of a disabled Always on Top item on GTK 3. */
  ALWAYS_ON_TOP_UNSUPPORTED,
  /** Tab menu item and command label. */
  TAB_CLOSE_LEFT,
  /** Tab menu item and command label. */
  TAB_CLOSE_RIGHT,
  /** Tab menu item. */
  TAB_OPEN_FOLDER,
  /** Notice when a tab's folder does not exist; takes the folder. */
  NOTICE_FOLDER_MISSING,
  /** Notice when a dialog's start folder does not answer; takes the folder. */
  NOTICE_FOLDER_SILENT,
  /** Notice: a dialog to open files did not open, as the user went on meanwhile. */
  NOTICE_OPEN_DROPPED,
  /** As above for a save dialog. */
  NOTICE_SAVE_DROPPED,
  /** As above for a folder dialog. */
  NOTICE_FOLDER_DROPPED,
  /** HyperSearch scope. */
  SCOPE_CURRENT_DOCUMENT,
  /** HyperSearch scope. */
  SCOPE_SELECTION,
  /** HyperSearch scope. */
  SCOPE_OPEN_DOCUMENTS,
  /** HyperSearch scope. */
  SCOPE_WORKSPACE,
  /** HyperSearch scope. */
  SCOPE_DIRECTORY,
  /** HyperSearch scope. */
  SCOPE_TREE,
  /** HyperSearch dialog and message title. */
  SEARCH_TITLE,
  /** HyperSearch dialog field label. */
  SEARCH_SCOPE_LABEL,
  /** HyperSearch dialog field label. */
  SEARCH_DIRECTORY_LABEL,
  /** HyperSearch dialog button. */
  SEARCH_BROWSE,
  /** HyperSearch dialog field label. */
  SEARCH_INCLUDE_LABEL,
  /** HyperSearch dialog field label. */
  SEARCH_EXCLUDE_LABEL,
  /** HyperSearch dialog check box. */
  SEARCH_HIDDEN,
  /** HyperSearch dialog: the workspace folder. */
  SEARCH_WORKSPACE,
  /** HyperSearch dialog: no workspace folder. */
  SEARCH_WORKSPACE_NONE,
  /** HyperSearch dialog button. */
  SEARCH_RUN,
  /** Message: no search text. */
  SEARCH_EMPTY,
  /** Message: the scope needs a document. */
  SEARCH_NO_DOCUMENT,
  /** Message: the selection scope without a selection. */
  SEARCH_NO_SELECTION,
  /** Message: the workspace scope without a folder. */
  SEARCH_NO_WORKSPACE,
  /** Message: a directory scope without a valid directory. */
  SEARCH_NO_DIRECTORY,
  /** Message: a file mask does not parse. */
  SEARCH_BAD_MASK,
  /** Results row of a set: text, scope, matches, files. */
  SEARCH_SET,
  /** Set row suffix while running: files done, files to search. */
  SEARCH_RUNNING,
  /** Set row suffix. */
  SEARCH_CANCELED,
  /** Set row suffix: the match limit. */
  SEARCH_TRUNCATED,
  /** Set row suffix. */
  SEARCH_NO_MEMORY,
  /** Set row suffix. */
  SEARCH_RERUNNING,
  /** Set row suffix. */
  SEARCH_PINNED,
  /** Set row suffix: what was skipped. */
  SEARCH_SKIPPED,
  /** Skipped count. */
  SEARCH_SKIPPED_BINARY,
  /** Skipped count. */
  SEARCH_SKIPPED_LARGE,
  /** Skipped count. */
  SEARCH_SKIPPED_UNREADABLE,
  /** Skipped count. */
  SEARCH_SKIPPED_LINES,
  /** Skipped count. */
  SEARCH_SKIPPED_COMPLEX,
  /** Results row of a file: name, folder, matches. */
  SEARCH_FILE,
  /** File row suffix. */
  SEARCH_FILE_COMPLEX,
  /** File row suffix. */
  SEARCH_FILE_LINES,
  /** Row suffix of a changed source. */
  SEARCH_CHANGED,
  /** Notice: navigation found other text at a result. */
  SEARCH_STALE,
  /** Notice: a rerun stopped. */
  SEARCH_RERUN_KEPT,
  /** Notice: a result's untitled document is closed. */
  SEARCH_CLOSED,
  /** Notice: next result without results. */
  SEARCH_NO_RESULTS,
  /** Notice: Next Result passed the last result. */
  SEARCH_WRAPPED_FIRST,
  /** Notice: Previous Result passed the first result. */
  SEARCH_WRAPPED_LAST,
  /** Results dock button. */
  RESULTS_STOP,
  /** Results dock button. */
  RESULTS_RERUN,
  /** Results dock button. */
  RESULTS_PIN,
  /** Results dock button. */
  RESULTS_CLEAR,
  /** Results dock button. */
  RESULTS_CLEAR_ALL,
  /** Results dock button. */
  RESULTS_HIDE,
  /** Command label. */
  COMMAND_REPLACE_IN_RESULTS,
  /** Command label. */
  COMMAND_RESTORE_REPLACE_RUN,
  /** Results dock button. */
  RESULTS_RERUN_FILE,
  /** Results dock button. */
  RESULTS_REPLACE,
  /** Notice: a file rerun could not read the file: its name and why. */
  SEARCH_RERUN_FILE_SKIPPED,
  /** Notice: a file rerun found no match: its name. */
  SEARCH_RERUN_FILE_EMPTY,
  /** Notice: replace or file rerun on a running set. */
  SEARCH_NOT_FINISHED,
  /** Replace preview title. */
  REPLACE_TITLE,
  /** Replace preview header: text, scope, matches, files. */
  REPLACE_HEADER,
  /** Replace preview label. */
  REPLACE_WITH_LABEL,
  /** Replace preview label. */
  REPLACE_FILES_LABEL,
  /** Replace preview label. */
  REPLACE_MATCHES_LABEL,
  /** Replace preview label. */
  REPLACE_PREVIEW_LABEL,
  /** Replace preview file row: name, folder, checked matches, matches. */
  REPLACE_FILE,
  /** Replace preview summary: matches and files checked. */
  REPLACE_SUMMARY,
  /** Replace preview summary. */
  REPLACE_NOTHING_CHECKED,
  /** Replace preview summary: the parse error. */
  REPLACE_BAD_TEMPLATE,
  /** Replace preview pane while computing. */
  REPLACE_COMPUTING,
  /** Replace preview note: changes not shown. */
  REPLACE_MORE,
  /** Replace preview note: why a file will be skipped. */
  REPLACE_PREVIEW_SKIPPED,
  /** Replace preview button. */
  REPLACE_APPLY,
  /** Notice: a replace already runs. */
  REPLACE_RUNNING,
  /** Reason of a file not replaced or restored: a save of it still runs. */
  REPLACE_FILE_BUSY,
  /** Replace report title: text and replacement. */
  REPLACE_REPORT_TITLE,
  /** Report summary while running: files done, files. */
  REPLACE_REPORT_PROGRESS,
  /** Report summary: changed, skipped, failed, not attempted. */
  REPLACE_REPORT_DONE,
  /** Report summary suffix: the backup folder. */
  REPLACE_REPORT_BACKUPS,
  /** Report row: matches replaced. */
  REPLACE_ROW_CHANGED,
  /** Report row. */
  REPLACE_ROW_RESTORED,
  /** Report row: the reason. */
  REPLACE_ROW_SKIPPED,
  /** Report row: the error. */
  REPLACE_ROW_FAILED,
  /** Report row. */
  REPLACE_ROW_NOT_ATTEMPTED,
  /** Report button. */
  REPLACE_STOP,
  /** Report button. */
  REPLACE_RESTORE,
  /** Report column. */
  REPLACE_FILE_COLUMN,
  /** Report column. */
  REPLACE_FOLDER_COLUMN,
  /** Report column. */
  REPLACE_RESULT_COLUMN,
  /** Restore report title: the run. */
  RESTORE_TITLE,
  /** Restore chooser title. */
  RESTORE_CHOOSE_TITLE,
  /** Restore chooser label. */
  RESTORE_CHOOSE_LABEL,
  /** Restore chooser row: start time, files. */
  RESTORE_RUN_ROW,
  /** Message: no run is kept. */
  RESTORE_NO_RUNS,
  /** Message: the runs cannot be listed. */
  RESTORE_LIST_FAILED,
  /** Save As over an open file: title. */
  SAVE_AS_OPEN_TITLE,
  /** Save As over an open file with unsaved changes: its name. */
  SAVE_AS_OPEN_MESSAGE,
  /** Save As over an open file: confirm. */
  BUTTON_REPLACE_FILE,
  /** Replace skip reason. */
  REASON_MISSING,
  /** Replace skip reason. */
  REASON_CHANGED,
  /** Replace skip reason. */
  REASON_READ_ONLY,
  /** Replace skip reason. */
  REASON_UNREADABLE,
  /** Replace skip reason. */
  REASON_TOO_LARGE,
  /** Replace skip reason. */
  REASON_BINARY,
  /** Replace skip reason. */
  REASON_MALFORMED,
  /** Replace skip reason. */
  REASON_NO_ROUND_TRIP,
  /** Replace skip reason. */
  REASON_NO_MATCHES,
  /** Replace skip reason. */
  REASON_UNMAPPABLE,
  /** Replace skip reason. */
  REASON_NO_MEMORY,
  /** Replace skip reason. */
  REASON_CLOSED,
  /** Replace skip reason. */
  REASON_TOO_COMPLEX,
  /** Replace skip reason. */
  REASON_UNCHANGED,
  /** Replace skip reason. */
  REASON_CHANGED_SINCE,
  /** Notice: the workspace folder. */
  WORKSPACE_SET,
  /** Tab title of a document whose file was deleted. */
  TAB_MISSING,
  /** Save notice: a reload runs. */
  SAVE_RELOADING,
  /** Save notice: a reload replaced the text while the save dialog was open; the file name. */
  SAVE_RELOADED,
  /** Save notice: bytes that do not encode back; the file name, then the encoding. */
  SAVE_NO_ROUND_TRIP,
  /** Notice: a file was deleted. */
  CHANGE_MISSING,
  /** External change prompt title. */
  CHANGE_TITLE,
  /** External change prompt for a document with unsaved changes. */
  CHANGE_MESSAGE,
  /** External change prompt for a document without unsaved changes. */
  CHANGE_CLEAN_MESSAGE,
  /** Save conflict prompt. */
  CHANGE_SAVE_MESSAGE,
  /** Button label. */
  BUTTON_KEEP_MINE,
  /** Button label. */
  BUTTON_RELOAD,
  /** Button label. */
  BUTTON_COMPARE,
  /** Button label. */
  BUTTON_OVERWRITE,
  /** Notice: a reload failed. */
  RELOAD_FAILED,
  /** Notice: no memory to reload. */
  RELOAD_TOO_LARGE,
  /** Notice: edits kept a reload from finishing. */
  RELOAD_EDITED,
  /** Compare cascade in the View menu. */
  MENU_COMPARE,
  /** Command label. */
  COMMAND_COMPARE_DOCUMENTS,
  /** Command label. */
  COMMAND_COMPARE_WITH_DISK,
  /** Compare chooser title. */
  COMPARE_CHOOSE_TITLE,
  /** Compare chooser label. */
  COMPARE_CHOOSE_LABEL,
  /** Notice: one document only. */
  COMPARE_NO_OTHER,
  /** Notice: a side exceeds the bounds. */
  COMPARE_TOO_LARGE,
  /** Comparison side: the file on disk. */
  COMPARE_DISK,
  /** Notice: no file to compare. */
  COMPARE_NO_FILE,
  /** Notice: the file cannot be read. */
  COMPARE_FAILED,
  /** Comparison notice: no differences. */
  COMPARE_IDENTICAL,
  /** Comparison notice: long lines cut. */
  COMPARE_LINES_CUT,
  /** Comparison window title. */
  COMPARE_WINDOW_TITLE,
  /** Comparison button. */
  COMPARE_NEXT,
  /** Comparison button. */
  COMPARE_PREVIOUS,
  /** Comparison position. */
  COMPARE_POSITION,
  /** Comparison position without differences. */
  COMPARE_NONE,
  /** File > Print. */
  COMMAND_PRINT,
  /** Print row while the pages are counted; takes the document name. */
  PRINT_PREPARING,
  /** Print row; takes the document name, the page and the page count. */
  PRINT_PROGRESS,
  /** Page header; takes the page and the page count. */
  PRINT_PAGE,
  /** Notice after a job; takes the document name and the pages sent. */
  PRINT_SENT,
  /**
   * Notice: a rendered document was printed without images whose drive did not answer: the
   * document, the page count.
   */
  PRINT_SENT_WITHOUT,
  /**
   * Notice: a rendered document was printed without images past the limit in all: the document, the
   * page count.
   */
  PRINT_SENT_OVER,
  /** Notice for a second job while one runs. */
  PRINT_RUNNING,
  /** Notice when the system has no printer. */
  PRINT_NO_PRINTER,
  /** Notice when the dialog's Selection choice meets no selection. */
  PRINT_NO_SELECTION,
  /** Notice for a page range past the end; takes the page count. */
  PRINT_NO_PAGES,
  /** Notice after a failed job; takes the document name. */
  PRINT_FAILED,
  /** Save dialog title where File > Print writes a PDF file. */
  PRINT_TO_PDF,
  /** File > Print Selection. */
  COMMAND_PRINT_SELECTION,
  /** File > Print Rendered Markdown. */
  COMMAND_PRINT_MARKDOWN,
  /** Tab tool tip line naming where the settings came from; takes the sources. */
  SETTINGS_FROM,
  /** A modeline as a settings source; takes its kind. */
  SETTINGS_MODELINE,
  /** Preferences box for reading .editorconfig files. */
  PREFERENCES_EDITOR_CONFIG,
  /** Preferences box for reading modelines. */
  PREFERENCES_MODELINES,
  /** Command label. */
  COMMAND_GO_TO_SYMBOL,
  /** Quick Open detail column heading over symbol rows. */
  SYMBOL_HEADING,
  /** Symbol row detail; takes the kind and the line. */
  SYMBOL_DETAIL,
  /** Symbol summary without a document. */
  SYMBOL_NO_DOCUMENT,
  /** Symbol summary while the scan runs; takes the document name. */
  SYMBOL_SCANNING,
  /** Symbol summary after the document changed during every scan; takes its name. */
  SYMBOL_CHANGING,
  /** Symbol summary for plain text; takes the document name. */
  SYMBOL_PLAIN,
  /** Symbol summary for a grammar without symbol rules; takes the document and grammar names. */
  SYMBOL_NO_RULES,
  /** Symbol summary; takes the matched and found counts and the document name. */
  SYMBOL_COUNT,
  /** Symbol summary after the scan stopped at its count; takes the summary and the count. */
  SYMBOL_CUT,
  /** Symbol summary with long lines skipped; takes the summary and the line count. */
  SYMBOL_SKIPPED,
  /** Notice when no symbol matches a file@symbol query; takes the query and the document name. */
  SYMBOL_NOT_FOUND,
  /** Workspace browser button: the shown folder's parent. */
  BROWSE_PARENT,
  /** Workspace browser button: the home folder. */
  BROWSE_HOME,
  /** Workspace browser button: the favorites menu. */
  BROWSE_FAVORITES,
  /** Workspace browser button: the workspace folder again. */
  BROWSE_WORKSPACE,
  /** Favorites menu item. */
  BROWSE_ADD_FAVORITE,
  /** Favorites menu item. */
  BROWSE_REMOVE_FAVORITE,
  /** Favorites menu row without favorites. */
  BROWSE_NO_FAVORITES,
  /** Path field hint. */
  BROWSE_PATH_HINT,
  /** Path field tool tip while it shows the workspace folder. */
  BROWSE_PATH_WORKSPACE,
  /** Path field tool tip while it shows another folder; takes the workspace folder. */
  BROWSE_PATH_OTHER,
  /** Filter field hint. */
  BROWSE_FILTER_HINT,
  /** Check box: list hidden entries. */
  BROWSE_HIDDEN,
  /** Browser column. */
  BROWSE_COLUMN_NAME,
  /** Browser column. */
  BROWSE_COLUMN_SIZE,
  /** Browser column. */
  BROWSE_COLUMN_MODIFIED,
  /** Notice: Reveal Active File outside the shown folder; takes the file name. */
  BROWSE_OUTSIDE,
  /** Notice: a typed folder does not exist; takes the path. */
  BROWSE_MISSING,
  /** Notice: a typed path is a file; takes the path. */
  BROWSE_NOT_FOLDER,
  /** Notice: a typed path does not parse; takes the text. */
  BROWSE_INVALID,
  /** Notice: a filter does not parse; takes the text. */
  BROWSE_BAD_FILTER,
  /** Notice: a rename moved the workspace folder; takes the new path. */
  WORKSPACE_MOVED,
  /** A count of one match, for {@link #count}. */
  COUNT_MATCH,
  /** A count of matches other than one, for {@link #count}. */
  COUNT_MATCHES,
  /** A count of one file, for {@link #count}. */
  COUNT_FILE,
  /** A count of files other than one, for {@link #count}. */
  COUNT_FILES,
  /** A count of one page, for {@link #count}. */
  COUNT_PAGE,
  /** A count of pages other than one, for {@link #count}. */
  COUNT_PAGES,
  /** A count of one bookmark, for {@link #count}. */
  COUNT_BOOKMARK,
  /** A count of bookmarks other than one, for {@link #count}. */
  COUNT_BOOKMARKS,
  /** A count of one symbol, for {@link #count}. */
  COUNT_SYMBOL,
  /** A count of symbols other than one, for {@link #count}. */
  COUNT_SYMBOLS,
  /** Notice: a delete took the workspace folder; takes its path. */
  WORKSPACE_DELETED,
  /** Tool tip and accessible name of the tab strip's list button. */
  TAB_LIST,
  /** {@link #TAB_LIST} while tabs are hidden; takes the hidden count. */
  TAB_LIST_HIDDEN,
  /** Preferences box making a window close with its last tab. */
  PREFERENCES_CLOSE_WINDOW_WITH_LAST_TAB,
  /** Edit menu cascade of the line commands. */
  MENU_LINE,
  /** Edit menu cascade of the case conversions. */
  MENU_CONVERT_CASE,
  /** File menu cascade of Close Others, Close to the Left and Close to the Right. */
  MENU_CLOSE_MULTIPLE,
  /** Tab menu item closing every tab; File > Close All has its own mnemonic. */
  TAB_CLOSE_ALL,
  /** Browser row for a folder whose listing is denied; the folder's name. */
  WORKSPACE_ACCESS_DENIED,
  /** Preferences box making a close of the shown tab show the most recently used tab. */
  PREFERENCES_CLOSE_SHOWS_LAST_USED,
  /** Preferences tab of the window display defaults. */
  PREFERENCES_TAB_VIEW,
  /** View tab heading over the defaults a new window starts from. */
  PREFERENCES_VIEW_NEW_WINDOWS,
  /** View tab heading over the choices every window follows. */
  PREFERENCES_VIEW_ALL_WINDOWS,
  /** View tab box: new windows wrap words. */
  PREFERENCES_VIEW_WORD_WRAP,
  /** View tab box: new windows mark whitespace. */
  PREFERENCES_VIEW_WHITESPACE,
  /** View tab box: new windows mark line endings. */
  PREFERENCES_VIEW_LINE_ENDINGS,
  /** View tab box: new windows show the overview strip. */
  PREFERENCES_VIEW_OVERVIEW,
  /** View tab box: new windows show line numbers. */
  PREFERENCES_VIEW_LINE_NUMBERS,
  /** View tab box: new windows show the workspace browser. */
  PREFERENCES_VIEW_WORKSPACE_BROWSER,
  /** View tab box: every window shows the main toolbar. */
  PREFERENCES_VIEW_TOOLBAR,
  /** View tab box: every editor shows the right margin line. */
  PREFERENCES_VIEW_RIGHT_MARGIN,
  /** View tab box: every editor shows indent guides. */
  PREFERENCES_VIEW_INDENT_GUIDES,
  /** View tab box: every editor marks modified lines. */
  PREFERENCES_VIEW_LINE_CHANGES,
  /** View tab box: every window shows the memory indicator. */
  PREFERENCES_VIEW_MEMORY_INDICATOR,
  /** Preferences list of the line ending of new documents. */
  PREFERENCES_NEW_LINE_ENDING,
  /** Preferences list of the encoding of new documents. */
  PREFERENCES_NEW_ENCODING,
  /** {@link #PREFERENCES_NEW_LINE_ENDING} entry for {@code lf}. */
  PREFERENCES_LINE_ENDING_LF,
  /** {@link #PREFERENCES_NEW_LINE_ENDING} entry for {@code crlf}. */
  PREFERENCES_LINE_ENDING_CRLF,
  /** {@link #PREFERENCES_NEW_LINE_ENDING} entry for {@code platform}. */
  PREFERENCES_LINE_ENDING_PLATFORM,
  /** Preferences refusal of a list value; takes the field's label. */
  PREFERENCES_BAD_CHOICE,
  /** View menu toggle of the status bar's memory indicator. */
  COMMAND_MEMORY_INDICATOR,
  /** Memory indicator text: the heap kept after collection and the maximum heap, in MB. */
  MEMORY_TEXT,
  /** Memory indicator tip line: the heap in use now, in MB. */
  MEMORY_TIP_USED,
  /** Memory indicator tip line: the maximum heap, in MB. */
  MEMORY_TIP_MAX,
  /** Memory indicator tip line: the open documents' reservation and budget, in MB. */
  MEMORY_TIP_DOCUMENTS,
  /** Memory indicator tip line: how to raise the maximum heap. */
  MEMORY_TIP_RAISE,
  /** Memory indicator tip line: what a click does. */
  MEMORY_TIP_CLICK,
  /** Notice after a click's garbage collection: the heap it freed, in MB. */
  MEMORY_FREED,
  /** Preferences field: {@code workspace.default}. */
  PREFERENCES_WORKSPACE_DEFAULT,
  /** Preferences: shown in the default workspace field while none is set. */
  PREFERENCES_WORKSPACE_DEFAULT_NONE,
  /** Preferences: chooses the default workspace folder. */
  BUTTON_CHOOSE_FOLDER,
  /** Preferences: clears the default workspace folder. */
  BUTTON_CLEAR_FOLDER,
  /** Status bar notice while a large document's editor is built: the file's name, its lines. */
  LOAD_PREPARING,
  /** Command label: the Window menu on macOS. */
  COMMAND_MINIMIZE,
  /** Command label: the Window menu on macOS. */
  COMMAND_ZOOM_WINDOW,
  /** Accessible name of an editor's overview strip. */
  ACCESSIBLE_OVERVIEW,
  /** Accessible name of the memory indicator: its text, empty before the first reading. */
  ACCESSIBLE_MEMORY,
  /** Accessible name of the tab strip's button group. */
  ACCESSIBLE_TAB_BUTTONS,
  /** View > Markdown View cascade: the modes, then the renderers. */
  MENU_MARKDOWN_VIEW,
  /** Markdown View > Source. */
  COMMAND_MARKDOWN_SOURCE,
  /** Markdown View > Split. */
  COMMAND_MARKDOWN_SPLIT,
  /** Markdown View > Preview. */
  COMMAND_MARKDOWN_PREVIEW,
  /** Markdown View > Basic. */
  COMMAND_PREVIEW_BASIC,
  /** Markdown View > Browser. */
  COMMAND_PREVIEW_BROWSER,
  /** The key that switches a Markdown tab to its next mode, in Keyboard Shortcuts. */
  COMMAND_MARKDOWN_CYCLE,
  /** Status bar field naming the preview renderer: the renderer's name. */
  STATUS_PREVIEW,
  /** The Basic renderer's name. */
  PREVIEW_RENDERER_BASIC,
  /** The Browser renderer's name. */
  PREVIEW_RENDERER_BROWSER,
  /** Notice when a saved Browser choice cannot start. */
  MARKDOWN_BROWSER_FALLBACK,
  /** Why the Browser renderer is disabled under GTK 4. */
  MARKDOWN_BROWSER_GTK4,
  /** Notice when the heap budget refuses a requested render. */
  MARKDOWN_NO_MEMORY,
  /** The preview's size notice: the document's chars and the live limit. */
  MARKDOWN_SIZE_NOTICE,
  /** The size notice's render action. */
  MARKDOWN_RENDER,
  /** Preferences: the preview renderer chooser. */
  PREFERENCES_PREVIEW_RENDERER,
  /** Markdown View > Sync Scrolling. */
  COMMAND_MARKDOWN_SYNC_SCROLL,
  /** Preferences: the Markdown scroll sync box. */
  PREFERENCES_MARKDOWN_SYNC_SCROLL,
  /** Preferences: the label of the Markdown open mode list. */
  PREFERENCES_MARKDOWN_OPEN_MODE,
  /** That list's Source choice. */
  MARKDOWN_OPEN_SOURCE,
  /** That list's Split choice. */
  MARKDOWN_OPEN_SPLIT,
  /** That list's Preview choice. */
  MARKDOWN_OPEN_PREVIEW,
  /** Accessible name of a Markdown preview pane. */
  ACCESSIBLE_MARKDOWN_PREVIEW,
  /** Why the Browser renderer is disabled after the browser control failed: the error. */
  MARKDOWN_BROWSER_FAILED,
  /** Why the Browser renderer is disabled when the browser's data folder could not be prepared. */
  MARKDOWN_BROWSER_DATA,
  /** A disabled menu item's label with its reason, where menus show no tool tip. */
  MENU_ITEM_REASON,
  /** File > Export as HTML. */
  COMMAND_EXPORT_HTML,
  /** Title of Export as HTML's messages. */
  EXPORT_HTML_TITLE,
  /** Notice after an export: the document's name and the file. */
  EXPORT_HTML_DONE,
  /**
   * Notice: a page was exported without images whose drive did not answer: the document, the file.
   */
  EXPORT_HTML_DONE_WITHOUT,
  /** A failed export: the file's name and the reason. */
  EXPORT_HTML_FAILED,
  /** A target that is the document's own file: the document's name. */
  EXPORT_HTML_SOURCE,
  /** View > Markdown View > Outline. */
  COMMAND_MARKDOWN_OUTLINE,
  /** Outline dock: the Hide button. */
  OUTLINE_HIDE,
  /** Outline dock summary: the document's name and the heading count. */
  OUTLINE_SUMMARY,
  /** Outline dock summary when headings were left out: name, listed, total. */
  OUTLINE_SUMMARY_CUT,
  /** Outline dock summary for a tab that is not Markdown, or no tab. */
  OUTLINE_NOT_MARKDOWN,
  /** Outline dock summary for a document over the size limit: name, limit. */
  OUTLINE_TOO_LARGE,
  /** Outline dock: a heading without text. */
  OUTLINE_EMPTY_HEADING,
  /** One heading. */
  COUNT_HEADING,
  /** Several headings. */
  COUNT_HEADINGS,
  /** Accessible name of the Outline dock's tree. */
  ACCESSIBLE_OUTLINE,
  /** Why a Browser preview failed when its page did not load in time: the seconds. */
  MARKDOWN_BROWSER_TIMEOUT,
  /** Startup message: file arguments holding {@code ?} or {@code *}, not opened. */
  LAUNCH_NAMES_UNPASSED,
  /** Startup message: the Java launcher expanded these patterns; no command-line file opened. */
  LAUNCH_NAMES_EXPANDED,
  /** Tool tip of the status bar's preview field. */
  STATUS_PREVIEW_TIP,
  /** Title of the dialog asking before a preview link opens a web address. */
  OPEN_LINK_TITLE,
  /** That dialog's question. */
  OPEN_LINK_MESSAGE,
  /** Title of the dialog that asks before a preview link opens a file on another computer. */
  OPEN_NETWORK_FILE_TITLE,
  /** That dialog's question. */
  OPEN_NETWORK_FILE_MESSAGE,
  /** Tool tip and name of a Markdown tab's toolbar drop-down. */
  MARKDOWN_ACTIONS,
  /** Tool tip and name of the button listing the toolbar buttons a narrow window hides. */
  TOOLBAR_MORE,
  /** A command's tool tip with its keys: the title, the keys. */
  TOOL_TIP_KEYS,
  /** A command outside its menu: the cascade's title, the command's title. */
  COMMAND_IN_CASCADE,
  /** Notice: a {@code file.md#id} target names no heading of the file; the id, the file's name. */
  MARKDOWN_NO_HEADING,
  /** Notice: a {@code file.md#id} target in a file too large to look in; name, limit, id. */
  MARKDOWN_HEADING_TOO_LARGE,
  /** Basic preview: the line shown in place of a table too wide for the pane. */
  MARKDOWN_TABLE_TOO_WIDE,
  /** Macros menu. */
  GROUP_MACROS,
  /** Command label. */
  COMMAND_RECORD_MACRO,
  /** Command label. */
  COMMAND_PLAY_RECORDED_MACRO,
  /** Notice: a recording started. */
  MACRO_RECORDING,
  /** Notice: a recording stopped; its step count. */
  MACRO_RECORDED,
  /** A count of one macro step. */
  COUNT_STEP,
  /** A count of macro steps. */
  COUNT_STEPS,
  /** Notice: a command a recording leaves out; its title. */
  MACRO_NOT_RECORDED,
  /** Notice: a mouse action a recording leaves out. */
  MACRO_NOT_RECORDED_MOUSE,
  /** Notice: Play Recorded Macro without one. */
  MACRO_NONE,
  /** Notice: a macro without steps. */
  MACRO_EMPTY,
  /** Notice: a macro refused on a read-only document. */
  MACRO_READ_ONLY,
  /** Notice: a macro refused while another records or runs. */
  MACRO_BUSY,
  /** Notice: a finished run; its iteration count. */
  MACRO_RAN,
  /** A count of one macro iteration. */
  COUNT_TIME,
  /** A count of macro iterations. */
  COUNT_TIMES,
  /** Notice: a counted run stopped; iteration, count, step, reason. */
  MACRO_STOPPED,
  /** Notice: a run to the end stopped; iteration, step, reason. */
  MACRO_STOPPED_TO_END,
  /** Stop reason: the step's command is disabled; its title. */
  MACRO_DISABLED,
  /** Stop reason: a find step found no match. */
  MACRO_NO_MATCH,
  /** Stop reason: a replace step found no next match. */
  MACRO_NO_NEXT_MATCH,
  /** Stop reason: Esc. */
  MACRO_CANCELED,
  /** Stop reason: the run's tab closed or another tab was selected. */
  MACRO_TAB_CHANGED,
  /** Command label. */
  COMMAND_RUN_MACRO_MULTIPLE,
  /** Command label. */
  COMMAND_SAVE_RECORDED_MACRO,
  /** Command label. */
  COMMAND_MANAGE_MACROS,
  /** Command label. */
  COMMAND_FOCUS_NEXT_REGION,
  /** Command label. */
  COMMAND_FOCUS_PREVIOUS_REGION,
  /** A saved macro's row in the palette, Keyboard Shortcuts and Preferences; its name. */
  MACRO_ROW,
  /** Refused macro key: Ctrl+Alt, which Windows sends for AltGr; the key. */
  MACRO_KEY_ALTGR,
  /** Status bar macro field while recording. */
  MACRO_STATUS_RECORDING,
  /** Status bar macro field during a counted run; the running iteration, count. */
  MACRO_STATUS_COUNT,
  /** Status bar macro field during a run to the end; the running iteration, percent. */
  MACRO_STATUS_TO_END,
  /** Run Multiple Times: the recorded macro's entry in the macro list. */
  MACRO_RECORDED_CHOICE,
  /** Run Multiple Times dialog title. */
  RUN_MACRO_TITLE,
  /** Run Multiple Times: macro field label. */
  RUN_MACRO_MACRO,
  /** Run Multiple Times: count choice. */
  RUN_MACRO_TIMES,
  /** Run Multiple Times: run to the end choice. */
  RUN_MACRO_TO_END,
  /** Run Multiple Times: the count is out of range; the largest count. */
  RUN_MACRO_COUNT_RANGE,
  /** Save Recorded Macro dialog title. */
  SAVE_MACRO_TITLE,
  /** Save Recorded Macro: name field label. */
  SAVE_MACRO_NAME,
  /** Save Recorded Macro and Manage Macros: key field label. */
  SAVE_MACRO_KEY,
  /** Refused macro name: its length; the longest name. */
  MACRO_NAME_LENGTH,
  /** Refused macro name: a char other than a letter, digit, space, - or _, or an outer space. */
  MACRO_NAME_CHARS,
  /** Refused macro name: a Windows device name; the name. */
  MACRO_NAME_DEVICE,
  /** Refused macro name: another macro has it, ignoring case; the other name. */
  MACRO_NAME_TAKEN,
  /** Notice: a macro saved; its name. */
  MACRO_SAVED,
  /** Notice and Manage Macros message: a macros folder write failed; the reason. */
  MACRO_FILE_FAILED,
  /** Manage Macros: a key set on an unreadable file. */
  MACRO_UNREADABLE_KEY,
  /** Manage Macros dialog title. */
  MANAGE_MACROS_TITLE,
  /** Manage Macros: name column. */
  MANAGE_MACROS_NAME,
  /** Manage Macros: key column. */
  MANAGE_MACROS_KEY,
  /** Manage Macros: column with why a file is unreadable. */
  MANAGE_MACROS_PROBLEM,
  /** Manage Macros: asked before a delete; the name. */
  MACRO_DELETE_ASK,
  /** Button. */
  BUTTON_RUN,
  /** Button. */
  BUTTON_RENAME,
  /** Button. */
  BUTTON_SET_KEY,
  /** Preferences Shortcuts page: a saved macro's row is selected. */
  PREFERENCES_MACRO_KEY,
  /** Accessible description of a context menu's show-menu action, as VoiceOver reads it. */
  ACCESSIBLE_SHOW_MENU,
  /** Accessible name of the Workspace Browser dock's tree. */
  ACCESSIBLE_WORKSPACE_BROWSER,
  /** Accessible name of the Search Results dock's table. */
  ACCESSIBLE_SEARCH_RESULTS,
  /** Accessible name of the Bookmarks dock's table. */
  ACCESSIBLE_BOOKMARKS,
  /** Accessible name of the top view of a tab split one above the other: the tab title. */
  ACCESSIBLE_VIEW_TOP,
  /** Accessible name of the bottom view of a tab split one above the other: the tab title. */
  ACCESSIBLE_VIEW_BOTTOM,
  /** Accessible name of the left view of a tab split side by side: the tab title. */
  ACCESSIBLE_VIEW_LEFT,
  /** Accessible name of the right view of a tab split side by side: the tab title. */
  ACCESSIBLE_VIEW_RIGHT;

  private static final String BUNDLE = "io.github.ajdailey.qcaret.app.i18n.messages";

  /** Loads the bundle on first use, after every constant exists. */
  private static final class Holder {
    static final ResourceBundle MESSAGES =
        ResourceBundle.getBundle(BUNDLE, Locale.getDefault(), UiText.class.getClassLoader());
  }

  /**
   * Returns the text.
   *
   * @return the bundle value
   */
  public String text() {
    return Holder.MESSAGES.getString(name());
  }

  /**
   * Formats the text as a pattern.
   *
   * @param args the pattern arguments
   * @return the formatted text
   */
  public String format(Object... args) {
    return String.format(Locale.ROOT, text(), args);
  }

  /**
   * Formats a count with its noun: {@code one} when the count is 1, else {@code many}.
   *
   * @param count the count
   * @param one the pattern for a count of one, such as {@link #COUNT_FILE}
   * @param many the pattern for any other count, such as {@link #COUNT_FILES}
   * @return the formatted count, such as {@code 1 file} or {@code 2 files}
   */
  public static String count(long count, UiText one, UiText many) {
    return (count == 1 ? one : many).format(count);
  }

  /**
   * Returns the bundle the constants read, for tests.
   *
   * @return the bundle
   */
  static ResourceBundle bundle() {
    return Holder.MESSAGES;
  }
}
