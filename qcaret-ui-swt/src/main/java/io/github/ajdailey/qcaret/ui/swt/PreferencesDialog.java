package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.MacroKeys;
import io.github.ajdailey.qcaret.app.command.ShortcutAdd;
import io.github.ajdailey.qcaret.app.command.ShortcutOverrides;
import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.EditorSchemes;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.AppearanceChoices;
import io.github.ajdailey.qcaret.app.view.PreferencesForm;
import io.github.ajdailey.qcaret.app.view.PreferencesInput;
import io.github.ajdailey.qcaret.core.hex.HexRows;
import io.github.ajdailey.qcaret.core.text.TextEncoding;
import io.github.ajdailey.qcaret.ui.swt.editor.SwtKeys;
import io.github.ajdailey.qcaret.ui.swt.platform.DialogTabs;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import io.github.ajdailey.qcaret.ui.swt.platform.WindowPlacement;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.TableColumn;
import org.eclipse.swt.widgets.TableItem;
import org.eclipse.swt.widgets.Text;

/**
 * Tools > Preferences: one tab per {@link PreferencesForm.Group}. OK and Apply hand the fields to
 * the {@link PreferencesInput}; a refused field shows its message above the buttons, selects its
 * tab and keeps the dialog open. Restore Defaults fills every tab and changes nothing until OK or
 * Apply. Clear History asks, then clears the saved search histories and HyperSearch's last run at
 * once, whatever OK, Apply or Cancel do afterwards. The Shortcuts tab edits overrides on top of the
 * default keymap: the key field records one stroke, a menu key included ({@link KeyCapture}), Add
 * refuses a stroke that types or that another command holds, Default Keys returns the selected
 * command to its defaults and Restore All Defaults drops every override. The theme files in Editor
 * colors and the font family list fill when a worker has listed them. Modeless; it returns at once.
 */
final class PreferencesDialog {
  private static final ThemeMode[] THEMES = {ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.SYSTEM};

  /** {@code editor.newLineEnding} values, in the list's order. */
  private static final String[] LINE_ENDINGS = {"lf", "crlf", "platform"};

  private static final String[] RENDERERS = {"basic", "browser"};
  private static final String[] OPEN_MODES = {"source", "split", "preview"};

  private final Shell shell;
  private final PreferencesInput input;
  private final FileChoosers choosers;
  private final List<CommandId> rows = new ArrayList<CommandId>();
  private final DialogTabs folder;
  private final Label message;
  private Text completionChars;
  private Button autoClose;
  private Text tabWidth;
  private Button insertSpaces;
  private Text rightMargin;
  private Text dateFormat;
  private Button editorConfig;
  private Button modelines;
  private Text maxHighlightLineChars;
  private Text pollSeconds;
  private Button autoReloadClean;
  private Text recoveryIntervalSeconds;
  private Text recoveryKeepDays;
  private Button sessionSnapshot;
  private Button sessionRestore;
  private Button strictJson;
  private Button closeWindowWithLastTab;
  private Button closeShowsLastUsed;
  private Text backupDays;
  private Text searchMaxLineChars;
  private Text excludedDirectories;
  private Combo theme;
  private EditorColorsChoice editorColors;
  private Text fontSize;
  private Combo fontFamily;
  private Text filter;
  private Table commands;
  private org.eclipse.swt.widgets.List keys;
  private Text capture;
  private Label keyMessage;
  private KeyStroke captured;
  private ShortcutOverrides overrides;
  private Combo newLineEnding;
  private Combo newEncoding;
  private Combo previewRenderer;
  private Button syncScroll;
  private Combo openMode;
  private Combo bytesPerRow;
  private PreferencesViewTab view;
  private WorkspaceDefaultRow workspaceDefault;

