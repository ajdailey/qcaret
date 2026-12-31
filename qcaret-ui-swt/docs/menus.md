# Menus

`MainMenuBar` builds a window's menu bar; `EncodingCascade` fills the charset
cascades, `RecentMenus` the File listings, `SavedMacroItems` the saved macros,
and `AppMenu` connects the macOS application menu. Command order, labels and
checked and enabled state come from `qcaret-app` (`CommandId`, `MenuTable`,
`CommandStates`); these classes only apply them. The context menus are in
[Main window](main-window.md#menus); module overview:
[qcaret-ui-swt](../README.md).

## Menu bar

`MainMenuBar` builds one menu per `CommandGroup` from `MenuTable` and applies
`CommandStates`; it reads no controller getter for item state.

- Each item's text shows the command's first key (`Keymap.menuKeyText`): GTK
  parses the text after the tab as one accelerator. Only the first window
  binding becomes an accelerator (`SwtKeys.accelerator`), so editor keys never
  fire from another control.
- A disabled item's accelerator does not fire on win32 or GTK, so enablement
  syncs on every `documentStateChanged` and on shell activation, not only on a
  menu's `Show`. Showing a menu or running one of its items syncs that menu's
  checks.
- A Display key filter runs window bindings that are not accelerators (Ctrl
  plus keypad +), when enabled, whichever control of the shell has focus;
  `KeyBehavior.windowTarget` names the command, or a saved macro, which
  `ApplicationController.runMacro` runs.
  - On GTK 4 (`Gtk4KeyBehavior`) the filter also runs the accelerators and the
    saved macros' keys and consumes the key: SWT runs a GTK 4 accelerator after
    the focused control, so the editor's `StyledText` would insert the CR that
    Ctrl+Shift+M carries.
  - On win32 (`Win32KeyBehavior`) it does the same for a key in a `Browser`,
    since the window's native accelerators never see one. The consumed key is
    marked handled, so WebView2 does not also act on it (Ctrl+F would open
    WebView2's find box).
- Alt and a letter or digit in the Markdown preview's `Browser` reaches no
  menu bar mnemonic on win32 either. `BrowserBehavior.menuMnemonics`
  (`Win32BrowserBehavior`) consumes such a key that the window filter left and
  posts `WM_SYSCOMMAND` with `SC_KEYMENU` and the key to the shell, through
  SWT's `Control.handle` and `internal.win32.OS.SendMessage` by reflection. A
  member that does not resolve logs one WARN, and the key opens nothing.
- A new keymap, from Preferences or the macros folder, keeps the bar
  (`MainMenuBar.apply`): each item takes its new keys and accelerator and the
  saved macro items are replaced. Do not replace the bar: on GTK 4 a replaced
  bar followed by a dialog closing crashes the JVM in `gtk_widget_has_focus`.
- Which commands the bar leaves to the application menu or the title bar is in
  [qcaret-app](../../qcaret-app/docs/views-and-commands.md#commands-and-menus).
  `MINIMIZE` runs `MainView.minimize` and is enabled while
  `MainView.minimizeSupported` holds; `ZOOM_WINDOW` runs `MainView.zoom`
  (toggles `Shell.setMaximized`) and is always enabled. `MainWindow` applies
  both to the active shell when it owns it at any depth
  (`ActiveWindow.ownedBy`), else to its own shell.

## Listed entries

| Menu | Entries |
|---|---|
| Window | The windows, when there are several, and the open documents, numbered in that order, the first nine as mnemonics |
| File > Recent Files | The recent files above Open All, Clean Up and Clear Recent Files, rebuilt when the menu shows and numbered as the Window menu is (`RecentMenus`) |
| File > Recently Closed | The closed files above Clear Recently Closed, built the same way |
| View > Syntax | The app's `SyntaxMenu`: the recently chosen grammars and a separator, Plain Text, then one cascade per category; rebuilt above Reload Grammars on each show. The status bar's language popup shows the same, rebuilt on each click |
| Macros | The saved macros after a separator (`SavedMacroItems`), each with its key as the item's accelerator, enabled from `CommandStates.savedMacroEnabled` |
| Encoding | Reopen with Encoding and Save with Encoding ([Encoding menu](#encoding-menu)) |

A path's `&` is doubled so it shows. The saved macro items are built with the
menu bar rather than on `Show`, so their keys work before the menu first opens.

### Encoding menu

The Encoding menu holds Reopen with Encoding and Save with Encoding cascades
(`EncodingCascade`): the common charsets from the start, and an Other cascade
disabled until `EncodingChoices` arrives from a worker, filled again when a
keymap change rebuilds the menus. `EncodingCascade.fill` adds `SLICE` charsets
per posted task and enables Other after the last, since one fill of every
charset blocks the UI thread for over a second on GTK 4. Reopen with Encoding
starts with Automatic Detection, which calls
`ApplicationController.reopenWithDetection`.

### Radio items

A `MenuTable.RADIO` command is a radio item. SWT sends `Selection` to the item
it deselects too, so the listener runs the command only for the item selected.

## macOS application menu

`AppMenu.hook` passes the window set's actions to `MenuBehavior.hookAppMenu`,
which `CocoaMenuBehavior` wires to the system's application menu; elsewhere it
hooks nothing. `MenuBehavior.systemCommands` names the commands the menu bar
leaves out
([qcaret-app](../../qcaret-app/docs/views-and-commands.md#commands-and-menus)).

- About, Quit and Preferences run `ABOUT`, `QUIT` and `PREFERENCES` in the
  window activated last and are left out of the menu bar; Hide, Hide Others and
  Show All stay native. Quit with no target window runs `requestQuit`.
- A system quit request (Cmd-Q, logout) arrives as a Display `SWT.Close`, which
  is vetoed and runs `WindowSet.requestQuit`, so the unsaved-changes prompts of
  every window and the ordered quit always run.
- A file opened with QCaret (Open With, a Dock drop) arrives as
  `SWT.OpenDocument`, one event per file, logged at DEBUG, and goes to
  `WindowSet.openFile` at once: the handoff grouping collects the events and
  holds the grouped request while a modal dialog shows
  ([qcaret-app](../../qcaret-app/docs/windows-and-tabs.md#handed-launches)). A
  name that is empty or does not parse opens nothing; an exception there would
  reach the event loop.
- A cold start gets the files as events in its first event-loop passes. A
  start that names nothing runs `LaunchDocuments.collect`
  (`CocoaLaunchDocuments`, `DocumentEventLoop`) right after the Display,
  before `AppMenu.hook`, and starts with the files it collects as file
  arguments, keeping the session as a start with file arguments does. A launch
  that hands off to a running instance takes them with `LaunchDocuments.await`,
  which waits up to 1 s for the first event and 200 ms after the last
  ([qcaret-launcher](../../qcaret-launcher/README.md)).
- The Window menu starts with Minimize (`CommandId.MINIMIZE`, `Cmd+M`) and Zoom
  (`CommandId.ZOOM_WINDOW`, no key), then a separator; SWT adds neither to an
  application-defined Window menu.
- The Workspace Browser deletes on Backspace too (`BrowserKeys`): the key
  labeled delete on a Mac keyboard sends Backspace.

Unverified: the Finder Open With menu, Hide Others and Show All.

## Tool window menus

The cocoa menu bar shows the key window's menus, and a window without a menu
bar shows only the application menu, so `Dialogs.shell`, for each modeless
shell, and `DiffWindow` call `MenuBehavior.toolWindowMenus` with
`ToolMenuBars.of(owner)`, the main window's `ToolMenuBars` found through the
owner chain. On cocoa that builds a `MainMenuBar` over the main window's
controller; other platforms build none.

- Its items act on the main window, except Close (`Cmd+W`,
  `MainMenuBar.closesToolWindow`), which closes the tool window, and the
  `ToolCommands` a tool window passes `Dialogs.shell` (a Hex Viewer's, in
  [Hex view](hex-view.md)), which run on the tool window. Both stay enabled.
- Minimize and Zoom act on the tool window (Minimize through
  [`WindowStacking.minimize`](main-window.md#always-on-top)).
- The bars sync enablement with the main window's and are rebuilt on a keymap
  change. A modal dialog gets none, so no command runs in a main window it
  blocks.
