package io.github.ajdailey.qcaret.app.command;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The default bindings on both key-name platforms. */
class KeymapTest {
  @Test
  void noStrokeIsBoundTwice() {
    assertEquals(List.of(), Keymap.defaults(false).duplicates());
    assertEquals(List.of(), Keymap.defaults(true).duplicates());
  }

  /**
   * Off macOS a {@code Control} key folds into {@code Mod}, and one that then repeats a key of the
   * same command is dropped; macOS keeps both.
   */
  @Test
  void aControlKeyFoldsIntoModOffMacOs() {
    ShortcutOverrides overrides =
        ShortcutOverrides.NONE.with(
            CommandId.SAVE,
            List.of(KeyStroke.parse("Control+S"), KeyStroke.parse("Mod+S"), KeyStroke.parse("F2")));
    Keymap other = Keymap.defaults(false).withOverrides(overrides);
    assertEquals("Ctrl+S, F2", other.keysText(CommandId.SAVE));
    assertEquals(CommandId.SAVE, other.windowBinding(KeyStroke.of(KeyStroke.PRIMARY, 's')));
    Keymap mac = Keymap.defaults(true).withOverrides(overrides);
    assertEquals("Ctrl+S, Cmd+S, F2", mac.keysText(CommandId.SAVE));
    assertEquals(CommandId.SAVE, mac.windowBinding(KeyStroke.of(KeyStroke.CONTROL, 's')));
  }

