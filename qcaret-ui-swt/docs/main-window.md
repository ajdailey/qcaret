# Main window

`MainWindow` and the controls around the editors: layout, tabs and tab moves,
focus regions, context menus, the toolbar, the status bar, fonts, placement,
Always on Top, full screen, file drop and accessible names, in `ui.swt` of
[qcaret-ui-swt](../README.md). The menu bar, the theme rebuild and the platform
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
- The pane that took the focus last is the tab's focused view.
- `attach` connects the controller: menu items run
  `ApplicationController.execute`, and a window-system close request runs
  `closeWindow`.
- `MainWindow` asks the controller to check the open files whenever the shell
  is activated.
- `open` sets the shell's minimum width from its content (`MainWindowMinimum`).
  Controls after the find field clip past the edge.

## Tabs

`TabStrip` owns the `CTabFolder` and its listeners; an `EditorTab` per
document is the item's data and the controller's `TabView`.

`TabMenu` is the one context menu of every tab; its items act on the tab it
opened for. A tab's close button and a middle click ask the `DocumentController`
to close it.

Dragging a tab within the strip moves it. An item cannot change position, so
the move disposes and recreates it. `TabStrip` ignores the `Selection` that
`CTabFolder` sends for a neighbor while the selected item is disposed, so the
moved tab stays shown. A tab close ignores that `Selection` too, and the
controller selects the tab shown next (see
[Windows and tabs](../../qcaret-app/docs/windows-and-tabs.md#tab-close)).

A closed tab's panes stop following their models at the close
(`EditorPane.release`). `DeferredDisposal` hides the tab's control at once and
disposes it in later UI tasks, each stopping after 20 ms.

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
Close, always shown. New and Close run `NEW` and `CLOSE` through
`ApplicationController.execute`, so Close asks about unsaved changes.

`TabList` fills the list menu on each show; a choice runs
`CTabFolder.setSelection` and sends the folder `Selection`, the path a tab click
takes.

SWT's chevron cannot be hidden through public API. `TabStripButtons` sets a
`CTabFolderRenderer` that draws nothing for it and holds its `ToolBar` at zero
width on each resize, so no second list control shows. A `showList` request
opens the list menu.

`CTabFolder` can leave a selected new last tab hidden; `TabList.showSelection`
turns MRU mode on and off once to show it.

The mouse wheel over the strip or the buttons selects the previous tab (wheel
up) or the next tab (wheel down).

`TabRowWheel` is a `Display` filter, since win32 sends the wheel to the focused
control rather than the one under the pointer. It cancels the event for that
control.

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

- A region is skipped while its control is disposed, hidden, disabled or of zero
  size, and the tab row while it has no tab. So a Markdown tab in Source has no
  preview stop, and in Preview no editor stop.
- `EditorTab` focuses a tab's view through `ViewFocus` when a document shows, a
  tab closes or a split changes: at once in the active window, otherwise at the
  window's next `SWT.Activate` or raise. SWT GTK activates the window of a
  control that takes focus, so focusing at once would pull a background window to
  the front and make it the handoff target.
- A focus the user asks for, such as the find bar, a tab click or `F6`, drops a
  waiting request first.
- The tab row takes focus through `forceFocus`, since `CTabFolder.setFocus`
  passes it to a child such as the chevron's tool bar.
- A click that selects another tab focuses that tab's view (`TabClick`, then
  `EditorTab.focusShown`); a click on the selected tab focuses the row. The
  frame records its focused editor at `SWT.Hide`; without it, on cocoa, a click
  back to a split tab focuses the first half.
- `move` does nothing while focus is in another shell: on macOS a tool window
  in front keeps the main window's menu bar and its `F6`.

## Menus

`MainMenuBar` builds each window's menu bar from `MenuTable` and the `Keymap`;
the menu bar, listed entries, the Encoding menu, radio items, the macOS
application menu and tool window menus are in [Menus](menus.md).

### Keyboard context menus

Shift+F10 and the Menu key send `MenuDetect` with `SWT.MENU_KEYBOARD`. For a
`Table`, `Tree` or `Canvas` SWT reports the pointer on GTK 3, and for a `Tree`
or `Canvas` on win32, so each listener sets `event.x` and `event.y` from
`KeyboardMenu`: below the selected or focused row, the selected tab, or the hex
caret.

- A row point is read after `MenuBehavior.showMenuRow` and clamped to the
  visible rows.
- GTK 4 SWT sends no keyboard `MenuDetect` and delivers no key for the Menu
  key, so each site calls `KeyBehavior.hookMenuKey`, which on GTK 4 turns
  Shift+F10 into that event and shows the control's menu.
- cocoa sends a keyboard `MenuDetect` only for a non-mouse `menuForEvent`, such
  as VoiceOver's menu command.

On cocoa SWT lists `AXShowMenu` (VO+Shift+M) for every control with a menu or a
`MenuDetect` listener, but its own action does not open the menu reliably.
`AccessibleLabels.openMenuOnAction` gives the editor's `StyledText`, the
preview, the results and Bookmarks tables and the Browser tree an accessible
action answering `AXShowMenu` through `KeyboardMenu.open`: a keyboard
`MenuDetect` and the control's menu at the event's point.

`AccessibleLabels.openTabMenuOnAction` gives `TabStrip`'s `CTabFolder` the same
action, and each tab an action of its own, which selects the tab and opens its
menu. On cocoa `CocoaTabElements` therefore puts one lightweight `Accessible`
per tab in the folder's `AXChildren` and hit test: SWT's `AccessibleActionEvent`
carries no child id. `AXTabs` and the focused element stay SWT's.

AppKit shows a pop-up menu's top 6 pt above the point SWT requests. Each
keyboard menu requests `MenuBehavior.popupLocation` of the point its top belongs
at, through `KeyboardMenu.place` or `EditorPane.menuLocation`.
`CocoaMenuBehavior` moves the point down by `POPUP_RISE`; the other platforms
return it unchanged.

### Editor context menu

`EditorMenu` is the context menu of the text views, `MenuTable.EDITOR_MENU`
with the Edit menu's Format, Encode/Decode and Convert Case cascades. It is one
popup per window, built on its first show and again after a key change; one popup
per view stalls a file open on GTK 4.

- An item runs through that view's `EditorInput.execute`, so in a split it acts
  on the view clicked. A command the view does not run (the Format commands)
  goes to `ApplicationController.execute`.
- The popup holds the view weakly, so it does not keep a closed document.

## Toolbar

`MainToolBar` is a fixed row under the menu bar, shown unless `ui.toolbar` is
false: New, Open, Save, Save All, Print, Undo, Redo, Cut, Copy, Paste, Find,
Replace, HyperSearch, Zoom In, Zoom Out. The bar has `SWT.RIGHT`, so a text
item's label sits on the icon row; without it GTK 3 puts the label under an
empty icon slot and the row grows for a Markdown tab.

- Each button runs its command through `ApplicationController.execute` and
  carries the command as data for its accessible name ([Accessible
  names](#accessible-names)).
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

### Toolbar overflow

`ToolbarOverflow` holds the bar in a clipping composite at no less than its
preferred width, and shows a More button at the row's end while an item lies
past the clip.

- More's menu lists the hidden items. Choosing one runs the item's `Selection`
  as a click does.
- The bar is never narrowed: a GTK 3 toolbar allocated less than its preferred
  width shows its own overflow arrow, whose entries run no command.

## Status bar and title

The status bar shows the window's `NoticeQueue` notices, each for 8 s
([notices](../../qcaret-app/docs/views-and-commands.md#notices)), the Warnings
link to Show Log while a WARN or ERROR line is unseen, and the selected
document's read-only marker, line and column, selection, encoding, line endings,
language and, while a Markdown preview shows, its renderer (`StatusFields`).
`WindowMacroDialogs` shows the recording marker or a run's progress beside them.
A caret move or state change schedules one read on the next UI turn; further
changes before it share that read.

While the `BusyCounter` counts an active operation, `WindowBusyCursor` shows
`PlatformTraits.busyCursor` over the shell, each editor
(`EditorPane.setWindowBusy`) and each shell the window owns, with their
`StyledText` controls; a Show filter, added only while busy, sets it on an
owned shell that opens meanwhile
([busy cursor](../../qcaret-app/docs/views-and-commands.md#busy-cursor)).

`StatusMenus` opens popups from the encoding, line-ending and preview fields.
The encoding popup is built on the first click and kept, since its Other
cascades list every charset.

`MemoryGauge` ends the bar while `ui.memoryIndicator` is on. A left click calls
`ApplicationController.collectGarbage`.

`documentStateChanged` sets the window title (`CommandStates.windowTitle`) at
once, so it paints in the same frame as the tab selection. The status fields and
the menu and toolbar edit state follow on the UI turn after a state change;
requests before then share that update (`StatusUpdates`). While an editor holds
its redraws (`EditorView.holdRedraw`), updates wait for the release, which posts
one. A macro run releases its view for one turn at each refresh
([Macros](../../qcaret-app/docs/macros.md)). `Gui` calls `showStatusNow` after
`startSession`, so the status bar does not wait for the startup events to drain.

`StatusText` sets the field texts. A text that does not fit lays the bar out
under the bar's redraw hold: without it win32 shows cut or overlapping text for
a frame.

## Fonts

`setFontSize` creates the new editor font, calls `EditorPane.setFont` on every
editor and disposes the old font; nothing is rebuilt. `setFontFamily` does the
same and also moves open comparison windows, text windows and the replace
preview to the family; text windows and the preview keep the default size.

`EditorFonts.family` resolves the saved family on the UI thread: one that is not
installed or not monospaced gives way to `Dialogs.monospaceName` with one WARN,
and the saved value stays.

## Placement

- `place` sizes and positions the shell through `WindowGeometry` before `open`.
  On Wayland the position is skipped and the size applies. On win32 the window
  is placed again with the trim measured from the sized shell, then fitted into
  its monitor's work area.
- `open` reads `getMaximized` and `getSize`, opens the shell and passes them
  to `WindowPlacement.afterOpen`. Callers must place the shell before
  `setMaximized(true)`: on win32 a `setBounds` or `setSize` on the hidden
  maximized shell cancels the maximize.
- `toFront` unminimizes the shell and raises it through `WindowRaise`
  ([Raise](#raise)).
- Every unmaximized move and resize outside full screen records the normal
  bounds, which `windowBounds` returns for the quit to save. On GTK 4 SWT
  misreads the surface state, so `windowMaximized` reports false for a maximized
  shell and the next session opens unmaximized.
- `WindowDialogs.rememberSize` gives the resizable windows (`preferences`,
  `shortcuts`, `palette`, `quickOpen`, `hyperSearch`, `replace`, `report`,
  `compare`, `text`, `log`) their last size after they open ([dialog
  placement](dialogs-and-docks.md#dialog-placement)), and keeps a size that
  changed when the window closes.

## Raise

`MainWindow.toFront` (handed files, the Window menu, quit prompts) calls
`WindowRaise.PLATFORM.raise`, which `PlatformTraits.windowRaise` chooses on
first use. `NativeRaise` calls `Shell.forceActive`. On GTK 3 under X11 SWT's
`forceActive` sends the time of QCaret's own last input, and a window manager
with focus-stealing prevention refuses a request older than the user's last
input elsewhere, so a launch from a terminal would leave the window behind it.
`GtkX11Raise` focuses with a current X server time instead, read from the
`PropertyNotify` events of a title rewrite. A member that does not resolve or a
call that fails logs one WARN, and later raises use `forceActive`.
`GtkX11RaiseTest` fails when an SWT upgrade removes a reflected member.

After the raise, `toFront` calls `ViewFocus.raised`, so the raised window's
view takes the focus without waiting for its `SWT.Activate`, which a window
manager may send late or not at all ([Focus regions](#focus-regions)).

## Always on Top

View > Always on Top runs `AlwaysOnTop` in app, which calls `MainView.setOnTop`
and reads `onTopSupported`; `MainWindow` passes both to
`WindowStacking.PLATFORM` (`ui.swt.platform`), which `PlatformTraits.stacking`
chooses on first use, after the Display exists. SWT has no public call, so each
implementation reaches SWT internals by reflection and the product compiles
against every platform's SWT jar. `ArchitectureTest.reflectionOnlyInExceptionClasses`
allows reflection only in the `ui.swt.platform` classes the
[module README](../README.md) names, `core.io.Flock`, and the foreign-function
callers `Win32MenuThemes`, `core.util.os.WindowsForegroundRights`,
`core.util.os.PosixRegularOpen` and `core.util.os.MacDialogMemory`.

| Platform | Class | Call |
|---|---|---|
| win32 | `Win32Stacking` | `OS.SetWindowPos` on `Control.handle` with `HWND_TOPMOST` or `HWND_NOTOPMOST`, no move, size or activation |
| cocoa | `CocoaStacking` | `NSWindow.setLevel` on `Shell.window`, floating (3) or normal (0), also on the window's dialogs |
| GTK 3 on X11 | `GtkX11Stacking` | `GTK3.gtk_window_set_keep_above` on `Shell.shellHandle`: a request to the window manager |
| GTK 3 on Wayland, GTK 4 | `WindowManagerStacking` | None; the item is disabled |

- A member that does not resolve, or a call that fails, logs one WARN and
  leaves the stacking unsupported (`PlatformStacking`); nothing throws to the
  caller. Always on Top, and Window > Minimize on cocoa, are disabled at the
  next menu sync.
- `WindowStackingTest` fails on its platform when an SWT upgrade removes a
  reflected member.
- Dialogs stay above the window. GTK and win32 do this themselves. On cocoa a
  Display `SWT.Show` filter in `CocoaStacking` raises each shell opened under a
  floating window, at any depth, to the floating level, and returns it to normal
  with the window; an `SWT.ON_TOP` shell keeps its level.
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
  the owner (`addChildWindow`) on `SWT.Deiconify`.
- The title bar's button minimizes without `WindowStacking`; a Display
  `SWT.Iconify` filter in `CocoaStacking` brings the owner back
  (`NSWindow.orderFront`).
- `MainView.minimizeSupported` is `WindowStacking.minimizeSupported`:
  `supported` on cocoa, true elsewhere, so Minimize stays enabled on GTK 3
  under Wayland and on GTK 4.

## Full Screen

View > Full Screen (F11; Control+Command+F on macOS) calls
`MainView.setFullScreen` with the opposite of `fullScreen`; `MainWindow` passes
both to `FullScreen` (`ui.swt.platform`), which `PlatformTraits.fullScreen`
creates per window. The state is not saved. While full screen, `windowBounds`
and `windowMaximized` report the window before full screen, which a quit saves.
Esc does not leave full screen.

| | win32, GTK (`NativeFullScreen`) | cocoa (`CocoaFullScreen`) |
|---|---|---|
| State | The last request, set before `Shell.setFullScreen(true)` and cleared after `setFullScreen(false)` | `Shell.getFullScreen`, which the title bar button also changes |
| Change | During the call on win32; a window manager request on GTK | An AppKit animation into a space of its own, after the call returns |
| Menu bar | Stays in the window | The system menu bar, shown when the pointer reaches the top edge |

AppKit ignores a change requested during its animation, so `CocoaFullScreen`
holds a request made within `SETTLE_MS` of the previous change and repeats it at
most `RETRIES` times.

SWT's `Shell.setBounds` and `setSize` leave full screen on cocoa and GTK, so
nothing resizes the main shell after `place`.

## Theme rebuild

On win32 `WindowViews` replaces each main window's controls when the side
`ui.theme` resolves to changes: [Theme rebuild](theme-rebuild.md).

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
| Tab strip (`CTabFolder`) and each tab | The folder: the selected tab's text; a tab: its text, with its tool tip as help ([tab names](#tab-names)) | tab group, tab |

SWT on GTK calls Java accessibility listeners only for the controls it draws,
not for native widgets such as a tool item or a `Tree`. `ToolBarNames.attach`
names each toolbar item that carries a `CommandId` by the command's title, and
`ToolBarNames.name` a `ToolMenu` drop-down added later by its title, through
the toolbar's `Accessible` and through `NativeNames`. `OutlineDock` names its
`Tree` Outline, and the other docks their lists by the dock, through
`AccessibleName` and `NativeNames`. `Gtk3NativeNames` sets `accessible-name`
on the widget's ATK object through SWT internals (a tool item's on the
GtkButton inside it); `NoNativeNames`, on every other platform, sets nothing.

| Platform | Toolbar icon buttons | Outline `Tree` |
|---|---|---|
| GTK 3 | The command title, such as `Find`; the tool tip is the description | `Outline` |
| GTK 4 | The tool tip, which GTK 4 reads as the name: `Find (Ctrl+F)` | Absent from AT-SPI; SWT binds no `gtk_accessible_*` call |
| win32 | The command title, from `ToolBarNames` (unverified) | `AccessibleName` (unverified) |
| cocoa | The item's tool tip | `AccessibleName` (unverified) |

On cocoa SWT's `CTabFolder` lists only its tabs as children, so VoiceOver
navigation reaches no pane. `AccessibleLabels.listChildControls`, called by
`TabStrip`, appends the folder's visible child controls to `AXChildren` after
the tabs and keeps them out of `AXTabs`; `CocoaAccessibleLabelsTest` fails on
the macOS runners if an SWT upgrade changes that.

### Tab names

`CTabFolder` answers names and help with its item texts, all mnemonic-escaped
(`Mnemonics.literal`), so without `TabTexts` a screen reader reads `x&&y.csv`
on every platform. `TabTexts`, added to `TabStrip`'s folder after
`CTabFolder`'s own listener, answers the same texts through `Mnemonics.plain`;
`CocoaTabElements` and `CocoaAccessibleLabels.tabName` do the same for the
per-tab elements and the tab frames.

## Platform traits

Every platform difference in the view layer goes through `PlatformTraits`
(`ui.swt.platform`): [Platform traits](platform-traits.md).

## File drop and the load row

`MainWindow.acceptDroppedFiles` registers `ElevatedDrop` and, when that returns
false, makes the shell a `DropTarget` for `FileTransfer` only, so a drag
offering no file is never accepted; the platforms pass a drop over a child to
the nearest target above it.

- Every drop is a copy, also after the user changes the operation mid-drag:
  accepting a move has the source delete the file.
- `dropped` parses the names and calls `ApplicationController.openDropped`; a
  name that does not parse shows the open failure and the rest open. A dropped
  folder is ignored
  ([workspace folder and browser](../../qcaret-app/docs/workspace-and-navigation.md#workspace-folder-and-browser)).
- The editor has no `DragSource`: a drag in the text selects.

UIPI blocks an OLE drop from unelevated Explorer into an elevated QCaret.
`ElevatedDrop.register` gives each main window the classic drop in place of the
`DropTarget`: on win32, when the process token is elevated,
`Win32ElevatedDrop` subclasses the shell's window, lets `WM_DROPFILES`,
`WM_COPYDATA` and `WM_COPYGLOBALDATA` through the message filter, calls
`DragAcceptFiles`, passes the names of a `WM_DROPFILES` to `dropped`, logs one
INFO line naming the window's handle, and returns true.

- The shell must then have no `DropTarget`: ole32 posts `WM_DROPFILES` only to a
  window with none.
- An unelevated window gets none of this.
- A failure logs one WARN, restores SWT's window procedure and returns false,
  and the shell gets its `DropTarget`.
- On GTK 4 a drop from another process reaches no target; a drag from the
  workspace browser works. Drops on cocoa are unverified.

A `ProgressRow` shows what `DocumentsView.showLoadProgress` passes, above the
status bar, and takes no room while hidden. While it shows, a Display `KeyDown`
filter sends Esc from any control of the shell to the cancel and consumes it.
