package io.github.ajdailey.qcaret.app.command;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The layout of every menu: the commands of each menu-bar menu in order with their separators, the
 * editor's and the tab's context menus, the status bar's encoding and line-ending menus, and which
 * check commands show as radio items. Consecutive commands with the same {@link
 * CommandId#submenu()} form one cascade. A separator before a cascade's first command sits in the
 * parent menu; one before a later command sits in the cascade. Where the system supplies an
 * application menu (macOS), About, Exit and Preferences sit there and are left out of Help, File
 * and Tools. Outside macOS the title bar supplies Minimize and Zoom, which are left out of Window.
 */
public final class MenuTable {
  /** Commands the macOS application menu runs instead of the menu bar. */
  public static final Set<CommandId> APP_MENU_COMMANDS =
      EnumSet.of(CommandId.ABOUT, CommandId.QUIT, CommandId.PREFERENCES);

  /** Commands the title bar runs instead of the menu bar outside macOS; unmodifiable. */
  public static final Set<CommandId> TITLE_BAR_COMMANDS =
      Collections.unmodifiableSet(EnumSet.of(CommandId.MINIMIZE, CommandId.ZOOM_WINDOW));

  /** Check commands shown as radio items: one choice of several. */
  public static final Set<CommandId> RADIO =
      EnumSet.of(
          CommandId.THEME_LIGHT,
          CommandId.THEME_DARK,
          CommandId.THEME_SYSTEM,
          CommandId.TAB_WIDTH_2,
          CommandId.TAB_WIDTH_4,
          CommandId.TAB_WIDTH_8,
          CommandId.TAB_WIDTH_OTHER,
          CommandId.LINE_ENDING_CRLF,
          CommandId.LINE_ENDING_LF,
          CommandId.LINE_ENDING_CR,
          CommandId.MARKDOWN_SOURCE,
          CommandId.MARKDOWN_SPLIT,
          CommandId.MARKDOWN_PREVIEW,
          CommandId.PREVIEW_BASIC,
          CommandId.PREVIEW_BROWSER,
          CommandId.HEX_TEXT,
          CommandId.HEX_SPLIT,
          CommandId.HEX_HEX);

  /** Edit > Convert Case, also in the editor menu. */
  private static final List<CommandId> CONVERT_CASE =
      Arrays.asList(
          CommandId.UPPER_CASE, CommandId.LOWER_CASE, CommandId.TITLE_CASE, CommandId.SWAP_CASE);

  /** Edit > Encode/Decode Text, also in the editor menu; null is a separator. */
  private static final List<CommandId> ENCODE_DECODE =
      Arrays.asList(
          CommandId.BASE64_ENCODE,
          CommandId.BASE64_DECODE,
          null,
          CommandId.URL_ENCODE,
          CommandId.URL_DECODE,
          null,
          CommandId.XML_ESCAPE,
          CommandId.XML_UNESCAPE,
          null,
          CommandId.JSON_ESCAPE,
          CommandId.JSON_UNESCAPE);

  /** Edit > Format XML and JSON, also in the editor menu; null is a separator. */
  private static final List<CommandId> FORMAT =
      Arrays.asList(
          CommandId.PRETTY_PRINT_XML,
          CommandId.MINIFY_XML,
          CommandId.CHECK_XML,
          null,
          CommandId.PRETTY_PRINT_JSON,
          CommandId.MINIFY_JSON,
          CommandId.CHECK_JSON,
          null,
          CommandId.COPY_XML_PATH,
          CommandId.COPY_JSON_PATH);

  /**
   * The editor's context menu in order; null is a separator. The Edit menu's cascades in it form
   * cascades as in the menu bar ({@link #editorSubmenu}); every other command is a top item.
   */
  public static final List<CommandId> EDITOR_MENU =
      Collections.unmodifiableList(
          concat(
              CommandId.UNDO,
              CommandId.REDO,
              null,
              CommandId.CUT,
              CommandId.COPY,
              CommandId.PASTE,
              null,
              CommandId.SELECT_ALL,
              null,
              CommandId.TOGGLE_BOOKMARK,
              CommandId.EDIT_BOOKMARK_COMMENT,
              null,
              CommandId.TOGGLE_FOLD,
              null,
              CommandId.OPEN_PATH_AT_CARET,
              null,
              FORMAT,
              ENCODE_DECODE,
              CommandId.TOGGLE_LINE_COMMENT,
              CONVERT_CASE));

  /** The status bar's line-ending menu, as radio items. */
  public static final List<CommandId> LINE_ENDING_MENU =
      List.of(CommandId.LINE_ENDING_LF, CommandId.LINE_ENDING_CRLF, CommandId.LINE_ENDING_CR);

  /** The status bar's encoding menu: the cascades the Encoding menu starts with. */
  public static final List<UiText> ENCODING_MENU =
      List.of(UiText.MENU_REOPEN_ENCODING, UiText.MENU_SAVE_ENCODING);

  /** The tab's context menu labels in order; null is a separator. */
  public static final List<UiText> TAB_MENU =
      Collections.unmodifiableList(
          Arrays.asList(
              UiText.COMMAND_CLOSE,
              UiText.COMMAND_CLOSE_OTHERS,
              UiText.TAB_CLOSE_LEFT,
              UiText.TAB_CLOSE_RIGHT,
              UiText.TAB_CLOSE_ALL,
              null,
              UiText.TAB_COPY_PATH,
              UiText.TAB_COPY_FILE_NAME,
              UiText.TAB_OPEN_FOLDER,
              null,
              UiText.COMMAND_MOVE_TO_NEW_WINDOW));

  private static final Map<CommandGroup, List<CommandId>> LAYOUT = layout();

  /**
   * A menu-bar entry.
   *
   * @param command the command
   * @param separatorBefore true when a separator precedes it
   */
  public record Entry(CommandId command, boolean separatorBefore) {}

  private MenuTable() {}

  /**
   * Returns the commands a menu lists.
   *
   * @param group a group whose {@link CommandGroup#menu()} is true
   * @param systemCommands the commands the system supplies outside the menu bar, left out
   * @return the commands in menu order
   */
  public static List<CommandId> commands(CommandGroup group, Set<CommandId> systemCommands) {
    List<CommandId> commands = new ArrayList<CommandId>();
    for (Entry entry : entries(group, systemCommands)) {
      commands.add(entry.command());
    }
    return commands;
  }

  /**
   * Returns a menu's entries. The Encoding menu's first entry has a separator, after the cascades
   * the view adds; a separator before a command the system supplies, or after nothing but such
   * commands, is dropped.
   *
   * @param group a group whose {@link CommandGroup#menu()} is true
   * @param systemCommands the commands the system supplies outside the menu bar, left out
   * @return the entries in menu order
   */
  public static List<Entry> entries(CommandGroup group, Set<CommandId> systemCommands) {
    List<CommandId> layout = LAYOUT.get(group);
    return layout == null ? new ArrayList<Entry>() : entries(layout, systemCommands);
  }

  /**
   * Returns the editor menu's entries, as {@link #entries(CommandGroup, Set)} gives a menu's.
   *
   * @return the entries of {@link #EDITOR_MENU} in order
   */
  public static List<Entry> editorEntries() {
    return entries(EDITOR_MENU, Set.of());
  }

  /**
   * Returns the cascade a command of {@link #EDITOR_MENU} sits in there.
   *
   * @param command the command
   * @return its {@link CommandId#submenu()} for a command of the Edit menu's Format, Encode/Decode
   *     and Convert Case cascades, else null
   */
  public static String editorSubmenu(CommandId command) {
    return FORMAT.contains(command)
            || ENCODE_DECODE.contains(command)
            || CONVERT_CASE.contains(command)
        ? command.submenu()
        : null;
  }

  private static List<Entry> entries(List<CommandId> layout, Set<CommandId> systemCommands) {
    List<Entry> entries = new ArrayList<Entry>();
    boolean separator = false;
    boolean leftOutOnly = false;
    for (CommandId command : layout) {
      if (command == null) {
        separator = !leftOutOnly;
      } else if (systemCommands.contains(command)) {
        separator = false;
        leftOutOnly = entries.isEmpty();
      } else {
        entries.add(new Entry(command, separator));
        separator = false;
        leftOutOnly = false;
      }
    }
    return entries;
  }

  /** Flattens commands, nulls and lists of them into one list. */
  private static List<CommandId> concat(Object... parts) {
    List<CommandId> out = new ArrayList<CommandId>();
    for (Object part : parts) {
      if (part instanceof List<?> list) {
        for (Object command : list) {
          out.add((CommandId) command);
        }
      } else {
        out.add((CommandId) part);
      }
    }
    return out;
  }

  private static Map<CommandGroup, List<CommandId>> layout() {
    Map<CommandGroup, List<CommandId>> m =
        new EnumMap<CommandGroup, List<CommandId>>(CommandGroup.class);
    m.put(
        CommandGroup.FILE,
        Arrays.asList(
            CommandId.NEW,
            CommandId.OPEN,
            CommandId.RELOAD,
            null,
            CommandId.OPEN_ALL_RECENT,
            CommandId.CLEAN_UP_RECENT,
            CommandId.CLEAR_RECENT_FILES,
            CommandId.REOPEN_CLOSED,
            CommandId.OPEN_ALL_CLOSED,
            CommandId.CLEAR_CLOSED_FILES,
            CommandId.FORGET_UNREACHABLE,
            null,
            CommandId.SET_WORKSPACE,
            CommandId.QUICK_OPEN,
            CommandId.OPEN_PATH_AT_CARET,
            CommandId.OPEN_IN_HEX_VIEWER,
            null,
            CommandId.SAVE,
            CommandId.SAVE_AS,
            CommandId.SAVE_COPY_AS,
            CommandId.SAVE_ALL,
            CommandId.EXPORT_HTML,
            null,
            CommandId.CLOSE,
            CommandId.CLOSE_ALL,
            CommandId.CLOSE_OTHERS,
            CommandId.CLOSE_LEFT,
            CommandId.CLOSE_RIGHT,
            null,
            CommandId.PRINT,
            CommandId.PRINT_SELECTION,
            CommandId.PRINT_MARKDOWN,
            null,
            CommandId.QUIT));
    m.put(
        CommandGroup.EDIT,
        concat(
            CommandId.UNDO,
            CommandId.REDO,
            null,
            CommandId.CUT,
            CommandId.COPY,
            CommandId.PASTE,
            null,
            CommandId.SELECT_ALL,
            null,
            CommandId.DUPLICATE,
            CommandId.DELETE_LINE,
            CommandId.MOVE_LINES_UP,
            CommandId.MOVE_LINES_DOWN,
            CommandId.JOIN_LINES,
            null,
            CommandId.REMOVE_DUPLICATE_LINES,
            CommandId.REMOVE_BLANK_LINES,
            CommandId.REVERSE_LINES,
            CommandId.TRIM_LEADING_WHITESPACE,
            CommandId.TRIM_TRAILING_WHITESPACE,
            CommandId.WRAP_PARAGRAPH,
            null,
            CommandId.INDENT_TO_SPACES,
            CommandId.INDENT_TO_TABS,
            CommandId.SORT_LINES_ASCENDING,
            CommandId.SORT_LINES_DESCENDING,
            CommandId.SORT_LINES_IGNORE_CASE,
            CommandId.SORT_LINES_NUMERIC,
            CONVERT_CASE,
            ENCODE_DECODE,
            FORMAT,
            null,
            CommandId.TOGGLE_LINE_COMMENT,
            CommandId.TOGGLE_BLOCK_COMMENT,
            null,
            CommandId.INDENT,
            CommandId.OUTDENT,
            CommandId.TAB_WIDTH_2,
            CommandId.TAB_WIDTH_4,
            CommandId.TAB_WIDTH_8,
            CommandId.TAB_WIDTH_OTHER,
            CommandId.INDENT_WITH_SPACES,
            null,
            CommandId.COMPLETE_WORD,
            CommandId.INSERT_DATE_TIME,
            CommandId.INSERT_NUMBER_SEQUENCE,
            CommandId.TRANSPOSE,
            CommandId.DELETE_WORD_BACK,
            CommandId.DELETE_WORD_FORWARD,
            null,
            CommandId.READ_ONLY));
    m.put(
        CommandGroup.SELECTION,
        Arrays.asList(
            CommandId.SELECT_LINE,
            CommandId.EXPAND_SELECTION,
            CommandId.SELECT_TO_MATCHING_BRACKET,
            null,
            CommandId.ADD_CARET_ABOVE,
            CommandId.ADD_CARET_BELOW,
            CommandId.ADD_NEXT_OCCURRENCE,
            CommandId.SKIP_OCCURRENCE,
            CommandId.SELECT_ALL_OCCURRENCES,
            CommandId.SPLIT_INTO_LINES,
            null,
            CommandId.COLUMN_MODE,
            null,
            CommandId.UNDO_SELECTION,
            CommandId.REDO_SELECTION));
    m.put(
        CommandGroup.SEARCH,
        Arrays.asList(
            CommandId.FIND,
            CommandId.FIND_NEXT,
            CommandId.FIND_PREVIOUS,
            CommandId.REPLACE,
            null,
            CommandId.HYPERSEARCH,
            CommandId.NEXT_RESULT,
            CommandId.PREVIOUS_RESULT,
            CommandId.REPLACE_IN_RESULTS,
            CommandId.RESTORE_REPLACE_RUN,
            CommandId.SEARCH_RESULTS,
            null,
            CommandId.GO_TO_LINE,
            CommandId.GO_TO_SYMBOL,
            CommandId.GO_TO_MATCHING_BRACKET,
            CommandId.GO_BACK,
            CommandId.GO_FORWARD,
            null,
            CommandId.TOGGLE_BOOKMARK,
            CommandId.NEXT_BOOKMARK,
            CommandId.PREVIOUS_BOOKMARK,
            CommandId.EDIT_BOOKMARK_COMMENT,
            CommandId.CLEAR_BOOKMARKS,
            null,
            CommandId.BOOKMARKS_LIST));
    m.put(
        CommandGroup.VIEW,
        Arrays.asList(
            CommandId.WORD_WRAP,
            CommandId.SHOW_WHITESPACE,
            CommandId.SHOW_LINE_ENDINGS,
            CommandId.LINE_NUMBERS,
            CommandId.RIGHT_MARGIN,
            CommandId.INDENT_GUIDES,
            CommandId.LINE_CHANGES,
            CommandId.OVERVIEW_STRIP,
            null,
            CommandId.RELOAD_GRAMMARS,
            CommandId.FOLD,
            CommandId.UNFOLD,
            CommandId.TOGGLE_FOLD,
            null,
            CommandId.FOLD_ALL,
            CommandId.UNFOLD_ALL,
            null,
            CommandId.SPLIT_HORIZONTAL,
            CommandId.SPLIT_VERTICAL,
            null,
            CommandId.UNSPLIT,
            CommandId.FOCUS_OTHER_VIEW,
            CommandId.COMPARE_DOCUMENTS,
            CommandId.COMPARE_WITH_DISK,
            null,
            CommandId.MARKDOWN_CYCLE,
            CommandId.MARKDOWN_SOURCE,
            CommandId.MARKDOWN_SPLIT,
            CommandId.MARKDOWN_PREVIEW,
            null,
            CommandId.PREVIEW_BASIC,
            CommandId.PREVIEW_BROWSER,
            null,
            CommandId.MARKDOWN_SYNC_SCROLL,
            CommandId.MARKDOWN_OUTLINE,
            null,
            CommandId.HEX_CYCLE,
            CommandId.HEX_TEXT,
            CommandId.HEX_SPLIT,
            CommandId.HEX_HEX,
            null,
            CommandId.ZOOM_IN,
            CommandId.ZOOM_OUT,
            CommandId.ZOOM_RESET,
            null,
            CommandId.THEME_LIGHT,
            CommandId.THEME_DARK,
            CommandId.THEME_SYSTEM,
            CommandId.TOOLBAR,
            CommandId.MEMORY_INDICATOR,
            CommandId.WORKSPACE_BROWSER,
            CommandId.ALWAYS_ON_TOP,
            CommandId.FULL_SCREEN,
            null,
            CommandId.COMMAND_PALETTE));
    m.put(
        CommandGroup.ENCODING,
        Arrays.asList(
            null, CommandId.LINE_ENDING_CRLF, CommandId.LINE_ENDING_LF, CommandId.LINE_ENDING_CR));
    m.put(
        CommandGroup.TOOLS,
        Arrays.asList(
            CommandId.MD5_TEXT,
            CommandId.MD5_FILES,
            CommandId.MD5_SELECTION,
            CommandId.SHA1_TEXT,
            CommandId.SHA1_FILES,
            CommandId.SHA1_SELECTION,
            CommandId.SHA256_TEXT,
            CommandId.SHA256_FILES,
            CommandId.SHA256_SELECTION,
            CommandId.SHA512_TEXT,
            CommandId.SHA512_FILES,
            CommandId.SHA512_SELECTION,
            null,
            CommandId.VERIFY_CHECKSUMS,
            null,
            CommandId.DOCUMENT_STATISTICS,
            null,
            CommandId.PREFERENCES));
    m.put(
        CommandGroup.MACROS,
        Arrays.asList(
            CommandId.RECORD_MACRO,
            CommandId.PLAY_RECORDED_MACRO,
            CommandId.RUN_MACRO_MULTIPLE,
            null,
            CommandId.SAVE_RECORDED_MACRO,
            CommandId.MANAGE_MACROS));
    m.put(
        CommandGroup.WINDOW,
        Arrays.asList(
            CommandId.MINIMIZE,
            CommandId.ZOOM_WINDOW,
            null,
            CommandId.NEW_WINDOW,
            CommandId.MOVE_TO_NEW_WINDOW,
            null,
            CommandId.NEXT_TAB,
            CommandId.PREVIOUS_TAB,
            CommandId.SWITCH_DOCUMENT,
            null,
            CommandId.FOCUS_NEXT_REGION,
            CommandId.FOCUS_PREVIOUS_REGION));
    m.put(
        CommandGroup.HELP,
        Arrays.asList(
            CommandId.USER_GUIDE,
            CommandId.USER_GUIDE_IN_BROWSER,
            CommandId.KEYBOARD_SHORTCUTS,
            CommandId.COMMAND_LINE_OPTIONS,
            CommandId.TIP_OF_THE_DAY,
            null,
            CommandId.SHOW_LOG,
            CommandId.DEBUG_LOG_FILE,
            CommandId.OPEN_LOG_FOLDER,
            CommandId.OPEN_SETTINGS_FOLDER,
            null,
            CommandId.REPORT_ISSUE,
            CommandId.CHECK_FOR_UPDATES,
            null,
            CommandId.ABOUT));
    return m;
  }
}
