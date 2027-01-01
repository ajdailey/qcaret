# Documents

Opening, loading, saving, encodings and printing of one window's documents:
`DocumentController`, `DocumentOpener`, `SaveAndReload` and `PrintController` in
`app.controller` of [qcaret-app](../README.md).

`DocumentController` holds the window's documents, one tab each, as
package-private `OpenDocument` entries: the document, its `OpenFile` file link,
editors, tab, grammar and declared settings. `DocumentSettings` (per-file
settings), `DocumentsUnder` (workspace browser Rename and Delete),
`DocumentGrammars` (grammar detection and choice), `DocumentEncodings` (Save
with Encoding, line-ending conversion), `TabClosing` (close order and the
unsaved prompt) and `DocumentSessions` (session tabs, remembered file state,
the closed-file list) take the entries directly. An entry reaches its window
only through its constructor arguments, the window's `MainView` and selected
entry.

`add` gives every document `editor.tabWidth` and `editor.insertSpaces`; a
remembered file state or a session tab replaces them, then the file's declared
settings ([Per-file settings](#per-file-settings)). A settings change leaves
open documents alone. Loads, saves and conversions each count as one view
activity until their worker ends.

## Opening

New opens an untitled document ("Untitled N") in `editor.newEncoding` with
`editor.newLineEnding`, which `ApplicationController` passes to
`DocumentController.setNewFile`. The same pair covers every other untitled
document (a closed last tab's replacement, a new window, a start), a missing
file opened by path, a file of 0 bytes (`LoadOptions.emptyCharset`) and the
ending of a loaded text without line breaks (`LoadOptions.empty`). Open goes
through `DocumentOpener`:

- A missing file opens an empty document for its path; its `.editorconfig`
  settings apply over the pair.
- A file already open ends the open at its tab, which shows by the rule in [Tab
  selection on open](#tab-selection-on-open). The match is by real path,
  resolved on the opener's worker and looked up (`find`) on the UI thread
  before the file is read.
- A document whose text does not encode back to the file's bytes opens
  read-only with a notice (`bytesGuarded`), and Save refuses it while it stays
  read-only. Save As writes a converted copy, and clearing Read-Only lets Save
  convert the file.
- A binary file asks Open in Hex Viewer (the default), Open as Text or Cancel
  (`HexViews.askBinaryOpen`); Open as Text gives a read-only ISO-8859-1 view
  whose tab and status bar say so. Save and Save As refuse that view in the
  controller, whatever command path calls them.
- A file the heap budget refuses, or over 2 GiB whatever the heap, shows the
  refusal (`TooLargeText`) with an Open in Hex Viewer button
  (`HexViews.showTooLarge`).

### Tab selection on open

`DocumentsView.addTab` adds a tab without selecting it or moving the focus; the
controller selects through `TabView.select`. Each open request is one
`Opening`: File > Open, a drop, Open All, the command line and a handoff pass
all their files as one request (a handoff group is one request, [Handed
launches](windows-and-tabs.md#handed-launches)), and their loads run in
parallel. A delivered tab is shown only when the window shows none or it is the
last file of the request; when the last file fails, the last one delivered in
request order is shown once every file has ended. A single open, New, Reopen
Closed Tab, Quick Open, a search result, a link, a recovered buffer and a tab
moved in select their tab.

A request's tabs take its request order whatever order the loads end in, and a
restore's tabs their saved order (`Opening.index`). A single open appends.

A request ends once every file has landed, failed, shown in another window or
is late ([Files that do not answer](#files-that-do-not-answer));
`Opening.takeEnd` reports it once, and `DocumentController` passes the landed
file latest in request order (null when none landed) and the request's
`Opening.Source` to `Opening.Ended.openEnded`. A restore never ends this way.
Only the end of the `LAUNCH` request, one per window, ends the hold that keeps
the window's title plain during a session restore (`WindowTitle`).

A tab an open request adds closes a pristine Untitled (untitled, empty, not
dirty) that was the window's only tab (`PristineUntitled`), without a prompt
and without a Reopen Closed Tab entry. A restore, a tab move and New keep it.

### Load progress and cancel

An open still running after `DocumentOpener.PROGRESS_DELAY_MILLIS` (300 ms)
shows through `DocumentsView.showLoadProgress`: the file's name, or the count
when several run, and the percent of their bytes read. A late file leaves the
row.

A document of `DocumentOpener.SLOW_PANE_LINES` (500,000) lines or more reaches
`Listener.opened` one UI turn later, so the busy cursor and the
`LOAD_PREPARING` notice paint before the editor's build
(`StyledText.setContent`) holds the UI thread.

`cancelLoads` (the row's Cancel, or Esc while it shows) ends every open the row
shows at once, also one still resolving its path, and calls `Listener.canceled`
on a later UI turn. What the worker delivers afterwards is dropped and its
reservation released. A session tab whose open is canceled counts as done,
reports no failure and leaves the next saved session.

### Files that do not answer

A file on a network drive that hangs blocks its system call, which Java cannot
end. `OpenTurns`, one per `WindowSet`, bounds the wait:

- A file without an answer for 5 s is late, each later one of the same request
  after 250 ms. A resolved path and each block read count as answers, so a slow
  load is not late.
- The request or restore goes on. `WaitingFiles` names the late files in a
  resting notice until the last one answers; other notices cover it for their
  time.
- A restore opens the files that lie where nothing answered after all others. The
  tabs keep their places. The nearest folder above a file that holds a late or
  answered file of the request decides (`SilentFolders`), so a share with one
  folder for each file counts as one place.
- With 64 files running or late over all windows, further ones are tried one at a
  time.
- With 128, a session's file is not tried when it lies there. Its
  entry stays in the session, and one notice gives the count. The reads QCaret
  starts itself (`FileAnswers`: recovery originals, images) end unanswered.
- With 200, no file is tried. One the user opens fails with a notice
  (`OPEN_TOO_MANY_SILENT`).
- A late file takes its place in the tab order. `Opening.mayShow` decides
  whether it shows: in a window that shows no tab, and as the only file of its
  request while the window still shows the tab it showed at the open. A late
  file of a larger request or of a restore otherwise selects no tab. One that
  another window holds by then changes nothing there.
- A late file that fails shows a notice instead of a message box, unless it may
  show.
- Esc gives up a window's late files (`DocumentController.stopWaiting`) when the
  shown tab has nothing else to cancel, and in a window without a tab outside a
  text field. Their session tabs leave the session. An unsaved buffer never is
  among them.
- A last tab's close opens an untitled document while a file is still to open,
  whatever `tabs.closeWindowWithLastTab` says.

No code on the UI thread may read a user's file, its real path included.

The JDK backs blocked virtual threads with at most 256 platform threads, and
with all of them blocked the program stops. A new worker that reads or writes a
user's file goes through one of these bounds, or runs once per user action:

| Work | Most threads that can hang |
|---|---|
| Opens, recovery originals, images, launch headings (`OpenTurns.MAX_ALL`) | 200 |
| Checks for changes by other programs (`CheckSlots.MAX`) | 32 |
| Folders of file dialogs (`StartFolder`: `MAX_LOOKS` and one forget call on macOS) | 9 |
| Watching folders (`FileMonitor`) | 2 |
| Sum | 243 |

The other 13 are for the work of one action each, such as a save, a reload or a
folder listing, and for the session and recovery files.

### One Open per load

Each open is one `DocumentController.Open`, the listener of that open alone, so
two loads of one file share nothing.

- Every end runs `Open.ended`, which reports a file that got no tab to its
  `Opening` and runs the restore's `done`. `SessionRestore` goes on at `done` or
  when the file is late, whichever comes first.
- An older open of a file that ends after a newer one reached the tab drops its
  callback (`OpenDocument.landed`).

### DocumentOpener

`DocumentOpener` opens files for one window on `qcaret-io-` workers. Each
`open` takes its own `Listener`, which gets one call ending the open, or none
once the opener is closed or the workers refuse the task; `Progress` is the
window's.

1. Once the open has its turn (`OpenTurns`), a worker resolves the path
   (`SafePaths.userFile`) and posts it to the UI thread, where `Listener.resolved` ends the open unread for an open document.
2. Otherwise a second worker estimates the load (`DocumentFiles.estimate`) and
   reserves it from the `MemoryBudget`. A load the budget cannot hold is
   refused unread; a load whose text outgrows the estimate past the budget is
   refused while reading. The notice names the size, the memory needed and a
   `-Xmx` value.
3. A loaded document arrives with its rows (`DisplayProjection.layout`) and its
   reservation lowered to the retained cost.
4. `UiPacer` hands loaded documents to `Listener.opened` in arrival order, at
   most `OPENED_PER_TURN` (4) per UI task, and posts the rest behind whatever
   was queued meanwhile. Each call builds a tab, so without the pacer a large
   handoff holds every other UI task.

`close` ends every open; a load finishing after it drops its document and
releases its reservation, so no document reaches a closed window. The token `open` returns cancels that open
alone. An unchecked failure reports `Listener.failed`, and a load's `Throwable`
goes on to the worker's handler.

## Encodings and line endings

`EncodingChoices` lists `TextEncoding.MENU` first, then every other charset.
`ApplicationController.loadEncodings` computes the list on a worker, since
`Charset.availableCharsets` blocks.

- Reopen with Encoding loads a clean document's file again with the chosen
  charset and replaces the document in its own tab once loaded, keeping the
  path the file was opened by. A failed or refused load, or a missing file,
  shows a notice, leaves the document open and adds no tab. One reopen of a
  document runs at a time; `OpenDocument.reopen` holds its `Open`, with the
  document, its revision and the load's token. Closing the tab cancels the
  load; an edit or a Save As during the load keeps the document and drops the
  load.
- `reopenWithDetection` does the same with detection, past a remembered
  charset, and leaves the document's `forced` charset null, so the file state
  and the session hold none.
- Save with Encoding in another charset changes only what the next save
  writes, drops the byte order mark and makes the document dirty.
- A line-ending conversion builds the new text on a `qcaret-cpu-` worker
  (`LineConversion`) and applies it as one undo step. A result whose document
  changed or closed meanwhile is dropped. Mixed endings are otherwise kept.

## Per-file settings

`FileSettingsReader` reads what a file declares in `.editorconfig` files and
modelines ([Per-file
settings](../../qcaret-core/docs/files-and-encodings.md#per-file-settings)),
from the sources `editor.editorConfig` and `editor.modelines` turn on;
`ApplicationController` passes it to `setFileSettings`. Each
read logs at WARN an `.editorconfig` it cannot read or parse and the sections it
skips.

On open, `DocumentOpener`'s `qcaret-io-` worker resolves the EditorConfig
properties before the load and reads the modelines from the loaded text;
`LoadedFile.settings` carries the result to the UI thread.

| Setting | Order, first wins |
|---|---|
| Charset | A forced charset (Reopen with Encoding, `-e`, Save with Encoding, remembered for the file or the session tab); a BOM; UTF-16 without one; a modeline or in-file declaration; EditorConfig; detection |
| Width, spaces or tabs | Modeline; EditorConfig; the remembered file state or session tab; `editor.tabWidth` and `editor.insertSpaces` |
| Ending Enter inserts | Modeline or EditorConfig, only while the text has no line break; the most frequent ending; `editor.newLineEnding` |

`end_of_line` converts no existing ending: a CR LF file in an `lf` project
stays CR LF and Enter inserts CR LF. A file that does not exist yet takes the
declared ending and indentation once a worker has read them, and the declared
charset only while it is empty and clean.

| Event | Settings read again | What changes |
|---|---|---|
| Save As to another path | For the target, on the worker that resolves its real path | Width, spaces, Enter's ending, trim, final newline and tool tip, once the write succeeds; the encoding written stays |
| Reload, external change | EditorConfig on the reload worker, modelines from the reloaded text | The same; the EditorConfig charset joins detection |
| Rename from the workspace browser | For the new path, on a `qcaret-io-` worker; dropped when the document moved again meanwhile | As Save As, when the result arrives |
| Reopen with Encoding | As an open | Everything an open sets; the chosen charset stays forced |

### Save cleanup

With `trim_trailing_whitespace = true` or `insert_final_newline = true`, a save
first computes `SaveCleanup.edits` from a snapshot on the `qcaret-bulk-` pool:
trailing spaces and tabs removed, then the document's line ending appended to a
text that does not end with a break. The UI thread applies the edit as one undo
step and the write takes its snapshot after it, so the bytes written are the
text shown. An edit made while the cleanup ran drops it and computes it again,
up to `DocumentSettings.CLEANUP_ATTEMPTS` (3) times; then the write goes on
without it. Esc or a close during the cleanup ends the save unwritten. `false`,
a missing property and a read-only document leave the text alone.

## Saving

`DocumentController` routes Save, Save As, Save All, the quit saves and reload
to `SaveAndReload`, one per window, which hands reload to `FileReload`.
`SaveAndReload` calls `DocumentSettings.prepareSave` for the save cleanup and
`DocumentsUnder` for the rename hold.

Save writes a `DocumentSnapshot` through `DocumentFiles.save` on a `qcaret-io-`
worker while editing goes on, then calls `markSaved`.

- An untitled document asks for a file first. A save while one runs for the
  same document shows a notice instead.
- Esc in the editor and closing the tab cancel a running save. A cancel before
  the move leaves the target unchanged; an in-place write that has begun runs
  to its end and reports saved.
- Each write of a chosen file holds that file's lock (`WriteLocks`, reached
  through `RunningWrites.locks`), so two never write one file at once, whichever
  tab, window or command they come from. A replace in files and its restore wait
  5 s for it (`ReplaceLocks`), then report the file as failed and go on. A write
  to another file does not wait, so a save to a drive that hangs does not hold back Save As elsewhere.
- Esc also gives up a running reload, which otherwise refuses every save of the
  document.
- A file without write permission fails with `SAVE_FAILED`.
- A save takes the text the tab holds when its dialog closes. `SAVE_RELOADED`
  names a file whose reload replaced that text while the dialog was open
  (`SaveTargets`).
- Save, Save As, Save a Copy As, Export as HTML and the checksum list's Save
  As check the target's text with `PathFormText.check` (`SafePaths.checkForm`)
  on their worker before any disk access. A rejected path, such as a Windows
  device name, shows the save or export failure with its `PathFormText`
  reason; the log keeps the exception's message.
- Each running Save, Save As, Save a Copy As and checksum list Save As lists
  its target in `RunningWrites` until its result reaches the UI thread; a
  workspace Rename or Delete of a folder holding one is refused.
- Save writes through the path the user opened, so a symbolic link is followed
  at each save.
- A target changed or created on disk since the load, the last save or the last
  reload is not written; the save conflict prompt offers Overwrite, Reload,
  Compare and Cancel ([External changes](external-changes.md)). Save As keeps that check
  when the target's real path, resolved on the save worker, is the document's
  file.
- Save As onto a file another tab holds, in any window (by real path, resolved
  on a `qcaret-io-` worker), closes that tab once the write succeeds. A dirty
  tab there is asked about first, and a decline writes nothing. An edit in that
  tab after the question asks Save, Don't Save or Cancel for it once the write
  ends.

Close asks Save, Don't Save or Cancel for a dirty document. Save closes once
the save succeeds; an edit made during the write asks again, with the tab and
its recovery file kept. A closed document disposes its editor and releases its
heap reservation.

### Save a Copy As

`SaveCopy` writes the document's snapshot through `DocumentFiles.save` on a
`qcaret-io-` worker, with no baseline, in the document's encoding, BOM and line
breaks. When the declared settings ask for the save cleanup, `SaveCleanup.edits`
applies to a `RopeStorage.from` copy of the snapshot, so the document's text,
undo history and dirty state are untouched. The document keeps its path, file
check and session entry, and the copy is not opened.

- A target whose real path is the document's file, or a hard link of it
  (`Files.isSameFile`, on the resolving worker), runs Save instead: a copy
  would write the document's own inode in place, outside `OpenFile.writing`
  and with its file check running.
- A written copy is checked at once in the tab holding that file, in any
  window, as an external change, and goes to the top of Recent Files.
- A failed write shows `SAVE_FAILED` with the target's name. It leaves the
  target unchanged, except a write in place ([Safe
  save](../../qcaret-core/docs/files-and-encodings.md#safe-save)), which can
  leave it partly written. Only Esc cancels the write (`SaveCopy.cancel`); a
  second copy of the same document while one runs shows a notice.
- Closing the tab, Don't Save and closing the window leave the write running,
  so a copy followed by Don't Save keeps the edits in the copy. The tab does
  not move to another window while the copy runs (`OpenFile.inFlight`).
- Quit, the snapshot quit included, waits for every running copy
  (`RunningCopies`), and a failed copy stops it as a failed save does. After
  `RunningCopies.BOUND` (30 s) a modal prompt in the active window
  (`MainView.askUnfinishedCopies`) names each copy still running: Quit goes on
  and logs the copies at WARN, possibly incomplete; Wait, Esc and the close
  button wait another bound.

## Other document commands

- Save All saves every dirty document in tab order.
- Reopen Closed Tab opens the newest of up to `REOPEN_LIMIT` (20) closed files
  again.
- Open All in Recent Files and Recently Closed (`OpenAll`) opens the listed
  files that are readable regular files as one request and names the others in
  one status notice, unlike a single open of a missing file. Recently Closed
  drops each file once its tab lands.
- Open Path at Caret (`OpenPathAtCaret`) looks at most `REACH` (4,096) chars
  each side of the primary caret, on a `qcaret-io-` worker, for a path
  ([rules](../../qcaret-core/docs/documents.md#path-at-the-caret)). A relative
  path resolves against the document's folder, or `WorkspaceController.root`
  for an untitled document, and must name a regular file, alone or with a
  Markdown heading after it (`HeadingPath.resolve`). No path, a URL, no base
  folder or no regular file shows a notice. A path `SafePaths.checkForm`
  rejects shows `OPEN_FAILED` before any disk check.
- Read-Only, the tab width and indentation with spaces are per document.
- A failed open shows `OPEN_FAILED` with the file name and a reason from
  `OpenFailure`.
- Each document has one `Bookmarks`, shared by its views and disposed on close.
- `WordCompletion` keeps one `WordIndex` per open document and builds it again
  on a `qcaret-cpu-` worker when the document's revision moved since the last
  build. `documentClosed` drops the index when the document closes or moves to
  another window.

### Split views

Split shows the selected document in a second view, side by side or one above
the other; with two views, the other arrangement only rearranges them. Each
view is an `EditorController` with its own `SelectionModel`,
`DisplayProjection` (copied from the focused view's rows) and scroll position,
so view state is per view, not per tab. Menu and find commands act on the
focused view. Unsplit closes every view but the focused one; closing the tab
disposes every view.

### Markdown preview

Each tab has a `MarkdownPreview`, created by `MarkdownPreviews.of` on first use,
which attaches the tab's pane (`TabView.markdownView`). It holds the view mode
(`MarkdownViewMode`: Source, Split, Preview) and the renders. A tab takes Split
or Preview only while its grammar is `markdown`; a change to another grammar
returns it to Source. Closing or moving the tab disposes the preview; a moved
tab keeps its mode.

The session tab and the per-file state keep the mode as `markdown` (`source`,
`split`, `preview`) only once the user picks one
(`OpenDocument.markdownPicked`). A tab with no pick takes `markdown.openMode`
at its next open or session restore, once its grammar is known.

While Browser is saved and `MainView.previewBrowserUnavailable` gives a reason,
previews draw with Basic, and the window's `BrowserFallbackNotice` posts
`MARKDOWN_BROWSER_FALLBACK` once.

| Trigger | Render |
|---|---|
| Source to Split or Preview | At once, on a `qcaret-cpu-` worker under the busy cursor (`BusyWork`) |
| An edit while not in Source | Cancels the running render; 300 ms after the last edit, without the busy cursor |
| `renderRequested` from the notice | At once, under the busy cursor, at any size |
| A grammar reload while not in Source | At once, without the busy cursor |
| A renderer change (`rendererChanged`) or a Browser failure (`browserFailed`) while not in Source | At once, under the busy cursor |

A document over `LIVE_LIMIT_CHARS` (1,048,576 chars) is not rendered on a
switch or an edit; the pane shows the size notice instead. A render over the
limit reserves 24 bytes per char from the `MemoryBudget` through
`MarkdownCharge` until a later render replaces it or the tab closes; a refused
reservation renders nothing and posts `MARKDOWN_NO_MEMORY`.

`MarkdownRenderJob` does the whole render on its worker, code colors included,
and writes the HTML page too while Browser draws. It reads no file: a hung one
would hold a CPU pool thread that highlighting and Find need. A Browser render
with image files stops before its page (`MarkdownPageStep`), `EmbeddedImages`
reads them on `qcaret-compute-` threads, and the page is written on the pool
afterwards. Each render carries a generation, raised by every edit, switch,
grammar reload and new render, and the revision it read; a result whose
generation or revision is not current is dropped. A palette or
`markdown.previewZoom` change rebuilds a shown Browser page on a worker
(`MarkdownRepage`) without a render.

Both renderers read images through `ImageReads`, one instance for every window.
A folder has one read at a time. One that does not answer within the
`OpenTurns` patience is late: the folder's images are skipped, and with 4
folders late every image is. Once a late read ends, the preview reads its
skipped images. An image not tried at the limit leaves its folder alone; it is
read once there is room (`OpenTurns.whenRoom`).

`MarkdownImages` decodes the shown render's local images on `qcaret-compute-`
threads (`Workers.Kind.COMPUTE`), one after another, each posted as it arrives; the next render, a
switch to Source and a close cancel the rest. An SVG, a file over 16 MiB and an
unreadable one post a placeholder. `MarkdownImageFiles.DISK` reads through
`core.io.LocalFiles`: `LinkHops` walks the path and every symbolic link on it,
refusing a device or network hop before touching it, then a regular file opens
through `RegularOpen` (a device or FIFO is refused without blocking) and the
read stops at 16 MiB whatever the size said. A `LinkTarget.network` image is
not drawable and is never read. Decoded images stay cached per window up to 64
MiB.

In Split, `sourceScrolled` and `previewScrolled` map the top line through the
shown render's source map and scroll the other side, and the scroll a mapping
causes is not mapped back. With `markdown.syncScroll` off neither scrolls the
other side; `revealSource`, a find match and a link still scroll the preview.

`MarkdownLinks` follows links; the pane (`MarkdownPreviewView`) only applies
the requests.

| Link | Basic click (`clicked`) | Browser navigation (`linkFollowed`) |
|---|---|---|
| Anchor | Scrolls to its heading | `about:` with a fragment: `scrollToAnchor` |
| Local file | `MarkdownFileLinks.open`; opens in the window at its fragment's heading (`HeadingJumps.openLink`) | `file:` or `qcaret-file:` URL: the same |
| `LinkTarget.network` file | `Tab.openNetworkFile`: `MainView.askOpenNetworkFile`; Open opens it as a local file | The same; judged without the document's folder, so any UNC path asks |
| `http`, `https`, `mailto`, `ftp`, no whitespace or control char | `MainView.askOpenUrl`; Open runs `MainView.launchUrl` | The same |
| Footnote reference | Scrolls to its footnote | - |
| Anything else (`javascript:`, `smb:`) | Dropped | Dropped |

`MarkdownFileLinks` follows a local file's path through its symbolic links
(`LinkHops.follow`) on a `qcaret-io-` worker before anything opens it:

| The path leads to | Result |
|---|---|
| This computer | `Tab.openFile` with the path as linked |
| Another computer | `Tab.openNetworkFile` with the path there, so the prompt shows what Open opens |
| A link that cannot be followed, or more than 40 links | `Tab.openNetworkFile` with the path as linked |
| A device | Dropped |

A later click, a switch to Source and a close drop the result.

Find, Replace and HyperSearch act on the tab's document and editor in every
mode. In Preview, `MarkdownPreview.revealMatch` scrolls the preview to the
match's source line. Basic content also selects the rendered text when the
match's text occurs once in its block's source and once in its rendered text,
outside a table; the render has no source offsets, so any other match only
scrolls.

#### Browser HTML and Export as HTML

`MarkdownHtmlWriter` writes a `MarkdownTree` with commonmark's `HtmlRenderer`
and its extensions' HTML renderers. Commonmark's URL sanitizer drops
`javascript:` and similar link targets, leaving the link without `href`; raw
HTML stays as written. Text, code and the table of contents write each control
char but a line break as `ControlChars.visibleKeepingBreaks` text, such as
`&lt;1B&gt;`.

| Element | HTML |
|---|---|
| Heading | `id` is the GitLab anchor from `MarkdownTree.anchor` |
| Other block, first on a later source line | `id="qcaret-line-<line>"`; `MarkdownHtml.idAt` maps a source line to the id for scrolling |
| Local image | `data:` URI when its type is known, `EmbeddedImages` read it (at most 16 MiB, not `network`) and the document's embedded total stays within 64 MiB; for the preview also `PagePictures` takes it (size readable, 268 megapixels a page; an export opens in a browser of its own); else its alt text |
| Remote image | A link with its alt text |
| Link to a local file | Preview: a `qcaret-file:` URL with the fragment kept (`MarkdownLinks.previewFileUrl`, [Browser pane](../../qcaret-ui-swt/docs/markdown-preview.md#browser-pane)); export: as written |

`LinkTarget.fileUrl` writes the URL from the path's text; do not use
`Path.toUri`, which reads the file. Code colors are computed in a pass before
rendering. `MarkdownPage` (`app.editor`) wraps a fragment in the page both use:
the content security policy meta, the title and the stylesheet in a `Palette`'s
colors. `InertTags` renames each `<meta`, `<link` and `<iframe` tag in the
fragment to `<wbr`: the policy covers neither a meta refresh nor the connection
a `<link rel="preconnect">` or `<link rel="dns-prefetch">` makes, and a frame's
`srcdoc` can hold both escaped.

File > Export as HTML (`MarkdownExport`, enabled for a Markdown tab) writes the
page with the Light palette in three steps under the busy cursor:

1. A `qcaret-compute-` thread parses the text and refuses the document's own file as
   the target, also through a link or another spelling of its path
   (`Files.isSameFile`).
2. `ImageReads` reads the images. One that does not answer within the
   `OpenTurns` patience shows as its alt text, and the closing notice is
   `EXPORT_HTML_DONE_WITHOUT`.
3. Another writes the page through `SafeSave`; a failed write shows
   `EXPORT_HTML_FAILED`.

A quit waits for a running export as for a Save a Copy As (`RunningCopies`),
also when its target does not answer.

### Outline

`MarkdownOutline`, one per window, is the Outline dock's `OutlineInput`: the
selected tab's headings while its grammar is `markdown`, empty otherwise. It
reads nothing while the dock is hidden. The dock collapses on a plain tab;
`shown` stays the user's choice, which the session saves.

- It renders on its own in every mode, Source included: at once when it binds
  a Markdown tab, and 300 ms after the last edit, on a `qcaret-cpu-` worker
  without the busy cursor. Results are dropped by generation and revision as a
  preview's are. A document over `LIVE_LIMIT_CHARS` lists nothing.
- `OutlineTree` keeps at most `MAX_ENTRIES` (10,000) entries of `TEXT_CHARS`
  (160) chars; the summary gives the total.
- `selected` follows the focused editor's caret line.
- `goTo` moves the caret to the heading's line (a jump for Go Back), puts that
  line at the editor's top and, in Split and Preview, calls
  `MarkdownPreview.revealSource`.

### Heading jumps

`HeadingJumps` moves a tab's caret to the heading a `file.md#id` target names,
for the command line and its handoff (`DocumentController.open(FileRequest)`),
preview links, Open Path at Caret and Quick Open, all through
`DocumentController.jumpToHeading`, which uses the jumps of the window holding
the document.

- A tab whose grammar is not known yet waits for `DocumentGrammars` to apply
  one. A grammar other than `markdown` ignores the id and shows
  `MARKDOWN_NO_HEADING`.
- A heading pass on a `qcaret-cpu-` worker parses a text snapshot; nothing is
  rendered. A document over `LIVE_LIMIT_CHARS` is not parsed and shows
  `MARKDOWN_HEADING_TOO_LARGE`.
- An unknown id shows `MARKDOWN_NO_HEADING` and leaves a file already open with
  its caret and scroll.
- A tab holds one jump; a later one replaces it. A pass whose tab closed or
  whose document was edited since the snapshot is dropped.
- A file named with the whole `name#id` (`HeadingPath.whole`) wins over the
  heading in a preview link.

### User guide tab

`GuideTab` holds one window's guide tab. `DocumentController.showGuide`
selects it when open; otherwise a `qcaret-io-` worker reads `UserGuide.text`
into an untitled, read-only document, shown in Preview at the end of the tab
row. `OpenDocument.guide` marks the tab and moves with it:

| Behavior | Where |
|---|---|
| Basic whatever `markdown.previewRenderer` says; the status bar names Basic | `MarkdownPreviews` (`browser()`), `MarkdownCommands.status` |
| Images read from the jar through `MarkdownImageFiles.GUIDE`; relative paths resolve against `UserGuide.TAB_FOLDER`, which names no folder on disk | `MarkdownPreviews`, `MarkdownImages` |
| A link to a file under `TAB_FOLDER` is not followed; anchors and web links act as in any preview | `MarkdownPreviews` (`openFile`) |
| Save, Save As and Read-Only refuse it; the tab title has no read-only mark | `SaveAndReload`, `CommandStates`, `toggleReadOnly`, `OpenDocument.updateTitle` |
| Never dirty, so no session tab, dirty buffer or recovery snapshot holds it | `DocumentSessions` |

### Hex view

`HexController` drives one hex view over a `core.hex` source: a tab's pane
over the document as Save writes it (`EncodedHexSource`), or a Hex Viewer
window over the file on disk (`FileHexSource`). The SWT view implements
`HexView`, forwards input through `HexInput` and paints the rows `row` returns.

- `HexReads` reads the visible rows on a worker, without the busy cursor; one
  read runs per view and a newer range replaces a waiting one. Reads, finds and
  copies carry the source's generation, and `setSource` moves it on, so a result
  for a replaced source is dropped.
- `HexScreen` holds the last complete frame while a read for another position
  or source runs, at most 300 ms (`HexScreen.HOLD_MILLIS`); then missing rows
  show blank until read. During a hold the view paints and hit-tests with the
  layout and top row last shown, so a click or drag acts on the rows on screen.
  A key, a scroll and every command act on the wanted position and the new
  source.
- Copy (`HexCopier`) refuses a selection over 16 MiB. Find (`HexFind`) runs
  under the busy cursor; Esc cancels it.
- While a pane shows and holds the focus, `HexCommands.runFocused` takes Copy,
  Select All, Go to Line, Find, Replace, Find Next, Find Previous and Esc from
  the editor.

`HexPanes` keeps each tab's `HexTab` (`HexMode`: Text, Split, Hex), created
on first use. A tab shows the hex pane or the Markdown preview, never both:
leaving Text sets the Markdown mode to Source, a Markdown mode other than
Source sets Text, and `markdown.openMode` does not apply to a tab in Split or
Hex. The session tab and the per-file state keep a picked mode as `hex`
(`text`, `split`, `hex`); a tab moved to another window keeps it.

- `HexText` builds the pane's `ByteOffsets` under the busy cursor on leaving
  Text. An edit dims the rows at once and rebuilds 300 ms after the last edit
  without the busy cursor; a build an edit overtook is dropped.
- In Split and Hex the focused editor's primary selection and the hex selection
  follow each other. A hex move made while the bytes are stale applies once the
  build lands.
- A document opened read-only because its bytes do not round-trip shows a
  pane notice whose button opens the file in a Hex Viewer.

`HexViewers` opens Hex Viewer windows from the binary prompt, the too-large
refusal, File > Open Bytes in Hex Viewer and the Workspace row action
(`WorkspaceInput.openInHexViewer`). It resolves the path through `SafePaths`
on a `qcaret-io-` worker; a read that finds the file changed, or a stamp check
when the window gains the focus, shows a notice whose Reload opens it again.
Sessions do not restore the windows. `hex.bytesPerRow` sets the rows of every
pane and window.

A window replacement (`rebindViews`) creates each shown pane and every viewer
again. A disposed view calls `HexInput.detach`, which does nothing unless that
view is the attached one, so the replaced window's late disposal leaves the new
views attached.

## Printing

`PrintController` runs File > Print, File > Print Selection and File > Print
Rendered Markdown, one job per window; a second request shows a notice. Print
prints the selection when the `PrintTarget` reports `selectionOnly`; Print
Selection prints it whatever the target reports, and without a selection shows
a notice and opens no dialog. A page range applies to the pages being printed,
the selection's under Print Selection. The command captures a `PrintSource`: a
text snapshot, the active view's selections, the tab width, the grammar and the
line-number setting. Later edits do not reach the job, and word wrap and folds,
which are view state, do not affect it. `MainView.choosePrinter` returns a
`PrintTarget`, the toolkit seam, or nothing for a canceled dialog.

The job runs on a `qcaret-print-` platform thread: `start` measures a page as
columns and rows, `PrintLayout.of` paginates, `page` prints each page in the
chosen range, `finish` hands the job over, and `close` always runs and discards
an unfinished job. Cancel, or closing the window, stops the job at the next
line or page and shows no notice. A `PrintFailure` shows a notice; so do an
empty selection and a range past the last page, which print nothing.

`PrintLayout` (`app.print`, no toolkit) walks the snapshot once and keeps each
page's start, so memory follows the page count. It tokenizes forward from the
first line, because a page's first line needs the state before it, so pages
must be built in ascending order.

### Rendered Markdown

Print Rendered Markdown, enabled on a Markdown tab, captures a
`MarkdownPrintSource` (text snapshot, folder, grammars) and prints the whole
rendering: the selection and a Selection scope do not apply; a page range does.
`MarkdownPrintPreparation` renders as the preview does on the CPU pool and
reads the local images through `ImageReads`, before the job's thread starts. An
SVG, a file over 16 MiB, an unreadable one, a picture too large to unpack, one
that would take the files past 64 MiB and one that does not answer print as a placeholder; the last two also
give `PRINT_SENT_OVER` and `PRINT_SENT_WITHOUT`. Cancel ends the
preparation at once. `MarkdownPrintJob` then lays out on the job's thread with
`MarkdownPageLayout` (`app.print`), whose Javadoc has the page break rules.
`MarkdownPrintSheet` is the toolkit seam for measuring and drawing.