  PreferencesDialog(Shell parent, PreferencesInput input, FileChoosers choosers) {
    this.input = input;
    this.choosers = choosers;
    shell = Dialogs.shell(parent, UiText.PREFERENCES_TITLE.text(), false);
    folder = Dialogs.tabs(shell);
    editor(tab(UiText.PREFERENCES_TAB_EDITOR));
    view = new PreferencesViewTab(tab(UiText.PREFERENCES_TAB_VIEW));
    files(tab(UiText.PREFERENCES_TAB_FILES));
    search(tab(UiText.PREFERENCES_TAB_SEARCH));
    appearance(tab(UiText.PREFERENCES_TAB_APPEARANCE));
    shortcuts(tab(UiText.PREFERENCES_TAB_SHORTCUTS));
    message = new Label(shell, SWT.WRAP);
    message.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    Composite buttons = Dialogs.buttonRow(shell, 1);
    Dialogs.button(
        buttons,
        UiText.BUTTON_RESTORE_DEFAULTS.text(),
        new Runnable() {
          @Override
          public void run() {
            restoreDefaults();
          }
        });
    Button ok =
        Dialogs.button(
            buttons,
            UiText.BUTTON_OK.text(),
            new Runnable() {
              @Override
              public void run() {
                if (apply()) {
                  shell.dispose();
                }
              }
            });
    Dialogs.button(buttons, UiText.BUTTON_CANCEL.text(), Dialogs.closer(shell));
    Dialogs.button(
        buttons,
        UiText.BUTTON_APPLY.text(),
        new Runnable() {
          @Override
          public void run() {
            apply();
          }
        });
    shell.setDefaultButton(ok);
    show(input.form());
    input.loadChoices(
        new Consumer<AppearanceChoices>() {
          @Override
          public void accept(AppearanceChoices choices) {
            if (!shell.isDisposed()) {
              editorColors.setFiles(choices.themeFiles());
              fillChoices(
                  fontFamily, EditorFonts.listed(shell.getDisplay(), choices.fontFamilies()));
            }
          }
        });
  }

  private Composite tab(UiText title) {
    Composite page = folder.add(title.text());
    GridLayout layout = new GridLayout(2, false);
    layout.marginWidth = 10;
    layout.marginHeight = 10;
    page.setLayout(layout);
    return page;
  }

  private static Text field(Composite page, UiText label) {
    new Label(page, SWT.NONE).setText(label.text());
    Text text = new Text(page, SWT.SINGLE | SWT.BORDER);
    GridData data = new GridData(SWT.FILL, SWT.CENTER, true, false);
    data.widthHint = 120;
    text.setLayoutData(data);
    return text;
  }

  private static Button check(Composite page, UiText label) {
    Button button = new Button(page, SWT.CHECK);
    button.setText(label.text());
    button.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
    return button;
  }

  private void editor(Composite page) {
    completionChars = field(page, UiText.PREFERENCES_COMPLETION_CHARS);
    autoClose = check(page, UiText.PREFERENCES_AUTO_CLOSE);
    maxHighlightLineChars = field(page, UiText.PREFERENCES_HIGHLIGHT_CHARS);
    tabWidth = field(page, UiText.PREFERENCES_TAB_WIDTH);
    insertSpaces = check(page, UiText.PREFERENCES_INSERT_SPACES);
    rightMargin = field(page, UiText.PREFERENCES_RIGHT_MARGIN);
    dateFormat = field(page, UiText.PREFERENCES_DATE_FORMAT);
    editorConfig = check(page, UiText.PREFERENCES_EDITOR_CONFIG);
    modelines = check(page, UiText.PREFERENCES_MODELINES);
    strictJson = check(page, UiText.PREFERENCES_STRICT_JSON);
    newLineEnding = list(page, UiText.PREFERENCES_NEW_LINE_ENDING);
    newLineEnding.add(UiText.PREFERENCES_LINE_ENDING_LF.text());
    newLineEnding.add(UiText.PREFERENCES_LINE_ENDING_CRLF.text());
    newLineEnding.add(UiText.PREFERENCES_LINE_ENDING_PLATFORM.text());
    newEncoding = list(page, UiText.PREFERENCES_NEW_ENCODING);
    for (String name : TextEncoding.MENU) {
      newEncoding.add(name);
    }
    new Label(page, SWT.NONE).setText(UiText.PREFERENCES_EDITOR_COLORS.text());
    editorColors = new EditorColorsChoice(page);
  }

