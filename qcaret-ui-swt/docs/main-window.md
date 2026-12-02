# Main window

`MainWindow` and the controls around the editors: layout, tabs and tab moves,
focus regions, menus, the toolbar, the status bar, fonts, placement, Always on
Top, full screen, file drop, the macOS application menu and accessible names, in
`ui.swt` of [qcaret-ui-swt](../README.md). The theme rebuild and the platform
traits have their own docs.

## Layout

`MainWindow` holds the menu bar, a horizontal `SashForm` with the workspace
browser left of a second horizontal `SashForm`, which holds a vertical
`SashForm` left of the [Outline dock](dialogs-and-docks.md#outline-dock). The
vertical sash holds a `CTabFolder` (one tab per document) over a horizontal
`SashForm` holding the HyperSearch results dock and the Bookmarks list dock side
by side. Below them are the find bar, the `ProgressRow` rows and a status bar.

- A hidden results or Bookmarks dock is an invisible control the sash leaves
  out; with both hidden the folder is maximized. With the browser hidden the
  sash right of it is maximized, and with the Outline dock hidden or collapsed
  the vertical sash is.
- A tab's control is a horizontal `SashForm`, the frame, holding the editors'
  `SashForm` and, for a Markdown tab out of Source, the preview pane
  ([Markdown preview](markdown-preview.md#tab-frame)). The editors' sash holds
  one `EditorPane`'s `control()`, or two after a split (`SWT.HORIZONTAL` side by
  side, `SWT.VERTICAL` one above the other).
- The pane that took the focus last is the tab's focused view; a pane's
  `FocusIn` reports it to the controller, and a view the controller focuses
  becomes it without waiting for the event.
- `attach` connects the controller: menu items run
  `ApplicationController.execute`, and a window-system close request runs
  `closeWindow`.
- `MainWindow` asks the controller to check the open files whenever the shell
  is activated.
- `open` sets the shell's minimum width from its content
  (`MainWindowMinimum`): the find row through the find field's Show history
  button, the status bar's shown fields without the notice, and the toolbar's
  More button. Controls after the find field clip past the edge. Without it
  the minimum is the trim alone.

## Tabs

`TabStrip` owns the `CTabFolder` and its listeners; an `EditorTab` per
document is the item's data and the controller's `TabView`.

`TabMenu` is the one context menu of every tab: each request disposes its
items and adds `MenuTable.TAB_MENU` for that tab, enabled from
`CommandStates.tabItems`. A right click opens it for the tab clicked, a
keyboard request below the selected tab. Its items act on that tab; File > Close
Multiple Tabs runs the same closes on the selected tab. A tab's close button
and a middle click ask the `DocumentController` to close it.

Dragging a tab within the strip moves it. An item cannot change position, so
the move disposes and recreates it. `TabStrip` ignores the `Selection` that
`CTabFolder` sends for a neighbor while the selected item is disposed, so the
moved tab stays shown. A tab close ignores that `Selection` too, and the
controller selects the tab shown next (see
[Windows and tabs](../../qcaret-app/docs/windows-and-tabs.md#tab-close)).

A closed tab's panes stop following their models at the close
(`EditorPane.release`). `TabStrip` hands the tab's control to
`DeferredDisposal`, which hides it at once and disposes it in later UI tasks of
at most 20 ms each, so a bulk close's widget teardown, most of its cost on GTK,
stays out of the command's UI task.

### Tab moves between windows

A tab drag uses the strip's `MouseDown` and `MouseUp`, no `DragSource`. A
release on another tab reorders. A release off the tabs reads the control under
the point from `Display.getCursorControl` (through a `MainWindow.PointerProbe`
tests replace):

- another main window's control moves the tab there, before the tab under the
  point or last;
- no QCaret control and a point outside the source shell opens a new window
  with its corner at the point; GTK 4 and Wayland place it themselves.
  `WindowGeometry.place` moves a window that does not fit there into the work
  area.

The shell's data names its `TabStrip`. A moved tab is a new `EditorTab` with new
`EditorPane`s over the same projection and selections; widgets do not cross
shells.

### Tab strip buttons

`TabStripButtons` is the folder's top-right control: New, the tab list and
Close, always shown. Each is a `Canvas` painting a `ToolIcons` image
(`tab-new`, `tab-list-down` or `tab-list-right`, `tab-close`) on the palette's
`gutter`, in the ink of the palette (see
[Theme and icons](theme-and-icons.md#palette-application)). New and Close run
`NEW` and `CLOSE` through `ApplicationController.execute`, so Close asks about
unsaved changes; their tool tips name the keys. Close is faded and inert
without a tab.

- The list button shows the count of hidden tabs (`CTabItem.isShowing`) beside
  its arrow, read on each strip paint; a count of another width resizes the
  group and lays the folder out again. Its tool tip and accessible name are
  Show All Tabs, with the hidden count when any. It has no key.
- `TabList` fills the list menu on each show: every tab in strip order,
  labeled as the tab, the selected one checked. Separators set the run shown
  in the strip apart from the hidden tabs on either side. Tabs sharing a name
  add their folder. A choice runs `CTabFolder.setSelection` and sends the
  folder `Selection`, the path a tab click takes.
- `TabStripButtons.ListGlyph` picks the arrow; the default is down.

SWT's chevron cannot be hidden through public API. `TabStripButtons` sets a
`CTabFolderRenderer` that draws nothing for it and holds its `ToolBar` at zero
width on each resize, so no second list control shows. The strip still reserves
the chevron's width (34 px on GTK 3, 43 px on GTK 4). A `showList` request
opens the list menu.

`CTabFolder` can leave a selected new last tab hidden: it appends the item to
the end of its show order, keeps that order when the tab fits beside the run
already shown, and measures no width for it. On each strip paint
`TabList.showSelection` turns MRU mode on and off once for a hidden selected
tab; ending MRU mode rebuilds the order from the first tab shown.

The mouse wheel over the strip or the buttons selects the previous tab (wheel
up) or the next tab (wheel down). `TabRowWheel` adds each event's `count` to a
total and calls `TabList.step` each time the total reaches 3 either way,
subtracting 3: a notch on GTK and win32 sends one event of about 3, a cocoa
trackpad gesture about 200 events of 1 or 2. A reversal restarts the total at
the event's count, and a step past the first or last tab clears it and leaves
the selection. `TabList.step` selects as a click does.

`TabRowWheel` is a `Display` filter, since win32 sends the wheel to the focused
control rather than the one under the pointer. It takes a wheel event over the
row from any control in the folder's shell and cancels it for that control, so
the editor under focus does not scroll.

### Focus regions

Window > Focus Next Region (`F6`) and Focus Previous Region (`Shift+F6`) call
`MainView.cycleFocus`, because Tab and Shift+Tab stay in the editor.
`MainWindow.cycleFocus` builds a `WindowFocusCycle` (interface `FocusCycle`)
from what the window shows, in this order: the selected tab's views
(`EditorTab.addRegions`: each editor, then the Basic or Browser preview, then
the hex pane), the file tab row, Workspace Browser, Search Results, Bookmarks,
Outline. `move` goes to the region after or before the one holding focus and
wraps; from outside every region, such as the find bar or the toolbar, it goes
to the first or the last.

- A region is skipped while its control is disposed, hidden or disabled, or
  has zero size itself or in a parent (a pane behind
  `SashForm.setMaximizedControl`), and the tab row while it has no tab. So a
  Markdown tab in Source has no preview stop, and in Preview no editor stop.
- The first region holding the focus is the current one; an editor lies
  inside the tab row's `CTabFolder` and comes before it.
- A dock's `Table` or `Tree` that takes focus with rows and no selection
  selects its first row, so a screen reader reads a row.
- The tab row takes focus through `forceFocus`, since `CTabFolder.setFocus`
  passes it to a child such as the chevron's tool bar. The focused folder
  marks its selected tab, so Shift+F10 opens that tab's menu.
- Left and Right on the focused row select the neighbor (`CTabFolder`), and
  the strip's `Selection` listener leaves the focus on the row.
- A click that selects another tab focuses that tab's view from any region
  (`TabClick.afterSelect`, then `EditorTab.focusShown`: the preview in Preview,
  the hex pane in Hex, else the editor focused when the tab's frame last hid).
  `CTabFolder` selects inside its own `SWT.MouseDown` listener, before any
  listener added later, so `TabClick` records the selection in a display
  filter and compares it in a folder listener. A click on the selected tab
  focuses the row (`CTabFolder`). The frame records its focused editor at
  `SWT.Hide`, because on cocoa a click back to a split tab focused the first
  half without it (cause not traced).
- `move` does nothing while focus is in another shell: on macOS a tool window
  in front keeps the main window's menu bar and its `F6`.

## Menus

`MainMenuBar` builds one menu per `CommandGroup` from `MenuTable` and applies
`CommandStates`; it reads no controller getter for item state.

- Each item shows every key of its command from the `Keymap`; only the first
  window binding becomes an accelerator (`SwtKeys.accelerator`, `SWT.MOD1` for
  Ctrl or Command), so editor keys never fire from another control.
- A disabled item's accelerator does not fire on win32 or GTK, so enablement
  syncs on every `documentStateChanged` and on shell activation, not only on a
  menu's `Show`. Showing a menu or running one of its items syncs that menu's
  checks.
- A Display key filter runs window bindings that are not accelerators (Ctrl
  plus keypad +), when enabled, whichever control of the shell has focus;
  `KeyBehavior.windowTarget` names the command, or a saved macro, which
  `ApplicationController.runMacro` runs.
  - On GTK 4 (`Gtk4KeyBehavior`) the filter also runs the accelerators and the
    saved macros' keys and consumes the key: SWT runs a GTK 4 accelerator from
    the window's shortcut controller after the focused control, so the
    editor's `StyledText` inserted the CR that Ctrl+Shift+M carries.
  - On win32 (`Win32KeyBehavior`) it does the same for a key in a `Browser`:
    SWT's Edge sends a key with Ctrl or Alt, or one that types no character, to
    the `Browser` from WebView2's `AcceleratorKeyPressed`, and the window's
    native accelerators never see it. The consumed key is marked handled, so
    WebView2 does not also act on it (Ctrl+F would open WebView2's find box).
- Alt and a letter or digit in the Markdown preview's `Browser` reaches no
  menu bar mnemonic on win32 either: SWT's Edge never sends it to the shell as
  `WM_SYSCHAR`. `BrowserBehavior.menuMnemonics` (`Win32BrowserBehavior`)
  consumes such a key that the window filter left and posts `WM_SYSCOMMAND`
  with `SC_KEYMENU` and the key to the shell, through SWT's `Control.handle`
  and `internal.win32.OS.SendMessage` by reflection. A member that does not
  resolve logs one WARN, and the key opens nothing.
- A `MenuTable.RADIO` command is a radio item. SWT sends `Selection` to the
  item it deselects too, so the listener runs the command only for the item
  selected.
- The Encoding menu holds Reopen with Encoding and Save with Encoding cascades
  (`EncodingCascade`): the common charsets from the start, and an Other
  cascade disabled until `EncodingChoices` arrives from a worker, filled again
  when a keymap change rebuilds the menus. `EncodingCascade.fill` adds
  `SLICE` (5) charsets per posted task and enables Other after the last: on
  GTK 4 each `MenuItem` walks SWT's nested popover models, and one fill of
  every charset blocks the UI thread for 1.4 to 2 s. A disposed Other or a
  later `build` stops a running fill. Reopen with Encoding starts with
  Automatic Detection, which calls `ApplicationController.reopenWithDetection`.
- The Macros menu lists the saved macros after a separator (`SavedMacroItems`),
  each with its key as the item's accelerator, built with the menu bar rather
  than on `Show` so the keys work before the menu first opens. The items are
  enabled from `CommandStates.savedMacroEnabled` with the other items.
- A new keymap, from Preferences or the macros folder, keeps the bar
  (`MainMenuBar.apply`): each item takes its new keys and accelerator and the
  saved macro items are replaced. Do not replace the bar: on GTK 4 a replaced
  bar followed by a dialog closing crashes the JVM in `gtk_widget_has_focus`.
- The Window menu lists the windows, when there are several, and the open
  documents, numbered in that order, the first nine as mnemonics. On cocoa it
  starts with Minimize (`CommandId.MINIMIZE`, `Cmd+M`) and Zoom
  (`CommandId.ZOOM_WINDOW`, no key), then a separator; SWT adds neither to an
  application-defined Window menu. Elsewhere `MenuBehavior.systemCommands`
  returns both (`MenuTable.TITLE_BAR_COMMANDS`), so the menu leaves them to the
  title bar; the command palette and the Shortcuts tab list both on every platform.
  `MINIMIZE` runs `MainView.minimize` and is enabled while
  `MainView.minimizeSupported` holds; `ZOOM_WINDOW` runs `MainView.zoom`
  (toggles `Shell.setMaximized`) and is always enabled. `MainWindow` applies
  both to the active shell when it owns it at any depth
  (`ActiveWindow.ownedBy`), else to its own shell.
- `RecentMenus` lists in File > Recent Files the recent files above Open All,
  Clean Up and Clear Recent Files, and in File > Recently Closed the closed
  files above Clear Recently Closed, each rebuilt when its menu shows and
  numbered as the Window menu is; a path's `&` is doubled.
- The View menu's Syntax cascade and the status bar's language popup show the
  app's `SyntaxMenu`: the recently chosen grammars and a separator, Plain Text,
  then one cascade per category. `MainMenuBar` rebuilds the cascade's entries
  above Reload Grammars on each show, and the popup on each click.

### Keyboard context menus

Shift+F10 and the Menu key send `MenuDetect` with `SWT.MENU_KEYBOARD`. For a
`Table`, `Tree` or `Canvas` SWT reports the pointer on GTK 3, and for a `Tree`
or `Canvas` on win32, so each listener sets `event.x` and `event.y` from
`KeyboardMenu`: below the selected or focused row, the selected tab, or the hex
caret. A `StyledText` places it below the caret itself.

- A row point is read after `MenuBehavior.showMenuRow`, which on cocoa and
  win32 scrolls a partly hidden row whole into view within the call. GTK
  applies that scroll over later frames and not always to the nearest place, so
  there the row stays and the point is the bottom of its visible part.
- The point is clamped to the visible rows, since a cocoa table reports rows in
  document coordinates.
- GTK 4 SWT sends no keyboard `MenuDetect` and delivers no key for the Menu
  key, so each site calls `KeyBehavior.hookMenuKey`, which on GTK 4 turns
  Shift+F10 into that event and shows the control's menu.
- cocoa sends a keyboard `MenuDetect` only for a non-mouse `menuForEvent`, such
  as VoiceOver's menu command.
- The tab strip takes keyboard focus through Ctrl+Shift+Tab from the editor
  (win32) and through F6 ([Focus regions](#focus-regions)); Ctrl+Tab leaves
  focus in the editor.

On cocoa SWT lists `AXShowMenu` (VO+Shift+M) for every control with a menu or a
`MenuDetect` listener, but its own action opens nothing for the Basic
preview's `StyledText`, opens the editor's menu only while the pointer is over
the editor text, and misses intermittently on Search Results, Bookmarks and the
Workspace Browser (measured on macOS 27). `AccessibleLabels.openMenuOnAction`
gives the editor's `StyledText`, the preview, the results and Bookmarks tables
and the Browser tree an accessible action answering `AXShowMenu` through
`KeyboardMenu.open`: a keyboard `MenuDetect` and the control's menu at the
event's point. The editor's `MenuDetect` listener shows `EditorMenu` at
`EditorPane.menuLocation`; the tables and the tree show their menus at
`KeyboardMenu.below` of the selected row. SWT adds its own `AXShowMenu` after
the action's, so the action list names it twice on each.

`TabStrip` gives its `CTabFolder` the same action, so VoiceOver names a tab's
action "show menu" instead of "action 1". SWT's action event carries no child
id, so every tab lists the action in place of `AXPress`, and each opens the
selected tab's menu below it, as the menu key does.

AppKit shows a pop-up menu's first item above the point SWT requests. Each
keyboard menu requests `MenuBehavior.popupLocation` of the point its top
belongs at: `KeyboardMenu.place` for the tab strip, the Workspace Browser,
Bookmarks, Search Results and the hex view; `EditorPane.menuLocation` for the
editor; and a `MenuDetect` listener on the preview, which passes
`StyledText`'s point through `place`. `CocoaMenuBehavior` moves the point down
by `POPUP_RISE`, chosen once from `OsTraits.macMajorVersion`; the other
platforms return it unchanged.

| macOS major version | `POPUP_RISE` |
|---|---|
| 1 through 15 (`RISE_THROUGH_15`) | 6 pt, measured on the macOS 15 runners |
| Any other, unparsable included (`RISE_FROM_26`) | 1 pt, measured on macOS 27; macOS 26 not measured |

A JVM built against an older SDK reads 16 to 25 on macOS 26 and later, which
takes 1 pt. On macOS 27 AppKit adds a native Ask Siri row, about 33 pt tall,
above QCaret's items; the rise is measured to QCaret's first item, not the
panel's top.

### Editor context menu

`EditorMenu` is the context menu of the text views, `MenuTable.EDITOR_MENU`
with the Edit menu's Format, Encode/Decode and Convert Case cascades: one popup
per window, built on its first show and again after a key change. One popup
per view stalls a file open on GTK 4. `SWT.MenuDetect` on each view's
`StyledText` makes that view the tab's focused view; a pointer request calls
`EditorInput.menuFromView`, and a keyboard request opens below the caret and
moves nothing. An item runs through that view's `EditorInput.execute`, so in a
split it acts on the view clicked; a command the view does not run (the Format
commands) goes to `ApplicationController.execute`, whose active view is the
one clicked. The popup holds the view weakly, so it does not keep a closed
document.

### macOS application menu

`AppMenu.hook` passes the window set's actions to `MenuBehavior.hookAppMenu`,
which `CocoaMenuBehavior` wires to the system's application menu; elsewhere it
hooks nothing. `MenuBehavior.systemCommands` names the commands the menu bar
leaves out: About, Preferences and Quit on cocoa, Minimize and Zoom elsewhere.

- About, Quit and Preferences run `ABOUT`, `QUIT` and `PREFERENCES` in the
  window activated last and are left out of the menu bar; Hide, Hide Others and
  Show All stay native. Quit with no target window runs `requestQuit`.
- A system quit request (Cmd-Q, logout) arrives as a Display `SWT.Close`, which
  is vetoed and runs `WindowSet.requestQuit`, so the unsaved-changes prompts of
  every window and the ordered quit always run.
- A file opened with QCaret (Open With, a Dock drop) arrives as
  `SWT.OpenDocument` and goes to `WindowSet.openFile`. A null or empty name
  opens nothing, and a name that does not parse logs a warning, since an
  exception there reaches the event loop.
- A cold start gets the files as events in its first event-loop passes. A
  start that names nothing runs `LaunchDocuments.collect`
  (`CocoaLaunchDocuments`, `DocumentEventLoop`) right after the Display,
  before `AppMenu.hook`, and starts with the files it collects as file
  arguments, keeping the session as a start with file arguments does. A launch
  that hands off to a running instance takes them with `LaunchDocuments.await`,
  which waits up to 1 s for the first event and 200 ms after the last
  ([qcaret-launcher](../../qcaret-launcher/README.md)).
- The Workspace Browser deletes on Backspace too (`BrowserKeys`): the key
  labeled delete on a Mac keyboard sends Backspace.
- A tool window has the main menus. The menu bar shows the key window's menus,
  and a window without a menu bar shows only the application menu, so
  `Dialogs.shell`, for each modeless shell, and `DiffWindow` call
  `MenuBehavior.toolWindowMenus` with `ToolMenuBars.of(owner)`, the main
  window's `ToolMenuBars` found through the owner chain. On cocoa that builds a
  `MainMenuBar` over the main window's controller; other platforms build none.
  - Its items act on the main window, except Close (`Cmd+W`,
    `MainMenuBar.closesToolWindow`), which closes the tool window, and the
    `ToolCommands` a tool window passes `Dialogs.shell` (a Hex Viewer's, in
    [Hex view](hex-view.md)), which run on the tool window. Both stay enabled.
  - Minimize and Zoom act on the tool window (Minimize through
    [`WindowStacking.minimize`](#always-on-top)).
  - The bars sync enablement with the main window's and are rebuilt on a
    keymap change. A modal dialog gets none, so no command runs in a main
    window it blocks.

Unverified: the Finder Open With menu, Hide Others and Show All.

## Toolbar

`MainToolBar` is a fixed row under the menu bar, shown unless `ui.toolbar` is
false: New, Open, Save, Save All, Print, Undo, Redo, Cut, Copy, Paste, Find,
Replace, HyperSearch, Zoom In, Zoom Out. The bar has `SWT.RIGHT`, so a text
item's label sits on the icon row; without it GTK 3 puts the label under an
empty icon slot and the row grows for a Markdown tab.

- Each button runs its command through `ApplicationController.execute`, shows
  the command and its keys as the tool tip, and carries the command as data
  for its accessible name ([Accessible names](#accessible-names)).
- Enablement syncs from `CommandStates` with the menu bar, and `EDIT_STATE` on
  each status read, coalesced with the status bar.
- `MarkdownSwitch` adds Source, Split and Preview at the end while the selected
  tab is a Markdown tab, and `MarkdownToolItems` the Markdown actions button
  after them ([Markdown preview](markdown-preview.md#tab-frame)). The button is
  an `SWT.PUSH` item whose icon draws its down arrow in the toolbar's ink:
  win32 draws an `SWT.DROP_DOWN` item's arrow black whatever the toolbar's
  colors.
- A click that left the focus on the bar returns it to the pane that had it
  last, the preview or the editor (`PaneFocus`), so Zoom In from the toolbar
  zooms the same pane again.
- The row is as high as a hidden probe toolbar holding an icon item and a text
  item, and centers the bar in it, so it keeps one height across tabs; on win32
  the Markdown switch's text items make a bar taller.

### Toolbar overflow

`ToolbarOverflow` holds the bar in a clipping composite at no less than its
preferred width, and shows a More button at the row's end while an item lies
past the clip. While More shows, the clip ends at the right edge of the last
item that fits whole beside it; `hidden()` lists the items past that edge.

- More's menu lists the hidden items in toolbar order, built when it opens:
  each with its command's title, `MenuIcons` icon, checked and enabled state
  and a disabled item's reason; a `ToolMenu` drop-down as a cascade of its own
  menu. Choosing an item runs the item's `Selection` as a click does, a check
  item flipped first.
- The bar is never narrowed: a GTK 3 toolbar allocated less than its preferred
  width shows its own overflow arrow, whose entries run no command. Neither
  GTK 3 nor GTK 4 wraps a `SWT.WRAP` toolbar into a second row.

## Status bar and title

The status bar shows a notice for 8 s (`NOTICE_MILLIS`), the Warnings link to
Show Log while a WARN or ERROR line is unseen, and the selected document's
read-only marker, line and column, selection, encoding, line endings, language
and, while a Markdown preview shows, its renderer (`StatusFields`). Left of the
read-only marker, `WindowMacroDialogs` shows the macro field `showMacroStatus`
sets: the recording marker or a run's progress; it takes no room while empty.
A caret move or state change schedules one read on the next UI turn; further
changes before it share that read.

While the `BusyCounter` counts an active operation, `WindowBusyCursor` shows
`PlatformTraits.busyCursor` over the shell, each editor
(`EditorPane.setWindowBusy`) and each shell the window owns, with their
`StyledText` controls; a Show filter, added only while busy, sets it on an
owned shell that opens meanwhile
([busy cursor](../../qcaret-app/docs/views-and-commands.md#busy-cursor)).

`StatusMenus` opens popups from the fields, each below its field as the
language popup does, and sets each field's tool tip to its action:

| Field | Popup |
|---|---|
| Encoding | Reopen with Encoding and Save with Encoding, the Encoding menu's `EncodingCascade`s; built on the first click and kept, since its Other cascades list every charset |
| Line endings | LF, CRLF and CR as radio items running the Line Endings commands; built on each click |
| Preview, while it names a renderer | Basic and Browser as radio items running View > Markdown View's commands |

Browser is disabled where it cannot run, with the reason in its tool tip, or
in its label on GTK 4, which drops menu tool tips (`MenuBehavior.label`).

`MemoryGauge` ends the bar while `ui.memoryIndicator` is on and is excluded
from the layout while it is off. It paints `MemoryFields.text` over a bar
filled to `MemoryFields.fill`, mixing the canvas's foreground into its
background at each paint, so it follows the native theme. The ink moves toward
white or black until it has 4.5 contrast with the background
(`SwtThemeService.readable`), because after a live change on cocoa SWT can
report a foreground close to the background. A left click calls
`ApplicationController.collectGarbage`. Its width only grows, so a refresh
does not move the fields beside it.

The window title is `CommandStates.windowTitle`, set with the status fields and
the menu and toolbar edit state on the UI turn after a state change; requests
before then share that update (`StatusUpdates`). While an editor holds its
redraws (`EditorView.holdRedraw`), updates wait for the release, which posts
one. A macro run releases its view for one turn at each refresh
([Macros](../../qcaret-app/docs/macros.md)), so the status bar updates and
paints with the editor there and once after the run. `Gui` calls
`showStatusNow` after `startSession`, so the untitled document's title does not
wait for the startup events to drain.

`StatusText` sets the field texts and the macro status:

- A text that fits its field is set in place and the field painted, with no
  layout. The position, selection and macro fields keep the widest width they
  have shown, so a shorter count fits; any other field fits only at its exact
  width.
- A text that does not fit sets every text and lays the bar out under the
  bar's redraw hold, then paints the bar and its fields before returning. On
  win32 a label paints its new text at its old size as it is set, so without
  the hold a text shows cut or beside old text for a frame.

## Fonts

`setFontSize` creates the new editor font, calls `EditorPane.setFont` on every
editor and disposes the old font. The widgets, the menu bar and the focus stay;
nothing is rebuilt. `setFontFamily` does the same and also moves open
comparison windows, text windows and the replace preview to the family; text
windows and the preview keep the default size.

`EditorFonts.family` resolves the saved family on the UI thread: one that
`Display.getFontList` does not hold, or whose `i` and `W` measure differently,
gives way to `Dialogs.monospaceName` with one WARN per window, and the saved
value stays. The Appearance tab keeps the scanned families `EditorFonts.listed`
finds in one `Display.getFontList` pass, since a font file's family can be
missing from it (macOS: `.SF NS Mono`, `Courier`), and adds a saved family the
list lacks, so OK does not drop it.

## Placement

- `place` sizes and positions the shell through `WindowGeometry` before `open`,
  as `WindowPlacement` runs it. On Wayland
  (`org.eclipse.swt.internal.gdk.backend` is `wayland`) the position is skipped
  and the size applies. On win32 `computeTrim` overstates the height once a
  menu bar is set, so the window is placed again with the trim measured from
  the sized shell, then fitted into its monitor's work area
  (`WindowGeometry.fit`): a placement without a location keeps the position
  Windows chose at creation, which can put a tall window under the taskbar.
- `open` reads `getMaximized`, opens the shell and passes both to
  `WindowPlacement.afterOpen`. GTK 4 drops a maximize requested before the
  shell maps, so `Gtk4WindowPlacement` maximizes the shell again; the other
  classes do nothing. The launcher's first window, every later window
  (`WindowSet.Factory`) and a theme rebuild's new window open through it.
- Every unmaximized move and resize outside full screen records the normal
  bounds, which `windowBounds` returns for the quit to save.
- `WindowDialogs.rememberSize` gives the resizable windows (`preferences`,
  `shortcuts`, `palette`, `quickOpen`, `hyperSearch`, `replace`, `report`,
  `compare`, `guide`, `text`, `log`) their last size after they open, inside
  the monitor's work area
  ([dialog placement](dialogs-and-docks.md#dialog-placement)), and keeps a size
  that changed when the window closes.
- The window icon is the `qcaret-*.png` set at 16 to 256 px
  (`Icons.Variant.DARK`).

## Always on Top

View > Always on Top runs `AlwaysOnTop` in app, which calls `MainView.setOnTop`
and reads `onTopSupported`; `MainWindow` passes both to
`WindowStacking.PLATFORM` (`ui.swt.platform`), which `PlatformTraits.stacking`
chooses on first use, after the Display exists. SWT has no public call, so each
implementation reaches SWT internals by reflection and the product compiles
against every platform's SWT jar. `ArchitectureTest.reflectionOnlyInExceptionClasses`
allows reflection only in the `ui.swt.platform` classes the
[module README](../README.md) names, `core.io.Flock`, and the foreign-function
callers `Win32MenuThemes` and `core.util.os.WindowsForegroundRights`.

| Platform | Class | Call | Verified |
|---|---|---|---|
| win32 | `Win32Stacking` | `OS.SetWindowPos` on `Control.handle` with `HWND_TOPMOST` or `HWND_NOTOPMOST`, no move, size or activation | In CI: `WS_EX_TOPMOST` each way |
| cocoa | `CocoaStacking` | `NSWindow.setLevel` on `Shell.window`, floating (3) or normal (0), also on the window's dialogs | In CI: the window's level and a dialog's, each way |
| GTK 3 on X11 | `GtkX11Stacking` | `GTK3.gtk_window_set_keep_above` on `Shell.shellHandle` | Under Xvfb: `_NET_WM_STATE_ABOVE` set and cleared when the window maps |
| GTK 3 on Wayland, GTK 4 | `WindowManagerStacking` | None | Item disabled |

- A member that does not resolve, or a call that fails, logs one WARN and
  leaves the stacking unsupported (`PlatformStacking`); nothing throws to the
  caller. Always on Top, and Window > Minimize on cocoa, are disabled at the
  next menu sync.
- `WindowStackingTest` fails on its platform when an SWT upgrade removes a
  reflected member.
- On a mapped GTK window the toggle is a request to the window manager; Xvfb
  has none, so a live toggle is unverified.
- Dialogs stay above the window. On GTK a dialog is transient for its parent
  and the find bar's history list, an `SWT.ON_TOP` shell, is an
  override-redirect popup; win32 makes a topmost window's owned windows
  topmost. On cocoa a Display `SWT.Show` filter in `CocoaStacking` raises each
  shell opened under a floating window, at any depth, to the floating level,
  and returns it to normal with the window; an `SWT.ON_TOP` shell keeps its
  level. Native file and message dialogs are sheets or modal panels, which
  AppKit stacks above. Only GTK on X11 is measured.
- When unsupported on GTK 3 the item's tool tip names the window manager's
  window menu (`WindowStacking.explainUnsupported`, a no-op on win32 and
  cocoa). SWT drops menu item tool tips on GTK 4.

### Minimize

Window > Minimize (`MINIMIZE`) calls `WindowStacking.minimize` through
`MainWindow.minimize`; on every platform but cocoa that is
`Shell.setMinimized`. SWT makes a shell with a parent an AppKit child window of
it (`Shell.updateParent`), and AppKit takes the parent off screen while a child
window is miniaturized.

- `CocoaStacking.minimize` removes a tool window from its owner's children
  (`NSWindow.removeChildWindow`) before it miniaturizes, and adds it back above
  the owner (`addChildWindow`) on `SWT.Deiconify`, unless the owner is hidden
  or minimized then.
- The title bar's button minimizes without `WindowStacking`: a Display
  `SWT.Iconify` filter in `CocoaStacking`, added on the Display current when
  the stacking is created, removes such a tool window from the children and
  brings the owner back (`NSWindow.orderFront`); it rejoins on restore the same
  way.
- `isVisible` stays true for an owner AppKit took off screen; `occlusionState`
  shows it.
- `MainView.minimizeSupported` is `WindowStacking.minimizeSupported`:
  `supported` on cocoa, true elsewhere, so Minimize stays enabled on GTK 3
  under Wayland and on GTK 4. While the cocoa stacking is unsupported, Minimize
  is disabled, and `CocoaStacking.minimize` and the `SWT.Iconify` filter do
  nothing, also after a failed `removeChildWindow`; the title bar's button
  then takes the owner off screen with the tool window.

## Full Screen

View > Full Screen (F11; Control+Command+F on macOS) calls
`MainView.setFullScreen` with the opposite of `fullScreen`; `MainWindow` passes
both to `FullScreen` (`ui.swt.platform`), which `PlatformTraits.fullScreen`
creates per window. The state is not saved. While full screen, the bounds
tracking skips every event, so `windowBounds` and `windowMaximized` report the
window before full screen, which a quit saves. Esc does not leave full screen.

| | win32, GTK (`NativeFullScreen`) | cocoa (`CocoaFullScreen`) |
|---|---|---|
| State | The last request, set before `Shell.setFullScreen(true)` and cleared after `setFullScreen(false)` | `Shell.getFullScreen`, which the title bar button also changes |
| Change | During the call on win32; a window manager request on GTK | An AppKit animation into a space of its own, after the call returns |
| Menu bar | Stays in the window | The system menu bar, shown when the pointer reaches the top edge |

`NativeFullScreen` sets the state before the call because win32 sends size
events inside it, which must count as full screen. AppKit ignores a change
requested during its animation, so `CocoaFullScreen` holds a request made
within `SETTLE_MS` (1 s) of the previous change until then, makes it again
while the shell does not show it (at most `RETRIES`, 5), and the check item
shows the held request.

SWT's `Shell.setBounds` and `setSize` leave full screen on cocoa and GTK, so
nothing resizes the main shell after `place`.

## Theme rebuild

On win32 a switch of the side `ui.theme` resolves to replaces each main
window's controls, since win32 controls read the native theme only when
created; GTK and cocoa never rebuild. `WindowViews` stages a hidden window one
tab per UI turn behind a `MainWindowSlot`, swaps it in, and reopens the tool
windows. Detail is in [Theme rebuild](theme-rebuild.md).

## Accessible names

`AccessibleName` (`ui.swt.platform`) sets the name a screen reader reads for a
control, and passes a description listener to `AccessibleLabels.describe`. On
cocoa (`CocoaAccessibleLabels`) the name is also the accessible description,
and `attach` adds `ACC.ROLE_GROUP`: VoiceOver reads a `Canvas` without a role
as `SWTComposite` with a blank description and does not read its name.
`attachKeepingRole` leaves the control's own role.

| Control | Name | Role on cocoa |
|---|---|---|
| `TabStripButtons` group | Tab buttons | group |
| New, tab list, Close | The tool tip, with the keys | push button |
| `OverviewStrip` | Overview | group |
| `MemoryGauge` | Memory and its text, such as `Memory 312/4096 MB` | group |
| Each view's `StyledText` (`EditorTab`) | The tab title, following each change; in a split with the view's place (`ViewNames`), such as `one.txt, top view` | text |
| Workspace Browser `Tree`, Search Results and Bookmarks `Table` | Workspace Browser, Search Results, Bookmarks | own |
| Each tab's frame, listed by `listChildControls` | The tab's text, following each change | group |

SWT on GTK calls Java accessibility listeners only for the controls it draws,
not for native widgets such as a tool item or a `Tree`. `ToolBarNames.attach`
names each toolbar item that carries a `CommandId` by the command's title, and
`ToolBarNames.name` a `ToolMenu` drop-down added later by its title, through
the toolbar's `Accessible` and through `NativeNames`. `OutlineDock` names its
`Tree` Outline, and the other docks their lists by the dock, through
`AccessibleName` and `NativeNames`. `Gtk3NativeNames` sets `accessible-name`
on the widget's ATK object through SWT internals (a tool item's on the
GtkButton inside it); `NoNativeNames`, on every other platform, sets nothing.
Read through AT-SPI under Xvfb (GTK 3.24.41, GTK 4.14.5):

| Platform | Toolbar icon buttons | Outline `Tree` |
|---|---|---|
| GTK 3 | The command title, such as `Find`; the tool tip is the description | `Outline` |
| GTK 4 | The tool tip, which GTK 4 reads as the name: `Find (Ctrl+F)` | Absent from AT-SPI, items included; SWT 3.135.0 binds no `gtk_accessible_*` call |
| win32 | The command title, from `ToolBarNames` (unverified) | `AccessibleName` (unverified) |
| cocoa | The item's tool tip | `AccessibleName` (unverified) |

The gutter is painted in the `StyledText` left margin and is no separate
control. A `ToolIcons.item` tool item reads its tool tip as its title on
cocoa (`ToolItem`), and the read-only `StyledText` views of Compare and Replace
in Results take the `Label` before them (`StyledText.getAssociatedLabel`).

On cocoa the panes' elements report the tab strip's `AXTabGroup` as their
parent, but SWT's `CTabFolder` lists only its tabs as children, so VoiceOver
navigation reaches no pane. `AccessibleLabels.listChildControls`, called by
`TabStrip`, appends the folder's visible child controls (the selected tab's
frame, `TabStripButtons`, the chevron) to `AXChildren` after the tabs, and
gives a tab's frame on its first listing the group role and the tab's text as
its name and description. SWT's `AXTabs` answer calls the same `getChildren`
with `getChildCount`'s count, where `AXChildren` passes 0 or `ACC.VISIBLE`, so
the listener adds `TABS_MARK` to the count and leaves `AXTabs` to the tabs;
`CocoaAccessibleLabelsTest` fails on the macOS runners if an SWT upgrade
changes that.

## Platform traits

Every platform difference in the view layer goes through `PlatformTraits`
(`ui.swt.platform`), answered by `Win32Traits`, `CocoaTraits`, `Gtk3Traits` and
`Gtk4Traits`: a value a view class needs is a `PlatformTraits` method, and
behavior that differs is a seam interface whose implementation a
`PlatformTraits` method returns. The toolkit choice, the values, the seams and
the ArchUnit rules that confine them are in
[Platform traits](platform-traits.md).

## File drop and the load row

`MainWindow.acceptDroppedFiles` makes the shell a `DropTarget` for
`FileTransfer` only, so a drag offering no file is never accepted; the
platforms pass a drop over a child to the nearest target above it.

- Every drop is a copy, also after the user changes the operation mid-drag:
  accepting a move has the source delete the file.
- `dropped` parses the names and calls `ApplicationController.openDropped`; a
  name that does not parse shows the open failure and the rest open. A dropped
  folder is ignored
  ([workspace folder and browser](../../qcaret-app/docs/workspace-and-navigation.md#workspace-folder-and-browser)).
- The editor has no `DragSource`: a drag in the text selects.

| Platform | Drop |
|---|---|
| GTK 3 | Measured with an XDND source in another process: a drop over an empty window and over the `StyledText` opens a tab with a copy, and a text drag is refused. A drag from the workspace browser opens over the `StyledText` and the tab strip (`WorkspaceDockLayoutTest`) |
| GTK 4 (`SWT_GTK4=1`) | A drop from another process reaches no target. A drag from the workspace browser opens over the `StyledText` and the tab strip (`WorkspaceDockLayoutTest`) |
| win32, cocoa | Unverified |

A `ProgressRow` shows what `DocumentsView.showLoadProgress` passes, above the
status bar, and takes no room while hidden. While it shows, a Display `KeyDown`
filter sends Esc from any control of the shell to the cancel and consumes it,
which covers a window with no tab and keeps Esc from also dropping carets.
