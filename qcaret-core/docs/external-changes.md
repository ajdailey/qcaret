# External change detection

`FileCheck` and `FileMonitor` in `core.watch` of [qcaret-core](../README.md).
What the editor does with a result is in [qcaret-app external
changes](../../qcaret-app/docs/external-changes.md).

## FileCheck

`FileCheck.check(path, baseline, token)` compares the file at the path the user
opened with a `FileBaseline` (stamp, SHA-256, time taken) on a worker. The path
is read through symbolic links at each check, so a retargeted link compares its
new target.

| File at the path | Result |
|---|---|
| No regular file | `MISSING`; `UNCHANGED` when the baseline is null (no file existed) |
| Stamp equals the baseline's, baseline not racy | `UNCHANGED`, nothing read |
| Same SHA-256 | `UNCHANGED` with the new stamp: a touch, or the same bytes renamed over the file |
| Other SHA-256, or a file where the baseline is null | `CHANGED` with the new baseline |

A baseline is racy (`FileBaseline.racy`) while its modification time lies
within 2 s of the time it was taken. A file system with a coarse clock, a copy
that keeps times, or NTFS tunneling can then record a second write of the same
size with the same stamp; the digest decides instead. Without a file key
(Windows), a file replaced with the same size and modification time under a
settled baseline reads `UNCHANGED`.

`read` digests in 1 MiB blocks and reads again while the stamp changes during
the read, at most three reads in all.

## FileMonitor

`FileMonitor` runs one `qcaret-watch-` thread while any file is watched. It
calls its listener with every watched file every `pollMillis`, on `checkAll`
(window activation), and with the files `check` names or a directory event
names. `pause` holds that thread for a listener waiting on a changing file.

- With `useWatchService`, each directory holding a watched file is registered
  once with a `WatchService` and released with its last file; a directory that
  cannot be registered is polled only. One worker registers and cancels in turn,
  never under the lock the UI thread takes: the JDK gives one key per directory,
  and a directory on a drive that hangs does not answer. While it does not, the
  later ones are polled only. Without it no directory is registered.
  `ExternalChanges` passes `OsTraits.watchServiceByDefault()`, false on macOS,
  where the JDK 21 `WatchService` is a scan of each directory every 2 s; there
  a change is found by the poll or on `checkAll`.
- `CheckSlots` runs the listener's checks on workers: at most 4 of one folder and
  32 in all, 8 of them for folders that have one already. A check on a drive that
  hangs keeps its slot, so the files of the other folders are checked while files
  of fewer than 24 folders hang.
- `suspend(root)` cancels the keys at or under a directory before it returns,
  waiting at most 250 ms for them, and registers none there until
  `resume(root)`; the files stay watched and polled. On Windows a key holds its
  directory open, which fails the rename or delete of any ancestor. After
  `resume` the directories of the files watched then are registered.
- The poll stays on: a `WatchService` misses network mounts and never sees a
  link's target change in another directory.
- An exception from the listener goes to the thread's uncaught-exception
  handler once per run of failures, and checking goes on.
- `setPollMillis` takes effect at once: the next check is one new interval
  away.
