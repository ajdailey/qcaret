# Sessions and recovery

The session file, per-file state and recovery files, in `app.session`,
`app.recovery` and `app.controller` of [qcaret-app](../README.md).

## Session file

`SessionStore` reads and writes `qcaret_session.conf`: a list of windows,
Recent Files and the per-file LRU. `SessionReader` and `SessionWriter` map the
keys. `Gui` reads the file before the Display.

| Case | Result |
|---|---|
| Over 4 MiB, does not parse, or another version | Loads as nothing with one WARN; kept as `.invalid` before the next save |
| No `version` key | Read as version 1 |
| A bad value | Falls back |
| A tab without a path or buffer | Skipped |

Every tab path, `file.N.path`, `recent.N` and per window `closed.N`,
`workspace`, `browseFolder`, `expanded.N` and each retained search's `folder`
pass through `InstallPaths` ([Saved paths](settings.md#saved-paths)): in
explicit and portable mode a path under the installation is written relative
to it, and a relative value reads against the installation.

### Save limits

`SessionStore` saves at most 32 windows, 256 tabs over all windows, 20 Recent
Files and 500 per-file entries, and per window 32 retained searches, 1,000
expanded directories and 20 closed files (`MAX_*`); a save drops the entries
past a limit from the end of each list. `SessionController` hands each written
session to `SessionLimitNotice`: the first save of a run that drops any of
these, the per-file entries aside, logs one WARN with every `SessionOverflow`
count and shows one notice naming the kinds in the window activated last.
Later saves report nothing; when the first is the quit's save, only the WARN
is written. A window past the limit counts as one window; its tabs and lists
are not counted. The per-file LRU evicts its oldest entry with no notice.

### Bookmark comment limit

A session keeps 1,000 bookmark comments over all tabs, while one document may
hold 1,000; the first tabs in saved order keep theirs. `SessionStore` writes
the count a save leaves out as `droppedComments`, because a quit save has no
window for a notice. The next restore shows one notice in the window activated
last, and the save `finish` arms clears the key; `Session.droppedComments` is
part of the record's equality, so that save writes even with no other change.
An instance that does not restore leaves the key. Clear
History from such an instance rewrites the file and keeps the count. A missing
or malformed key reads as 0. The per-file LRU holds no comments.

## Restore and save

`SessionController` owns restore and save, one per `WindowSet`. Only an
instance started with `restore` true saves, so `-m` never replaces the session.
`Gui` passes `StartupRequest.ownsSession`: true without `-m`, `--no-session`
or `--diff` (unless `--session`), outside `BESIDE` and with the session lock
taken, whether or not the start names files.

- The first saved window restores into the window open at start, and each
  further one into a new window at its saved bounds, in saved order; `Gui`
  places the first window from the session too.
- A window that cannot be created gives its tabs to the first. A window left
  without a tab opens an untitled document.
- Files on the command line open after the restore, in the first window, as
  one request, each in its own tab in request order
  ([Tab selection on open](documents.md#tab-selection-on-open)); a file a
  restored tab shows counts as opened. A tab that does not restore stops none
  of them. From the restore's start until that request ends, the first
  window's `WindowTitle` is held and the title reads plain `QCaret`
  ([Tab selection on open](documents.md#tab-selection-on-open)).
- After a `--window-*` start each saved window keeps the bounds it loaded.

| What | Restored |
|---|---|
| Tabs | One at a time in their saved order, unselected unless the window shows none, then the saved active tab, else the last tab restored (`DocumentController.restoreEnded`); a tab of a file that does not open, or is too large, is skipped and every name goes in one status bar notice, logged at WARN |
| Per view | Selections, top line (kept through the rewraps of a wrapped window), collapsed folds; a fold applies once a region starts on its line, until an edit or a fold command |
| Per tab | Split arrangement and weights, focused view, tab width, spaces, forced charset, chosen grammar, binary view, bookmarks and comments, read-only state, Markdown view and hex modes |
| Per window: browser and docks | Workspace folder, browser visibility, shown folder, filter, Hidden state, sash and expanded directories; results dock, Bookmarks list and Outline dock visibility and their sashes; Reopen Closed Tab's files |
| Per window: display | Word wrap, whitespace and line-ending marks, overview strip, line numbers, Always on Top (kept as saved, not applied, where the platform does not support it) |
| Retained searches | Requests only, as `ResultSet.State.RESTORED` sets that Rerun fills; running every search at start could read whole trees |

A remembered charset the runtime lacks warns and detects; one that no longer
decodes the file warns and detects too.

### Window display defaults

`ViewToggles` sets each new window's word wrap, whitespace and line-ending
marks, overview strip, line numbers and workspace browser from `UiState.view`
(`ui.wordWrap` and the other keys in [Settings](settings.md#keys)). A window
that restores a session entry then takes the entry's values; a start without
the session and a new window keep the keys. A View toggle, or the browser's
Hide Browser button (`WorkspaceController.hide`), changes its own window and
writes the key; the restore writes none. `Gui` loads the session with
`SessionStore.load(ViewDefaults)`, so an entry that lacks a display key, or
holds a value other than `true` or `false`, reads the preference.

`WorkspaceDefault` gives a window not restored from the session
`workspace.default` as its workspace folder: the window open at a start without
the session or over a session with no window, File > New Window, a `-n`
handoff and a tab moved to a new window. A restored window keeps its session
folder, none included. A `qcaret-io-` worker checks the folder and resolves its
real path; the browser keeps the visibility `ui.workspaceBrowser` gave it, and
a workspace set in the window meanwhile stays. A missing, relative or
non-directory folder leaves none, with one WARN per run.

### Save timing

A change arms one 2 s timer, and changes before it fires share it, so a burst
of edits cannot put a save off. The timer numbers a capture on the UI thread,
and a lifecycle worker writes it under `saveLock`, skipping any capture a later
one has written. An unchanged session writes nothing. New windows, closed
windows and tab moves arm the same timer.

A timed save whose write fails (`SessionStore.Write.FAILED`, as when Windows
refuses the replace while another process holds the file open) re-arms the
timer on the UI thread at the `SaveBackoff` delay: 2 s after the first failure,
doubling to at most 60 s, so the session reaches the file without a further
change. The `owner`, `closed` and quit-hold checks of a change apply, so no
retry follows `close` or runs during a quit prompt. A write that lands ends
the run. `SessionStore` logs one WARN per run of failures and DEBUG for the
rest, each naming the file and `LogText.reason`, never a path. A `REFUSED`
write (saving disabled, or over 4 MiB) is not retried; the next change tries
again.

A quit that asks arms no save from `quitStarted` on. `quitAnswered` keeps the
windows after the last answer and before the first close, so the last save
lists every tab and the file an untitled document was saved to at a prompt; the
Recent Files and the LRU are read at the end and hold what the closes added. A
process end during a prompt captures the live windows.

### Session lock

Only the holder of `SessionLock` (`qcaret_session.lock`, a `ProcessLock`)
writes `qcaret_session.conf`. `Gui` takes it before a start that would restore.
Its first quit listener releases it once the quit has written the session and
finished recovery, so a launch during the quit takes it at once; `run`
releases it on any other end. A quit canceled at a prompt keeps it. A start that
finds it still held after 1 s (`SessionLock.WAIT`) runs as `BESIDE` does: Recent Files only, no restore, no
save, no window placement, one INFO line. This covers every launch that runs
alone (`Handoff.ALONE`) while another instance owns the session. A lock file
that cannot be created or locked, as in a read-only settings directory, leaves
the start restoring and owning the session, with one WARN. Until `close`,
`SafePaths.holdLock` makes every open and save of the lock file fail with
`SESSION_LOCK_REFUSED`.

### Error exit

`ErrorExitMarker` is `qcaret_error.flag` beside the session file. The
launcher's `UiFailures` writes it through `AtomicFiles` before its quit,
holding the name of the crash file it wrote in `logs/`, or empty when that
write failed
([UI-thread failures](../../qcaret-launcher/README.md#ui-thread-failures)),
outside `SessionStore`, so it is written after the store disabled saving too; a
failed write logs one WARN and the quit runs. That quit is `WindowSet.quit`: no
prompt, the dirty buffers' recovery files written and kept, and the session
saved unless the restore was running.

`ErrorExitStart` reads the marker in `Gui` before the Display:

| Start | Session | Notice, when the marker is pending | Marker afterwards |
|---|---|---|---|
| Restores and owns the session | `Session.withoutWindows`: Recent Files and per-file state | `SESSION_ERROR_EXIT_FILE`, or `SESSION_ERROR_EXIT` without a crash file | Deleted |
| Any other: `--no-session`, `--diff` without `--session`, `-m`, `BESIDE`, the session lock held elsewhere | Restores none, as usual | `SESSION_ERROR_EXIT_LOG_FILE`, or `SESSION_ERROR_EXIT_LOG` without a crash file | `noticeShown` |

A marker holding `noticeShown` shows no notice. The `_FILE` notices name the
crash file; a marker naming anything but a `CrashLog` name counts as none. A start that skips the windows opens one
window as a start over a session without windows does: placed from
`qcaret.conf`, display toggles from the `ui.*` keys, `workspace.default` from
`WorkspaceDefault`. Command-line files open in it. Before the Display it moves
every file in `snapshot/` to `recovery/snapshot-<ms>/`
(`RecoveryStore.moveSnapshotsToRecovery`), where the recovery dialog lists
them: only the skipped tabs named those buffers, and the next snapshot quit
would delete them. It owns the session, so the save its restore arms replaces
the skipped windows 2 s after the start.

The notice goes to the first window's status bar before the restore. The
recovery dialog, modeless, opens in the same window once `RecoveryController`
has listed the dead directories on a worker; the notice clears after 8 s
whether or not the dialog is open.

### Session restore preference

`session.restore` decides whether an owning start opens the session's windows
(`StartupRequest.restoresWindows`):

| Start | Owns the session | Opens its windows |
|---|---|---|
| `--session`, with or without files or `--diff` | Yes | Yes, whatever the preference |
| No option and no `--diff`, with or without files | Yes | Only with `session.restore` on |
| No option, with `--diff` | No | No |
| `--no-session`, `-m` | No | No |

An owning start with the preference off runs as an error-exit skip does
([Error exit](#error-exit)): `Session.withoutWindows`, the snapshot files moved
to `recovery/snapshot-<ms>/`, one window with the named files or an untitled
document. It still takes the session lock and saves the session, so Recent
Files and per-file state carry on. An error exit takes precedence and shows its notice.

### Clear History

Clear History leaves the result sets in the dock for the run and keeps them out
of every capture (`SearchController.forgetHistory`). `forgetSearches` removes
them from the file at once: an owner writes a new capture, and any other
instance rewrites it without searches through `SessionRewrite`, which holds
the session lock for the rewrite. While another instance holds the lock, the
non-owner writes nothing and the owner's last save stands, retained searches
included.

| `SessionRewrite.Result` | Notice |
|---|---|
| `REMOVED` | None |
| `FAILED` | `PREFERENCES_HISTORY_NOT_REMOVED` |
| `OWNED_ELSEWHERE` | `PREFERENCES_HISTORY_SESSION_OWNED`: close the owning instance and clear again |

Clear History during a restore also reaches the saved windows not restored yet:
`SessionController` restores them without their searches.

A launch that failed its handoff to a live primary gets Recent Files alone from
`Session.recentOnly`, so it restores nothing and no file state applies.

## Per-file state

`SessionController` keeps the per-file LRU (`FileLru`, `SessionStore.MAX_FILES`,
500 entries) behind `DocumentController.FileMemory`, keyed by the opened
document's real path (caret, top line, tab settings, forced charset, chosen
grammar, Markdown view mode, hex mode); a relative `file.N.path` reads as its
resolved path. A closing file's state goes in; an opening file's comes out, in
`DocumentOpener.Listener.options` for the charset and after the load for the
rest. Reopen Closed Tab therefore lands where the file was. A width or
indentation the file declares replaces the remembered and session tab settings
([Per-file settings](documents.md#per-file-settings)).

## Recovery files

`RecoveryFile` is format version 1: a header, the body and a trailer digest,
streamed in chunks. A text with an unpaired surrogate goes as UTF-16BE, one
char at a time, because the JDK's coders replace such a char.

`RecoveryStore` holds `<settings>/recovery/<instance>/`, where `<instance>` is
the process id, the start time in milliseconds and a count of the instance
directories the process opened. `owner.lock`, held through a `ProcessLock`,
decides liveness. `claimDead` gets null for this process's own directory; the
count keeps two window sets of one JVM opening in one clock tick from sharing a
directory. `claimDead` locks each dead directory until its claim
closes, so two starts cannot list one buffer. `open` creates its directory and
takes its `owner.lock` while holding `<settings>/recovery.lock`, and `claimDead`
takes directory locks only while holding it: otherwise a sibling's claim locks
the new, empty directory and deletes it, and the start runs with recovery off.
Each waits up to 2 s for
`recovery.lock`; a start that gets none runs with recovery off, a claim that gets
none lists nothing until the next start. `moveSnapshotsToRecovery` fills its
new directory under the same lock. On a JDK without `flock`, `open`
fails and recovery files are off. While the lock is held, `SafePaths.holdLock`
makes every open and save of that `owner.lock` fail with
`RECOVERY_LOCK_REFUSED`: a save replaces the file, the lock stays on the old
one, and a second start lists the live instance's buffers as a crash's.

`RecoveryController` runs one queue on `qcaret-io-` workers under `runLock`, so
a write cannot land after the delete that follows it. One controller and one
instance directory serve every window: `WindowSet.dirtyBuffers` lists them, and
a buffer id is unique in the instance. `RecoveryOffer` holds the dialog's rows;
the dialog shows in the window activated last.

| Event | Effect on the buffer's file |
|---|---|
| `recovery.intervalSeconds` | Dirty buffers whose revision is not on disk are written from a snapshot; a failed write is retried at the next interval, with one notice |
| Save, undo back to the saved text, close with discard | Deleted |
| Ordered quit | The instance directory goes |
| `quit` with dirty buffers (shutdown hook, `UiFailures`) | Written, directory kept, offered at the next start |
| Restore in the dialog | New file written first, then the old one deleted; a failed write keeps the old one until a retry succeeds or the buffer needs no recovery |
| Rename from the workspace browser | Written again at the next interval with the new path, whatever its revision |
| Damaged file | Listed, not restorable, kept; Discard is the user's choice |
| Recovery file cannot be read | Listed as "Recovery file cannot be read" with a WARN, kept; Restore reads it again; the directory's other files are listed as usual |
| Original cannot be read | Listed as `UNREADABLE`, restorable; the other files of the instance are unaffected |
| `recovery.keepDays` | Older files in dead directories go at start |

`addRecovered` opens the buffer dirty and writes nothing. A buffer with no
session tab takes its file's remembered Markdown pick, else
`markdown.openMode`, as an open does (`DocumentSessions.applyRecovered`). When
the original still holds the buffer's base, the document takes the file's current baseline;
otherwise, or when the file cannot be read, it keeps the recorded base, so
`ExternalChanges` shows the change prompt and a save asks first. The recorded
base's stamp carries a file key no file has (`RecoveryController.RECORDED_KEY`).
Do not use a null key: Windows gives no file key, so the stamp would equal an
unreadable original's and `SafeSave` would replace it without asking. A clean
tab of the file gives way, in the window holding it; a dirty one keeps its text and
the row stays. Any other buffer opens in the window activated last.

## Quit snapshot

With `session.snapshot` on and this instance owning the session, a quit
(`SnapshotQuit`) writes every window's dirty buffers to `<settings>/snapshot/`
and asks about no document; a failed write falls back to the prompts. The
write runs again when the dirty buffers then differ from those written,
matched by buffer id and revision, not by position. The quit then waits for
every running Save a Copy As as the prompted quit does, with the same prompt
after `RunningCopies.BOUND`, and a failed copy stops it. The tabs name their
buffers, and the next start opens them dirty. The write deletes every snapshot
it does not name, and a restored buffer takes a new id, so a Quit during a
restore waits for `WindowSet.restoreEnded`, called at the end of
`SessionController.finish`. Canceling the running load ends that tab's restore.
Without an owner the quit prompts. A shutdown hook quit goes through recovery
files and the dialog instead.
