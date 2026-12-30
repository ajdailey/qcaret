# Workspace and navigation

The workspace folder and browser, Quick Open, Go to Symbol, navigation history
and Recent Files: `WorkspaceController`, `QuickOpen`, `SymbolRows`,
`SymbolCache`, `NavigationHistory` and `RecentFiles` in `app.controller` of
[qcaret-app](../README.md). The listing and index walks are in [qcaret-core
search](../../qcaret-core/docs/search.md#workspace-folder).

## Workspace folder and browser

File > Set Workspace Folder stores one folder per window, kept by the session,
as its real path (`WorkspaceController`). A window not restored from the session
starts with `workspace.default`
([Window display defaults](sessions-and-recovery.md#window-display-defaults)).
The index and the browser leave out hidden entries and
`workspace.excludedDirectories`; a change of
`workspace.excludedDirectories` lists and indexes the folder again.

- View > Workspace Browser shows the shown folder's tree (`BrowserListings`).
  A directory is listed on a `qcaret-io-` worker the first time it expands
  (`DirectoryListing`), 500 entries at a time behind a "Show N more of M" row.
  A link to a directory that contains it lists as a row that does not expand.
- A link to another computer lists as a directory without its target being read
  ([qcaret-core search](../../qcaret-core/docs/search.md#workspace-folder)); its
  first expand connects, and a target that is a file or cannot be reached shows
  the error row. A relist of an expanded link connects again. A restored session
  leaves such a link collapsed (`BrowserListings.expandRestored`), and the index
  leaves it out.
- A directory that cannot be listed shows one error row
  (`BrowserListings.failure`): `Access denied: <folder>` for an
  `AccessDeniedException`, else `Cannot list:` and the exception's message. On Windows the legacy
  junctions in a profile, such as `My Documents` and `Application Data`, deny
  listing; they are hidden and system, so they show only with Hidden checked.
- Each row carries its Size and Modified texts, built with the listing on the
  worker (`BrowserRows`), so no row reads the disk on the UI thread: a file's
  size in B, or KiB, MiB or GiB with one decimal, and the default locale's
  short date, with the short date and time as the tool tip
  (`WorkspaceNode.modifiedTime`). A directory has no size.
- Refresh lists every listed directory again, keeping the old rows until the
  new ones arrive, and rebuilds the index. A listing whose rows and their Size
  and Modified texts equal the shown ones calls no `workspaceChanged`
  (`BrowserRows.same`).
- Activating a window lists its shown browser's directories again the same way,
  without the index build or the other windows (`BrowserActivation`, from
  `ApplicationController.windowActivated`). A directory whose read still runs
  keeps it, so repeated activations run one read per directory. A hidden
  browser lists nothing on activation; showing it lists its idle directories
  again (`WorkspaceController.toggle`). The browser registers no folder watch.
- Reveal Active File lists each directory down to the selected document's file,
  shows enough entries to hold it and selects it.
- A drop on a window, from the browser or another program, goes to
  `ApplicationController.openDropped`, where `DroppedFiles` leaves out every
  directory, following links, on a `qcaret-io-` worker and opens the rest; a
  missing or special path stays in, so the open reports it.
- A file row opens on activation. The row menu is
  `WorkspaceSelectionInput.MENU`: Open, Open in Default Application and Open
  in Hex Viewer, the file operations below, then Copy Path, Search in Folder
  and Set as Workspace Folder.

Open in Default Application refuses a file the system would run, through
`OsTraits.runsInsteadOfOpening` on a worker. Both extension lists are
denylists: a program installed later can register another extension to run.

| Platform | Runnable when |
|---|---|
| Windows | The extension is in `RunnableTypes.WINDOWS` or `PATHEXT` (`Files.isExecutable` is true for every readable file there) |
| macOS | The extension is in `RunnableTypes.MAC`, or the execute bit is set |
| Linux | The execute bit is set |

## Several selected rows

`WorkspaceSelection` enables and runs the row menu and keys over the rows the
view reports selected, with the focused row; an empty selection stands for the
shown folder.

| Action | Several rows selected |
|---|---|
| Open, Open in Default Application, Open in Hex Viewer | every selected file; folders are left out; Open in Default Application asks first above 10 files (`OPEN_UNASKED`) |
| Copy Path | every selected file and folder path, one per line (`System.lineSeparator()`) |
| Search in Folder, Rename | disabled |
| New File, New Folder, Set as Workspace Folder | the focused row, when it is a directory |
| Delete | every selected entry below the shown folder, after one prompt (`SelectionDelete`) |
| Enter, double click | the focused row |
| Drag | every selected file (`BrowserDrag`) |

`SelectionDelete` runs Delete for one entry or several and leaves out an entry
under another selected entry. A worker reads each entry and counts each
folder's contents; an entry that cannot be read refuses the whole delete. For
several entries the prompt names the count, the first ten names then `+N`, the
folders' contents ("alpha holds 1 file.", "The 2 folders hold 3 files and 1
folder.", a zero part left out), that links go as links, and the unsaved open
documents under any entry. A second worker deletes the entries in order; an
entry that stops partway does not stop the others, and one message reports
every stop. Each entry then settles as described under Delete below.

## Browsing other folders

`WorkspaceBrowse` shows another folder in the tree without changing the
workspace folder, which stays the scope of the index, Quick Open and
HyperSearch's Workspace folder. A shown folder outside it takes the row menu's
file operations and Reveal Active File; the index changes only for an
operation under the workspace folder.

- The path field takes an absolute path, a path relative to the shown folder,
  or `~` for the home folder. Parent shows the shown folder's parent, Home the
  home folder, and Workspace the workspace folder again. Home is `user.home` as
  the JVM started (`HomeFolder`): in explicit and portable mode on Linux the
  launcher points `user.home` at the settings directory and keeps the first
  value in `qcaret.userHome`.
- A typed path's text is checked first on a `qcaret-io-` worker
  (`PathFormText.check`); a rejected one, such as a Windows device name, shows
  `BROWSE_REFUSED` with its reason.
- A folder is checked and resolved to its real path on a `qcaret-io-` worker;
  a later request drops an earlier one still being checked. A missing path, a
  file, or a path that does not parse leaves the tree as it is and shows a
  notice. A shown folder that cannot be read lists as its error row.
- A new shown folder drops every listing; a listing still running is canceled
  and its result dropped.
- Favorites are `workspace.favorite.N`, shared by every window: Add Shown
  Folder, Remove Shown Folder, and a favorite opens like a typed path.
- The filter (`NameFilter`, such as `*.java;*.md`) applies to files, never to
  directories, and ignores case on Windows and macOS. The Hidden check box
  lists hidden entries; `workspace.excludedDirectories` stays out either way.
  A header click sorts by name, size or modified time, directories first; a
  second click reverses the order. A filter, hidden or sort change lists every
  listed directory again, keeping the old rows until the new ones arrive; a
  filter that does not parse shows a notice and changes nothing.
- Set as Workspace Folder on empty space makes the shown folder the workspace
  folder.
- The session keeps the shown folder, the filter and the Hidden state per
  window; the sort is not kept. `WorkspaceBrowse` holds the listing options and
  restores the session's folders, resolved on a `qcaret-io-` worker.

## Browser file operations

`WorkspaceFiles` runs the row menu's Search in Folder, New File, New Folder and
Rename, and `SelectionDelete` runs Delete. Rename and Delete apply to a row below the shown folder,
New File and New Folder to a directory row or the shown folder itself (the menu
over empty space). Names are checked on the UI thread, files are touched on
`qcaret-io-` workers (`FileOperations` in qcaret-core), and no operation follows a symbolic
link or a Windows junction.

- Search in Folder opens HyperSearch with Folder and subfolders set to
  the row's directory, or a file row's parent; the user still presses Search.
- A name must be one file name: not blank, `.` or `..`, and without `/`, `\`
  or NUL, on every platform. `SafePaths.userFile` then rejects a Windows device
  name (the notice gives the `PathFormText` reason), and on Windows
  `SafePaths.checkNewName` rejects a name ending in a dot or space, which
  Windows would drop (`a.` creates `a`). A taken name is refused, so nothing is
  replaced. New File opens the new file in a tab.
- Rename keeps the entry in its directory. A case-only rename on a
  case-insensitive file system goes through a temporary name, since
  `Files.move` returns without renaming when source and target are one file; a
  distinct entry with that name is refused.
- Rename moves every open document under the entry, in every window
  (`PathMove`, applied by `DocumentsUnder`): real path, opened path, watch, tab
  and window titles, grammar detection, per-file settings ([Per-file
  settings](documents.md#per-file-settings)), Reopen Closed Tab and Recent
  Files entries, and the remembered state of closed files (caret, encoding,
  grammar). The baseline and the unsaved changes stay, and the session is
  saved. A failed
  rename changes nothing. The hold ends in every window it was taken in and
  every window holding a document at the end, so a tab moved meanwhile leaves
  no hold behind.
- A rename of the workspace folder or a parent moves the workspace folder and
  a folder browsed to under the entry in every window
  (`WorkspaceFollow.follow`), with a notice: the index is built again under the
  new path, the browser lists it again with its expanded directories, and the
  session is saved.
- A rename or delete of a folder first cancels the directory watches at or
  under it in every window holding a document (`DocumentsUnder.closeWatches`,
  `FileMonitor.suspend`) on the worker, and the UI thread lets them register
  again once the result is applied: under the new path after a rename, the old
  one after a failure. On Windows a watched directory fails the rename or
  delete of any of its ancestors; the documents' polling goes on throughout.
- From the moment the name is accepted until the move lands or fails, the
  documents under the entry are held in every window: their checks stop, so a
  check that finds the source path empty marks nothing missing, and Save, Save
  As onto a path under the entry and Reload refuse with a notice. A save in that
  window would write the source path, mark the document clean, and leave the
  edits in a recreated file under the old name. A recovery write in the window
  records the source path and is written again with the new one at the next
  interval.
- Delete is permanent, with no trash. It asks first, Cancel the default: the
  prompt names the file, the link (its target stays) or the folder with its
  file and folder counts, counted on a worker, says it cannot be undone and
  lists the open documents under it with unsaved changes. A folder is deleted
  children first and stops at the first entry that fails, reporting the entry,
  the reason and what is left. Open documents under the entry stay open and are
  checked at once, which marks a deleted file missing (see [External
  changes](external-changes.md)). A finished delete of the workspace folder or
  a parent clears the workspace folder in every window with a notice
  (`WorkspaceFollow.clearUnder`), and a folder browsed to under the entry
  with it; a delete that stops partway leaves the workspace folder set.
- Rename and Delete refuse, with `FILE_BUSY`, while any `OpenFile.Work` (save,
  Save a Copy As, reload, change prompt, rename) is in flight on a document
  under the entry, or a `RunningWrites` target lies under it: a Save As, Save
  a Copy As or checksum list Save As writing into the folder.
- After each operation the directory is listed again, the listings under a
  removed folder are dropped, and the new row is selected. The same happens in
  every other window's browser that lists the directory, without the
  selection (`BrowserWindows`); a Refresh lists its directories again in the
  other windows too. One file created, renamed or deleted under a window's
  workspace folder changes its index in place (`FileIndex.withChange`); a
  folder or a link, a cut index or a build in progress builds it again.

## File index

The file index (`FileIndex`, at most 200,000 files, charged to the
`MemoryBudget`, held in `FileIndexHolder`) is built on a `qcaret-search-`
worker when the folder is set and on Refresh; a new build cancels the running one. A folder change drops the
old index at once; Refresh keeps it until the new one arrives. A dropped,
replaced or stale index and window close return its charge.

## Quick Open

File > Quick Open (`QuickOpen`) lists the open documents that match, in tab
order among equals, then the index's files, at most 100 rows.

- `Fuzzy` scores the file name; a file whose name does not match is scored on
  its path below the folder and ranks after every name match; equal scores put
  the shorter path first.
- A file open in a tab is listed once, as the document.
- A typed query also matches the Recent Files neither open nor in the index,
  after the workspace files, without a folder too. A link inside the folder is
  indexed under its own path and can list beside its target.
- An empty query lists the open documents in tab order, then the Recent Files
  not open, newest first, and the summary counts the indexed files. Both lists
  hold real paths, so a file shows once.
- A row's detail is the path below the folder, the whole path outside it, or
  empty for an untitled document; `QuickOpenRow.open` marks an open document.
- A query ending in `:line` or `:line:column` opens there.
- A query `name#id`, with no `/` after the last `#`, matches `name` and on open
  calls `DocumentController.jumpToHeading` with the decoded id, unless the
  chosen file's name holds `#id`.
- A query with `@` matches symbols ([Go to Symbol](#go-to-symbol)). `@text`
  lists the selected document's symbols; `file@text` matches files by the text
  before the first `@` and, on open, moves the caret to the symbol that `Fuzzy`
  scores highest for the text after it, the first among equals, or shows a
  notice when none matches.
- An index of up to 2,000 files is matched on the UI thread, a larger one on a
  `qcaret-cpu-` worker canceled by the next query or the popup's close. An
  index build that ends while the popup shows matches the query again.

Window > Switch Document is the same popup over the open documents only.

## Go to Symbol

Search > Go to Symbol (Mod+R) opens Quick Open with `@` typed (`initialQuery`).
`SymbolRows` lists the selected document's symbols that `Fuzzy` matches on the
name, best first and by line among equals, at most 500; an empty query lists
them by line. The detail column is the kind and the line.

- `DocumentSymbols` scans the document on a `qcaret-cpu-` worker with
  `SymbolScanner` ([Symbol rules](../../qcaret-core/docs/grammars.md#symbol-rules)).
  A document whose highlighter has no grammar, plain text or one still being
  detected, is scanned with the grammar `GrammarSet.detect` picks for it.
- `SymbolCache`, one per window (`DocumentController.symbolCache`), keeps each
  open document's last finished scan. A request at its revision and grammar
  lists it without a scan. Any other request resumes it with
  `SymbolScanner.rescan` from the first line its edits changed, the unchanged
  start and end counted by a `DocumentListener`; a grammar change scans from
  the first line. A request for the running scan's grammar joins it; one for
  another grammar cancels it. Closing the popup does not cancel a scan, so the
  next request finds it kept.
- The kept scan is charged to the `MemoryBudget` at `SymbolScan.bytes`; one the
  budget refuses is listed and not kept. Closing or moving the document
  cancels its scan and releases the charge.
- A result read at an older revision than the document's is dropped and
  requested again, at most three times per popup; the summary then says the
  document kept changing.
- Choosing a row records the caret for Go Back (`EditorController.jumping`) and
  moves it to the name's start, the line and column clamped to the current
  text.
- `file@symbol` requests the symbols after the file opens. The jump is dropped
  when the document changed, the caret moved or the editor closed during the
  scan.

## Navigation history

`NavigationHistory` keeps Go Back and Go Forward's caret positions (Search
menu), at most 100.

- A position is recorded where the caret was before a jump: Go to Line, Next or
  Previous Bookmark, a Bookmarks list row, a search result, Quick Open, Go to
  Symbol (`EditorController.jumping`), and a change of the selected document,
  which records the caret of the document left.
- A jump in the turn a document was selected records nothing more, so opening a
  result in another document adds one position. Ordinary caret moves record
  nothing.
- A position in an open document is an `Anchor` and follows edits. When the
  document closes it becomes the file's line and column, and an untitled
  document's positions are dropped.
- Going to a closed file's position checks on a `qcaret-io-` worker that the
  file exists, then opens it; a missing file's position is dropped with a
  notice and the move goes on.

## Recent Files

`RecentFiles` is File > Recent Files: the last 20 files opened, newest first,
once each by real path, so a file opened through a link and through its target
is one entry. The session file keeps it. Clear Recent Files empties it.

Clean Up (`RecentFiles.cleanUp`) reads each listed path's attributes on a
`qcaret-io-` worker and drops a path that is gone (`NoSuchFileException`,
which covers a dangling link) or now a folder. A path under an unmounted mount
point raises `NoSuchFileException` and is dropped. A path whose read fails
otherwise, such as access denied or an unreachable share, stays (the share case
is unverified on Windows). A blocked check holds only the worker, and a second
Clean Up in the same window while one runs does nothing. The result applies on
the UI thread, with a notice of the count, unless the window has closed.
