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
count and shows one notice naming the kinds in the window activated last. The
per-file LRU evicts its oldest entry with no notice.

### Bookmark comment limit

A session keeps 1,000 bookmark comments over all tabs, while one document may
hold 1,000; the first tabs in saved order keep theirs. `SessionStore` writes
the count a save leaves out as `droppedComments`, because a quit save has no
window for a notice. The next restore shows one notice in the window activated
last, and the save after it clears the key.

## Restore and save

`SessionController` owns restore and save, one per `WindowSet`. Only an
instance started with `restore` true saves, so `-m` never replaces the session.
`Gui` passes `StartupRequest.ownsSession`: true without `-m`, `--no-session`
or `--diff` (unless `--session`), outside `BESIDE` and with the session lock
taken, whether or not the start names files.

- The first saved window restores into the window open at start, and each
  further one into a new window at its saved bounds, in saved order.
- A window left without a tab opens an untitled document.
- A window can close during the restore. Its tabs that have not opened yet go to
  the other window activated last (`SessionRestore.windowClosing`); after the
  restore only those with an unsaved buffer do.
- Files on the command line open after the restore, in the first window, as one
  request, each in its own tab in request order ([Tab selection on
  open](documents.md#tab-selection-on-open)); a file a restored tab shows
  counts as opened.

| What | Restored |
|---|---|
| Tabs | One at a time in their saved order, unselected unless the window shows none; at the window's end the saved active tab, else the last tab restored, unless the user chose another one or the saved one is late (`UnrestoredTabs.finish`); a tab of a file that does not open, or is too large, is skipped, and one status bar notice, also logged at WARN, names the first five and counts the rest |
| Per view | Selections, top line (kept through the rewraps of a wrapped window), collapsed folds |
| Per tab | Split arrangement and weights, focused view, tab width, spaces, forced charset, chosen grammar, binary view, bookmarks and comments, read-only state, Markdown view and hex modes |
| Per window: browser and docks | Workspace folder, browser visibility, shown folder, filter, Hidden state, sash and expanded directories; results dock, Bookmarks list and Outline dock visibility and their sashes; Reopen Closed Tab's files |
| Per window: display | Word wrap, whitespace and line-ending marks, overview strip, line numbers, Always on Top (kept as saved, not applied, where the platform does not support it) |
| Retained searches | Requests only, as `ResultSet.State.RESTORED` sets that Rerun fills; running every search at start could read whole trees |

A remembered charset that the runtime lacks, or that does not decode the file,
warns and detects.

### Tabs not opened yet

The restore goes on past a file that does not answer ([Files that do not
answer](documents.md#files-that-do-not-answer)), and a quit does not wait for
it. `UnrestoredTabs` keeps each saved tab until its own open ends, and
`SessionRestore.pending` the saved windows not created yet. Every save, during
the restore too, writes them as they were saved, in their place.

- An entry ends when a tab took its state over, the file is gone
  (`DocumentOpener.gone`: the name is a folder's, or its folder holds something
  and not the name), it is binary or too large, or the user gave it up: Esc
  while it is waited for, File > Forget Unreachable Files (`UnreachableFiles`)
  once it is kept.
- Any other failure keeps the entry, and the next start tries again: a drive
  that is not mounted, which can leave its mount folder empty, no permission, a
  missing folder.
- A file the user opens takes over its kept entry, its window's before another
  window's: the tab gets what a restore gives, then the request's line, heading
  and read-only flag.
- An entry that still waits goes to the user's tab once its own open answers. That
  tab keeps its carets, scroll and split, and without bookmarks, comments and
  folds in the entry its Markdown and hex mode too; with unsaved changes it takes
  the bookmarks, comments and folds only.
- Of two entries of one file in a window, the tab has the second one's state and
  the marks of both.
- When a takeover fails, the entry stays, with a notice.
- Closing a tab never removes a kept entry. A closing window hands its entries
  to another one.
- A file the user opens is an entry of its window until it answers, where its tab
  will go, unless the session holds one for it. One that fails in time leaves none, since the user
  saw why.
- A buffer whose file has unsaved changes in another tab stays an entry, with a
  notice.
- `RecoveryController.restoreSnapshot` bounds its wait for the original. After
  `SessionRestore.SNAPSHOT_PATIENCE` (10 s) the restore goes on without it.

### Window display defaults

`ViewToggles` sets each new window's word wrap, whitespace and line-ending
marks, overview strip, line numbers and workspace browser from `UiState.view`
(`ui.wordWrap` and the other keys in [Settings](settings.md#keys)). A window
that restores a session entry then takes the entry's values; a start without
the session and a new window keep the keys. A View toggle, or the browser's
Hide Browser button (`WorkspaceController.hide`), changes its own window and
writes the key; the restore writes none.

`WorkspaceDefault` gives a window not restored from the session
`workspace.default` as its workspace folder. A restored window keeps its
session folder, none included. A `qcaret-io-` worker checks the folder and
resolves its real path; the browser keeps the visibility `ui.workspaceBrowser`
gave it. A missing, relative or non-directory folder leaves none, with one WARN
per run.

### Folders that do not answer

A `qcaret-io-` worker resolves a session window's workspace and browsed folders
(`WorkspaceBrowse.restoreFolders`). Until it answers, `FolderRestore` gives
every save the saved folders, expanded directories and browser visibility, so
one on a drive that does not answer stays in the session. A folder the user
chose meanwhile wins over the late answer.

### Save timing

A change arms one 2 s timer, and changes before it fires share it. The timer
numbers a capture on the UI thread, and a lifecycle worker writes it under
`saveLock`, skipping any capture a later one has written. An unchanged session
writes nothing. New windows, closed windows and tab moves arm the same timer.

A timed save whose write fails (`SessionStore.Write.FAILED`) re-arms the timer
at the `SaveBackoff` delay: 2 s after the first failure, doubling to at most 60
s. No retry follows `close` or runs during a quit prompt. `SessionStore` logs
one WARN per run of failures and DEBUG for the rest, each naming the file and
`LogText.reason`, never a path. A `REFUSED` write (saving disabled, or over 4
MiB) is not retried; the next change tries again.

The timer runs during a restore as well.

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
saved.

`ErrorExitStart` reads the marker in `Gui` before the Display:

| Start | Session | Notice, when the marker is pending | Marker afterwards |
|---|---|---|---|
| Restores and owns the session | `Session.withoutWindows`: Recent Files and per-file state | `SESSION_ERROR_EXIT_FILE`, or `SESSION_ERROR_EXIT` without a crash file | Deleted |
| Any other: `--no-session`, `--diff` without `--session`, `-m`, `BESIDE`, the session lock held elsewhere | Restores none, as usual | `SESSION_ERROR_EXIT_LOG_FILE`, or `SESSION_ERROR_EXIT_LOG` without a crash file | `noticeShown` |

A marker holding `noticeShown` shows no notice. The `_FILE` notices name the
crash file; a marker naming anything but a `CrashLog` name counts as none. A
start that skips the windows opens one window, as a start over a session
without windows does. Before the Display it moves every file in `snapshot/` to
`recovery/snapshot-<ms>/` (`RecoveryStore.moveSnapshotsToRecovery`), where the
recovery dialog lists them: only the skipped tabs named those buffers. It owns the session, so the save its
restore arms replaces the skipped windows 2 s after the start. `SessionCopy`
first copies the session file, when it has tabs, to
`logs/session-<time>-<pid>.conf`, the newest 10 kept, and `SESSION_KEPT` names
it.

When the copy fails, the start logs one WARN, shows `SESSION_NOT_KEPT` and does
not own the session:

- The session file and `snapshot/` stay as they are, and the marker is deleted,
  so the next start restores both.
- `Gui` releases the session lock at once: Clear History takes it for its
  rewrite.
- A quit asks about each unsaved document, whatever `session.snapshot` says.

With `session.restore` off and no `--session`, a failed copy only logs the WARN:
every start replaces the session's windows then.

The notice goes to the first window's status bar before the restore.

### Session restore preference

`session.restore` decides whether an owning start opens the session's windows
(`StartupRequest.restoresWindows`):

| Start | Owns the session | Opens its windows |
|---|---|---|
| `--session`, with or without files or `--diff` | Yes | Yes, whatever the preference |
| No option and no `--diff`, with or without files | Yes | Only with `session.restore` on |
| No option, with `--diff` | No | No |
| `--no-session`, `-m` | No | No |

An owning start with the preference off runs as an error-exit skip does ([Error
exit](#error-exit)), but keeps no session copy: `Session.withoutWindows`, the
snapshot files moved to `recovery/snapshot-<ms>/`, one window with the named
files or an untitled document. It still takes the session lock and saves the
session, so Recent Files and per-file state carry on. An error exit takes
precedence and shows its notice.

### Clear History

Clear History leaves the result sets in the dock for the run and keeps them out
of every capture (`SearchController.forgetHistory`). `forgetSearches` removes
them from the file at once: an owner writes a new capture, and any other
instance rewrites it without searches through `SessionRewrite`, which holds the
session lock for the rewrite. Both delete the copies `SessionCopy` kept, since
a copy holds the searches; a failed delete gives `FAILED`. A malformed session
file and `qcaret_session.conf.invalid` keep only the lines with a known key
outside `window.W.search.`, so their windows can still be saved by hand
(`MalformedFile`); one over 4 MiB or in UTF-16 is left as it is and gives
`FAILED`. While another
instance holds the lock, the non-owner writes nothing and the owner's last save
stands, retained searches included.

| `SessionRewrite.Result` | Notice |
|---|---|
| `REMOVED` | None |
| `FAILED` | `PREFERENCES_HISTORY_NOT_REMOVED` |
| `OWNED_ELSEWHERE` | `PREFERENCES_HISTORY_SESSION_OWNED`: close the owning instance and clear again |

Clear History during a restore also reaches the saved windows not restored yet:
`SessionRestore` saves and restores them without their searches.

A launch that failed its handoff to a live primary gets Recent Files alone from
`Session.recentOnly`, so it restores nothing and no file state applies.

## Per-file state

`SessionController` keeps the per-file LRU (`FileLru`,
`SessionStore.MAX_FILES`, 500 entries) behind `DocumentController.FileMemory`,
keyed by the opened document's real path (caret, top line, tab settings, forced
charset, chosen grammar, Markdown view mode, hex mode); a relative
`file.N.path` reads as its resolved path. A closing file's state goes in; an
opening file's comes out, in `DocumentOpener.Listener.options` for the charset
and after the load for the rest. A width or indentation the file declares
replaces the remembered and session tab settings ([Per-file
settings](documents.md#per-file-settings)).

## Recovery files

`RecoveryFile` is format version 1: a header, the body and a trailer digest,
streamed in chunks. A text with an unpaired surrogate goes as UTF-16BE, one
char at a time, because the JDK's coders replace such a char.

`RecoveryStore` holds `<settings>/recovery/<instance>/`, where `<instance>` is
the process id, the start time in milliseconds and a count of the instance
directories the process opened. `owner.lock`, held through a `ProcessLock`,
decides liveness. `claimDead` locks each dead directory until its claim closes,
so two starts cannot list one buffer. `open` creates its directory and takes
its `owner.lock` while holding `<settings>/recovery.lock`, and `claimDead`
takes directory locks only while holding it: otherwise a sibling's claim locks
the new, empty directory and deletes it, and the start runs with recovery off.
Each waits up to 2 s for `recovery.lock`; a start that gets none runs with
recovery off, a claim that gets none lists nothing until the next start.
`moveSnapshotsToRecovery` fills its new directory under the same lock. On a JDK
without `flock`, `open` fails and recovery files are off. While the lock is
held, `SafePaths.holdLock` makes every open and save of that `owner.lock` fail
with `RECOVERY_LOCK_REFUSED`: a save replaces the file, the lock stays on the
old one, and a second start lists the live instance's buffers as a crash's.

The settings folder can hold entries another account planted
([Settings folder](../../qcaret-core/docs/files-and-encodings.md)):

- A link in place of `recovery/` turns recovery off, one in place of `snapshot/`
  fails the quit snapshot, and any other link, junction or FIFO there is left
  alone with a WARN. A recovery file opens through `RegularOpen.openNoFollow`,
  so none holds the queue.
- `claimDead` takes a directory by its name, its `owner.lock` or a recovery file
  in it. `cleanUp` deletes the names QCaret writes; another file stays, and its
  directory with it.
- An entry that cannot be read, locked, moved or deleted is skipped alone with a
  WARN; the others go on. `RecoveryStore.skipped` counts the dead instances
  `claimDead` could not lock or read.
- When `open` fails, `RECOVERY_OFF` gives the reason and the folder once. When
  a dead instance or a snapshot could not be offered, `RECOVERY_NOT_OFFERED`
  says so once in the run. A directory of another name that cannot be listed is
  not QCaret's and is only logged.

`RecoveryController` runs one queue on `qcaret-io-` workers under `runLock`, so
a write cannot land after the delete that follows it. An unsaved
text's file goes only once the file that replaces it is written. One controller and one
instance directory serve every window: `WindowSet.dirtyBuffers` lists them, and
a buffer id is unique in the instance. The queue reads and writes in the
settings folder only. Do not read an original file in it: one on a drive that
does not answer would hold `runLock`, and no recovery file or quit snapshot
would be written until it answers. `RecoveryOriginals` reads the originals
through `FileAnswers`, each on its own worker with the patience of `OpenTurns`:
5 s, then 250 ms while a file is late. `RecoveryOffer` holds the dialog's rows;
the dialog shows in the window activated last.

| Event | Effect on the buffer's file |
|---|---|
| `recovery.intervalSeconds`, from the start on, a session restore included | Dirty buffers whose revision is not on disk are written from a snapshot; a failed write is retried at the next interval, with one notice |
| Save, undo back to the saved text, close with discard | Deleted |
| Ordered quit | The instance directory goes |
| `quit` with dirty buffers (shutdown hook, `UiFailures`) | Written unless the file holds the revision, also when an earlier write has just failed; a write that fails is tried once more after the deletes. Directory kept, offered at the next start |
| Save at a quit whose drive does not answer | Written before the quit goes on, kept when the tab closes (`leave`), offered at the next start |
| Restore in the dialog | New file written first, then the old one deleted; a failed write keeps the old one until a retry succeeds or the buffer needs no recovery |
| Rename from the workspace browser | Written again at the next interval with the new path, whatever its revision |
| Damaged file | Listed, not restorable, kept; Discard is the user's choice |
| Recovery file cannot be read | Listed as "Recovery file cannot be read" with a WARN, kept; Restore reads it again; the directory's other files are listed as usual |
| Original cannot be read | Listed as `UNREADABLE`, restorable; the other files of the instance are unaffected |
| Original is a device, another computer's or no regular file | Listed as `NOT_CHECKED`, not read before Restore: `original` checks the path as `SafePaths.checkForm`, `DeviceNames.onNetwork` and `LinkHops` do, reads at most the base's size, and stops when the dialog ends |
| Original does not answer | Listed as `UNKNOWN` ("Does not answer"), restorable; a late answer updates the row |
| `recovery.keepDays` | A dead directory's files go at start, that long after the dialog first showed them (`offered` in the directory). Files never shown do not go by age |

`addRecovered` opens the buffer dirty and writes nothing. A buffer with no
session tab takes its file's remembered Markdown pick, else
`markdown.openMode`, as an open does (`DocumentSessions.applyRecovered`). When
the original still holds the buffer's base, the document takes the file's
current baseline. When it holds other bytes, cannot be read or does not answer,
the document keeps the recorded base, so `ExternalChanges` shows the change prompt and a
save asks first. A missing original leaves no baseline, and a save creates the
file. The recorded base's stamp carries a file key no file has
(`RecoveryOriginals.RECORDED_KEY`). Do not use a null key: Windows gives no
file key, so the stamp would equal an unreadable original's and `SafeSave`
would replace it without asking. A clean tab of the file gives way, in the
window holding it; a dirty one keeps its text and the row stays. Any other
buffer opens in the window activated last.

## Quit snapshot

With `session.snapshot` on and this instance owning the session, a quit
(`SnapshotQuit`) writes every window's dirty buffers to `<settings>/snapshot/`
and asks about no document; a write that fails falls back to
the prompts, and so does a recovery queue that gets no block written and no task done for
30 s (`QueueBound`): a slow disk is waited for, a hung one is not. The folder is
created and checked once per write of all buffers. The write runs again when the dirty buffers then differ from those
written. The quit then waits for every running Save a Copy As as the prompted
quit does, with the same prompt after `RunningCopies.BOUND`, and a failed copy
stops it. The tabs name their buffers, and the next start opens them dirty. The
write deletes only snapshots this run wrote. Without an owner the quit prompts. A shutdown hook
quit goes through recovery files and the dialog instead.

### Snapshots no tab opened

A file in `snapshot/` can hold the only copy of its text. It goes when the
buffer opened from it has its recovery file, is saved or is discarded, never
because the session does not name it. That covers tabs past the session's
limits, a damaged file, a text too large for the free heap, and a session file
that does not parse.

An instance that owns the session moves such files to
`recovery/snapshot-<ms>/` before its restore (those the session does not name)
and after it (those whose tab could not read them). The snapshots of a quit that
runs meanwhile stay (`RecoveryStore.moveSnapshots`): their tabs are open. The
recovery dialog lists the moved ones until the user restores or discards them.

`WindowSet.reserveBuffers` keeps the ids the session names from new buffers, and
`RecoveryStore.writeSnapshot` replaces no file of another run. A quit that does
not go through deletes the snapshots it wrote (`RecoveryController.dropSnapshots`),
so the next start offers no text the user saved or discarded since. One stays
while its buffer's recovery file could not be written.
