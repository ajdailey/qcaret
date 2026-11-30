package io.github.ajdailey.qcaret.app.about;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.MenuTable;
import io.github.ajdailey.qcaret.app.command.ShortcutOverrides;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** Tip text takes each command's first key from the keymap in use, or none. */
class TipListTest {
  private static int indexOf(UiText text) {
    for (int i = 0; i < TipList.size(); i++) {
      if (TipList.tip(i).text() == text) {
        return i;
      }
    }
    throw new AssertionError(text.name());
  }

  @Test
  void theKeyFollowsThePlatform() {
    int quickOpen = indexOf(UiText.TIP_QUICK_OPEN);
    assertTrue(
        TipList.text(quickOpen, Keymap.defaults(false, true))
            .startsWith("File > Quick Open (Ctrl+P) finds"));
    assertTrue(
        TipList.text(quickOpen, Keymap.defaults(false, false))
            .startsWith("File > Quick Open (Ctrl+P) finds"));
    assertTrue(
        TipList.text(quickOpen, Keymap.defaults(true, false))
            .startsWith("File > Quick Open (Cmd+P) finds"));
    int goToSymbol = indexOf(UiText.TIP_GO_TO_SYMBOL);
    assertTrue(
        TipList.text(goToSymbol, Keymap.defaults(true, false))
            .startsWith("Search > Go to Symbol (Cmd+R) lists"));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_FOCUS_REGION), Keymap.defaults(false, true))
            .startsWith("Window > Focus Next Region (F6) moves"));
  }

  @Test
  void theFullScreenTipNamesEachPlatformsKey() {
    int fullScreen = indexOf(UiText.TIP_FULL_SCREEN);
    assertTrue(
        TipList.text(fullScreen, Keymap.defaults(false, true))
            .startsWith("View > Full Screen (F11) fills"));
    Keymap mac = Keymap.defaults(true, false);
    assertTrue(
        TipList.text(fullScreen, mac)
            .startsWith("View > Full Screen (" + mac.menuKeyText(CommandId.FULL_SCREEN) + ") "));
    assertFalse(mac.menuKeyText(CommandId.FULL_SCREEN).contains("F11"));
  }

  @Test
  void theMarkdownTipsNameTheirMenuPathsAndKeys() {
    Keymap linux = Keymap.defaults(false, true);
    Keymap mac = Keymap.defaults(true, false);
    assertTrue(
        TipList.text(indexOf(UiText.TIP_MARKDOWN_CYCLE), linux)
            .startsWith("View > Markdown View > Cycle Markdown View (Ctrl+Shift+M) steps"));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_MARKDOWN_CYCLE), mac)
            .startsWith(
                "View > Markdown View > Cycle Markdown View ("
                    + mac.menuKeyText(CommandId.MARKDOWN_CYCLE)
                    + ") steps"));
    assertTrue(mac.menuKeyText(CommandId.MARKDOWN_CYCLE).startsWith("Cmd+"));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_MARKDOWN_OUTLINE), linux)
            .startsWith("View > Markdown View > Outline lists"));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_EXPORT_HTML), linux)
            .startsWith("File > Export as HTML writes"));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_PRINT_MARKDOWN), linux)
            .startsWith("File > Print Rendered Markdown prints"));
  }

  @Test
  void anUnboundCommandsTipHasNoKey() {
    Keymap keymap = Keymap.defaults(false, true);
    assertEquals("", keymap.menuKeyText(CommandId.ALWAYS_ON_TOP));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_ALWAYS_ON_TOP), keymap)
            .startsWith("View > Always on Top keeps"));
    for (int i = 0; i < TipList.size(); i++) {
      String text = TipList.text(i, keymap);
      assertFalse(text.contains("()"), text);
      assertFalse(text.contains("%"), text);
      assertFalse(text.contains("  "), text);
    }
  }

  @Test
  void theUsersKeysReplaceTheDefaults() {
    List<String> refused = new ArrayList<String>();
    Keymap keymap =
        Keymap.defaults(false, true)
            .withOverrides(
                ShortcutOverrides.parse(
                    Map.of(
                        ShortcutOverrides.PREFIX + CommandId.QUICK_OPEN.name(),
                        "Mod+Alt+K",
                        ShortcutOverrides.PREFIX + CommandId.GO_TO_SYMBOL.name(),
                        ""),
                    refused));
    assertEquals(List.of(), refused);
    assertTrue(
        TipList.text(indexOf(UiText.TIP_QUICK_OPEN), keymap)
            .startsWith("File > Quick Open (Ctrl+Alt+K) finds"));
    assertTrue(
        TipList.text(indexOf(UiText.TIP_GO_TO_SYMBOL), keymap)
            .startsWith("Search > Go to Symbol lists"));
  }

  @Test
  void anyIndexNamesATip() {
    Keymap keymap = Keymap.defaults(false, true);
    assertEquals(TipList.text(0, keymap), TipList.text(TipList.size(), keymap));
    assertEquals(TipList.text(TipList.size() - 1, keymap), TipList.text(-1, keymap));
  }

  @Test
  void everyTipIsDistinct() {
    Set<UiText> texts = new HashSet<UiText>();
    for (int i = 0; i < TipList.size(); i++) {
      TipList.Tip tip = TipList.tip(i);
      assertTrue(texts.add(tip.text()), tip.text().name());
      assertTrue(tip.text().name().startsWith("TIP_"), tip.text().name());
    }
    assertTrue(TipList.size() >= 30, "tips: " + TipList.size());
  }

  /** Returns the command's menu-bar path, such as {@code View > Compare > Compare Documents}. */
  private static String menuPath(CommandId command) {
    String path = command.group().title() + " > ";
    if (command.submenu() != null) {
      path += command.submenu().replace("&", "") + " > ";
    }
    return path + command.title();
  }

  @Test
  void everyTipNamesItsCommandsMenuPathBeforeTheKey() {
    for (int i = 0; i < TipList.size(); i++) {
      TipList.Tip tip = TipList.tip(i);
      if (tip.command() == null) {
        continue;
      }
      assertTrue(
          MenuTable.commands(tip.command().group(), Set.of()).contains(tip.command()),
          tip.text().name());
      String named =
          MenuTable.APP_MENU_COMMANDS.contains(tip.command())
              ? tip.command().title()
              : menuPath(tip.command());
      assertTrue(tip.text().text().contains(named + "%s"), tip.text().name() + " names " + named);
    }
  }

  @Test
  void everyMenuPathInATipResolves() {
    List<String> menus = new ArrayList<String>();
    List<String> paths = new ArrayList<String>();
    for (CommandGroup group : CommandGroup.values()) {
      if (group.menu()) {
        menus.add(group.title() + " > ");
        for (CommandId command : MenuTable.commands(group, Set.of())) {
          paths.add(menuPath(command));
        }
      }
    }
    int named = 0;
    int withMenuCommand = 0;
    for (int i = 0; i < TipList.size(); i++) {
      CommandId command = TipList.tip(i).command();
      if (command != null && !MenuTable.APP_MENU_COMMANDS.contains(command)) {
        withMenuCommand++;
      }
      String text = TipList.tip(i).text().text();
      int at = 0;
      while (at < text.length()) {
        int end = at + 1;
        if (startsMenuPath(text, at, menus)) {
          end = resolvedEnd(text, at, paths);
          assertTrue(end > at, TipList.tip(i).text().name() + ": " + text.substring(at));
          named++;
        }
        at = end;
      }
    }
    assertTrue(named >= withMenuCommand, "paths: " + named);
  }

  private static boolean startsMenuPath(String text, int at, List<String> menus) {
    if (at > 0 && Character.isLetter(text.charAt(at - 1))) {
      return false;
    }
    for (String menu : menus) {
      if (text.startsWith(menu, at)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Returns the end of the longest menu path at {@code at} that ends the name: the text ends there
   * or goes on with neither a letter nor a space and a capitalized word, so {@code File > Open}
   * does not resolve {@code File > Open Bytes}.
   */
  private static int resolvedEnd(String text, int at, List<String> paths) {
    int best = -1;
    for (String path : paths) {
      int end = at + path.length();
      if (text.startsWith(path, at) && endsName(text, end)) {
        best = Math.max(best, end);
      }
    }
    return best;
  }

  private static boolean endsName(String text, int end) {
    if (end == text.length()) {
      return true;
    }
    char next = text.charAt(end);
    if (Character.isLetter(next)) {
      return false;
    }
    return next != ' ' || end + 1 == text.length() || !Character.isUpperCase(text.charAt(end + 1));
  }
}