  private void files(Composite page) {
    pollSeconds = field(page, UiText.PREFERENCES_POLL_SECONDS);
    autoReloadClean = check(page, UiText.PREFERENCES_AUTO_RELOAD);
    recoveryIntervalSeconds = field(page, UiText.PREFERENCES_RECOVERY_SECONDS);
    recoveryKeepDays = field(page, UiText.PREFERENCES_RECOVERY_DAYS);
    sessionSnapshot = check(page, UiText.PREFERENCES_SESSION_SNAPSHOT);
    sessionRestore = check(page, UiText.PREFERENCES_SESSION_RESTORE);
    closeWindowWithLastTab = check(page, UiText.PREFERENCES_CLOSE_WINDOW_WITH_LAST_TAB);
    closeShowsLastUsed = check(page, UiText.PREFERENCES_CLOSE_SHOWS_LAST_USED);
  }

  private void search(Composite page) {
    searchMaxLineChars = field(page, UiText.PREFERENCES_SEARCH_LINE_CHARS);
    backupDays = field(page, UiText.PREFERENCES_BACKUP_DAYS);
    excludedDirectories = field(page, UiText.PREFERENCES_EXCLUDED_DIRECTORIES);
    workspaceDefault = new WorkspaceDefaultRow(page, choosers, this::showMessage);
    Dialogs.button(
            page,
            UiText.BUTTON_CLEAR_HISTORY.text(),
            new Runnable() {
              @Override
              public void run() {
                askClearHistory();
              }
            })
        .setLayoutData(new GridData(SWT.BEGINNING, SWT.CENTER, false, false, 2, 1));
  }

  /** Opens the prompt before the histories are cleared. */
  ClearHistoryDialog askClearHistory() {
    ClearHistoryDialog prompt =
        new ClearHistoryDialog(
            shell,
            new Runnable() {
              @Override
              public void run() {
                input.clearHistory();
              }
            });
    prompt.open();
    return prompt;
  }

  private void appearance(Composite page) {
    new Label(page, SWT.NONE).setText(UiText.PREFERENCES_THEME.text());
    theme = Dialogs.combo(page, false);
    theme.add(UiText.PREFERENCES_THEME_LIGHT.text());
    theme.add(UiText.PREFERENCES_THEME_DARK.text());
    theme.add(UiText.PREFERENCES_THEME_SYSTEM.text());
    fontSize = field(page, UiText.PREFERENCES_FONT_SIZE);
    fontFamily =
        choice(page, UiText.PREFERENCES_FONT_FAMILY, UiText.PREFERENCES_FONT_FAMILY_DEFAULT);
    previewRenderer = list(page, UiText.PREFERENCES_PREVIEW_RENDERER);
    previewRenderer.add(UiText.PREVIEW_RENDERER_BASIC.text());
    previewRenderer.add(UiText.PREVIEW_RENDERER_BROWSER.text());
    syncScroll = check(page, UiText.PREFERENCES_MARKDOWN_SYNC_SCROLL);
    openMode = list(page, UiText.PREFERENCES_MARKDOWN_OPEN_MODE);
    openMode.add(UiText.MARKDOWN_OPEN_SOURCE.text());
    openMode.add(UiText.MARKDOWN_OPEN_SPLIT.text());
    openMode.add(UiText.MARKDOWN_OPEN_PREVIEW.text());
    bytesPerRow = list(page, UiText.PREFERENCES_HEX_BYTES_PER_ROW);
    for (int width : HexRows.WIDTHS) {
      bytesPerRow.add(Integer.toString(width));
    }
  }

