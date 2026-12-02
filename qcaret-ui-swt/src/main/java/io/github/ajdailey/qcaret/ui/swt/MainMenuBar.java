package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.MenuTable;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.CommandStates;
import io.github.ajdailey.qcaret.app.controller.EncodingChoices;
import io.github.ajdailey.qcaret.app.controller.SyntaxMenu;
import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.ui.swt.editor.SwtKeys;
import io.github.ajdailey.qcaret.ui.swt.platform.MenuBehavior;
import io.github.ajdailey.qcaret.ui.swt.platform.WindowStacking;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;

/**
 * The main window's menu bar: one menu per {@link CommandGroup} with its {@link MenuTable} entries,
 * a {@link MenuTable#RADIO} command as a radio item that runs on selection only, the Encoding
 * menu's Reopen with Encoding and Save with Encoding cascades, and the Window menu's open
 * documents. Item state comes from {@link CommandStates}; this class only applies it.
 *
 * <p>Showing a top menu, or running one of its items, syncs that menu only. Enablement of every
 * item also follows {@link #syncEnablement}, which the window runs on each document and focus
 * change, because a disabled item's accelerator does not fire. Each encoding cascade is an {@link
 * EncodingCascade}, whose Other cascade {@link #encodingsLoaded} fills. {@link #apply} changes the
 * keys of the built bar and never replaces it. The View menu's Syntax cascade holds the {@link
 * SyntaxMenu} entries above Reload Grammars, rebuilt each time the View menu shows; {@link
 * #showSyntaxMenu} pops up the same entries. {@link RecentMenus} rebuilds the File menu's Recent
 * Files and Recently Closed listings each time the File menu shows. {@link SavedMacroItems} adds
 * the saved macros to the Macros menu when the bar is built. {@link MenuIcons} gives the command
 * items their icons; the listing cascades carry none. Call on the UI thread.
 */
final class MainMenuBar {
  /** Widget data of the Window menu's document entries. */
  private static final String LISTED = "qcaret.listed";

  /** Widget data of the Syntax cascade's grammar entries. */
  private static final String SYNTAX = "qcaret.syntax";

  /** The last language popup; replaced by the next and disposed with the shell. */
  private Menu syntaxPopup;

  private final Shell shell;
  private final ApplicationController controller;
  private final CommandStates states;
  private final MenuIcons icons;
  private final Map<CommandId, MenuItem> items = new EnumMap<CommandId, MenuItem>(CommandId.class);
  private final Map<CommandGroup, Menu> menus = new EnumMap<CommandGroup, Menu>(CommandGroup.class);
  private final EncodingCascade reopen;
  private final EncodingCascade saveAs;
  private final RecentMenus recent;
  private EncodingChoices encodings;
  private Keymap built;

  // Tool window menus.
  private Shell closes;
  private ToolCommands own;

  /**
   * Makes Close close a tool window that carries this bar, and the tool window's {@link
   * ToolCommands} run on it; those items stay enabled. Every other item still runs on the
   * controller. Call before {@link #build}.
   *
   * @param tool the tool window the bar is on
   */
  void closesToolWindow(Shell tool) {
    closes = tool;
    own = tool.getData(ToolCommands.KEY) instanceof ToolCommands commands ? commands : null;
  }

  private void run(CommandId command) {
    if (own != null && own.runs(command)) {
      own.run(command);
    } else if (command == CommandId.CLOSE && closes != null) {
      closes.close();
    } else {
      controller.execute(command);
    }
  }

  private boolean enabled(CommandId command) {
    return (own != null && own.runs(command))
        || (command == CommandId.CLOSE && closes != null)
        || states.enabled(command);
  }

  /**
   * Creates the menu bar's owner; {@link #build} creates the menus.
   *
   * @param shell the main window's shell
   * @param controller the window's controller
   */
  MainMenuBar(Shell shell, ApplicationController controller, MenuIcons icons) {
    this.shell = shell;
    this.controller = controller;
    this.icons = icons;
    this.states = new CommandStates(controller);
    reopen = new EncodingCascade(this, shell, controller, true);
    saveAs = new EncodingCascade(this, shell, controller, false);
    recent = new RecentMenus(controller, states);
  }

  /**
   * Returns the state the items apply.
   *
   * @return the command states over this window's controller
   */
  CommandStates states() {
    return states;
  }

