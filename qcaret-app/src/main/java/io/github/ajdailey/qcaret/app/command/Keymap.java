package io.github.ajdailey.qcaret.app.command;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * The one table of key bindings. Menu accelerators, the editor's key dispatch and Help > Keyboard
 * Shortcuts all read it. Only {@link Binding.Scope#WINDOW} bindings become menu accelerators; the
 * editor runs its {@link Binding.Scope#EDITOR} bindings itself, so a key such as {@code Ctrl+C}
 * never fires from another control. Immutable.
 */
public final class Keymap {
  private static final int P = KeyStroke.PRIMARY;
  private static final int S = KeyStroke.SHIFT;
  private static final int F2 = KeyStroke.F1 + 1;
  private static final int F3 = KeyStroke.F1 + 2;
  private static final int F4 = KeyStroke.F1 + 3;
  private static final int F6 = KeyStroke.F1 + 5;
  private static final int F11 = KeyStroke.F1 + 10;

  private final List<Binding> bindings;
  private final boolean mac;
  private final MacroKeys macros;

  /**
   * Creates a keymap. Off macOS each {@link KeyStroke#CONTROL} becomes {@link KeyStroke#PRIMARY}
   * ({@link KeyStroke#forPlatform}), and a binding that repeats an earlier one is dropped.
   *
   * @param bindings the bindings, in display order
   * @param mac true when keys are written with macOS names
   */
  public Keymap(List<Binding> bindings, boolean mac) {
    this(bindings, mac, MacroKeys.NONE);
  }

  private Keymap(List<Binding> bindings, boolean mac, MacroKeys macros) {
    List<Binding> kept = new ArrayList<Binding>(bindings.size());
    for (Binding binding : bindings) {
      Binding folded = binding.forPlatform(mac);
      if (!kept.contains(folded)) {
        kept.add(folded);
      }
    }
    this.bindings = Collections.unmodifiableList(kept);
    this.mac = mac;
    this.macros = macros.forPlatform(mac);
  }

  /**
   * Returns the default bindings off Linux; see {@link #defaults(boolean, boolean)}.
   *
   * @param mac true for macOS
   * @return the keymap
   */
  public static Keymap defaults(boolean mac) {
    return defaults(mac, false);
  }

  /**
   * Returns the default bindings. {@link KeyStroke#PRIMARY} is Command on macOS and Ctrl elsewhere;
   * Ctrl+Y and the Insert and Delete clipboard keys are bound only off macOS. Upper and lower case
   * have no keys on Linux, where IBus takes Ctrl+Shift+U. On macOS, where Option+Shift with Left or
   * Right selects words, the block selection keys add Command, and Add Caret Above and Below take
   * Control+Shift. Select Line and Transpose take Control on macOS, where Command+L is Go to Line;
   * Delete Word Back and Forward take Option there, as word moves do. On macOS Toggle Block Comment
   * is Command+Option+/ and Expand Selection Control+Command+Shift+Right, since the system takes
   * Command+Shift+/ (Help menu search) and Command+Shift+Space. Exit is Ctrl+Q off macOS, where the
   * application menu's Quit has Command+Q; Find Next and Find Previous list Command+G and
   * Command+Shift+G first there, so their menu items show them. Fold All and Unfold All are Alt+[
   * and Alt+] off macOS, since Windows delivers AltGr as Ctrl+Alt, and Command+Option+[ and ] on
   * macOS. Full Screen is F11, and Control+Command+F on macOS. Minimize is Command+M on macOS only;
   * Zoom has no key. Record Macro is Mod+Shift+R and Play Recorded Macro Mod+Shift+E. Focus Next
   * Region and Focus Previous Region are F6 and Shift+F6 on every platform; Focus Other View has no
   * key.
   *
   * @param mac true for macOS
   * @param linux true for Linux
   * @return the keymap
   */
  public static Keymap defaults(boolean mac, boolean linux) {
    List<Binding> b = new ArrayList<Binding>();
    window(b, CommandId.NEW, P, 'n');
    window(b, CommandId.OPEN, P, 'o');
    window(b, CommandId.SAVE, P, 's');
    window(b, CommandId.SAVE_AS, P | S, 's');
    window(b, CommandId.CLOSE, P, 'w');
    window(b, CommandId.CLOSE_ALL, P | S, 'w');
    editor(b, CommandId.UNDO, P, 'z');
    editor(b, CommandId.REDO, P | S, 'z');
    if (!mac) {
      editor(b, CommandId.REDO, P, 'y');
    }
    editor(b, CommandId.CUT, P, 'x');
    editor(b, CommandId.COPY, P, 'c');
    editor(b, CommandId.PASTE, P, 'v');
    if (!mac) {
      editor(b, CommandId.CUT, S, KeyStroke.DELETE);
      editor(b, CommandId.COPY, P, KeyStroke.INSERT);
      editor(b, CommandId.PASTE, S, KeyStroke.INSERT);
    }
    editor(b, CommandId.SELECT_ALL, P, 'a');
    editing(b, mac, linux);
    productivity(b, mac);
    window(b, CommandId.ZOOM_IN, P, '=');
    window(b, CommandId.ZOOM_IN, P, KeyStroke.KEYPAD_ADD);
    window(b, CommandId.ZOOM_OUT, P, '-');
    window(b, CommandId.ZOOM_OUT, P, KeyStroke.KEYPAD_SUBTRACT);
    window(b, CommandId.ZOOM_RESET, P, '0');
    if (mac) {
      window(b, CommandId.FULL_SCREEN, KeyStroke.CONTROL | P, 'f');
    } else {
      window(b, CommandId.FULL_SCREEN, 0, F11);
    }
    window(b, CommandId.MARKDOWN_CYCLE, P | S, 'm');
    window(b, CommandId.HEX_CYCLE, P | S, 'x');
    window(b, CommandId.RECORD_MACRO, P | S, 'r');
    window(b, CommandId.PLAY_RECORDED_MACRO, P | S, 'e');
    // Minimize: the Window menu item exists on macOS only.
    if (mac) {
      window(b, CommandId.MINIMIZE, P, 'm');
    }
    window(b, CommandId.NEXT_TAB, P, KeyStroke.PAGE_DOWN);
    window(b, CommandId.PREVIOUS_TAB, P, KeyStroke.PAGE_UP);
    window(b, CommandId.KEYBOARD_SHORTCUTS, 0, KeyStroke.F1);
    window(b, CommandId.FOCUS_NEXT_REGION, 0, F6);
    window(b, CommandId.FOCUS_PREVIOUS_REGION, S, F6);
    window(b, CommandId.FIND, P, 'f');
    if (mac) {
      window(b, CommandId.FIND_NEXT, P, 'g');
      window(b, CommandId.FIND_PREVIOUS, P | S, 'g');
    }
    window(b, CommandId.FIND_NEXT, 0, F3);
    window(b, CommandId.FIND_PREVIOUS, S, F3);
    if (mac) {
      window(b, CommandId.REPLACE, P | KeyStroke.ALT, 'f');
    } else {
      window(b, CommandId.REPLACE, P, 'h');
      window(b, CommandId.QUIT, P, 'q');
    }
    window(b, CommandId.HYPERSEARCH, P | S, 'f');
    window(b, CommandId.REPLACE_IN_RESULTS, P | S, 'h');
    window(b, CommandId.NEXT_RESULT, 0, F4);
    window(b, CommandId.PREVIOUS_RESULT, S, F4);
    editor(b, CommandId.NEWLINE, 0, KeyStroke.ENTER);
    editor(b, CommandId.NEWLINE, S, KeyStroke.ENTER);
    editor(b, CommandId.DELETE_BACK, 0, KeyStroke.BACKSPACE);
    editor(b, CommandId.DELETE_BACK, S, KeyStroke.BACKSPACE);
    editor(b, CommandId.DELETE_FORWARD, 0, KeyStroke.DELETE);
    editor(b, CommandId.CANCEL, 0, KeyStroke.ESCAPE);
    editor(b, CommandId.FOLD, P | S, '[');
    editor(b, CommandId.UNFOLD, P | S, ']');
    int foldAll = mac ? P | KeyStroke.ALT : KeyStroke.ALT;
    editor(b, CommandId.FOLD_ALL, foldAll, '[');
    editor(b, CommandId.UNFOLD_ALL, foldAll, ']');
    return new Keymap(b, mac);
  }

  /** Adds the editing, selection and caret-move bindings. */
  private static void editing(List<Binding> b, boolean mac, boolean linux) {
    int a = KeyStroke.ALT;
    if (mac) {
      window(b, CommandId.SAVE_ALL, P | a, 's');
    }
    window(b, CommandId.REOPEN_CLOSED, P | S, 't');
    window(b, CommandId.GO_TO_LINE, P, mac ? 'l' : 'g');
    window(b, CommandId.GO_TO_SYMBOL, P, 'r');
    editor(b, CommandId.DUPLICATE, P, 'd');
    editor(b, CommandId.DELETE_LINE, P | S, 'l');
    editor(b, CommandId.MOVE_LINES_UP, a, KeyStroke.UP);
    editor(b, CommandId.MOVE_LINES_DOWN, a, KeyStroke.DOWN);
    editor(b, CommandId.JOIN_LINES, P, 'j');
    if (!linux) {
      editor(b, CommandId.UPPER_CASE, P | S, 'u');
      editor(b, CommandId.LOWER_CASE, P, 'u');
    }
    editor(b, CommandId.INDENT, P, ']');
    editor(b, CommandId.OUTDENT, P, '[');
    editor(b, CommandId.OUTDENT, S, KeyStroke.TAB);
    editor(b, CommandId.INSERT_TAB, 0, KeyStroke.TAB);
    int addCaret = (mac ? KeyStroke.CONTROL : P) | S;
    editor(b, CommandId.ADD_CARET_ABOVE, addCaret, KeyStroke.UP);
    editor(b, CommandId.ADD_CARET_BELOW, addCaret, KeyStroke.DOWN);
    editor(b, CommandId.ADD_NEXT_OCCURRENCE, P, 'e');
    editor(b, CommandId.TOGGLE_LINE_COMMENT, P, '/');
    editor(b, CommandId.TOGGLE_BLOCK_COMMENT, mac ? P | a : P | S, '/');
    int control = mac ? KeyStroke.CONTROL : P;
    editor(b, CommandId.SELECT_ALL_OCCURRENCES, a, KeyStroke.ENTER);
    editor(b, CommandId.SKIP_OCCURRENCE, P, 'k');
    if (mac) {
      editor(b, CommandId.EXPAND_SELECTION, KeyStroke.CONTROL | P | S, KeyStroke.RIGHT);
    } else {
      editor(b, CommandId.EXPAND_SELECTION, P | S, KeyStroke.SPACE);
    }
    editor(b, CommandId.SELECT_LINE, control, 'l');
    editor(b, CommandId.TRANSPOSE, control, 't');
    editor(b, CommandId.DELETE_WORD_BACK, mac ? a : P, KeyStroke.BACKSPACE);
    editor(b, CommandId.DELETE_WORD_FORWARD, mac ? a : P, KeyStroke.DELETE);
    int word = mac ? a : P;
    int block = mac ? P | a | S : a | S;
    for (int shift = 0; shift <= S; shift += S) {
      boolean select = shift != 0;
      editor(b, select ? CommandId.SELECT_LEFT : CommandId.CARET_LEFT, shift, KeyStroke.LEFT);
      editor(b, select ? CommandId.SELECT_RIGHT : CommandId.CARET_RIGHT, shift, KeyStroke.RIGHT);
      editor(b, select ? CommandId.SELECT_UP : CommandId.CARET_UP, shift, KeyStroke.UP);
      editor(b, select ? CommandId.SELECT_DOWN : CommandId.CARET_DOWN, shift, KeyStroke.DOWN);
      editor(
          b,
          select ? CommandId.SELECT_WORD_LEFT : CommandId.WORD_LEFT,
          word | shift,
          KeyStroke.LEFT);
      editor(
          b,
          select ? CommandId.SELECT_WORD_RIGHT : CommandId.WORD_RIGHT,
          word | shift,
          KeyStroke.RIGHT);
      CommandId start = select ? CommandId.SELECT_LINE_START : CommandId.LINE_START;
      CommandId end = select ? CommandId.SELECT_LINE_END : CommandId.LINE_END;
      editor(b, start, shift, KeyStroke.HOME);
      editor(b, end, shift, KeyStroke.END);
      if (mac) {
        editor(b, start, P | shift, KeyStroke.LEFT);
        editor(b, end, P | shift, KeyStroke.RIGHT);
      }
      editor(b, select ? CommandId.SELECT_PAGE_UP : CommandId.PAGE_UP, shift, KeyStroke.PAGE_UP);
      editor(
          b, select ? CommandId.SELECT_PAGE_DOWN : CommandId.PAGE_DOWN, shift, KeyStroke.PAGE_DOWN);
      CommandId top = select ? CommandId.SELECT_DOCUMENT_START : CommandId.DOCUMENT_START;
      CommandId bottom = select ? CommandId.SELECT_DOCUMENT_END : CommandId.DOCUMENT_END;
      editor(b, top, P | shift, KeyStroke.HOME);
      editor(b, bottom, P | shift, KeyStroke.END);
      if (mac) {
        editor(b, top, P | shift, KeyStroke.UP);
        editor(b, bottom, P | shift, KeyStroke.DOWN);
      }
    }
    editor(b, CommandId.BLOCK_LEFT, block, KeyStroke.LEFT);
    editor(b, CommandId.BLOCK_RIGHT, block, KeyStroke.RIGHT);
    editor(b, CommandId.BLOCK_UP, block, KeyStroke.UP);
    editor(b, CommandId.BLOCK_DOWN, block, KeyStroke.DOWN);
  }

  /**
   * Adds the bookmark, bracket, completion, command palette, Quick Open and history bindings. Word
   * completion is Ctrl+Space, or Option+Esc on macOS, where Ctrl+Space switches the input source.
   * Go Back and Go Forward are Alt+Left and Alt+Right, or Control+Command+Left and Right on macOS,
   * where Option+Left and Right move by word.
   */
  private static void productivity(List<Binding> b, boolean mac) {
    editor(b, CommandId.TOGGLE_BOOKMARK, P, F2);
    editor(b, CommandId.NEXT_BOOKMARK, 0, F2);
    editor(b, CommandId.PREVIOUS_BOOKMARK, S, F2);
    editor(b, CommandId.EDIT_BOOKMARK_COMMENT, P | S, F2);
    editor(b, CommandId.GO_TO_MATCHING_BRACKET, P, 'b');
    editor(b, CommandId.SELECT_TO_MATCHING_BRACKET, P | S, 'b');
    if (mac) {
      editor(b, CommandId.COMPLETE_WORD, KeyStroke.ALT, KeyStroke.ESCAPE);
    } else {
      editor(b, CommandId.COMPLETE_WORD, P, KeyStroke.SPACE);
    }
    window(b, CommandId.COMMAND_PALETTE, P | S, 'p');
    window(b, CommandId.PREFERENCES, P, ',');
    window(b, CommandId.QUICK_OPEN, P, 'p');
    window(b, CommandId.SWITCH_DOCUMENT, P | S, 'o');
    int back = mac ? KeyStroke.CONTROL | P : KeyStroke.ALT;
    window(b, CommandId.GO_BACK, back, KeyStroke.LEFT);
    window(b, CommandId.GO_FORWARD, back, KeyStroke.RIGHT);
  }

  private static void window(List<Binding> b, CommandId command, int modifiers, char c) {
    b.add(new Binding(command, KeyStroke.of(modifiers, c), Binding.Scope.WINDOW));
  }

  private static void window(List<Binding> b, CommandId command, int modifiers, int key) {
    b.add(new Binding(command, new KeyStroke(modifiers, key), Binding.Scope.WINDOW));
  }

  private static void editor(List<Binding> b, CommandId command, int modifiers, char c) {
    b.add(new Binding(command, KeyStroke.of(modifiers, c), Binding.Scope.EDITOR));
  }

  private static void editor(List<Binding> b, CommandId command, int modifiers, int key) {
    b.add(new Binding(command, new KeyStroke(modifiers, key), Binding.Scope.EDITOR));
  }

  /**
   * Returns every binding.
   *
   * @return the bindings, in display order
   */
  public List<Binding> bindings() {
    return bindings;
  }

  /**
   * Returns the stroke a menu item sets as its accelerator: the command's first window binding.
   *
   * @param command the command
   * @return the stroke, or null when the command has no window binding or no menu
   */
  public KeyStroke accelerator(CommandId command) {
    if (!command.group().menu()) {
      return null;
    }
    for (Binding binding : bindings) {
      if (binding.command() == command && binding.scope() == Binding.Scope.WINDOW) {
        return binding.stroke();
      }
    }
    return null;
  }

  /**
   * Returns a command's first key as the platform writes it, for a menu item: GTK parses the text
   * after the tab as one accelerator, so a list of keys shows a key that is not bound.
   *
   * @param command the command
   * @return the key, empty when the command has none
   */
  public String menuKeyText(CommandId command) {
    for (Binding binding : bindings) {
      if (binding.command() == command) {
        return binding.text(mac);
      }
    }
    return "";
  }

  /**
   * Returns a command's keys as the platform writes them, joined with {@code ", "}.
   *
   * @param command the command
   * @return the keys, empty when the command has none
   */
  public String keysText(CommandId command) {
    StringBuilder text = new StringBuilder();
    for (Binding binding : bindings) {
      if (binding.command() == command) {
        if (text.length() > 0) {
          text.append(", ");
        }
        text.append(binding.text(mac));
      }
    }
    return text.toString();
  }

  /**
   * Returns the shortcut reference as plain text: one line per command with keys, grouped by menu,
   * the editor's keys last, then any {@link #conflicts}.
   *
   * @return the text
   */
  public String reference() {
    return reference("");
  }

  /**
   * Returns the shortcut reference's rows whose group, command or keys contain a filter, ignoring
   * case, as {@link #reference()} writes them.
   *
   * @param filter the text sought; empty keeps every row
   * @return the text
   */
  public String reference(String filter) {
    String needle = filter.toLowerCase(Locale.ROOT);
    StringBuilder text = new StringBuilder();
    for (CommandGroup group : CommandGroup.values()) {
      boolean header = false;
      for (CommandId command : CommandId.values()) {
        String keys = keysText(command);
        if (command.group() != group || keys.isEmpty()) {
          continue;
        }
        String row = group.title() + " " + command.title() + " " + keys;
        if (!row.toLowerCase(Locale.ROOT).contains(needle)) {
          continue;
        }
        if (!header) {
          text.append(group.title()).append('\n');
          header = true;
        }
        text.append("  ").append(command.title()).append('\t').append(keys).append('\n');
      }
      if (group == CommandGroup.MACROS) {
        macros().referenceRows(text, needle, header);
      }
    }
    List<String> conflicts = conflicts();
    if (!conflicts.isEmpty() && needle.isEmpty()) {
      text.append(UiText.SHORTCUTS_CONFLICTS.text()).append('\n');
      for (String conflict : conflicts) {
        text.append("  ").append(conflict).append('\n');
      }
    }
    return text.toString();
  }

  /**
   * Returns the command an editor runs for a stroke.
   *
   * @param stroke the stroke
   * @return the command, or null when the stroke has no editor binding
   */
  public CommandId editorCommand(KeyStroke stroke) {
    for (Binding binding : bindings) {
      if (binding.scope() == Binding.Scope.EDITOR && binding.stroke().equals(stroke)) {
        return binding.command();
      }
    }
    return null;
  }

  /**
   * Returns the command a window stroke runs when it is not the command's menu accelerator, such as
   * a second window binding.
   *
   * @param stroke the stroke
   * @return the command, or null when the stroke is an accelerator or unbound in the window
   */
  public CommandId windowCommand(KeyStroke stroke) {
    for (Binding binding : bindings) {
      if (binding.scope() == Binding.Scope.WINDOW && binding.stroke().equals(stroke)) {
        return stroke.equals(accelerator(binding.command())) ? null : binding.command();
      }
    }
    return null;
  }

  /**
   * Returns the command a window stroke runs, a menu accelerator included.
   *
   * @param stroke the stroke
   * @return the command, or null when the stroke is unbound in the window
   */
  public CommandId windowBinding(KeyStroke stroke) {
    for (Binding binding : bindings) {
      if (binding.scope() == Binding.Scope.WINDOW && binding.stroke().equals(stroke)) {
        return binding.command();
      }
    }
    return null;
  }

  /**
   * Returns the keymap with a command's keys replaced wherever the overrides set them. A key keeps
   * the scope of the command's default keys, so an editor command stays one; a command without
   * defaults is a window command, or an editor one in {@link CommandGroup#EDITOR}.
   *
   * @param overrides the keys set in place of the defaults
   * @return the keymap
   */
  public Keymap withOverrides(ShortcutOverrides overrides) {
    List<Binding> merged = new ArrayList<Binding>();
    for (Binding binding : bindings) {
      if (overrides.strokes(binding.command()) == null) {
        merged.add(binding);
      }
    }
    for (CommandId command : CommandId.values()) {
      List<KeyStroke> strokes = overrides.strokes(command);
      if (strokes != null) {
        Binding.Scope scope = scope(command);
        for (KeyStroke stroke : strokes) {
          merged.add(new Binding(command, stroke, scope));
        }
      }
    }
    return new Keymap(merged, mac, macros);
  }

  private Binding.Scope scope(CommandId command) {
    for (Binding binding : bindings) {
      if (binding.command() == command) {
        return binding.scope();
      }
    }
    return command.group() == CommandGroup.EDITOR ? Binding.Scope.EDITOR : Binding.Scope.WINDOW;
  }

  /**
   * Returns a command's keys.
   *
   * @param command the command
   * @return its strokes in binding order
   */
  public List<KeyStroke> strokes(CommandId command) {
    List<KeyStroke> strokes = new ArrayList<KeyStroke>();
    for (Binding binding : bindings) {
      if (binding.command() == command) {
        strokes.add(binding.stroke());
      }
    }
    return strokes;
  }

  /**
   * Returns the command holding a stroke, apart from a given one.
   *
   * @param stroke the stroke
   * @param except the command left out
   * @return the first other command bound to the stroke, or null
   */
  public CommandId holder(KeyStroke stroke, CommandId except) {
    for (Binding binding : bindings) {
      if (binding.command() != except && binding.stroke().equals(stroke)) {
        return binding.command();
      }
    }
    return null;
  }

  /**
   * Lists the keys two commands share, one line each. A window binding wins over an editor binding
   * of the same stroke; within a scope the first binding wins.
   *
   * @return for example {@code Ctrl+K: Find, Copy}; empty when none
   */
  public List<String> conflicts() {
    List<String> found = new ArrayList<String>();
    for (int i = 0; i < bindings.size(); i++) {
      for (int j = i + 1; j < bindings.size(); j++) {
        Binding a = bindings.get(i);
        Binding b = bindings.get(j);
        if (a.stroke().equals(b.stroke()) && a.command() != b.command()) {
          found.add(
              UiText.SHORTCUTS_CONFLICT_LINE.format(
                  a.text(mac), a.command().title(), b.command().title()));
        }
      }
    }
    found.addAll(macros().conflicts());
    return found;
  }

  /**
   * Lists strokes bound more than once: twice in one scope, or in the window and an editor, where
   * the window binding also reaches the editor.
   *
   * @return each duplicated stroke as the platform writes it, lower case, empty when none
   */
  public List<String> duplicates() {
    List<String> found = new ArrayList<String>();
    for (int i = 0; i < bindings.size(); i++) {
      for (int j = i + 1; j < bindings.size(); j++) {
        if (bindings.get(i).stroke().equals(bindings.get(j).stroke())) {
          found.add(bindings.get(i).text(mac).toLowerCase(Locale.ROOT));
        }
      }
    }
    return found;
  }

  // Saved macros.

  /**
   * Returns the keymap with a table of saved macros; {@link #macros} resolves their keys.
   *
   * @param keys the saved macros
   * @return the keymap
   */
  public Keymap withMacroKeys(MacroKeys keys) {
    return new Keymap(bindings, mac, keys);
  }

  /**
   * Returns the saved macros' keys over this keymap's bindings.
   *
   * @return the macro bindings
   */
  public MacroBindings macros() {
    return new MacroBindings(this, macros);
  }

  /**
   * Reports whether another keymap has the same bindings and key names, whatever its saved macros.
   *
   * @param other the other keymap
   * @return true when only the saved macros may differ
   */
  public boolean sameBindings(Keymap other) {
    return other.mac == mac && other.bindings.equals(bindings);
  }

  /**
   * Returns a key as the platform writes it.
   *
   * @param stroke the key
   * @return for example {@code Ctrl+Shift+1}
   */
  public String keyText(KeyStroke stroke) {
    return stroke.text(mac);
  }

  /** Reports whether keys take macOS names. */
  boolean mac() {
    return mac;
  }
}
