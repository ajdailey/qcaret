package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Fuzzy;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.MacroKeys;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.PaletteEntry;
import io.github.ajdailey.qcaret.app.view.PaletteInput;
import java.util.ArrayList;
import java.util.List;

/**
 * The command palette: every menu command and each saved macro as {@code Macros: <name>}, filtered
 * with {@link Fuzzy} on its title and then on its menu and title: best score first, then enabled
 * before disabled, then menu order. A row shows the command's keys and whether {@link
 * CommandStates} enables it; only an enabled command runs. Confined to the UI thread.
 */
final class CommandPalette implements PaletteInput {
  private final ApplicationController application;
  private final CommandStates states;
  private final Keymap keymap;

  CommandPalette(ApplicationController application, Keymap keymap) {
    this.application = application;
    this.states = new CommandStates(application);
    this.keymap = keymap;
  }

  @Override
  public List<PaletteEntry> filter(String query) {
    List<PaletteEntry> entries = new ArrayList<PaletteEntry>();
    List<Integer> scores = new ArrayList<Integer>();
    for (CommandGroup group : CommandGroup.values()) {
      if (!group.menu()) {
        continue;
      }
      for (CommandId command : CommandId.values()) {
        if (command.group() != group || command == CommandId.COMMAND_PALETTE) {
          continue;
        }
        String title = command.qualifiedTitle();
        int score = Fuzzy.score(query, title);
        if (score < 0) {
          score = Fuzzy.score(query, group.title() + " " + title);
        }
        if (score < 0) {
          continue;
        }
        boolean enabled = states.enabled(command);
        int at = 0;
        while (at < entries.size()
            && before(scores.get(at), entries.get(at).enabled(), score, enabled)) {
          at++;
        }
        scores.add(at, score);
        entries.add(
            at,
            new PaletteEntry(
                command, title, group.title(), keymap.keysText(command), enabled, null));
      }
      if (group == CommandGroup.MACROS) {
        macroRows(query, entries, scores);
      }
    }
    return entries;
  }

  /** Adds the saved macros that match a query, each after the rows {@link #before} it. */
  private void macroRows(String query, List<PaletteEntry> entries, List<Integer> scores) {
    boolean enabled = states.savedMacroEnabled();
    String group = CommandGroup.MACROS.title();
    for (MacroKeys.Entry macro : keymap.macros().keys().entries()) {
      String title = UiText.MACRO_ROW.format(macro.name());
      int score = Fuzzy.score(query, title);
      if (score < 0) {
        continue;
      }
      int at = 0;
      while (at < entries.size()
          && before(scores.get(at), entries.get(at).enabled(), score, enabled)) {
        at++;
      }
      scores.add(at, score);
      entries.add(
          at,
          new PaletteEntry(
              null, title, group, keymap.macros().keyText(macro.name()), enabled, macro.name()));
    }
  }

  /** True when a listed row with {@code score} and {@code enabled} sorts before a new one. */
  private static boolean before(int score, boolean enabled, int newScore, boolean newEnabled) {
    return score > newScore || (score == newScore && (enabled || !newEnabled));
  }

  @Override
  public void runMacro(String name) {
    if (states.savedMacroEnabled()) {
      application.runMacro(name);
    }
  }

  @Override
  public void run(CommandId command) {
    if (states.enabled(command)) {
      application.execute(command);
    }
  }
}