  /**
   * Creates the menu bar with the keys of a keymap and sets it on the shell; call once. Each item
   * shows its command's first key ({@link Keymap#menuKeyText}); only window bindings become
   * accelerators.
   *
   * @param keymap the key bindings
   */
  void build(Keymap keymap) {
    built = keymap;
    items.clear();
    menus.clear();
    Menu bar = new Menu(shell, SWT.BAR);
    Set<CommandId> systemCommands = MenuBehavior.PLATFORM.systemCommands(shell.getDisplay());
    for (final CommandGroup group : CommandGroup.values()) {
      if (!group.menu()) {
        continue;
      }
      MenuItem header = new MenuItem(bar, SWT.CASCADE);
      header.setText(group.label());
      Menu menu = new Menu(shell, SWT.DROP_DOWN);
      header.setMenu(menu);
      menus.put(group, menu);
      if (group == CommandGroup.ENCODING) {
        reopen.build(menu, UiText.MENU_REOPEN_ENCODING);
        saveAs.build(menu, UiText.MENU_SAVE_ENCODING);
      }
      Menu target = menu;
      String cascade = null;
      for (MenuTable.Entry entry : MenuTable.entries(group, systemCommands)) {
        final CommandId command = entry.command();
        String submenu = command.submenu();
        if (submenu == null) {
          target = menu;
          cascade = null;
        } else if (!submenu.equals(cascade)) {
          if (entry.separatorBefore() && menu.getItemCount() > 0) {
            new MenuItem(menu, SWT.SEPARATOR);
          }
          MenuItem holder = new MenuItem(menu, SWT.CASCADE);
          holder.setText(submenu);
          String unavailable = states.unavailable(command);
          if (unavailable != null) {
            holder.setEnabled(false);
            holder.setToolTipText(unavailable);
          }
          target = new Menu(shell, SWT.DROP_DOWN);
          holder.setMenu(target);
          cascade = submenu;
        }
        if (entry.separatorBefore() && target.getItemCount() > 0) {
          new MenuItem(target, SWT.SEPARATOR);
        }
        final boolean radio = MenuTable.RADIO.contains(command);
        MenuItem item =
            new MenuItem(target, radio ? SWT.RADIO : command.check() ? SWT.CHECK : SWT.PUSH);
        item.setData(command);
        showKeys(item, command, keymap);
        item.addListener(
            SWT.Selection,
            new Listener() {
              @Override
              public void handleEvent(Event event) {
                if (radio && !((MenuItem) event.widget).getSelection()) {
                  return;
                }
                run(command);
                if (!shell.isDisposed()) {
                  sync(group);
                }
              }
            });
        items.put(command, item);
        if (command == CommandId.ALWAYS_ON_TOP && !states.enabled(command)) {
          WindowStacking.PLATFORM.explainUnsupported(item);
        }
      }
      icons.decorate(menu);
      if (group == CommandGroup.MACROS) {
        SavedMacroItems.fill(menu, keymap, controller);
      }
      menu.addListener(
          SWT.Show,
          new Listener() {
            @Override
            public void handleEvent(Event event) {
              sync(group);
            }
          });
    }
    shell.setMenuBar(bar);
    if (encodings != null) {
      encodingsLoaded(encodings);
    }
    syncAll();
  }

  /**
   * Applies a keymap to the built bar: each item's keys and accelerator, and the Macros menu's
   * saved macro items. The bar and its menus stay; on GTK 4 a replaced bar followed by a dialog
   * closing crashed the process in {@code gtk_widget_has_focus} (measured under Xvfb). Builds the
   * bar when none is built.
   *
   * @param keymap the key bindings
   */
  void apply(Keymap keymap) {
    if (built == null) {
      build(keymap);
      return;
    }
    if (shell.isDisposed()) {
      return;
    }
    boolean keys = !built.sameBindings(keymap);
    built = keymap;
    if (keys) {
      for (Map.Entry<CommandId, MenuItem> entry : items.entrySet()) {
        if (!entry.getValue().isDisposed()) {
          showKeys(entry.getValue(), entry.getKey(), keymap);
        }
      }
    }
    Menu macros = menus.get(CommandGroup.MACROS);
    if (macros != null && !macros.isDisposed()) {
      SavedMacroItems.replace(macros, keymap, controller);
      SavedMacroItems.sync(macros, states);
    }
  }

  /** Shows a command's keys in its item's text and its window binding as the accelerator. */
  private void showKeys(MenuItem item, CommandId command, Keymap keymap) {
    String keys = keymap.menuKeyText(command);
    item.setText(keys.isEmpty() ? command.label() : command.label() + "\t" + keys);
    KeyStroke accelerator = keymap.accelerator(command);
    item.setAccelerator(accelerator == null ? 0 : SwtKeys.accelerator(accelerator));
    if (command == CommandId.PREVIEW_BROWSER) {
      showReason(item, command);
    }
  }