  private static Combo list(Composite page, UiText label) {
    new Label(page, SWT.NONE).setText(label.text());
    Combo combo = Dialogs.combo(page, false);
    combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    return combo;
  }

  /** Adds a list whose first entry stands for an empty value; a worker's list fills the rest. */
  private static Combo choice(Composite page, UiText label, UiText first) {
    new Label(page, SWT.NONE).setText(label.text());
    Combo combo = Dialogs.combo(page, false);
    combo.add(first.text());
    combo.select(0);
    combo.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    return combo;
  }

  /** Selects a value, adding it when the list lacks it, so an uninstalled family stays saved. */
  private static void selectChoice(Combo combo, String value) {
    if (value.isEmpty()) {
      combo.select(0);
      return;
    }
    if (combo.indexOf(value) < 0) {
      combo.add(value);
    }
    combo.select(combo.indexOf(value));
  }

  private static String chosen(Combo combo) {
    int index = combo.getSelectionIndex();
    return index <= 0 ? "" : combo.getItem(index);
  }

  /** Replaces a list's entries after the first and keeps the selected value. */
  private static void fillChoices(Combo combo, List<String> values) {
    String keep = chosen(combo);
    combo.remove(1, combo.getItemCount() - 1);
    for (String value : values) {
      combo.add(value);
    }
    selectChoice(combo, keep);
  }

