# Views and commands

The command line, the view contracts, commands, key bindings and menu state, in
`app.cli`, `app.view`, `app.command` and `app.controller` of
[qcaret-app](../README.md).

## Command line

`CommandLineParser` turns the arguments into a `CommandLine`: an action (run,
help, version), the `-d` level, `-l`, and a `StartupRequest` holding the files,
the `--window-*` geometry, `--settings`, `-m`, `-n`, `--session` or
`--no-session` (`SessionMode`) and the two `--diff` files.

- Each `FileRequest` carries its `+<line>[:<column>]`, which applies to the
  next file only, and the `-r` and `-e` in force, which apply to every later
  file.
- The launcher reads no file argument. The window that opens the request splits
  `file.md#id` into the file and `FileRequest.heading` on a worker
  (`LaunchHeadings`, `HeadingFiles.resolve`); a name on a drive that does not
  answer stays whole, and the check and the open share one `OpenTurns.Patience`.
  A `+<line>` wins over the heading.
- The parser accepts `--opt value`, `--opt=value`, `-o value`, combined short
  options (`-ml`, `-md2`) and `--`, after which every argument is a file, a
  `+<line>` too. `--diff` takes the next two arguments. `-e` is checked against
  the runtime's charsets.
- Paths resolve against the working directory without touching the file
  system; the caller validates them. A file argument holding `?` or `*` that
  the file system refuses as a path (Windows) goes to `CommandLine.unpassed`
  instead of failing the parse: a Windows launcher delivers a name outside the
  ANSI code page with `?`.
- `WildcardExpansion.patterns` recognizes the Windows Java launcher's expansion
  of such an argument from `sun.java.command`; the launcher then opens no file
  of that launch.
- An unknown option, a bad value, a position with no file after it, or `-n`
  with `-m` throws `CommandLineException` with one line naming the argument.