  /**
   * Syncs one top menu: its items' checked and enabled state and the entries it lists.
   *
   * @param group the menu's group
   */
  void sync(CommandGroup group) {
    for (Map.Entry<CommandId, MenuItem> entry : items.entrySet()) {
      CommandId command = entry.getKey();
      MenuItem item = entry.getValue();
      if (command.group() != group || item.isDisposed()) {
        continue;
      }
      setEnabled(item, enabled(command));
      if (command.check()) {
        boolean checked = states.checked(command);
        if (item.getSelection() != checked) {
          item.setSelection(checked);
        }
      }
    }
    if (group == CommandGroup.ENCODING) {
      syncEncodings();
    }
    if (group == CommandGroup.WINDOW) {
      syncDocuments();
    }
    if (group == CommandGroup.MACROS) {
      SavedMacroItems.sync(menus.get(group), states);
    }
    if (group == CommandGroup.VIEW) {
      syncSyntax();
      MenuItem browser = items.get(CommandId.PREVIEW_BROWSER);
      if (browser != null && !browser.isDisposed()) {
        showReason(browser, CommandId.PREVIEW_BROWSER);
      }
    }
    if (group == CommandGroup.FILE) {
      recent.syncRecent(items.get(CommandId.CLEAR_RECENT_FILES));
      recent.syncClosed(items.get(CommandId.CLEAR_CLOSED_FILES));
    }
  }

  /**
   * Lists the windows of the instance when there are several.
   *
   * @return the number of windows listed
   */
  private int syncWindows(Menu menu) {
    List<CommandStates.OpenedDocument> windows = states.openedWindows();
    if (windows.size() < 2) {
      return 0;
    }
    new MenuItem(menu, SWT.SEPARATOR).setData(LISTED);
    for (int i = 0; i < windows.size(); i++) {
      final int index = i;
      MenuItem item = new MenuItem(menu, SWT.CHECK);
      item.setText(listed(i, windows.get(i).text()));
      item.setData(LISTED);
      item.setSelection(windows.get(i).shown());
      item.addListener(
          SWT.Selection,
          new Listener() {
            @Override
            public void handleEvent(Event event) {
              controller.showWindow(index);
            }
          });
    }
    return windows.size();
  }

  /** Returns a Window menu entry numbered from 1, the first nine as mnemonics. */
  private static String listed(int index, String text) {
    String numbered = UiText.RECENT_FILE.format(index + 1, Mnemonics.literal(text));
    return index < 9 ? numbered : numbered.substring(1);
  }

  /** Lists the {@link SyntaxMenu} entries above Reload Grammars. */
  /**
   * Shows why a command is unavailable: in the item's tool tip, or in its label where menus show no
   * tool tip.
   */
  private void showReason(MenuItem item, CommandId command) {
    String reason = states.unavailable(command);
    MenuBehavior.PLATFORM.showReason(item, command.label(), reason);
  }

  private void syncSyntax() {
    MenuItem reload = items.get(CommandId.RELOAD_GRAMMARS);
    if (reload == null || reload.isDisposed()) {
      return;
    }
    Menu menu = reload.getParent();
    for (MenuItem item : menu.getItems()) {
      if (SYNTAX.equals(item.getData())) {
        if (item.getMenu() != null) {
          item.getMenu().dispose();
        }
        item.dispose();
      }
    }
    int count = fillSyntax(menu, states.syntaxMenu());
    if (count > 0) {
      new MenuItem(menu, SWT.SEPARATOR, count).setData(SYNTAX);
    }
  }

  /**
   * Inserts the recent grammars, a separator, Plain Text and the category cascades at the top of a
   * menu, each item tagged {@link #SYNTAX}.
   *
   * @return the number of items inserted
   */
  private int fillSyntax(Menu menu, SyntaxMenu model) {
    int index = 0;
    for (CommandStates.SyntaxChoice choice : model.recent()) {
      syntaxItem(menu, index++, choice);
    }
    if (index > 0) {
      new MenuItem(menu, SWT.SEPARATOR, index++).setData(SYNTAX);
    }
    if (model.plain() != null) {
      syntaxItem(menu, index++, model.plain()).setText(UiText.MENU_SYNTAX_PLAIN.text());
    }
    for (SyntaxMenu.Category category : model.categories()) {
      MenuItem holder = new MenuItem(menu, SWT.CASCADE, index++);
      holder.setText(category.label().text());
      holder.setData(SYNTAX);
      Menu cascade = new Menu(shell, SWT.DROP_DOWN);
      holder.setMenu(cascade);
      List<CommandStates.SyntaxChoice> choices = category.choices();
      for (int i = 0; i < choices.size(); i++) {
        syntaxItem(cascade, i, choices.get(i));
      }
    }
    return index;
  }

