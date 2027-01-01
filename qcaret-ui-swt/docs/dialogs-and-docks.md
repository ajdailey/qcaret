# Dialogs and docks

The dialogs, windows and docks around the main window, in `ui.swt` and
`ui.swt.search` of [qcaret-ui-swt](../README.md).

## Nested event loops

Dialogs (`Dialogs`, `ErrorDialog`, `AboutDialog`, `TextWindow`) open without a
nested event loop: `open` returns at once and buttons act through listeners.
`showText` and `showLog` open their window modal and owned by the innermost
visible modal dialog, if any (`ModalShells.owner`; Licenses opened from About).
`ErrorDialog` escapes `&` in its message; callers pass the text unescaped.

Five calls run a nested event loop, so code around them must tolerate
re-entrant events: `FileDialog.open`, `DirectoryDialog.open`,
`PrintDialog.open`, `MessageBox.open` (only `ErrorExitBox`, the launcher's
exit message box), and `Clipboard.getContents` on GTK, which
`MainWindow.clipboardText` uses. Open a native dialog through `NativeDialogs`,
which counts it on its top-level shell so a window rebuild waits for it;
`ArchitectureTest` fails any other `Dialog.open` call. `PrintSupport.choose`
takes `NativeDialogs::open` as its opener.

## Modal shells

GTK gives input only to the newest modal shell, and the compositor can stack a
window over a modal it is not owned by. A modal out of reach then blocks every
QCaret window. `ModalShells` checks the Display's visible modal shells and the
native dialogs `NativeDialogs` counts:

| Platform | Modal shell | Window opened while it shows |
|---|---|---|
| GTK 3 and 4, X11 and Wayland | Input goes only to the newest modal shell | The compositor can stack it over the modal |
| win32 | Disables every other shell | Stacks above its owner, and can cover a modal another window owns |
| cocoa | Blocks input to every other shell | Child windows stack above their owner (`CocoaStacking` raises them to the floating level while on top); native dialogs are sheets or modal panels |

`ModalShells` reads only public SWT state, so one class serves every platform.
GTK on Wayland does not report a minimized window.

| Call | Used by | Waits while |
|---|---|---|
| `owner(window)` | The owner of `showText`, `showLog`, the macro dialogs, and the dialogs of `showInfo`, `showTooLarge` and `askBinaryOpen`: the innermost visible modal the window owns, or the window | Never |
| `whenReachable` | Messages and prompts about a user action's result: `showInfo`, `showTooLarge`, `askBinaryOpen` | A native dialog runs, a modal another window owns shows, or the window is minimized |
| `whenClear` | Prompts and windows with no user action in their window: the file check's `askExternalChange` and `askReload`, `askUnfinishedCopies` at quit, `showRecovery`, `showComparison`, the replace report (`WindowDialogs.showReplaceReport`, after the preview or run chooser closes), a grouped handoff request (`Gui`, through `WindowSet.setHandoffHold`), the macOS application menu's items and quit request (`AppMenu`) | Any modal shell or native dialog shows, or the window is minimized |