Which start owns and restores the session is in [Session restore
preference](sessions-and-recovery.md#session-restore-preference).
`LaunchTerminal` reports whether a launch came from a terminal (the
`qcaret.terminal` property when set, else `System.console()`) or runs under CI
(a non-empty `CI` variable); the launcher shows a start failure in a message
box only when neither holds.

## UI thread

`UiDispatcher` is the only route onto the UI thread: `asyncExec` from any
thread, `timerExec` and `cancelTimer` on the UI thread, no synchronous variant.
Submissions after disposal are dropped.

## Busy cursor

A user-started operation on a worker shows the busy cursor while it runs, or
shows its own progress; input is never blocked. `MainWindow` and each
`EditorController` count active operations in a `BusyCounter`.

- While the window's counter is active, `WindowBusyCursor` (`qcaret-ui-swt`)
  shows the cursor over the shell, every editor in the window and every shell
  the window owns.
- An editor's counter drives `EditorView.setBusy`. An editor shows busy while
  its own counter or its window's is active.

`BusyWork` raises the counter at `start` and runs `work` on a worker, then
`finished` on the UI thread after `work` returns or throws and after every task
`work` posted before it returned; the counter goes idle after `finished` on
every path. A refused start returns false with the counter idle and `finished`
not run. A new user-started operation uses it.

The window counter is raised by hand only where one operation spans several
worker steps or posts its result under a lock, as in `DocumentOpener`,
`CompareController`, `SearchController.start`, `ReplaceController.Report` and
`SaveAndReload.write`.

Editor commands that run on a worker use `BusyWork` on
`EditorController.busyCursor`.

`LaunchCursor` holds one operation for 1 s on a UI timer after
`MainView.launch` or `launchUrl` returns true, since the launched application's
window appears later.

An operation that shows its own progress needs no cursor. Upkeep the user did
not start, per-keystroke work in a popup or dialog and small reads of QCaret's
own files show nothing.

`BusyCoverageTest` in `qcaret-launcher` lists every `Workers` submission in
this module with what it shows. It fails on an unlisted submission, and on a
listed operation that does not create a `BusyWork` or make the call its row
names.

## View contracts

`MainView` is the main window as the controller sees it; every method runs on
the UI thread and returns without waiting for the user. It extends these parts:

| Part | Contract |
|---|---|
| `DocumentsView` | `addTab` at an index returns a `TabView`; runs the file choosers and the unsaved-changes and binary-file prompts, each answering through a callback; `documentStateChanged` makes the view read menu and status state again |
| `SearchView` | The HyperSearch dialog takes and returns a `SearchForm` (`SearchScope`); `chooseFolder`; the results dock reads `ResultsInput` by index (`ResultLabel` rows) after each `resultsChanged` |
| `BookmarksView` | The Bookmarks list reads `BookmarksInput` by index (`BookmarkRow` rows) after each `bookmarksChanged`; the comment prompt answers null on a cancel |
| `WorkspaceView` | The browser reads `WorkspaceInput` rows (`WorkspaceNode`) per directory after each `workspaceChanged`; Quick Open reads `QuickOpenInput` rows (`QuickOpenRow`) after each filter change and `quickOpenChanged` |
| `CompareView` | `askExternalChange` answers `ChangeChoice`s (Compare can come more than once before the last answer); asks for a document to compare with; shows a `Comparison` |
| `ActivityIndicator` | `setActive` and `setIdle` from any thread; `BusyCounter` counts overlapping operations on the UI thread |

`StatusFields` is the status bar's text for the selected document;
`MemoryFields` is the memory indicator's text, tool tip and fill.

### Notices

Each window's `NoticeQueue` shows one status bar notice at a time for 8 s
(`SHOW_MILLIS`) through the dispatcher's timer. The queue holds the text; the
view's `Line` only shows it.

| Call | Use for | Shows |
|---|---|---|
| `MainView.showNotice` (`NoticeQueue.showNow`) | The result of the user's own command, prompt answer or click in the window, including a worker's result for it | At once. A queued notice it replaces goes back to the front of the waiting ones and later shows for a full 8 s; a `showNotice` notice it replaces is dropped |
| `MainView.queueNotice` (`NoticeQueue.add`) | Notices no user action asked for: startup, the session restore and its limits, the file check and reloads, workspace moves, grammar loading, the Markdown browser fallback | After the notices before it, in arrival order |

- A notice equal to the one showing or one waiting is not added again.
- At most 8 wait (`MAX_WAITING`). A queued notice past the bound drops the
  oldest waiting one.
- `restingNotice` sets the text the status bar shows while no notice does, for a
  state that lasts, such as files that do not answer.
- `endNotice` removes a waiting notice or ends the showing one early; the
  load's preparing notice ends this way when the pane is built.
- A closing window's notices are dropped; the logged ones stay in Show Log.
- A theme rebuild moves the queue to the new window
  ([window slot](../../qcaret-ui-swt/docs/theme-rebuild.md#window-slot)).

The startup notices are also logged with their full text, so Show Log keeps
them: the skipped session files and the command line's unopened names at WARN,
which shows the Warnings link, and a restored file opened read-only at INFO.

The Hex view's notice bar is not queued: `HexController.notice` holds one
notice and its action until the condition behind it ends.

### Tabs and editors

- A tab forwards its close button, selection, drags and context-menu items as
  `TabInput`.
- An editor forwards its input as `EditorInput`, in display offsets, and runs
  editing commands through `EditorInput.execute`.
- A view's `ViewLayout` answers the pixel and column queries caret navigation
  needs: rows per page, the row at a y, and the visual column at an x, past a
  line's end too.
- A tab holds one or two `EditorView`s of its document (`TabView.firstView`,
  `split`, `setSideBySide`, `unsplit`). A view reports focus through
  `TabInput.viewFocused` and its visible display range through
  `EditorInput.viewportChanged`, and shows find matches through
  `EditorView.showMatches`.
- A tab's `markdownView` is its Markdown preview pane (`MarkdownPreviewView`),
  which forwards its input as `MarkdownPreviewInput`.

### Window placement

`WindowGeometry.place` sizes and positions the main window before it opens. Per
dimension the command line wins over the remembered geometry, which wins over
1024 x 768. The size is the client area plus the trim. The monitor is the one
containing the requested or remembered top-left corner, else the primary; the
size is clamped to its work area, then the location so the whole window lies
inside it. Without a position, the window system places the window, and where
it ignores a position (Wayland) only the size applies.

`WindowGeometry.fit` clamps a window's size to a work area, then moves it
inside; dialogs, tool windows and the Windows main window use it
([Dialog placement](../../qcaret-ui-swt/docs/dialogs-and-docks.md#dialog-placement)).

## Commands and menus

`CommandId` lists every command with its group (`CommandGroup`, the menu that
lists it), label, check state and cascade. `MenuTable` lays out each menu's
commands in order with its separators, the editor and tab context menus, the
status bar's encoding and line-ending popups, and the check commands shown as
radio items (Theme, Tab Width, Line Endings, Markdown View's modes and
renderers, Hex View's modes). Consecutive commands with one cascade form that
cascade; a separator before a cascade's first command sits in the parent menu.
The editor menu shares the Edit menu's Format, Encode/Decode and Convert Case
lists, and only those form cascades there (`MenuTable.editorSubmenu`).
`ResultsInput.MENU` and `BookmarksInput.MENU` order the docks' row menus.
Every `MenuTable` item has a mnemonic (`&` before the letter, `&&` a literal
ampersand), unique within its menu. Listed entries have none: grammars,
charsets, saved macros, and Recent and Window entries past the ninth.

The `EDITOR` group holds the caret moves, block selection keys, Tab, Enter,
Backspace, Delete and Esc, which have no menu. On macOS About, Exit and
Preferences sit in the application menu (`MenuTable.APP_MENU_COMMANDS`) and are
left out of Help, File and Tools. Outside macOS the title bar supplies Minimize
and Zoom (`MenuTable.TITLE_BAR_COMMANDS`), which are left out of Window; the
command palette and the Shortcuts tab list both on every platform. Minimize runs
`MainView.minimize`, Zoom `MainView.zoom`; both act on the active window, a
tool window included.

## Key bindings

`Keymap` is the one table of key bindings (`Binding`: a command, a `KeyStroke`,
a scope). Menu item text, accelerators, the editor's key dispatch and Help >
Keyboard Shortcuts all read it.

- A `WINDOW` binding is a menu accelerator when it is the first window binding
  of a command in a menu; a second one (Ctrl plus keypad +), and one of a
  command without a menu item, runs from the window's key filter.
- An `EDITOR` binding runs only from the focused editor, so `Ctrl+C` never
  fires in another control.
- `Keymap.defaults(mac, linux)` binds `PRIMARY` (Ctrl, or Command on macOS).
  `KeyStroke.CONTROL` is the macOS Control key. Off macOS the `Keymap`
  constructor folds `CONTROL` into `PRIMARY` (`KeyStroke.forPlatform`), in the
  bindings and the saved macros' keys, and drops a binding that repeats an
  earlier one, so a `Control+` key a macOS `qcaret.conf` or macro file holds
  runs on Ctrl. Without the fold the binding never matches a key press, and its
  accelerator has no modifier, since `SWT.MOD4` is 0 there.
- `reference(filter)` lists the bindings whose group, command or keys contain
  the filter.

`Keymap.defaults` holds every default, and its Javadoc explains most platform
choices. The others, with the conflict each avoids:

| Command | Keys | Reason |
|---|---|---|
| Replace | Mod+H; Cmd+Option+F on macOS | Cmd+H hides the application |
| Add Caret Above and Below | Ctrl+Shift+Up and Down on every platform | Linux desktops take Ctrl+Alt+Up and Down, and GNOME Ctrl+Alt+Shift+Up and Down, for workspaces |
| Edit Bookmark Comment | Mod+Shift+F2 | Alt+F2 opens the GNOME and KDE run dialogs; Ctrl+F2 focuses the macOS menu bar |
| Title Case, Swap Case | None | Ctrl+Alt+letter is AltGr on Windows and types a char on many layouts |
| Save All | Cmd+Option+S on macOS only | Ctrl+Alt+S off macOS is AltGr+S on Windows |
| Cycle Markdown View | Mod+Shift+M | Ctrl+Alt+letter is AltGr on Windows; Cmd+M is Minimize on macOS; Mod+Shift+V is paste without formatting in other programs |
| Cycle Hex View | Mod+Shift+X | Mod+Shift+H is Replace in Results; IBus takes Ctrl+Shift+U; Ctrl+Alt+letter is AltGr on Windows |

The Print commands have no key, since Mod+P is Quick Open. User overrides are
in [Settings](settings.md#key-binding-overrides).

## Menu and status state

`CommandStates` computes every menu item's checked and enabled state, the
Window menu's document list, a tab menu's state and the status bar's
`StatusFields` (built by `StatusBarText`), reading the controllers on each
call. Views and the main toolbar read this state there and never from
controller getters (ArchUnit `viewsTakeCheckStateFromCommandStates`).

| Condition | Enabled |
|---|---|
| No document | `WINDOW_COMMANDS` (zoom, theme, HyperSearch and Preferences among them), Help, and the checksum commands but Generate from Selection |
| Read-only document | Not the edits or the line-ending conversions; Copy stays. Save is off while its file's bytes do not encode back |
| Binary file's view | Also not Save, Save As, Save a Copy As, Read-Only or either encoding cascade |
| Undo, Redo | A step in the document's history |
| Cut, Copy | A selection (`EditorController.hasSelection` walks the carets, never the text); Copy also with one in the focused hex pane |
| Next and Previous Result, Replace in Results | A match in a retained set |
| Go Back, Go Forward | A position that way |
| Open All, Clean Up, Clear Recent Files, Reopen Closed Tab, Clear Recently Closed | A listed file |
| Forget Unreachable Files | A kept session entry without an unsaved buffer, in any window |
| Reload from Disk | A file on the document |
| Close to the Left, Close to the Right | A tab on that side of the selected one |
| Minimize | `MainView.minimizeSupported` |

`EDIT_STATE` (Undo, Redo, Cut, Copy, Print Selection) follows the history and
the carets, and the view reads it on every status turn. The keys of Undo, Redo,
Cut and Copy are editor bindings, not accelerators, so a disabled item leaves
them live in the editor and in native text fields. A disabled menu item's
accelerator does not fire, so the view syncs enablement on every
`documentStateChanged`.

## Memory indicator

`MemoryIndicator` holds View > Memory Indicator (`ui.memoryIndicator`) for one
window and passes `MemoryFields` to `MainView.showMemory`. While the indicator
shows, a `MemoryProbe` read runs on a CPU worker, and the next read is armed
with `timerExec` 2 s after the result arrives; hiding it cancels the timer and
starts no read. A read result from before a hide is dropped by its generation.
`ApplicationController.collectGarbage`, the view's click, runs `System.gc()` on
a CPU worker between two reads and shows the drop in live used heap as a
notice.

`MemoryStatus.of` picks the figure the text and bar show:

| Heap pools | Figure |
|---|---|
| An old generation (`G1 Old Gen`, `PS Old Gen`, `Tenured Gen`, `ZGC Old Generation`) | The larger of its usage after its last collection and its usage now |
| No old generation, collection usage reported (`Shenandoah`) | The pools' usage after their last collection, summed |
| No collection usage reported, or the sum above is 0 | The live used heap |

The maximum is `Runtime.maxMemory()`, the heap `MemoryBudget` takes its 60% of.
The tool tip adds the live used heap, the open documents' reservation against
that budget and the `-Xmx` hint.

## Command palette

View > Command Palette opens the view's palette over `CommandPalette`: every
other menu command and each saved macro with its menu, keys and enabled state.
Choosing an enabled row runs the command.

The palette, Keyboard Shortcuts and the Preferences Shortcuts tab show
`CommandId.qualifiedTitle`: the cascade title, a colon and the item title
(`SHA-256: Generate`), or the item title alone when it starts with the cascade
title as a whole word (`Split Horizontally`).