  private void shortcuts(Composite page) {
    page.setLayout(new GridLayout(1, false));
    filter = new Text(page, SWT.SEARCH | SWT.ICON_CANCEL | SWT.BORDER);
    filter.setMessage(UiText.SHORTCUTS_FILTER.text());
    filter.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    commands = new Table(page, SWT.BORDER | SWT.FULL_SELECTION | SWT.V_SCROLL | SWT.SINGLE);
    commands.setHeaderVisible(true);
    Dialogs.gridLines(commands);
    GridData tableData = new GridData(SWT.FILL, SWT.FILL, true, true);
    tableData.heightHint = 220;
    commands.setLayoutData(tableData);
    for (UiText title :
        new UiText[] {UiText.SHORTCUTS_GROUP, UiText.SHORTCUTS_COMMAND, UiText.SHORTCUTS_KEYS}) {
      new TableColumn(commands, SWT.LEFT).setText(title.text());
    }
    Composite editor = new Composite(page, SWT.NONE);
    editor.setLayout(new GridLayout(5, false));
    editor.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    keys = Dialogs.list(editor);
    GridData keysData = new GridData(SWT.FILL, SWT.FILL, true, false, 1, 2);
    keysData.heightHint = 56;
    keys.setLayoutData(keysData);
    capture = new Text(editor, SWT.BORDER | SWT.READ_ONLY);
    capture.setMessage(UiText.PREFERENCES_KEY_CAPTURE.text());
    GridData captureData = new GridData(SWT.FILL, SWT.CENTER, true, false, 4, 1);
    captureData.widthHint = 160;
    capture.setLayoutData(captureData);
    KeyCapture.install(capture);
    Dialogs.button(
        editor,
        UiText.BUTTON_CLEAR_KEY.text(),
        new Runnable() {
          @Override
          public void run() {
            captured = null;
            capture.setText("");
          }
        });
    Dialogs.button(
        editor,
        UiText.BUTTON_ADD_KEY.text(),
        new Runnable() {
          @Override
          public void run() {
            addCaptured();
          }
        });
    Dialogs.button(
        editor,
        UiText.BUTTON_REMOVE_KEY.text(),
        new Runnable() {
          @Override
          public void run() {
            removeSelected();
          }
        });
    Dialogs.button(
        editor,
        UiText.BUTTON_RESET_KEY.text(),
        new Runnable() {
          @Override
          public void run() {
            CommandId command = selected();
            if (command != null) {
              setOverrides(overrides.without(command));
            }
          }
        });
    Dialogs.button(
        page,
        UiText.BUTTON_RESET_ALL_KEYS.text(),
        new Runnable() {
          @Override
          public void run() {
            setOverrides(ShortcutOverrides.NONE);
          }
        });
    keyMessage = new Label(page, SWT.WRAP);
    keyMessage.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    capture.addListener(
        SWT.KeyDown,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            KeyStroke stroke = SwtKeys.stroke(event.stateMask, event.keyCode, event.character);
            if (stroke != null) {
              event.doit = false;
              record(stroke);
            }
          }
        });
    capture.addListener(
        SWT.Traverse,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (event.detail == SWT.TRAVERSE_ESCAPE || event.detail == SWT.TRAVERSE_RETURN) {
              event.doit = false;
            }
          }
        });
    filter.addListener(
        SWT.Modify,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            fill();
          }
        });
    commands.addListener(
        SWT.Selection,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            showKeys();
          }
        });
  }

  /** Puts a form's values in the fields. */
  private void show(PreferencesForm form) {
    completionChars.setText(form.completionChars());
    autoClose.setSelection(form.autoClose());
    maxHighlightLineChars.setText(form.maxHighlightLineChars());
    tabWidth.setText(form.tabWidth());
    insertSpaces.setSelection(form.insertSpaces());
    rightMargin.setText(form.rightMargin());
    dateFormat.setText(form.dateFormat());
    editorConfig.setSelection(form.editorConfig());
    modelines.setSelection(form.modelines());
    strictJson.setSelection(form.strictJson());
    pollSeconds.setText(form.pollSeconds());
    autoReloadClean.setSelection(form.autoReloadClean());
    recoveryIntervalSeconds.setText(form.recoveryIntervalSeconds());
    recoveryKeepDays.setText(form.recoveryKeepDays());
    sessionSnapshot.setSelection(form.sessionSnapshot());
    sessionRestore.setSelection(form.sessionRestore());
    closeWindowWithLastTab.setSelection(form.closeWindowWithLastTab());
    closeShowsLastUsed.setSelection(form.closeShowsLastUsed());
    backupDays.setText(form.backupDays());
    searchMaxLineChars.setText(form.searchMaxLineChars());
    excludedDirectories.setText(form.excludedDirectories());
    theme.select(form.theme().ordinal());
    editorColors.select(form.themeFile().isEmpty() ? form.editorColors() : form.themeFile());
    fontSize.setText(form.fontSize());
    selectChoice(fontFamily, form.fontFamily());
    setOverrides(form.shortcuts());
    newLineEnding.select(List.of(LINE_ENDINGS).indexOf(form.newLineEnding()));
    newEncoding.select(newEncoding.indexOf(form.newEncoding()));
    previewRenderer.select(Math.max(0, List.of(RENDERERS).indexOf(form.previewRenderer())));
    syncScroll.setSelection(form.markdownSyncScroll());
    openMode.select(Math.max(0, List.of(OPEN_MODES).indexOf(form.markdownOpenMode())));
    bytesPerRow.select(bytesPerRow.indexOf(form.hexBytesPerRow()));
    view.show(form.view());
    workspaceDefault.show(form.workspaceDefault());
    for (TableColumn column : commands.getColumns()) {
      column.pack();
    }
  }

  private PreferencesForm form() {
    String colors = editorColors.selected();
    boolean scheme = EditorSchemes.known(colors);
    return new PreferencesForm(
        completionChars.getText(),
        autoClose.getSelection(),
        maxHighlightLineChars.getText(),
        tabWidth.getText(),
        insertSpaces.getSelection(),
        pollSeconds.getText(),
        autoReloadClean.getSelection(),
        recoveryIntervalSeconds.getText(),
        recoveryKeepDays.getText(),
        sessionSnapshot.getSelection(),
        backupDays.getText(),
        searchMaxLineChars.getText(),
        excludedDirectories.getText(),
        THEMES[theme.getSelectionIndex()],
        fontSize.getText(),
        overrides,
        scheme ? "" : colors,
        chosen(fontFamily),
        rightMargin.getText(),
        dateFormat.getText(),
        editorConfig.getSelection(),
        modelines.getSelection(),
        scheme ? colors : EditorSchemes.FOLLOW,
        closeWindowWithLastTab.getSelection(),
        closeShowsLastUsed.getSelection(),
        newLineEnding.getSelectionIndex() < 0
            ? ""
            : LINE_ENDINGS[newLineEnding.getSelectionIndex()],
        newEncoding.getSelectionIndex() < 0 ? "" : newEncoding.getText(),
        view.checks(),
        workspaceDefault.value(),
        sessionRestore.getSelection(),
        strictJson.getSelection(),
        RENDERERS[Math.max(0, previewRenderer.getSelectionIndex())],
        syncScroll.getSelection(),
        OPEN_MODES[Math.max(0, openMode.getSelectionIndex())],
        bytesPerRow.getSelectionIndex() < 0 ? "" : bytesPerRow.getText());
  }

  /** Fills every tab with the defaults; nothing changes until OK or Apply. */
  void restoreDefaults() {
    show(input.defaults());
    message.setText("");
  }

  /**
   * Hands the fields to the controller.
   *
   * @return false when a field was refused: its tab shows and the message says why
   */
  boolean apply() {
    PreferencesForm.Problem problem = input.apply(form());
    message.setText(problem == null ? "" : Mnemonics.literal(problem.message()));
    if (problem != null) {
      folder.select(problem.group().ordinal());
    }
    shell.layout(true, true);
    return problem == null;
  }

  /**
   * Selects a theme setting changed outside the dialog; the other fields keep their edits.
   *
   * @param mode the theme setting
   */
  void showThemeMode(ThemeMode mode) {
    for (int i = 0; i < THEMES.length; i++) {
      if (THEMES[i] == mode) {
        theme.select(i);
      }
    }
  }

  /** Shows a stroke in the key field. */
  void record(KeyStroke stroke) {
    captured = stroke;
    capture.setText(stroke.text(PlatformTraits.PLATFORM.macKeys()));
  }

  private Keymap working() {
    return input.keymap(overrides);
  }

  private void setOverrides(ShortcutOverrides next) {
    overrides = next;
    keyMessage.setText("");
    fill();
  }

  /** Adds the recorded key to the selected command, or shows why nothing changes. */
  void addCaptured() {
    CommandId command = selected();
    ShortcutAdd add =
        ShortcutAdd.of(command, captured, working(), PlatformTraits.PLATFORM.macKeys());
    if (add.strokes() == null) {
      keyMessage.setText(Mnemonics.literal(add.message()));
      keyMessage.getParent().layout(true);
      return;
    }
    setOverrides(overrides.with(command, add.strokes()));
    captured = null;
    capture.setText("");
  }

  /** Removes the selected key from the selected command. */
  void removeSelected() {
    CommandId command = selected();
    int index = keys.getSelectionIndex();
    if (command != null && index >= 0) {
      List<KeyStroke> list = new ArrayList<KeyStroke>(working().strokes(command));
      list.remove(index);
      setOverrides(overrides.with(command, list));
    }
  }

  private CommandId selected() {
    int index = commands.getSelectionIndex();
    return index < 0 || index >= rows.size() ? null : rows.get(index);
  }

  /** Lists every command matching the filter with its keys; a changed one is marked. */
  private void fill() {
    CommandId keep = selected();
    commands.removeAll();
    rows.clear();
    Keymap current = working();
    String needle = filter.getText().toLowerCase(Locale.ROOT);
    for (CommandGroup group : CommandGroup.values()) {
      for (CommandId command : CommandId.values()) {
        if (command.group() != group) {
          continue;
        }
        String title =
            overrides.strokes(command) == null
                ? command.qualifiedTitle()
                : UiText.PREFERENCES_KEY_CHANGED.format(command.qualifiedTitle());
        String[] row = {group.title(), title, current.keysText(command)};
        if (String.join(" ", row).toLowerCase(Locale.ROOT).contains(needle)) {
          new TableItem(commands, SWT.NONE).setText(row);
          rows.add(command);
          if (command == keep) {
            commands.setSelection(rows.size() - 1);
          }
        }
      }
      if (group == CommandGroup.MACROS) {
        macroRows(current, needle);
      }
    }
    showKeys();
  }

  /**
   * Lists the saved macros matching the filter with their keys; a macro's row has no command, so
   * the key buttons leave it alone and the key message names Manage Macros.
   */
  private void macroRows(Keymap current, String needle) {
    for (MacroKeys.Entry entry : current.macros().keys().entries()) {
      String[] row = {
        CommandGroup.MACROS.title(),
        UiText.MACRO_ROW.format(entry.name()),
        current.macros().keyText(entry.name())
      };
      if (String.join(" ", row).toLowerCase(Locale.ROOT).contains(needle)) {
        new TableItem(commands, SWT.NONE).setText(row);
        rows.add(null);
      }
    }
  }

  private void showKeys() {
    keys.removeAll();
    int index = commands.getSelectionIndex();
    boolean macro = index >= 0 && index < rows.size() && rows.get(index) == null;
    keyMessage.setText(macro ? UiText.PREFERENCES_MACRO_KEY.text() : "");
    keyMessage.getParent().layout(true);
    CommandId command = selected();
    if (command != null) {
      for (KeyStroke stroke : working().strokes(command)) {
        keys.add(stroke.text(PlatformTraits.PLATFORM.macKeys()));
      }
    }
  }

  /** Selects a command's row, for tests. */
  void select(CommandId command) {
    commands.setSelection(rows.indexOf(command));
    showKeys();
  }

  /** Selects one of the selected command's keys, for tests. */
  void selectKey(int index) {
    keys.select(index);
  }

  /** Opens the dialog 640 wide, or wider where a page's labels need it. */
  void open() {
    Dialogs.open(shell, Math.max(640, shell.computeSize(SWT.DEFAULT, SWT.DEFAULT).x), 600);
  }

  /**
   * Opens the dialog at another one's bounds and stacking place ({@link
   * WindowPlacement#openInPlace}) with its fields, Shortcuts filter, selected tab and message, to
   * replace it; the caller disposes the other one.
   *
   * @param old the open dialog this one replaces
   */
  void openOver(PreferencesDialog old) {
    show(old.form());
    filter.setText(old.filter.getText());
    folder.select(old.folder.selection());
    message.setText(old.message.getText());
    shell.setBounds(old.shell.getBounds());
    shell.layout(true, true);
    WindowPlacement.PLATFORM.openInPlace(shell, old.shell);
  }

  Shell shell() {
    return shell;
  }

  DialogTabs folder() {
    return folder;
  }

  /** Shows a line above the buttons, which are built after the tabs. */
  private void showMessage(String text) {
    new MessageLine(message).accept(text);
  }

  PreferencesInput input() {
    return input;
  }

  Label message() {
    return message;
  }

  Label keyMessage() {
    return keyMessage;
  }

  Text pollSeconds() {
    return pollSeconds;
  }

  Text excludedDirectories() {
    return excludedDirectories;
  }

  Combo theme() {
    return theme;
  }

  Combo editorColors() {
    return editorColors.combo();
  }

  Combo fontFamily() {
    return fontFamily;
  }

  Text rightMargin() {
    return rightMargin;
  }

  Text dateFormat() {
    return dateFormat;
  }

  Combo newLineEnding() {
    return newLineEnding;
  }

  Combo newEncoding() {
    return newEncoding;
  }

  Combo previewRenderer() {
    return previewRenderer;
  }

  Button syncScroll() {
    return syncScroll;
  }

  Combo openMode() {
    return openMode;
  }

  Combo bytesPerRow() {
    return bytesPerRow;
  }

  PreferencesViewTab view() {
    return view;
  }

  WorkspaceDefaultRow workspaceDefault() {
    return workspaceDefault;
  }
}