A wait rechecks every 250 ms. `MainWindowSlot` runs a window's waits, except the
report's, so a prompt that waits through a window rebuild opens in the new
window; a window disposed meanwhile runs the call at once, and the view answers
it as closed. Information with no user action behind it is a status bar notice,
not a dialog: the session's skipped files, the command line's unopened names, a
restored file opened read-only. `WindowViews` holds a theme rebuild's swap while
`ModalShells.shown` is true ([theme rebuild](theme-rebuild.md#holds)).
`ModalStackingCheck`, a test extension, fails a test in which a shell shows over
a visible modal that does not own it.

## Dialog placement

`Dialogs.open` packs a dialog and centers it over its owner, and
`Dialogs.center` places a given size the same way. Both clamp the size to the
work area of the owner's monitor and move the window inside it
(`WindowGeometry.fit`). `WindowDialogs.rememberSize` places a window through
`Dialogs.center` after it opens, at its remembered size or its own; this covers
the `ui.swt.search` windows that open themselves (`ReplaceDialog`,
`ReportWindow`). `DiffWindow` and the replace run chooser go through
`Dialogs.center` too.

## Window icons

Every dialog and tool window shows the main window's icon set.
`Dialogs.inheritIcons(shell, owner)` copies `owner`'s images when it has any,
so a dialog opened from a dialog takes them from the owning dialog.
`Dialogs.shell` calls it, and `DiffWindow` calls it for the shell it builds
itself. `ui.swt.search` cannot reach `Dialogs` without a package cycle, so
`WindowDialogs` builds the shells of `ReportWindow`, `RunChooser` and
`ReplaceDialog` with `Dialogs.shell` and passes `RunChooser` `Dialogs::list`.
`MainWindow` owns and disposes the images; a dialog never disposes them.
`ArchitectureTest` fails a code unit that creates an owned `Shell` without
calling `inheritIcons`; the main window's top-level shell and the borderless
`CompletionPopup` are exempt.

## Prompts

| Class | Behavior |
|---|---|
| `UnsavedDialog` | Save, Don't Save and Cancel answer through a callback; closing it answers Cancel |
| `BinaryDialog` | Open in Hex Viewer (the default), Open as Text or Cancel, answered once; closing it answers Cancel ([Hex view](hex-view.md)) |
| `ReloadDialog` | Asks before Reload from Disk replaces unsaved changes; modal, Cancel is the default |
| `OpenLinkDialog` | Asks before a Markdown preview link opens a web address (`MainView.askOpenUrl`, Open Link) or a file on another computer (`askOpenNetworkFile`, Open Network File): the address or path in a read-only field with bidirectional controls written out, Open and Cancel; modal, Cancel the default and focused |
| `ReplaceOpenDialog` | Asks before Save As replaces a file another tab holds with unsaved changes |
| `ClearHistoryDialog` | Asks before Clear History |
| `DeleteDialog`, `OpenManyDialog` | Ask before a delete, and before Open in Default Application on more than 10 files; Cancel is the default and focused |
| `UnfinishedCopiesDialog` | Asks whether to quit while Save a Copy As still writes; Wait is the default, and closing it answers Wait |
| `StatisticsDialog`, `HashTextDialog`, `ChecksumDialog`, `TipDialog` | Modeless; Esc closes, except that it first cancels a checksum run; closing cancels a running count or checksum run |
| `ManageMacrosDialog` | Modal; Delete asks through `DeleteDialog`; refusals and failed writes show under the fields |
| `FileNameDialog`, `BookmarkCommentDialog` | OK answers the text; Cancel, Esc and closing answer null |

## Shortcuts and Preferences

Help > Keyboard Shortcuts opens `ShortcutsWindow`, a modeless table of every
bound command, every saved macro with a key and, without a filter, the key
conflicts. A second request brings the open window forward.

Tools > Preferences (the application menu on macOS) opens `PreferencesDialog`, a
modeless window with one tab per `PreferencesForm.Group`, over
`PreferencesInput`. The tab folder comes from `Dialogs.tabs` ([Dialog
tabs](theme-and-icons.md#dialog-tabs)). A live switch of side on win32 replaces
an open Preferences in place ([live switch](theme-and-icons.md#live-switch)).

- OK and Apply pass the fields to the controller; a refused field shows its
  message above the buttons, selects its tab and keeps the dialog open.
- Restore Defaults fills every tab and applies nothing until OK or Apply.
- A theme setting changed elsewhere, such as View > Theme, reaches the open
  dialog through `MainView.showThemeMode`, which selects it in the Theme list
  and leaves the other fields' edits. A win32 theme rebuild waits while the
  dialog is open ([theme rebuild](theme-rebuild.md)).
- Clear History on the Search and Workspace tab asks through
  `ClearHistoryDialog`, then clears the saved histories, HyperSearch's last run
  and the session's retained searches at once; Cancel on the dialog does not
  restore them.
- The Shortcuts tab's key field and each `KeyField` take every key stroke but
  Tab and Shift+Tab while focused (`KeyCapture`): every item of the display's
  menu bars and of `MenuBehavior.applicationMenuItems` holds no accelerator from
  focus in to focus out. Otherwise the macOS menu bar takes a key equivalent
  such as Cmd+S first.
- `setKeymap` changes the menu bar's keys in place and hands the keymap to
  every `EditorPane` and an open `ShortcutsWindow`.

## File and folder dialogs

Every native file and folder dialog opens through `FileChoosers`, the only class
that sets a start folder (`ArchitectureTest.dialogFoldersOnlyInFileChoosers`).
SWT reads that folder on the UI thread, so one on a network share that does not
answer would freeze the window for a minute or more.
`ApplicationController.withStartFolder` therefore looks at the folder on a
worker first (`StartFolder`). It asks for a new name in the folder, as the system
can answer for the folder itself from memory after its share died:

| Case | Result |
|---|---|
| The folder answers | The dialog opens in it, or in the home folder when it is gone |
| No answer within 1 s, or an earlier look still hangs | The dialog opens in the home folder, with `NOTICE_FOLDER_SILENT` in the window that asks: the status bar, or the line above the buttons of HyperSearch and Preferences (`MessageLine`) |
| Another file dialog waits, another dialog has opened since (`ModalShells.opened`), the window closes, or the tab a Save As was asked for is not selected any more | No dialog, and a notice where the silent folder's shows (`NOTICE_OPEN_DROPPED`, `NOTICE_SAVE_DROPPED`, `NOTICE_FOLDER_DROPPED`), except for a second request of the same kind while the first still comes; a save target counts as canceled, so a quit that asked for it stops |
| macOS: the folder the system remembers does not answer within 1 s | It is forgotten first (core `DialogMemory`), which can take another 1 s, as macOS goes there whatever start folder a dialog is given |

A dialog that showed before the request does not count: HyperSearch is modal, and
its Browse opens a chooser over it.

The start folder is the first there is of (`DialogFolders`):

1. the dialog's own: the document's folder, the workspace folder, the text of a
   folder field;
2. the last one of its kind: open (`open.directory`), save (`save.directory`) or
   folder, which lasts for the run;
3. the shown file's;
4. `open.directory`, then `save.directory`;
5. the home folder.

A dialog always gets one: without it, Windows goes to a folder it remembers,
which nothing has looked at. SWT's `DirectoryDialog` only suggests its start
folder on Windows, so a folder chooser can still go to the remembered one.

## Recovery dialog

`RecoveryDialog` lists a dead instance's buffers over `RecoveryInput`: file,
write time and how the original stands, all rows selected. A state that arrives
late keeps the selection. Restore and Discard
act on the selected rows; Later and closing the dialog keep the rest for the
next start. It is modeless and closes when no row is left.

## Command palette and Quick Open

View > Command Palette opens `CommandPaletteWindow`, a modal dialog with a
filter field over the rows `PaletteInput.filter` returns. Enter or a double
click closes the dialog and runs the command on the next UI turn, after the
editor has its focus back.

File > Quick Open and Window > Switch Document open `QuickOpenWindow`, the same
kind of dialog over `QuickOpenInput`. Enter passes the row to the controller on
the next UI turn; closing the dialog cancels a running match.

## Workspace browser

`WorkspaceDock` is the workspace browser: a row of icon tool bars, the
`BrowseBar` fields and a `Tree` with Name, Size and Modified columns.

- The icons come from `ToolIcons.item`, not push buttons, since a push button
  draws a dark face under the win32 dark theme ([theme and
  icons](theme-and-icons.md#win32)). Each is a tool bar of its own, so each is a
  tab stop (`ToolIconsTest`).
- `BrowserSideWidth` sets the dock's default width, which follows each resize
  until session weights are restored or a sash drag changes them.
- `BrowseBar` holds the path and filter fields. Neither field asks for a width,
  so a long path never widens the dock. Enter in a field passes its text to
  `WorkspaceBrowseInput`. `workspaceChanged(null)` sets a field only when the
  model's folder or filter changed, so a refresh or theme rebuild keeps typed
  text.
- A directory row holds an empty placeholder child until it first expands,
  which asks `WorkspaceInput.expand` to list it; the listed rows replace the
  placeholder on `workspaceChanged`.
- A change updates the rows in place (`BrowserTreeSync`): a remaining row keeps
  its item, so its expansion and selection stay. Do not rebuild a level with
  `removeAll`: it clears the selection on cocoa and win32 and scrolls win32 to
  the top.
- `reveal` expands the chain's directories but not its last row: a renamed or
  new folder it selects is not listed, and a refill would leave the row no
  child and so no expand arrow.
- `BrowserSelection` passes the selected rows and the focused row to
  `WorkspaceSelectionInput`, which enables and runs the row menu and keys.
- `BrowserDrag` makes the tree a `FileTransfer` `DragSource` offering Copy
  only, with the selected file rows' paths; folders are left out. A drop on a
  QCaret window reaches the shell's
  [file drop](main-window.md#file-drop-and-the-load-row) target. The source
  must handle no `dragFinished`, so that the file stays when a target reports
  Move, as a GTK 3 target can.
- A right click over empty space clears the selection, and the context menu acts
  on the shown folder.
- Plain Delete and F2 delete and rename the selected rows from a `KeyDown`
  listener on the tree. No default window binding uses either key
  (`KeymapTest`), so the `MainWindow` key filter does not take them.
- The tree is not virtual: GTK's virtual `Tree` is quadratic in a node's child
  count, and a directory shows 500 rows at a time.

## Find bar and HyperSearch dialog

`FindBar` sits above the status bar while `FindController` is open: the search
field, Match case, Whole word, Regex, Previous, Next, the notice and Close,
plus a replace row (field, Replace, Replace All) for Replace.

Both fields are `HistoryField`s listing the saved history from `FindState`: a
`Text`, an arrow button, and a list in an `SWT.ON_TOP | SWT.NO_FOCUS` shell, so
the field keeps the keyboard.

- `HistoryField` takes its accessible name from the `Label` created just before
  it in the same parent.
- Do not replace `HistoryField` with a drop-down `Combo`: a cocoa `NSComboBox`
  list runs a tracking loop on the UI thread that outlives its window and keeps
  the process running after a quit with the list open; that list also takes no
  Enter and searches on each highlight.

Keys and focus:

- Typing or choosing an entry finds incrementally; moving the list's highlight
  with Up and Down does not.
- Escape anywhere in the bar closes it and focuses the editor. While a field's
  list is open, Enter puts the highlighted entry in the field and Escape closes
  the list; each consumes its key.

`SearchDialog` (Search > HyperSearch) is modal; Search passes a `SearchForm` to
the controller and closes. While a `HistoryField`'s list is open, Enter and
Escape go to it, so they neither press Search nor close the dialog.

## Results dock

`ResultsDock` (`ui.swt.search`) shows the `ResultsInput` model as an indented
tree in a virtual `Table`: set rows, file group rows and match rows, a `+` or
`-` before a set or group. GTK's `Tree` takes seconds to expand or clear 10,000
children; a virtual table changes only its row count. `ResultRows` maps rows to
paths. A row whose path is missing from the model loads nothing, since GTK 4 can
request a row's data after the controller's dispose emptied the model.

- A row shows a tab as a space and a control char as `ControlChars.visible`
  text, such as `<1B>`, since a native cell draws no control char. The model's
  text keeps the chars for Copy and Copy All Results. The replace preview's
  match table, the Bookmarks Text column and the Outline tree do the same.
- Stop, Rerun, Replace, Pin and Clear act on the selected row's set, or on the
  newest set without a selection.
- A cut of more than 2,000 rows replaces the table, since GTK removes rows one
  at a time.

## Bookmarks dock

`BookmarksDock` shows the `BookmarksInput` model in a virtual `Table` with Line,
Comment and Text columns.

`TableFit.spread` keeps Line at its width and gives Comment and Text the rest of
the table's width at each resize, so the table shows no horizontal scroll bar.

- It sets the columns that narrow before those that widen: columns wider than
  the table for a moment leave win32 showing both scroll bars.
- Neither column gets narrower than its header text plus
  `TableFit.HEADER_PADDING` while both fit: under a dark win32 theme SWT draws
  the header itself, and a narrowed header shows `...`.
- Line is left-aligned, because win32 always shows a table's first column
  left-aligned while that custom draw would follow an `SWT.RIGHT` style.

Enter and a double click go to the selected row, and Delete removes its
bookmark; a cut of more than 2,000 rows replaces the table, as in the results
dock.

## Outline dock

`OutlineDock` shows the `OutlineInput` model, the selected Markdown tab's
headings, as a `Tree` right of the editors and the bottom docks. View > Markdown
View > Outline shows and hides it. While shown it collapses on a tab that is not
Markdown, or with no tab, and the editors and bottom docks take its width;
`MarkdownOutline` decides, and the check item stays on.

- A heading's parent is the closest earlier heading of a higher level, so an
  H3 under an H1 is one step in. Every level shows expanded.
- A click on a heading's text calls `goTo` and keeps the focus in the tree;
  Enter and a double click call it and focus the tab's view (the preview in
  Preview).
- `refresh` creates items in slices of 500 items, one per UI turn through
  `UiDispatcher.asyncExec`, and a newer refresh abandons the running fill.
- Create a parent's new children last first: GTK appends a row by walking its
  siblings, so appending a long sibling list is quadratic.
- The tree is not virtual: GTK disables type-ahead in a virtual `Tree`.

## Replace windows

`ReplaceDialog` (`ui.swt.search`) is the replace preview, modal, with virtual
check tables for the files and matches. The view's content is a `ShownContent`,
and `ControlBoxes` draws its control chars over the line's tint ([editor
pane](editor.md#control-chars)); copy puts the original chars on the clipboard.

`ReportWindow` is a run's report, modeless; closing it does not stop the run.
`RunChooser` lists the runs kept for Restore Replace Run.

## Change prompt and comparison

`ChangeDialog` asks about a file another program changed, in the words of its
`ChangeQuestion` (with or without unsaved changes): Keep Mine, Reload and
Compare, or, for a save that found the change, Overwrite, Reload, Compare and
Cancel. It is modeless, so the comparison window it opens takes input; Compare
leaves it open, and closing it answers Keep Mine, or Cancel for a save.

`DiffWindow` shows a `Comparison`: a modeless window owned by the main window
with two read-only `StyledText` controls, recolored on a palette change. Each
side's content is a `ShownContent` over the widget's own, and `ControlBoxes`
draws its control chars ([editor pane](editor.md#control-chars)); copy puts the
original chars on the clipboard.

- After a scroll or a caret move, each side copies its top line and horizontal
  offset to the other. The side that moved leads, so a stale paint of the other
  side does not pull it back.