  private MenuItem syntaxItem(Menu menu, int index, final CommandStates.SyntaxChoice choice) {
    MenuItem item = new MenuItem(menu, SWT.RADIO, index);
    item.setText(Mnemonics.literal(choice.name()));
    item.setSelection(choice.checked());
    item.setData(SYNTAX);
    item.addListener(
        SWT.Selection,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (((MenuItem) event.widget).getSelection()) {
              controller.setSyntax(choice.id());
            }
          }
        });
    return item;
  }

  /**
   * Pops up the {@link SyntaxMenu} entries below a control; choosing a grammar sets it. The popup
   * replaces the previous one.
   *
   * @param below the control the menu opens at
   */
  void showSyntaxMenu(Control below) {
    SyntaxMenu model = states.syntaxMenu();
    if (model.isEmpty()) {
      return;
    }
    if (syntaxPopup != null && !syntaxPopup.isDisposed()) {
      syntaxPopup.dispose();
    }
    Menu popup = new Menu(shell, SWT.POP_UP);
    syntaxPopup = popup;
    fillSyntax(popup, model);
    Point at = below.toDisplay(0, below.getSize().y);
    popup.setLocation(at.x, at.y);
    popup.setVisible(true);
  }

  /** Syncs every menu, as showing each would. */
  void syncAll() {
    for (CommandGroup group : menus.keySet()) {
      sync(group);
    }
  }

  /** Enables every item and encoding cascade from {@link CommandStates}. */
  void syncEnablement() {
    for (Map.Entry<CommandId, MenuItem> entry : items.entrySet()) {
      if (!entry.getValue().isDisposed()) {
        setEnabled(entry.getValue(), enabled(entry.getKey()));
      }
    }
    if (reopen.holder() != null && !reopen.holder().isDisposed()) {
      setEnabled(reopen.holder(), states.reopenEnabled());
      setEnabled(saveAs.holder(), states.saveEncodingEnabled());
    }
    SavedMacroItems.sync(menus.get(CommandGroup.MACROS), states);
  }

  /** Enables the items of {@link CommandStates#EDIT_STATE}. */
  void syncEditState() {
    for (CommandId command : CommandStates.EDIT_STATE) {
      MenuItem item = items.get(command);
      if (item != null && !item.isDisposed()) {
        setEnabled(item, enabled(command));
      }
    }
  }

  private void syncEncodings() {
    reopen.sync(states.reopenEnabled(), "");
    saveAs.sync(states.saveEncodingEnabled(), states.saveEncoding());
  }

  /**
   * Lists the open documents after the Window commands, the selected one checked. The windows and
   * then the documents are numbered, the first nine as mnemonics.
   */
  private void syncDocuments() {
    Menu menu = menus.get(CommandGroup.WINDOW);
    if (menu == null || menu.isDisposed()) {
      return;
    }
    for (MenuItem item : menu.getItems()) {
      if (LISTED.equals(item.getData())) {
        item.dispose();
      }
    }
    int windows = syncWindows(menu);
    List<CommandStates.OpenedDocument> documents = states.openedDocuments();
    if (!documents.isEmpty()) {
      new MenuItem(menu, SWT.SEPARATOR).setData(LISTED);
    }
    for (int i = 0; i < documents.size(); i++) {
      final int index = i;
      MenuItem item = new MenuItem(menu, SWT.RADIO);
      item.setText(listed(windows + i, documents.get(i).text()));
      item.setSelection(documents.get(i).shown());
      item.setData(LISTED);
      item.addListener(
          SWT.Selection,
          new Listener() {
            @Override
            public void handleEvent(Event event) {
              if (((MenuItem) event.widget).getSelection()) {
                controller.documents().select(index);
              }
            }
          });
    }
  }

  /**
   * Fills each Other encoding cascade once and enables it.
   *
   * @param choices the runtime's choices
   */
  void encodingsLoaded(EncodingChoices choices) {
    encodings = choices;
    reopen.fill(choices);
    saveAs.fill(choices);
    syncEncodings();
  }

  /**
   * Returns the charsets {@link #encodingsLoaded} gave.
   *
   * @return the choices, or null before they load
   */
  EncodingChoices encodings() {
    return encodings;
  }

  /** Enables or disables an item and shows its icon in that state, when it changes. */
  void setEnabled(MenuItem item, boolean enabled) {
    if (item.getEnabled() != enabled) {
      item.setEnabled(enabled);
      icons.showState(item);
    }
  }

  /**
   * Returns a command's item.
   *
   * @param command the command
   * @return the item, or null when no menu lists it
   */
  MenuItem item(CommandId command) {
    return items.get(command);
  }

  /**
   * Returns a top menu.
   *
   * @param group the menu's group
   * @return the menu
   */
  Menu menu(CommandGroup group) {
    return menus.get(group);
  }

  /**
   * Returns an encoding cascade's Other item.
   *
   * @param reopens true for Reopen with Encoding, false for Save with Encoding
   * @return the cascade item
   */
  MenuItem otherEncodings(boolean reopens) {
    return reopens ? reopen.other() : saveAs.other();
  }
}