  @Test
  void onlyWindowBindingsBecomeAccelerators() {
    Keymap keymap = Keymap.defaults(false);
    assertEquals(
        KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, 's'),
        keymap.accelerator(CommandId.SAVE_AS));
    assertNull(keymap.accelerator(CommandId.COPY));
    assertNull(keymap.accelerator(CommandId.UNDO));
    assertEquals(CommandId.COPY, keymap.editorCommand(KeyStroke.of(KeyStroke.PRIMARY, 'c')));
    assertNull(keymap.editorCommand(KeyStroke.of(KeyStroke.PRIMARY, 's')));
  }

  @Test
  void aSecondWindowKeyRunsFromTheWindowFilter() {
    Keymap keymap = Keymap.defaults(false);
    assertNull(keymap.windowCommand(KeyStroke.of(KeyStroke.PRIMARY, '=')));
    assertEquals(
        CommandId.ZOOM_IN,
        keymap.windowCommand(new KeyStroke(KeyStroke.PRIMARY, KeyStroke.KEYPAD_ADD)));
  }

  @Test
  void aMenuShowsACommandsFirstKeyOnly() {
    Keymap keymap = Keymap.defaults(false);
    assertEquals("Ctrl+X", keymap.menuKeyText(CommandId.CUT));
    assertEquals("Ctrl+Shift+Z", keymap.menuKeyText(CommandId.REDO));
    assertEquals("", keymap.menuKeyText(CommandId.RELOAD));
  }

  @Test
  void keyNamesFollowThePlatform() {
    assertEquals("Ctrl+Shift+Z, Ctrl+Y", Keymap.defaults(false).keysText(CommandId.REDO));
    assertEquals("Cmd+Shift+Z", Keymap.defaults(true).keysText(CommandId.REDO));
    assertTrue(Keymap.defaults(false).keysText(CommandId.PASTE).contains("Shift+Insert"));
    assertFalse(Keymap.defaults(true).keysText(CommandId.PASTE).contains("Insert"));
  }

  @Test
  void theReferenceListsMenusThenTheEditorKeys() {
    String reference = Keymap.defaults(false).reference();
    assertTrue(reference.startsWith("File\n  New\tCtrl+N\n"), reference);
    assertTrue(reference.contains("Help\n  Keyboard Shortcuts\tF1\n"), reference);
    assertTrue(reference.contains("Editor\n  Caret Left\tLeft\n"), reference);
    assertTrue(
        reference.endsWith(
            "  New Line\tEnter, Shift+Enter\n"
                + "  Delete Previous Character\tBackspace, Shift+Backspace\n"
                + "  Delete Next Character\tDelete\n"
                + "  Cancel Save, Running Edit, Extra Carets or Find Bar\tEsc\n"),
        reference);
  }

  @Test
  void theReferenceFilterKeepsMatchingRowsUnderTheirGroup() {
    String filtered = Keymap.defaults(false).reference("BLOCK select");
    assertEquals(
        "Editor\n"
            + "  Block Select Left\tAlt+Shift+Left\n"
            + "  Block Select Right\tAlt+Shift+Right\n"
            + "  Block Select Up\tAlt+Shift+Up\n"
            + "  Block Select Down\tAlt+Shift+Down\n",
        filtered);
    assertEquals("", Keymap.defaults(false).reference("no such command"));
  }

  /**
   * Line transforms, Encode/Decode, Insert Date and Time, Document Statistics, Title Case, Swap
   * Case and Edit > Format stay menu only.
   */
  private static final Set<CommandId> MENU_ONLY =
      EnumSet.of(
          CommandId.SORT_LINES_ASCENDING,
          CommandId.SORT_LINES_DESCENDING,
          CommandId.SORT_LINES_IGNORE_CASE,
          CommandId.REMOVE_DUPLICATE_LINES,
          CommandId.TRIM_TRAILING_WHITESPACE,
          CommandId.WRAP_PARAGRAPH,
          CommandId.INSERT_DATE_TIME,
          CommandId.DOCUMENT_STATISTICS,
          CommandId.TITLE_CASE,
          CommandId.SWAP_CASE,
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
          CommandId.CHECK_XML,
          CommandId.PRETTY_PRINT_JSON,
          CommandId.MINIFY_JSON,
          CommandId.CHECK_JSON,
          CommandId.COPY_XML_PATH,
          CommandId.COPY_JSON_PATH,
          CommandId.INSERT_NUMBER_SEQUENCE);

  @Test
  void everyEditingCommandHasAKey() {
    Keymap keymap = Keymap.defaults(true);
    for (CommandId command : CommandId.values()) {
      boolean editing =
          command.group() == CommandGroup.EDIT || command.group() == CommandGroup.EDITOR;
      if (editing && !command.check() && !MENU_ONLY.contains(command)) {
        assertFalse(keymap.keysText(command).isEmpty(), command.name());
      }
    }
  }

  /** D4: IBus takes Ctrl+Shift+U on Linux; Option+Shift+Left and Right select words on macOS. */
  @Test
  void platformCollisionsLeaveTheirKeysOut() {
    for (boolean mac : new boolean[] {false, true}) {
      for (boolean linux : new boolean[] {false, true}) {
        assertEquals(List.of(), Keymap.defaults(mac, linux).duplicates(), mac + " " + linux);
      }
    }
    assertEquals("", Keymap.defaults(false, true).keysText(CommandId.UPPER_CASE));
    assertEquals("Ctrl+Shift+U", Keymap.defaults(false, false).keysText(CommandId.UPPER_CASE));
    assertEquals("Alt+Shift+Left", Keymap.defaults(false).keysText(CommandId.BLOCK_LEFT));
    assertEquals("Cmd+Option+Shift+Left", Keymap.defaults(true).keysText(CommandId.BLOCK_LEFT));
    assertTrue(
        Keymap.defaults(true).keysText(CommandId.SELECT_WORD_LEFT).contains("Option+Shift+Left"));
  }

  /**
   * Add Caret avoids Ctrl+Alt+Up and Down (workspace switching on Linux) and macOS's block keys.
   */
  @Test
  void addCaretKeys() {
    for (boolean linux : new boolean[] {false, true}) {
      Keymap keymap = Keymap.defaults(false, linux);
      assertEquals("Ctrl+Shift+Up", keymap.keysText(CommandId.ADD_CARET_ABOVE));
      assertEquals("Ctrl+Shift+Down", keymap.keysText(CommandId.ADD_CARET_BELOW));
      assertNull(
          keymap.editorCommand(
              new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT | KeyStroke.SHIFT, KeyStroke.UP)));
    }
    Keymap mac = Keymap.defaults(true);
    assertEquals("Ctrl+Shift+Up", mac.keysText(CommandId.ADD_CARET_ABOVE));
    assertEquals(
        CommandId.ADD_CARET_BELOW,
        mac.editorCommand(new KeyStroke(KeyStroke.CONTROL | KeyStroke.SHIFT, KeyStroke.DOWN)));
    assertEquals(
        CommandId.BLOCK_UP,
        mac.editorCommand(
            new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT | KeyStroke.SHIFT, KeyStroke.UP)));
  }

  /**
   * Focus Next and Previous Region are the window keys F6 and Shift+F6 on every platform, so their
   * menu items show them, and no other command holds either; Focus Other View has no key.
   */
  @Test
  void focusRegionsTakeF6AndShiftF6AndCollideWithNothing() {
    KeyStroke f6 = new KeyStroke(0, KeyStroke.F1 + 5);
    KeyStroke shiftF6 = new KeyStroke(KeyStroke.SHIFT, KeyStroke.F1 + 5);
    for (boolean mac : new boolean[] {false, true}) {
      for (boolean linux : new boolean[] {false, true}) {
        Keymap keymap = Keymap.defaults(mac, linux);
        assertEquals(f6, keymap.accelerator(CommandId.FOCUS_NEXT_REGION));
        assertEquals(shiftF6, keymap.accelerator(CommandId.FOCUS_PREVIOUS_REGION));
        assertEquals("F6", keymap.keysText(CommandId.FOCUS_NEXT_REGION));
        assertEquals("Shift+F6", keymap.keysText(CommandId.FOCUS_PREVIOUS_REGION));
        assertNull(keymap.holder(f6, CommandId.FOCUS_NEXT_REGION));
        assertNull(keymap.holder(shiftF6, CommandId.FOCUS_PREVIOUS_REGION));
        assertEquals("", keymap.keysText(CommandId.FOCUS_OTHER_VIEW));
      }
    }
  }

  /**
   * Quick Open is Mod+P beside the palette's Mod+Shift+P, Switch Document Mod+Shift+O. Go Back and
   * Go Forward are window keys: Alt+Left and Alt+Right, which no editor key uses off macOS, and
   * Control+Command+Left and Right on macOS, where Option+Left and Right move by word.
   */
  @Test
  void quickOpenAndHistoryKeys() {
    for (boolean mac : new boolean[] {false, true}) {
      for (boolean linux : new boolean[] {false, true}) {
        Keymap keymap = Keymap.defaults(mac, linux);
        assertEquals(List.of(), keymap.duplicates(), mac + " " + linux);
        assertEquals(
            KeyStroke.of(KeyStroke.PRIMARY, 'p'), keymap.accelerator(CommandId.QUICK_OPEN));
        assertEquals(
            KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, 'o'),
            keymap.accelerator(CommandId.SWITCH_DOCUMENT));
        int back = mac ? KeyStroke.CONTROL | KeyStroke.PRIMARY : KeyStroke.ALT;
        assertEquals(new KeyStroke(back, KeyStroke.LEFT), keymap.accelerator(CommandId.GO_BACK));
        assertEquals(
            new KeyStroke(back, KeyStroke.RIGHT), keymap.accelerator(CommandId.GO_FORWARD));
        assertNull(keymap.editorCommand(new KeyStroke(back, KeyStroke.LEFT)));
      }
    }
    assertEquals("Ctrl+P", Keymap.defaults(false).keysText(CommandId.QUICK_OPEN));
    assertEquals("Alt+Left", Keymap.defaults(false).keysText(CommandId.GO_BACK));
  }

  /**
   * Edit Bookmark Comment takes Mod+Shift+F2 beside the other bookmark keys: no default of GNOME,
   * KDE, Windows or macOS uses it, unlike Alt+F2 (GNOME and KDE run dialogs) and Ctrl+F2 (macOS
   * menu bar focus).
   */
  /**
   * Select Line and Transpose take Control on macOS, where Command+L is Go to Line; Delete Word
   * takes Option there; Expand Selection and Toggle Block Comment avoid keys macOS takes; Undo and
   * Redo Selection, Title Case and Swap Case have no key.
   */
  @Test
  void selectionAndWordCommandKeysPerPlatform() {
    Keymap other = Keymap.defaults(false, false);
    Keymap mac = Keymap.defaults(true, false);
    String[][] expected = {
      {"SELECT_ALL_OCCURRENCES", "Alt+Enter", "Option+Enter"},
      {"SKIP_OCCURRENCE", "Ctrl+K", "Cmd+K"},
      {"EXPAND_SELECTION", "Ctrl+Shift+Space", "Ctrl+Cmd+Shift+Right"},
      {"TOGGLE_BLOCK_COMMENT", "Ctrl+Shift+/", "Cmd+Option+/"},
      {"SELECT_LINE", "Ctrl+L", "Ctrl+L"},
      {"TRANSPOSE", "Ctrl+T", "Ctrl+T"},
      {"DELETE_WORD_BACK", "Ctrl+Backspace", "Option+Backspace"},
      {"DELETE_WORD_FORWARD", "Ctrl+Delete", "Option+Delete"},
      {"UNDO_SELECTION", "", ""},
      {"REDO_SELECTION", "", ""},
      {"TITLE_CASE", "", ""},
      {"SWAP_CASE", "", ""}
    };
    for (String[] row : expected) {
      CommandId command = CommandId.valueOf(row[0]);
      assertEquals(row[1], other.keysText(command), row[0]);
      assertEquals(row[1], Keymap.defaults(false, true).keysText(command), row[0]);
      assertEquals(row[2], mac.keysText(command), row[0]);
    }
  }

  @Test
  void editBookmarkCommentTakesModShiftF2() {
    for (boolean mac : new boolean[] {false, true}) {
      for (boolean linux : new boolean[] {false, true}) {
        Keymap keymap = Keymap.defaults(mac, linux);
        KeyStroke stroke = new KeyStroke(KeyStroke.PRIMARY | KeyStroke.SHIFT, KeyStroke.F1 + 1);
        assertEquals(CommandId.EDIT_BOOKMARK_COMMENT, keymap.editorCommand(stroke));
        assertNull(keymap.editorCommand(new KeyStroke(KeyStroke.ALT, KeyStroke.F1 + 1)));
        if (mac) {
          assertNull(keymap.editorCommand(new KeyStroke(KeyStroke.CONTROL, KeyStroke.F1 + 1)));
        }
      }
    }
    assertEquals("Ctrl+Shift+F2", Keymap.defaults(false).keysText(CommandId.EDIT_BOOKMARK_COMMENT));
    assertEquals("Cmd+Shift+F2", Keymap.defaults(true).keysText(CommandId.EDIT_BOOKMARK_COMMENT));
  }

  @Test
  void aStrokeRoundTripsItsStoredForm() {
    for (Binding binding : Keymap.defaults(true, false).bindings()) {
      assertEquals(binding.stroke(), KeyStroke.parse(binding.stroke().stored()));
    }
    assertEquals(
        new KeyStroke(KeyStroke.PRIMARY | KeyStroke.SHIFT, 'k'), KeyStroke.parse("Mod+Shift+K"));
    assertEquals(new KeyStroke(KeyStroke.PRIMARY, '+'), KeyStroke.parse("Mod++"));
    assertEquals(
        new KeyStroke(KeyStroke.CONTROL, KeyStroke.F1 + 11), KeyStroke.parse("Control+F12"));
    assertNull(KeyStroke.parse("Mod+Nothing"));
    assertNull(KeyStroke.parse("F13"));
    assertNull(KeyStroke.parse(""));
  }

  @Test
  void onlyAPlainPrintableKeyOrSpaceTypes() {
    assertTrue(new KeyStroke(0, 'k').types());
    assertTrue(new KeyStroke(KeyStroke.SHIFT, 'k').types());
    assertTrue(new KeyStroke(0, KeyStroke.SPACE).types());
    assertFalse(new KeyStroke(KeyStroke.ALT, 'k').types());
    assertFalse(new KeyStroke(0, KeyStroke.F1).types());
  }

  @Test
  void overridesReplaceACommandsKeysAndKeepItsScope() {
    Keymap defaults = Keymap.defaults(false);
    KeyStroke k = new KeyStroke(KeyStroke.PRIMARY | KeyStroke.ALT, 'k');
    Keymap keymap =
        defaults.withOverrides(
            ShortcutOverrides.NONE
                .with(CommandId.FIND, List.of(k))
                .with(CommandId.COPY, List.of(new KeyStroke(KeyStroke.ALT, 'c')))
                .with(CommandId.SAVE, List.of()));
    assertEquals(k, keymap.accelerator(CommandId.FIND));
    assertEquals("Ctrl+Alt+K", keymap.keysText(CommandId.FIND));
    assertEquals(CommandId.COPY, keymap.editorCommand(new KeyStroke(KeyStroke.ALT, 'c')));
    assertNull(keymap.accelerator(CommandId.COPY));
    assertEquals("", keymap.keysText(CommandId.SAVE));
    assertNull(keymap.holder(new KeyStroke(KeyStroke.PRIMARY, 's'), CommandId.FIND));
  }

  @Test
  void compareCommandsHaveNoDefaultKeyAndTakeOneAsWindowCommands() {
    Keymap defaults = Keymap.defaults(false);
    assertEquals("", defaults.keysText(CommandId.COMPARE_DOCUMENTS));
    assertEquals("", defaults.keysText(CommandId.COMPARE_WITH_DISK));
    KeyStroke f7 = new KeyStroke(0, KeyStroke.F1 + 6);
    Keymap keymap =
        defaults.withOverrides(
            ShortcutOverrides.NONE.with(CommandId.COMPARE_WITH_DISK, List.of(f7)));
    assertEquals(f7, keymap.accelerator(CommandId.COMPARE_WITH_DISK));
  }

  @Test
  void aSharedKeyIsReportedInTheConflictsAndTheReference() {
    Keymap defaults = Keymap.defaults(false);
    assertTrue(defaults.conflicts().isEmpty());
    assertFalse(defaults.reference().contains("Conflicts"));
    KeyStroke save = new KeyStroke(KeyStroke.PRIMARY, 's');
    assertEquals(CommandId.SAVE, defaults.holder(save, CommandId.FIND));
    Keymap keymap =
        defaults.withOverrides(ShortcutOverrides.NONE.with(CommandId.FIND, List.of(save)));
    assertEquals(List.of("Ctrl+S: Save, Find"), keymap.conflicts());
    assertTrue(keymap.reference().contains("Conflicts\n  Ctrl+S: Save, Find\n"));
  }

  @Test
  void overridesParseAndRefuseWhatCannotBeBound() {
    List<String> refused = new ArrayList<String>();
    ShortcutOverrides overrides =
        ShortcutOverrides.parse(
            Map.of(
                "shortcut.FIND", "Mod+K Alt+K",
                "shortcut.SAVE", "",
                "shortcut.COPY", "k",
                "shortcut.CUT", "Mod+Nope",
                "shortcut.GONE", "Mod+K"),
            refused);
    assertEquals(2, overrides.strokes(CommandId.FIND).size());
    assertEquals(List.of(), overrides.strokes(CommandId.SAVE));
    assertNull(overrides.strokes(CommandId.COPY));
    assertEquals(2, refused.size());
    assertEquals("Mod+K Alt+K", overrides.keys().get("shortcut.FIND"));
    assertEquals(overrides, ShortcutOverrides.parse(overrides.keys(), new ArrayList<String>()));
  }

  /** The workspace browser handles plain Delete and F2 itself; a window binding would take them. */
  @Test
  void noDefaultWindowBindingTakesPlainDeleteOrF2() {
    KeyStroke delete = new KeyStroke(0, KeyStroke.DELETE);
    KeyStroke f2 = new KeyStroke(0, KeyStroke.F1 + 1);
    for (boolean mac : new boolean[] {false, true}) {
      for (Binding binding : Keymap.defaults(mac).bindings()) {
        if (binding.scope() == Binding.Scope.WINDOW) {
          assertFalse(binding.stroke().equals(delete), binding.toString());
          assertFalse(binding.stroke().equals(f2), binding.toString());
        }
      }
    }
  }

  /**
   * Exit is a window key off macOS, held by no other default on Linux or Windows; macOS leaves Quit
   * to the application menu. The macOS menu items of Find Next and Find Previous show Command+G.
   */
  @Test
  void exitAndMacFindKeys() {
    KeyStroke q = KeyStroke.of(KeyStroke.PRIMARY, 'q');
    for (boolean linux : new boolean[] {false, true}) {
      Keymap keymap = Keymap.defaults(false, linux);
      assertEquals(q, keymap.accelerator(CommandId.QUIT));
      assertNull(keymap.holder(q, CommandId.QUIT));
      assertEquals(List.of(), keymap.duplicates());
    }
    Keymap mac = Keymap.defaults(true);
    assertEquals("", mac.keysText(CommandId.QUIT));
    assertNull(mac.holder(q, CommandId.QUIT));
    assertEquals("Cmd+G", mac.menuKeyText(CommandId.FIND_NEXT));
    assertEquals("Cmd+Shift+G", mac.menuKeyText(CommandId.FIND_PREVIOUS));
    assertEquals("Cmd+G, F3", mac.keysText(CommandId.FIND_NEXT));
    assertEquals(CommandId.FIND_NEXT, mac.windowCommand(new KeyStroke(0, KeyStroke.F1 + 2)));
  }

  /**
   * Windows delivers AltGr as Ctrl+Alt, so a Ctrl+Alt key fires while a user types the AltGr char
   * of that key. Fold All and Unfold All take Alt off macOS, and Save All has no key there; no
   * default binding off macOS holds Ctrl+Alt.
   */
  @Test
  void foldAllKeysAvoidAltGr() {
    for (boolean linux : new boolean[] {false, true}) {
      Keymap keymap = Keymap.defaults(false, linux);
      assertEquals("Alt+[", keymap.keysText(CommandId.FOLD_ALL));
      assertEquals("Alt+]", keymap.keysText(CommandId.UNFOLD_ALL));
      List<String> ctrlAlt = new ArrayList<String>();
      for (Binding binding : keymap.bindings()) {
        int modifiers = binding.stroke().modifiers();
        if ((modifiers & KeyStroke.PRIMARY) != 0 && (modifiers & KeyStroke.ALT) != 0) {
          ctrlAlt.add(binding.text(false));
        }
      }
      assertEquals(List.of(), ctrlAlt);
      assertEquals("", keymap.keysText(CommandId.SAVE_ALL));
    }
    Keymap mac = Keymap.defaults(true);
    assertEquals("Cmd+Option+[", mac.keysText(CommandId.FOLD_ALL));
    assertEquals("Cmd+Option+]", mac.keysText(CommandId.UNFOLD_ALL));
  }

  @Test
  void fullScreenTakesThePlatformKey() {
    KeyStroke f11 = new KeyStroke(0, KeyStroke.F1 + 10);
    assertEquals(f11, Keymap.defaults(false, true).accelerator(CommandId.FULL_SCREEN));
    assertEquals("F11", Keymap.defaults(false).keysText(CommandId.FULL_SCREEN));
    Keymap mac = Keymap.defaults(true);
    assertEquals(
        new KeyStroke(KeyStroke.CONTROL | KeyStroke.PRIMARY, 'f'),
        mac.accelerator(CommandId.FULL_SCREEN));
    assertEquals("Ctrl+Cmd+F", mac.keysText(CommandId.FULL_SCREEN));
  }

  /** Minimize takes Cmd+M on macOS beside Cycle Markdown View's Cmd+Shift+M, without a conflict. */
  @Test
  void minimizeTakesCmdMOnMacosOnly() {
    Keymap mac = Keymap.defaults(true);
    assertEquals(KeyStroke.of(KeyStroke.PRIMARY, 'm'), mac.accelerator(CommandId.MINIMIZE));
    assertEquals("Cmd+M", mac.keysText(CommandId.MINIMIZE));
    assertEquals(
        KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, 'm'),
        mac.accelerator(CommandId.MARKDOWN_CYCLE));
    assertEquals(List.of(), mac.conflicts());
    for (boolean linux : new boolean[] {false, true}) {
      assertEquals(List.of(), Keymap.defaults(false, linux).strokes(CommandId.MINIMIZE));
    }
  }

  @Test
  void zoomWindowHasNoKey() {
    for (boolean mac : new boolean[] {false, true}) {
      assertEquals(List.of(), Keymap.defaults(mac).strokes(CommandId.ZOOM_WINDOW));
    }
  }

  /**
   * Cycle Markdown View's key is its menu item's accelerator; the modes have no default key, and a
   * saved key for one still binds it.
   */
  @Test
  void cycleMarkdownViewIsAnAcceleratorAndTheModesHaveNoKey() {
    KeyStroke m = KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, 'm');
    for (boolean mac : new boolean[] {false, true}) {
      Keymap keymap = Keymap.defaults(mac);
      assertEquals(List.of(m), keymap.strokes(CommandId.MARKDOWN_CYCLE));
      assertEquals(m, keymap.accelerator(CommandId.MARKDOWN_CYCLE));
      assertNull(keymap.windowCommand(m));
      assertNull(keymap.editorCommand(m));
      for (CommandId mode :
          List.of(
              CommandId.MARKDOWN_SOURCE, CommandId.MARKDOWN_SPLIT, CommandId.MARKDOWN_PREVIEW)) {
        assertEquals("", keymap.keysText(mode));
      }
    }
    assertEquals("Ctrl+Shift+M", Keymap.defaults(false).keysText(CommandId.MARKDOWN_CYCLE));
    assertEquals("Cmd+Shift+M", Keymap.defaults(true).keysText(CommandId.MARKDOWN_CYCLE));
    List<String> refused = new ArrayList<String>();
    ShortcutOverrides saved =
        ShortcutOverrides.parse(Map.of("shortcut.MARKDOWN_SPLIT", "Mod+Shift+2"), refused);
    assertEquals(List.of(), refused);
    Keymap keymap = Keymap.defaults(false).withOverrides(saved);
    assertEquals(
        KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, '2'),
        keymap.accelerator(CommandId.MARKDOWN_SPLIT));
  }

  @Test
  void recordAndPlayTakeModShiftRAndE() {
    for (Keymap keymap :
        new Keymap[] {
          Keymap.defaults(false, true), Keymap.defaults(false), Keymap.defaults(true)
        }) {
      assertEquals(
          KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, 'r'),
          keymap.accelerator(CommandId.RECORD_MACRO));
      assertEquals(
          KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, 'e'),
          keymap.accelerator(CommandId.PLAY_RECORDED_MACRO));
      assertEquals("", keymap.keysText(CommandId.MANAGE_MACROS));
    }
  }

  /**
   * A saved macro's key is a window key and its menu item's accelerator; a binding holding the same
   * key keeps it. A macro key off macOS refuses Ctrl+Alt, which Windows sends for AltGr.
   */
  @Test
  void macroKeysRunFromTheWindowAndAvoidBindingsAndAltGr() {
    KeyStroke one = KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, '1');
    KeyStroke copy = KeyStroke.of(KeyStroke.PRIMARY, 'c');
    Keymap keymap =
        Keymap.defaults(false)
            .withMacroKeys(
                new MacroKeys(
                    List.of(
                        new MacroKeys.Entry("Wrap", one),
                        new MacroKeys.Entry("Clash", copy),
                        new MacroKeys.Entry("Again", one),
                        new MacroKeys.Entry("Plain", null),
                        new MacroKeys.Entry("Typed", KeyStroke.of(0, 'q')))));
    assertEquals(KeyTarget.macro("Wrap"), keymap.macros().windowBindingTarget(one));
    assertNull(keymap.macros().windowTarget(one));
    assertNull(keymap.editorCommand(one));
    assertEquals(one, keymap.macros().accelerator("Wrap"));
    assertNull(keymap.macros().accelerator("Again"));
    assertNull(keymap.macros().accelerator("Clash"));
    assertNull(keymap.macros().accelerator("Plain"));
    assertNull(keymap.macros().accelerator("Typed"));
    assertNull(keymap.macros().windowBindingTarget(KeyStroke.of(0, 'q')));
    assertNull(keymap.macros().macro(copy));
    assertEquals(
        List.of("Ctrl+C: Copy, Macros: Clash", "Ctrl+Shift+1: Macros: Wrap, Macros: Again"),
        keymap.conflicts());
    assertTrue(keymap.reference("wrap").contains("Macros\n  Macros: Wrap\tCtrl+Shift+1"));
    assertEquals(
        UiText.MACRO_KEY_ALTGR.format("Ctrl+Alt+K"),
        keymap.macros().keyProblem(KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.ALT, 'k'), "Wrap"));
    assertNull(
        Keymap.defaults(true)
            .macros()
            .keyProblem(KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.ALT, 'k'), "Wrap"));
    assertNull(
        keymap.macros().keyProblem(KeyStroke.of(KeyStroke.PRIMARY | KeyStroke.SHIFT, '2'), "Wrap"));
    assertEquals(
        UiText.PREFERENCES_KEY_TAKEN.format("Ctrl+Shift+1", "Macros: Wrap"),
        keymap.macros().keyProblem(one, "Other"));
    assertEquals(
        UiText.PREFERENCES_KEY_TAKEN.format("Ctrl+C", CommandId.COPY.title()),
        keymap.macros().keyProblem(copy, "Other"));
    assertEquals(
        UiText.PREFERENCES_KEY_TYPES.format("Shift+A"),
        keymap.macros().keyProblem(KeyStroke.of(KeyStroke.SHIFT, 'a'), "Other"));
    Keymap overridden = keymap.withOverrides(ShortcutOverrides.NONE);
    assertEquals(keymap.macros().keys(), overridden.macros().keys());
  }
}
