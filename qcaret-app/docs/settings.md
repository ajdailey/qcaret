# Settings

The settings directory, `qcaret.conf`, the running `Settings` copy and key
binding overrides, in `app.config` and `app.controller` of
[qcaret-app](../README.md). The user guide's
[Settings folder](../../docs/user-guide.md#settings-folder) describes the
directory modes and the files a user acts on.

## Settings directory

`SettingsLocation` picks the settings directory: `--settings <dir>` (explicit),
the installation directory `qcaret.home` when it holds `portable.txt`
(`SettingsLocation.PORTABLE_MARKER`) or `qcaret.conf` (`SETTINGS_FILE`) as a
regular file (portable), else on Linux `<qcaret.home>/bin` when either sits
beside the `bin/qcaret` script (portable, `OsTraits.launcherDirectory`), else
the per-user directory of the OS. A `qcaret.home`, `XDG_CONFIG_HOME` or
`APPDATA` value that is not an absolute path is ignored (`EnvPaths.absolute`).
SWT's native libraries load from the installation's `lib/swt`, else from the
per-user cache (`NativesLocation` in the bootstrap). They are never unpacked
into the settings directory, where another account could replace one. In
explicit and portable mode on Linux, `PlatformSetup` moves `user.home` to the
settings directory through `FileConfinement.confineHome`.

## Directory contents

| File | Contents |
|---|---|
| `qcaret.conf` | Settings (Java properties, `version=1`), written at the first save |
| `qcaret_session.conf` | Each window's tabs and docks, Recent Files, the state of the last 500 files ([Sessions and recovery](sessions-and-recovery.md)) |
| `recovery/` | Recovery files of unsaved buffers, one directory per running instance |
| `recovery.lock` | Held while an instance opens its recovery directory or claims dead ones |
| `snapshot/` | Unsaved buffers a quit wrote with `session.snapshot` on |
| `instance.lock`, `instance.endpoint` | Single-instance lock and handoff endpoint ([Single instance](single-instance.md)) |
| `qcaret_session.lock` | Held by the instance that restores and saves the session (`SessionLock`) |
| `qcaret_error.flag` | Written by a quit after an internal error, naming its crash file; the next start that would restore the session skips its windows (`ErrorExitMarker`) |
| `logs/` | `qcaret.log`, `qcaret-<pid>.log`, `crash-<time>-<pid>.log` and `session-<time>-<pid>.conf`, the session copies [Error exit](sessions-and-recovery.md#error-exit) makes (newest 10 of each kept) |
| `cache/` | `guide.html` for User Guide in Web Browser; on Linux the shader cache in `cache/shaders` (explicit and portable mode, set by `bin/qcaret`); on Windows the WebView2 data in `cache\webview2`, which QCaret grants the current user full access to at each start |
| `grammars/`, `themes/`, `macros/` | User grammars, theme files, saved macros |
| `replace-backups/` | Original bytes of the files a replace run rewrote |

In explicit and portable mode on Linux, GTK's `.swt/trims.prefs` lands in the
settings directory, and `bin/qcaret` points `MESA_SHADER_CACHE_DIR` and
`__GL_SHADER_DISK_CACHE_PATH` at `cache/shaders` unless either is set; programs
QCaret starts inherit both. Outside the settings directory QCaret then writes
only an empty `~/.config/ibus/bus`, SWT's libraries in the per-user cache when
the installation has no `lib/swt`, and, while the Markdown preview uses the
Browser renderer, WebKitGTK's files under `~/.cache` and `~/.local/share`.

## Saved paths

`ConfigStore` and `SessionStore` pass every user path through `InstallPaths`.
Its base is the installation directory, `qcaret.home`, also when the settings
directory is `<qcaret.home>/bin`; a run without `qcaret.home` (tests, an IDE)
uses the settings directory.

| Mode | Write | Read |
|---|---|---|
| Explicit, portable | The base or a path under it, by the base's name as given or its real path: relative to the base, `/`-separated, `.` for the base itself. Any other path: as given | A value without a root resolves against the base's real path, never the working directory; an absolute value is normalized |
| Per-user | As given | As above |

`InstallPaths` compares the normalized text of a stored path, so `..` cannot
leave the base, and reads no path but the base. Do not resolve a stored path's
real path: each one passes at the start before the window and at every save, and
one on a network drive that does not answer would stop both. A path that reaches
the installation through a link outside it stays absolute.

The `qcaret.conf` keys are `search.history.directory.N`, `workspace.favorite.N`,
`workspace.default`, `open.directory` and `save.directory`;
the session keys are in [Session file](sessions-and-recovery.md#session-file).
`Preferences` and `Session` hold resolved absolute paths. `ConfigStore.load`
rewrites the file when `InstallPaths.write` changes a stored path key: an
absolute value under the base becomes relative. Per-user mode and a read-only
settings directory leave the file as it is. Recovery file and replace backup
headers keep absolute paths: after a move the recovery list names the old
location.

## Preferences record

`Preferences` holds `ui.theme`, `window.*`, `log.debugFile` (attaches the debug
log file at the next start), `Options` (the Preferences dialog's settings),
`UiState` (what the UI remembers, with `ViewDefaults`, the display state a
window starts from), `ShortcutOverrides` and `Appearance` (`editor.fontFamily`,
and `ui.editorColors` as a scheme or a theme file). `TipSettings` holds
`help.tipsOnStartup` and `help.nextTip`. `PreferenceKeys` maps them to and from
`qcaret.conf`. A new setting is a record component and its lines in
`PreferenceKeys`, plus a `PreferencesForm` field when the dialog shows it.

## Settings file

The calls of `ConfigStore` block and are serialized by a lock. They run off the
UI thread, apart from the first load before the Display:

| Call | Effect |
|---|---|
| `load()` | Reads the file |
| `reload()` | As `load`, but null for a file that cannot be read or parsed |
| `save(before, after)` | Re-reads the file and writes only the keys that differ between the two settings, so another process's newer values and unknown keys stay. No difference writes nothing. A missing or malformed file gets every key of `after` |

`merge(base, theirs, mine)` applies the keys that differ from `base` to
`theirs` over `mine`, except keys `mine` also changed. The file is Java
properties, sorted keys, no date comment, `version=1`, written as ASCII with
Unicode escapes. `PropertiesFiles` reads it as UTF-8 after dropping one leading
BOM, or as ISO-8859-1 when it holds a malformed UTF-8 sequence. Lists use
indexed keys read from 0 until the first gap.

| Condition | Behavior |
|---|---|
| File missing | Defaults; `session.snapshot` defaults by mode (`ConfigStore.defaults`) |
| No `version` key | Read as version 1, so an empty portable marker is valid |
| Unreadable, over 1 MiB, does not parse, or another version | Malformed: defaults, one WARN, and the first save copies it to `qcaret.conf.invalid` before replacing it |
| A value that does not parse or is out of range | That value's default, one WARN naming the key; the file is not malformed |
| Read-only directory | Saving disabled with one WARN |
| A save over 1 MiB | Refused with one WARN; the file stays |
| Malformed since the last load | The save keeps it as `qcaret.conf.invalid` |
| Per-user directory missing | Created owner-only by the first save |
| Settings directory another account owns or can write | Per-user: the launch exits 1 with `qcaret: <reason>`, also in a message box when not started from a terminal, unless `CI` is set (`LaunchTerminal`). Portable and explicit: one WARN (launcher `SettingsFolderCheck`, `SafePaths.acceptUntrusted`), and the folder and its subfolders stay in use; links in them are still not followed |
| A folder or link above the settings directory that another account can rename or replace | Every mode: one WARN, and the folder is accepted as a refused portable one is; a missing per-user folder is created |

Reads go through `SettingsLinks.open` and writes through `SettingsLinks.resolve`
and `AtomicFiles.writeReplacingLink`, so a `qcaret.conf` that is a symbolic link
the user owns, into a folder only the user can write, stays one and the file it
names is replaced. Any other link is neither read nor written: the load reports
the file unreadable and the save fails with a WARN. A FIFO, device or folder
named `qcaret.conf` is refused the same way, without blocking the launch
([Settings folder
trust](../../qcaret-core/docs/files-and-encodings.md#settings-folder-trust),
which covers the folder of each hop and of the final target). Only file names and keys are logged, never
values. No file lock is held: two processes saving within one read and write
can lose one of the two.

## Running settings

`Settings` (`app.controller`) is the one running copy. Every controller reads
`current()`, apart from the View display toggles: word wrap, the marks, the
overview strip, line numbers and the workspace browser are per-window state,
and `ui.wordWrap` and its siblings set only what a window starts with ([Window
display defaults](sessions-and-recovery.md#window-display-defaults)). `set` replaces the
copy, calls the listeners on the UI thread and queues the change for a
`qcaret-lifecycle-` worker. Workers drain the queue in order under `saveLock`,
which the UI thread never takes, as one `save` from the first change's `before`
to the last change's `after`. `ApplicationController.apply` is the listener
that brings each running window in line, whatever the change's source.

`refresh` drains the queue, loads the file on a worker and takes up what
another process changed; a change made meanwhile survives through `merge`. A
failed save, a read-only directory or a file that cannot be read or parsed
keeps the running settings. `takeUnreadable` is true once per run after a
refresh found the file unreadable while saving is on; `PreferencesController`
then shows a notice when Preferences opens or Clear History runs.

## Preferences dialog

`PreferencesController` runs `refresh` before the dialog opens, so the dialog
shows the file's values, and hands checked fields to `set`. A failed save shows
a notice, and the settings stay applied for the run. Every setting applies to
the running windows; none needs a restart. On the View tab, the six per-window
boxes change only the defaults, and Toolbar, Right margin, Indent guides,
Modified line marks and Memory indicator apply to every window, as their View
menu items do. Apply writes only the View boxes changed since the dialog opened
or the last Apply, so a View menu toggle made while the dialog shows keeps its
value.

`clearHistory` empties every `search.history.*.N` list and `SearchController`'s
last run at once, apart from `apply`, so Cancel does not restore them. It runs
`refresh` first, so another process's entries go too. Retained searches leave
`qcaret_session.conf` at the same press (see [Sessions and
recovery](sessions-and-recovery.md#clear-history)). A failed save shows
`PREFERENCES_HISTORY_NOT_REMOVED`: the lists stay empty for the run and the
entries stay in the file. The next press must save through `Settings.setFrom`:
`set` would write nothing, since the running settings already match.
`Settings.forgetMalformedHistory` then removes the history lines from
`qcaret.conf.invalid` and from a malformed `qcaret.conf`, with every line that
is not a `key=value` entry; a failure shows the same notice.

## Key binding overrides

`Keymap.withOverrides` replaces a command's keys from `ShortcutOverrides`. A
key takes the scope of the command's default keys, or window scope for a menu
command without any. `ShortcutOverrides.parse` refuses a value with a stroke
that does not parse or that types text (`KeyStroke.types`), with one WARN
naming the key; a key naming no command stays in the file. `KeyStroke.stored`
is the platform-free form: `Mod+Alt+K`. The dialog refuses a key another
command or a saved macro holds. A saved macro's key is in its macro file, not
in `qcaret.conf` ([Macros](macros.md#saved-macros-and-keys)).
`Keymap.conflicts`, such as a conflict written by hand, is logged at start and on a change and
listed at the end of Help > Keyboard Shortcuts while no filter is set.

## Keys

| Key | Values | Default | Set from |
|---|---|---|---|
| `ui.theme` | `light`, `dark`, `system` | `light` | View > Theme; Tools > Preferences, Appearance |
| `ui.editorColors` | An editor color scheme, or a file name in `themes/` without `.theme` (below) | `follow` | Tools > Preferences, Editor |
| `ui.toolbar` | `true`, `false`: the windows show the main toolbar | `true` | View > Toolbar; Tools > Preferences, View |
| `ui.rightMargin` | `true`, `false`: the editors show the right margin line | `false` | View > Right Margin; Tools > Preferences, View |
| `ui.indentGuides` | `true`, `false`: the editors show indent guides | `false` | View > Indent Guides; Tools > Preferences, View |
| `ui.lineChanges` | `true`, `false`: the editors mark the lines changed since the last load or save | `false` | View > Modified Line Marks; Tools > Preferences, View |
| `ui.memoryIndicator` | `true`, `false`: the status bars show the memory indicator | `false` | View > Memory Indicator; Tools > Preferences, View |
| `ui.wordWrap` | `true`, `false`: a window without a session entry starts with word wrap on | `false` | View > Word Wrap; Tools > Preferences, View |
| `ui.whitespace` | `true`, `false`: such a window starts with the whitespace marks | `false` | View > Show Whitespace; Tools > Preferences, View |
| `ui.lineEndings` | `true`, `false`: such a window starts with the line-ending marks | `false` | View > Show Line Endings; Tools > Preferences, View |
| `ui.overview` | `true`, `false`: such a window starts with the overview strip | `true` | View > Overview Strip; Tools > Preferences, View |
| `ui.lineNumbers` | `true`, `false`: such a window starts with line numbers | `true` | View > Line Numbers; Tools > Preferences, View |
| `ui.workspaceBrowser` | `true`, `false`: such a window starts with the workspace browser shown | `false` | View > Workspace Browser; the browser's Hide Browser button; Tools > Preferences, View |
| `ui.lastDateFormat` | The pattern Insert Date and Time used last, selected first in its list | none | Edit > Insert Date and Time |
| `ui.numberSequence.start`, `ui.numberSequence.step` | Whole numbers in 64 bits: the start and step Insert Number Sequence used last | 1, 1 | Edit > Insert Number Sequence |
| `ui.numberSequence.width` | 0 to 64: the zero-padded width Insert Number Sequence used last | 0 | Edit > Insert Number Sequence |
| `ui.numberSequence.base` | `decimal`, `hexUpper`, `hexLower`: the base Insert Number Sequence used last | `decimal` | Edit > Insert Number Sequence |
| `window.x`, `.y`, `.width`, `.height`, `.maximized` | The normal position, client size and maximized state at the last exit | none; `.maximized` `false` | Window close and Exit, unless the run was given `-m` or a `--window-*` option, runs beside a primary, or found the session lock held |
| `log.debugFile` | `true`, `false`: the debug log file is attached at start | `false` | Help > Debug Log File |
| `help.tipsOnStartup` | `true`, `false`: Tip of the Day opens at start, after the session restore and the recovery prompt | `false` | Help > Tip of the Day, Show tips on startup |
| `help.nextTip` | 0 to 9999: the tip shown next; past the last tip it wraps | 0 | Each tip shown |
| `editor.completionChars` | 0 to 20: word chars typed before completion opens, 0 for never | 0 | Tools > Preferences, Editor |
| `editor.autoClose` | `true`, `false`: typing an opener inserts its closer | `true` | Tools > Preferences, Editor |
| `editor.maxHighlightLineChars` | 1,000 to 1,000,000: a longer line shows without syntax colors | 10000 | Tools > Preferences, Editor |
| `editor.tabWidth` | 1 to 16: columns per tab stop of a document without saved settings | 4 | Tools > Preferences, Editor |
| `editor.insertSpaces` | `true`, `false`: such a document indents with spaces | `false` | Tools > Preferences, Editor |
| `editor.rightMargin` | 1 to 1000: the column the right margin line sits left of, and the widest line Wrap Paragraph makes | 80 | Tools > Preferences, Editor |
| `editor.dateFormat` | A `DateTimeFormatter` pattern, at most 100 chars: Insert Date and Time's first format | `yyyy-MM-dd HH:mm` | Tools > Preferences, Editor |
| `editor.editorConfig` | `true`, `false`: an opened file takes the settings of its `.editorconfig` files | `true` | Tools > Preferences, Editor |
| `editor.modelines` | `true`, `false`: an opened file takes the settings of its vim and Emacs modelines | `true` | Tools > Preferences, Editor |
| `markdown.previewRenderer` | `basic`, `browser`: what draws the Markdown preview of every window; `browser` shows Basic where Browser cannot run | `basic` | View > Markdown View; Tools > Preferences, Appearance; the Markdown actions and status bar menus |
| `markdown.syncScroll` | `true`, `false`: in Split, a scroll of the editor or the preview scrolls the other, in every window | `true` | View > Markdown View > Sync Scrolling; Tools > Preferences, Appearance; the Markdown actions menu |
| `markdown.openMode` | `source`, `split`, `preview`: the mode of a Markdown file the user has picked no mode for; a picked mode is remembered per file and in the session | `split` | Tools > Preferences, Appearance |
| `markdown.previewZoom` | 50 to 300: the preview's text size in percent, in every window; images, print and export keep their size | 100 | `Ctrl`+wheel over the preview; View > Zoom commands when the preview had the focus last |
| `hex.bytesPerRow` | `8`, `16`, `32`: bytes per row in hex panes and Hex Viewer windows | `16` | Tools > Preferences, Appearance |
| `editor.strictJson` | `true`, `false`: Edit > Format XML and JSON accepts RFC 8259 JSON only, and a comment is an error | `false` | Tools > Preferences, Editor |
| `editor.newLineEnding` | `lf`, `crlf`, `platform` (CRLF on Windows, else LF): Enter's line ending in a new document, a missing file opened by path and a text without line breaks, unless per-file settings set one | `lf` | Tools > Preferences, Editor |
| `editor.newEncoding` | An Encoding menu charset, spelled as there: the encoding of a new document, a missing file opened by path and a 0-byte file, unless forced or set by `.editorconfig` | `UTF-8` | Tools > Preferences, Editor |
| `editor.fontSize` | 0 for the platform's default, or 4 to 72 points | 0 | Tools > Preferences, Appearance |
| `editor.fontZoom` | 0 for not zoomed, or 4 to 72: the zoomed size, drawn in place of `editor.fontSize`; a new size or family in Preferences resets it to 0 | 0 | `Ctrl`+wheel, View > Zoom commands |
| `editor.fontFamily` | A monospace family, empty for the platform's default; one not installed or proportional draws the default with one warning and stays saved | empty | Tools > Preferences, Appearance |
| `file.pollSeconds` | 1 to 3600: seconds between checks of every open file | 5 | Tools > Preferences, Files |
| `file.autoReloadClean` | `true`, `false`: a changed file reloads a buffer without unsaved changes | `true` | Tools > Preferences, Files |
| `recovery.intervalSeconds` | 5 to 600: seconds between writes of each changed unsaved buffer's recovery file | 30 | Tools > Preferences, Files |
| `recovery.keepDays` | 1 to 365: days a recovery file left by a crash is kept after its first offer | 30 | Tools > Preferences, Files |
| `tabs.closeWindowWithLastTab` | `true`, `false`: closing a window's last tab, or moving it to another window, closes the window, and the last window quits; off, an untitled document takes the tab's place | `false` | Tools > Preferences, Files |
| `session.snapshot` | `true`, `false`: the session owner's quit asks nothing and the next start restores unsaved and untitled buffers; closing a window that is not the last moves its unsaved tabs to the window activated last ([Quit snapshot](sessions-and-recovery.md#quit-snapshot)) | `true` per-user, `false` portable or explicit | Tools > Preferences, Files |
| `session.restore` | `true`, `false`: a start that owns the session opens its windows ([Session restore preference](sessions-and-recovery.md#session-restore-preference)) | `true` | Tools > Preferences, Files |
| `search.maxLineChars` | 10,000 to 100,000,000: HyperSearch and replace skip and count a longer line | 1000000 | Tools > Preferences, Search and Workspace |
| `replace.backupDays` | 1 to 365: days a replace run's backups are kept | 7 | Tools > Preferences, Search and Workspace |
| `workspace.excludedDirectories` | Directory names separated by `;`: the browser, Quick Open's index and directory searches skip them | `.git;.svn;.hg;target;node_modules;build` | Tools > Preferences, Search and Workspace |
| `shortcut.<COMMAND>` | Keys separated by spaces, such as `Mod+Alt+K F7`; `Mod` is Ctrl, or Command on macOS, and `Control` is the macOS Control key; empty for no key | The command's default keys | Tools > Preferences, Shortcuts |
| `search.regex`, `.caseSensitive`, `.wholeWord`, `.hiddenFiles` | The find bar's and HyperSearch's toggles | `false` | The find bar, HyperSearch |
| `search.history.text.N`, `.directory.N`, `.mask.N`, `.replace.N` | Search texts of the find bar and HyperSearch, HyperSearch's directories and include masks, the find bar's replacements; newest first, 20 each | none | The find bar, HyperSearch |
| `syntax.recent` | The last five grammars chosen, ids separated by `;` | none | View > Syntax |
| `dialog.<name>.width`, `.height` | A resizable dialog's or tool window's last size, fitted to the monitor's work area when it opens | none | Closing the dialog |
| `workspace.favorite.N` | The workspace browser's favorite folders in the order added, 20 at most | none | The browser's Favorites menu |
| `open.directory` | The folder a dialog for files to read starts in when no file is shown ([start folder order](../../qcaret-ui-swt/docs/dialogs-and-docks.md)); read as `save.directory` is | none | Choosing a file in an open dialog |
| `save.directory` | The folder a save dialog starts in for a tab without a file ([saved paths](#saved-paths)); over 4,096 chars or with a control char reads as none | none | Choosing a file in a save dialog |
| `tabs.closeShowsLastUsed` | `true`, `false`: closing the shown tab shows the open tab used most recently; off, the tab after it, else the one before | `false` | Tools > Preferences, Files |
| `workspace.default` | A folder, empty for none: the workspace folder of a window not restored from the session ([Window display defaults](sessions-and-recovery.md#window-display-defaults)); over 4,096 chars or with a control char reads as none | empty | Tools > Preferences, Search and Workspace |

`ui.editorColors` names a built-in scheme (`follow`, `light`, `dark`,
`sandstone`, `nightwater`, `garden-light`, `garden-dark`, `legal-pad`, `paper`,
`midnight`, `phosphor`, `graphite`) or a theme file laid over `follow`'s
palette. It colors the editors, tab strip, compare windows and replace preview;
`follow` takes `ui.theme`'s side, and native controls follow `ui.theme` only.
Any other value reads as `follow` with one warning. While the key is missing or
`follow`, a `ui.themeFile` line names the theme file, and the next save
replaces that line with `ui.editorColors`.
