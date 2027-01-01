# External changes and Compare

`ExternalChanges`, `FileReload` (reload and the change prompts, for
`SaveAndReload`) and `CompareController`, in `app.controller` of
[qcaret-app](../README.md). The file check itself is in
[qcaret-core external changes](../../qcaret-core/docs/external-changes.md).

## Checks

`ExternalChanges` checks each open document's file through `FileCheck` when the
`FileMonitor` names it: every `file.pollSeconds`, on window activation
(`ApplicationController.windowActivated`), on a directory event (none on macOS)
and after Restore Run, Save a Copy As or a checksum list wrote the file. It
checks the path the user opened, kept per document beside the real path that
names the tab and deduplicates opens.

Each check runs on a `qcaret-watch-` worker of its own in one of the
`CheckSlots`, shared by every window: at most 4 for the files of one folder and
64 in all. A file has one check at a time, and one due meanwhile runs after it,
so a file on a drive that does not answer holds one slot. Do not check the files
in turn on one thread: the first hung one would stop change detection for all.

A result reaches `FileReload` on the UI thread only when the document's watch
generation and baseline are unchanged, however late the file answers: a save or
a reload pauses the watch and raises the generation, so the document's own
write is never reported. A result against an older generation checks the file
again, so a change found meanwhile does not wait for the next poll.

A directory event wakes a check during another program's write, so a `CHANGED`
result waits until the file's stamp holds for 100 ms, up to five waits, and is
then reported once with the last bytes read. The wait holds no slot.

| Check result | Clean document | Dirty document |
|---|---|---|
| Same bytes, another stamp | Stamp taken as the save baseline | Same, unless the user kept a change |
| Other bytes | Reload; with `file.autoReloadClean` off, the prompt | Prompt: Keep Mine, Reload, Compare |
| No file | Kept, marked missing in the tab and dirty | Same |
| File back with the same bytes | Missing mark cleared; clean again when the text is unchanged since | Missing mark cleared |

Save of a missing file writes it without a prompt and clears the mark. A
delete from the workspace browser checks the documents under the deleted entry
at once; a rename from it moves their watches to the new path
([Browser file operations](workspace-and-navigation.md#browser-file-operations)).

## Reload

Reload reads the file on a `qcaret-io-` worker and compares it with the text
on the bulk pool, block by block, in two passes that hold only the changed span
(`DocumentFiles.reload`), and replaces the span between the common prefix and
suffix as one undo step. Each view's caret keeps
its line and column; the views keep their top line. The document is clean
afterwards, and undo returns to the text before, dirty.

- The charset is the one the user chose (Reopen with Encoding, `--encoding`, or
  remembered for the file; detection when that does not decode), else detection
  as for an open, or ISO-8859-1 for a binary file's view.
- `LoadReservation.reload` charges the span past the document's undo headroom
  until the UI thread has applied it. A span the budget cannot hold leaves the
  text as it is, with a notice, and so does a failed read. After either, the
  file is read again only on a new change, and the save baseline stays, so the
  next save asks.
- A file written in place between the passes fails the reload with a notice,
  and the next check reloads again.
- A document edited during the read reloads again, up to three reads in all
  (`SaveAndReload.RELOAD_ATTEMPTS`), then stops with a notice. An edit that
  made a clean document dirty stops the reload: the text stays and the change
  prompt shows, or the Reload from Disk prompt when the user started the
  reload. An edit during a reload the user confirmed over dirty text is
  replaced, and undo returns it.
- Reload applies the file's `roundTrips` as an open does. Bytes that do not
  round trip set `bytesGuarded` and read-only, with the open's notice text in
  the status bar. Bytes that do clear the flag, and clear read-only when the
  guard alone set it (`readOnlyByGuard`); Toggle Read-Only makes the state the
  user's.

## Prompts

- One prompt per document at a time. A newer change while it is open becomes
  the change the answer acts on.
- Keep Mine takes the file's new baseline for the checks (`watch.baseline()`)
  but keeps the save baseline (`OpenFile.baseline`) and sets
  `OpenFile.differs`, so the next save asks even when both writes have one size
  and time. Recovery records `OpenFile.base()`, what the buffer last matched, so
  the save asks after a restart too. Closing the prompt keeps.
- The save conflict prompt replaces the save's notice: Overwrite writes without
  the baseline check, Reload and Compare act as in the change prompt, and
  Cancel leaves the document dirty.

## Compare

`CompareController` opens the read-only comparison. Compare Documents (View >
Compare) asks for another open document; Compare with File on Disk and the
prompts' Compare put the file on disk left of the buffer.

- The texts are snapshots; the file is read in the charset a reload would use.
- `Comparisons` builds the rows with `LineDiff` on a `qcaret-cpu-` worker.
- A side over 100,000 lines or 16 Mi chars gets a notice instead
  (`Comparisons.MAX_LINES`, `MAX_CHARS`); a line over 10,000 chars is compared
  whole and shown cut.
- A `Comparison` holds both sides' rows (a line on one side only faces an empty
  filler row), each row's kind and the first row of each run of changes.
