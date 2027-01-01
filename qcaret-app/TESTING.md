# qcaret-app testing

## Harness

The controller tests run the UI thread on the test thread through
`ManualUiDispatcher`. `FakeView` calls `ManualUiDispatcher.checkUiThread` in
every method, so a view call from a worker fails the test instead of passing on
the test thread. `ManualUiDispatcher` holds timers of 5 s and over until
`runLongTimers`, because the recovery timer rearms itself. Its `timerExec` off
the test thread throws, as SWT's does off the UI thread, and fails the next
drain even where the caller catches the throw. It is in the test jar for the
other modules.

`Harness` builds a controller over `FakeView` with a recent log and a mock
debug log file. `Windows` is a set of `FakeView`s for the multi-window tests.
`ThreadDumps` polls a thread dump, virtual threads included, until a worker
reaches a call, for a wait that has no other signal. Tests that need a symbolic
link skip where links cannot be created, and tests of a file without write
permission skip where the user writes every file.

## Coverage

### Windows, handoff and quit

| Class | Covers |
|---|---|
| `HandoffTest` | The handoff between client and server over loopback: what it carries, token checks, stale endpoints, `ERR` replies, the retry, a killed primary, an owner-only endpoint in a shared settings directory |
| `EndpointCheckTest` | Which `instance.endpoint` files the check refuses, on POSIX and Windows, and a file changed while it is read. Regression: a FIFO swapped in before the open blocked until a writer came |
| `AclCheckTest` | Which ACL entries refuse `instance.endpoint`: an allow entry for another account; deny, audit, alarm and inherit-only entries accepted |
| `HandoffLimitsTest` | Each bound on a peer, and the next launch taken after a dropped peer. Regression: a launch paged out for 6 s broke the exchange at a 5 s bound |
| `RefusalLogTest` | One WARN a minute for failed proofs and closed connections, the next one counting each kind between |
| `ConnectionLimitsTest` | A new connection taking the place of the oldest unproven one once its grace has passed, never of a proven one |
| `HandoffBurstTest` | 100 launches started before the server all taken |
| `AcceptRetryTest` | A handoff taken after three failed accepts (regression: one failure ended the listener); `close`, `stop` and an interrupt ending the pause |
| `EndpointTest` | `instance.endpoint` round trip and every malformed field refused, with the 4,096-byte cap |
| `InstanceServerInterruptTest` | The accept loop and a held handoff returning on an interrupted thread with the flag still set |
| `WindowSetTest` | What the windows share, handoff targets, the one-buffer rule, close and quit |
| `HandoffGroupsTest` | `HandoffGroups`: one request per quiet time, requests that open alone, the hold, a quit during the wait |
| `HandoffGroupingTest` | Handoffs through `WindowSet.receiveHandoff` opening as one request ending on the last arrival |
| `PristineUntitledTest` | A lone pristine Untitled closing when a request's tab or a handoff lands; a dirty, named or accompanied tab, a restore, a tab move and New keeping it |
| `QuitSequenceTest` | Finish listeners, a quit with the workers closed |
| `WindowCommandsTest` | The Window menu's labels and indexes, Show Window, moving a tab to another window |
| `WindowSessionTest` | Capture and restore over several windows, launches and quits during a restore or the recovery dialog, Clear History |
| `TabMoveTest` | The state a tab move carries, its refusals, work that ends after a move, close and quit around a move, the memory budget released once |
| `EmptiedWindowTest` | A tab move that takes a window's last tab, with `tabs.closeWindowWithLastTab` off and on |
| `UnsavedTabsMoveTest` | A window close with `session.snapshot` on moving its unsaved tabs to the other window, and the prompt with it off |
| `ViewRebindTest` | `DocumentController.stageViews` and `rebindViews`: every tab bound again with its state, and tabs changed during staging |
| `DocumentLifecycleTest` | An `OpenDocument` entry moving across windows with its settings, buffer id and grammar, and a rename or close racing the move |
| `QuitPromptsTest` | The quit's unsaved prompts: answers, Cancel, each way a save ends the quit, edits during the saves, Compare at a save conflict |
| `QuitAndCloseSavesTest` | A quit's save racing a window close's save of the same document; a quit without the session asking although `session.snapshot` is on |
| `OpenTurnsTest` | The patience of a file that does not answer, a slow one that does, and the limits past which files are tried one at a time or not at all |
| `ManyHungFilesTest` | A session with more files on a hung drive than each limit: the restore ends, the files of other folders open first, the files not tried stay in the session, the user's files open; 300 files opened at once, hung and healthy; a local file opens beside hung ones named through a link. Regressions: a share with one folder for each file went past the limit; the 65th hung file stopped every open |
| `SilentFoldersTest` | The nearest folder with a recorded file decides whether a file lies where nothing answers |
| `QuitWritesTest` | The recovery and snapshot files after each task of the queue at a quit. Regressions: the text of a hung save was deleted before it was written again; the end of a restore moved the snapshot of a running quit to the recovery dialog; one buffer's written file dropped the snapshot of another whose write failed; an error exit took a failed write for one still queued; one long text counted as a disk that hangs; the bound ended up to 30 s late when the queue got something done first |
| `HungSaveTest`, `WriteLocksTest` | Two saves of one file, from one tab or two windows, while the first hangs in the middle of a write in place; no lock left. Regression: Save As back to a file wrote it twice at once |
| `HungDriveTest` | Restore, open, save, Esc, window close and quit with files on a drive that hangs (`HungDrive`), and unsaved text kept through each: a timed save, both quits, an internal error's quit, a kill, starts with the drive hung and back, Clear History. Regressions: the restore stopped at the first hung file; no session was saved during it; a quit waited for its end; a new buffer could take the id of a snapshot not restored yet |
| `EntryTakeoverTest` | A file the user opens whose session entry was kept or waits: what its tab takes, the request's line and flags, which window's entry goes first, the title's hold, a takeover that fails. Regression: an entry without marks moved the split, the scroll and the focus of the user's tab; the second entry of a file lost its state |
| `SnapshotKeepTest` | Unsaved text no restored tab opened: past the tab limit, too large, damaged, an unreadable session. Regressions: the quit after the next start deleted it; a buffer older than `recovery.keepDays` expired before its first offer, a crash's included |
| `OpeningTest`, `TabSelectionTest` | Which tab an open or a restore selects: at most two selections, ending on the request's last file or the saved active tab |
| `LastTabTest` | The untitled document opened after the last tab closes or moves out, `tabs.closeWindowWithLastTab`, and the untitled document left out of the session |
| `TabCloseTest` | The tab shown after each close command, unsaved prompts in tab order, `tabs.closeShowsLastUsed` |
| `AlwaysOnTopTest` | The toggle, its disabled state where unsupported, and the per-window saved flag |

### Sessions, recovery and settings

| Class | Covers |
|---|---|
| `SessionStoreTest` | Session file round trip, limits, malformed, oversized and unknown-version files, failed writes, no write through a link into a folder others can write |
| `SessionCopyTest` | One copy per start, the newest 10 kept, no copy without tabs, a failed copy reported, every copy deleted for Clear History, none deleted by itself in a linked folder. Regression: a clock set back deleted the copy just made |
| `SessionRewriteTest` | Clear History on a malformed session file and its `.invalid` copy: only the search lines go, and a file that cannot be cleared is reported |
| `SessionOverflowTest` | Each save limit reached by one entry past it: the count left out and the file holding exactly the limit |
| `StartWithFilesTest` | A start with files and `session.snapshot` on: the files open after the restore, and their unsaved buffers return at the next start. Regressions: the window title named each restored tab before the named file; an open ending before the launch open wrote its own title |
| `SessionLockTest` | The session lock held by a child JVM and by this one, and refused as a user file |
| `SessionControllerTest` | Restore through real files, the order of concurrent saves, and the notices. Regression: each startup notice replaced the one before |
| `SessionSaveRetryTest` | The retry of a failing timed save, its end once the save succeeds, and no retry armed after `close` or during a quit |
| `SaveBackoffTest` | The retry delay doubling from 2 s to the 60 s cap |
| `RecoveryFileTest` | Recovery file round trip over every buffer size, surrogates, damage |
| `PlantedEntriesTest` | Links, junctions, FIFOs and foreign files in the recovery and snapshot folders, originals not read before Restore, and the folders of an earlier version. Regressions: a link in `recovery/` made the start delete the files of the folder it named; a FIFO held the recovery queue; a folder that cannot be listed hid every recovery file |
| `RecoveryStoreTest` | Liveness by lock, age limits, claims of a dead instance's files. Regression: a sibling's claim deleted the directory before `recovery.lock` was taken |
| `ErrorExitMarkerTest` | The marker's states and the crash file it names; no write through a link into a folder others can write |
| `DialogFoldersTest` | The order of the folders a dialog can start in, `open.directory` and `save.directory` apart, kept over a restart and by Clear History |
| `SaveTargetsTest` | A file reloaded or changed on disk while its save dialog is open |
| `StartFolderTest` | A dialog's start folder that does not answer: the home folder and its notice, no second look, the home folder for a dialog without one or whose folder is gone; a silent folder the system remembers forgotten first, within a bound, and one that answers kept; each look asking for a new name; dropped for a second file dialog, a dialog opened meanwhile and a left tab |
| `RecoveryHangTest` | Buffers whose original does not answer (`HeldReads`): recovery writes go on, the row, a restore and a snapshot tab on the recorded base. Regression: the recovery queue read originals and stopped behind a hung one |
| `FileAnswersTest` | A read that answers, one given up and its late answer, closed workers |
| `FolderRestoreTest` | A session's folders that do not answer: kept in the session, a folder chosen meanwhile. Regression: the next save dropped them |
| `RecoveryControllerTest` | The recovery lifecycle, the dialog's choices, failed writes, the snapshot quit, `recovery.keepDays`, the notices when recovery cannot start and when a file cannot be offered, controls in names. Regression: a save replaced an unreadable original on Windows without asking |
| `ConfigStoreTest` | `qcaret.conf`: merging stores, round trip and defaults, invalid and oversized files, encodings, owner-only creation, saves through links, and a FIFO in its place not blocking the load |
| `SettingsTest` | The ordered write queue and `refresh`, a read-only directory, `setFrom` |
| `ViewDefaultsTest` | The `ui.*` window defaults: which windows take them, and a toggle changing its window only and writing the key |
| `NewFileDefaultsTest` | `editor.newLineEnding` and `editor.newEncoding` on New, and their lists in Preferences |
| `PreferencesControllerTest` | Each Preferences setting's effect on the running window, except those tested with their area, zoom, Clear History |
| `SnapshotDefaultTest`, `SnapshotDefaultFormTest` | `session.snapshot`'s default per settings mode, a stored value winning, and the effective value in Preferences |
| `HelpControllerTest` | Show Log clearing the warning state without a window set |
| `TipSettingsTest` | `help.tipsOnStartup` and `help.nextTip` |
| `InstallPathsTest` | Paths relative to the installation in every mode, written relative when inside it and as given outside it, Windows separators, case and network paths, links. Regression: every stored path was resolved, so one on a hung drive stopped the start |
| `ConfigPathsTest`, `SessionPathsTest` | Path keys of `qcaret.conf` and the session: relative in portable mode and valid after the installation moves, absolute in per-user mode, older absolute paths rewritten once |
| `WorkspaceDefaultTest` | `workspace.default` for a new window and a start without the session, a missing default, a portable session across a move of the installation |

### Commands and Help

| Class | Covers |
|---|---|
| `ApplicationControllerTest` | The theme save, the quit's placement save, licenses read on a worker, About, the unopened-names notice and its WARN line |
| `CommandDispatchTest` | Every `CommandId` with no document, two selections, and every region collapsed in a split: none throws or leaves an activity running |
| `CommandStatesTest` | Every command's checked and enabled state with no document, a text document and a binary view; the status fields |
| `ShellCommandsTest` | No command changing a file opened as binary; encoding, line ending, tab and Help commands and their failure notices; the zoom bounds |
| `GuideTabTest` | The User Guide tab: read-only and Basic whatever renderer is chosen, reused by a second request, out of the session and recovery, nothing written to the settings directory |
| `UserGuideCopyTest` | The guide copy replacing a symbolic link at its name, the file the link named unchanged |
| `UserGuidePageTest` | The shipped guide page: every `#` link names a heading anchor, images embedded, no script or other reference, the content security policy first |
| `LicenseNoticesTest` | The Licenses text naming every bundled component at the versions the parent POM pins |
| `KeymapTest` | No stroke bound twice on any platform, each platform's key choices, the lookups, saved macro keys and their conflicts, and the `CONTROL` fold off macOS |
| `ShortcutAddTest` | The shortcut editor's Add and each refusal |
| `CommandIdTest` | Every qualified title, with no cascade title repeated |
| `CommandPaletteTest` | `Fuzzy`, the listed commands, running only an enabled one. Regression: `o` listed a disabled command first |
| `MemoryIndicatorTest` | View > Memory Indicator, no read while hidden, a click's collection on a `qcaret-cpu-` worker |
| `MemoryStatusTest` | The shown heap figure for each collector's pools |
| `BusyWorkTest` | The busy indicator through a task's result and failures, and closed workers |
| `BusyOperationsTest` | The busy cursor raised and cleared by About, Open Settings Folder, Reload Grammars, a checksum and a missing workspace folder |
| `LaunchCursorTest` | A taken launch holding the busy cursor until its timer; a refused one leaving it idle |
| `MenuTableTest` | Every command placed once, cascades, radio items, the macOS application and Window menus, unique mnemonics in every menu |
| `ChecksumToolsTest` | Generate, Generate from Files and Verify, including a file past the read buffer, unreadable files, cancel, selection bytes in the document's charset |
| `ChecksumFilesTest` | A checksum list's Save As and its refusals, Verify across folders, unreadable entries, a UNC name off the share and a FIFO among them |
| `ChecksumSaveOverTabTest` | A checksum list saved over a file open in a tab: a clean tab reloads, a dirty one asks |
| `TipOfTheDayTest` | The Tip of the Day command, wrapping, the startup show and when it waits |
| `TipListTest` | Each tip's key from the keymap and overrides, and every menu path a tip names resolving |
| `ZoomCommandsTest` | The editor and preview zooms, their limits and the wheel |

### Documents

| Class | Covers |
|---|---|
| `DocumentOpenerTest` | Each way a load ends releasing its reservation, and a burst of loads leaving the UI thread free between turns |
| `LargeOpenNoticeTest` | The `LOAD_PREPARING` notice and busy state while a 500,001-line editor is built |
| `DocumentControllerTest` | Open, edit, save, Save As, links, the unsaved prompt, `closeAll`, the heap refusal, reopens and saves with edits meanwhile |
| `OpenFailureTest`, `PathFormTextTest` | The open failure text for each exception and each `PathFormException` reason, Windows device paths included on any host |
| `SaveRefusalTest` | Save refused for a file that does not round-trip (regression: `ED 40` became `FA 5C`), without write permission, or without an encoder |
| `FileCommandsTest` | Reload from Disk, Recently Closed, encoding detection overrides, tab defaults, the title, drops, Esc on a sort and a comparison |
| `EditingSettingsTest` | Save All, Reopen Closed Tab, Read-Only, the tab settings, Go to Line |
| `EncodingChoicesTest`, `LineConversionTest` | The charset list; the line-ending conversion |
| `FileSettingsControllerTest` | `.editorconfig` and modelines through open and save: the precedence, the save cleanup, `end_of_line` and `charset` |
| `SaveCleanupTest` | The trim and final-newline table |
| `SaveCopyTest` | Save a Copy As: refusals, the document left dirty, a copy over another tab's file, cancel, and a quit waiting for a copy |
| `OpenAllTest` | Open All in Recent Files and Recently Closed over open, missing and closed files |
| `PrintControllerTest` | Print, Print Selection and Print Rendered Markdown on a platform worker: page ranges, selections, cancel, failures, a second job refused, an image that does not answer, image files past the limit |
| `PrintLayoutTest` | Page breaks, wrapping, tabs, wide and control chars, line numbers, token state across pages |
| `MarkdownPageLayoutTest` | Rendered Markdown pagination: where paragraphs, code, tables and headings break, repeated table headers |
| `HexControllerTest` | The hex pane over an in-memory source: reads on demand, a stale read dropped, caret, Copy and its bound, Go to Offset, Find, a changed file |
| `HexHoldTest` | The frame kept while a gated source's reads wait: jumps, drags, a replaced source or view, slow, failed and refused reads, a changed file, input during the hold |
| `HexPaneTest` | A tab's hex pane: its modes and where they are kept, caret sync, the rebuild after an edit, the exclusion with the Markdown preview |
| `HexViewerTest` | Hex Viewer windows: the binary prompt's answers, the too-large refusal's button, Open in Hex Viewer, Reload after a change, closing |
| `HexCursorTest`, `HexOffsetTextTest` | The hex caret's moves, clicks and drags; offset parsing, the status line and Copy as Hex text |
| `HexBytesPerRowTest`, `HexModeSessionTest` | `hex.bytesPerRow` (8, 16 or 32); the hex mode a tab and a remembered file keep |
| `HexTextRebuildTest` | `HexText`'s incremental rebuild against a full build after random edits in UTF-8 and GB18030; one edit alone does not reuse earlier offsets |
| `HexRebindTest` | Hex mode and the Hex Viewer surviving a tab move and a window replacement |

### External changes

| Class | Covers |
|---|---|
| `ExternalChangesHangTest` | One file that does not answer: the others are checked, it has one check outstanding, a late answer against another baseline or a closed tab is dropped. Regression: one thread checked the files in turn and stopped at the hung one; a pass counted before its file was checked again |
| `ExternalChangesTest` | A truncate and a later write reported once |
| `AppearedFileSaveTest` | A save whose file another program created since the open or the delete: the conflict prompt and its answers, Save All, close, a dangling link |
| `ExternalChangeTest` | Reload of a clean document, the prompt for a dirty one, deleted and returning files, a retargeted link, budget refusals, Compare from the prompt |

### Editor

| Class | Covers |
|---|---|
| `EditorControllerTest` | Multi-caret typing as one undo step, Enter, Backspace and Delete over CR LF and surrogates, clipboard line endings, read-only, virtual breaks |
| `ControlCharEditingTest` | A control char as one model char and 2 display columns; `MAX_ROW_CONTROLS` |
| `MultiCaretTest` | Caret moves and selection, block selection into virtual space, add caret, line commands restoring every caret on undo, composition |
| `EditorRandomTest` | 1,000 fixed seeds of 300 random commands checked after each step and undone and redone; no command joins a CR and an LF. `-Dqcaret.editor.seed=N` runs one seed, `-Dqcaret.editor.seeds=N` the first N |
| `SplitViewTest` | Two views over one text, arrangement, focus, Unsplit |
| `ProductivityTest` | Typed pairs, line transforms and their stale results, bookmarks, bracket matching past the UI-thread scan, completion |
| `CodecRunsTest` | Encode and Decode over several ranges on a worker as one undo step, refusals, stale results, indentation conversions |
| `SelectionCommandsTest` | Select All Occurrences, Skip Occurrence, Expand Selection, the selection history, word and case commands, grapheme-cluster moves |
| `EditorAdditionsTest` | Right Margin, Document Statistics, Insert Date and Time |
| `EditorAidsTest` | Indent Guides, modified-line marks, Wrap Paragraph |
| `FormatRunsTest`, `FormatOutcomeTest` | Pretty Print, Minify and Check as one undo step, errors and the error mark, `editor.strictJson`, and the notice when nothing changes |
| `CaretCommandsTest` | Insert Number Sequence, Open Path at Caret, Copy XML and JSON Path, Full Screen |
| `WorkerResultsTest` | Document Statistics in the snapshot's encoding; a failing find reporting |
| `BookmarksTest` | Bookmarks and comments following edits, undo and redo, the 1,000 removed-edit limit, comment bounds |
| `BookmarkListTest` | Edit Bookmark Comment and the Bookmarks list following edits, tab changes and collapsed regions |
| `OverviewTest`, `OverviewMarksTest` | Overview strip marks recomputed after an edit and the line and row mapping |

### Macros

| Class | Covers |
|---|---|
| `MacroPlaybackTest` | Every step kind recorded live and replayed, one Undo per run, Esc, failures, the input hold, counted runs and runs to the end |
| `MacroRewrapTest` | A step after a rewrap landing where it did live |
| `MacroRedrawHoldTest` | The run's view held for a run and released at its end and on a refresh turn |
| `MacroRandomTest` | Live equals replay over 36 seeded runs of 40 actions, after a write and parse of the text format |
| `MacroFormatTest` | The text format's round trip, comments, BOM, malformed lines with their line number |
| `MacroStoreTest` | The macro folder: write, list, rename and delete, unreadable files listed with a reason; a folder others can write refused, no write through a link into one |
| `MacroCommandsTest` | The Macros menu's states, Save Recorded Macro, macro keys, Run Multiple Times, Manage Macros, a folder write failure without a message |
| `MacroNamesTest`, `MacroRecorderTest`, `RecordabilityTest` | Macro names; recording merges and notices; each command group's class |

### Display projection and folding

| Class | Covers |
|---|---|
| `DisplayProjectionTest` | The projection against a display text built from `RowBreaks` after seeded random edits; stale rewraps and the large-change fallback |
| `ProjectionWorkTest` | Text reads and lines measured per layout, viewport, fold and edit at two document sizes, independent of the runner |
| `FoldingTest` | The projection with collapsed lines over seeded rounds (`-DfoldRounds=N` sets how many), offered regions, stale Fold All results |
| `FoldingCommandsTest` | The fold commands and margin, caret moves and edits over hidden lines, split views |
| `MergedFoldSourceTest`, `GrammarFoldingTest` | Two fold sources merged; grammar fold regions and Fold All over 110,000 lines |
| `ColumnMetricsTest`, `RowIndexTest` | Column 150 at a 7.22 px advance; `RowIndex.replaceAll` against `replace` |
| `LineChangesTest`, `TextStatisticsTest` | Modified-line marks from a line diff; the statistics counts over split text |
| `MarkdownDisplayMapTest` | The Basic pane's char and line mapping both ways, tables and code lines |
| `MarkdownTableLayoutTest`, `TableWrapTest`, `BlockSpacingTest`, `MarkdownSpansTest` | Column widths and wrapping, block separators, spans and roles |

### Syntax highlighting and Markdown

| Class | Covers |
|---|---|
| `SyntaxHighlighterTest` | The highlighter on real workers: edits shift tokens at once, and outputs for an older revision never overwrite newer text |
| `SyntaxControllerTest` | Grammar detection, the manual choice across reload and session, the recent list, user grammars, comment commands |
| `MarkdownPreviewTest` | `MarkdownPreview` on real workers: when it renders, stale results dropped, scroll sync, link clicks, the Browser renderer's fallback. Regressions: a link to a file on another computer, also through a symbolic link, opened unasked; a hung image held a CPU pool thread at each edit |
| `MarkdownFindTest` | Find, Replace and HyperSearch on a Markdown tab in Split and Preview |
| `PagePicturesTest` | The pixels of one Browser preview page, and a gigantic picture left out of it but not of an export |
| `MarkdownHtmlWriterTest`, `MarkdownPageTest`, `InertTagsTest`, `SameFrameLinksTest` | The Browser and export HTML, its content security policy, and `<meta`, `<link` and `<iframe` disarmed in the body. Regressions: each TOC copied the heading list; an image naming `/dev/zero` or a FIFO filled the heap or blocked the render |
| `MarkdownExportTest` | File > Export as HTML: the page, images, one that does not answer, refusals |
| `MarkdownCommandsTest`, `MarkdownOpenModeTest` | View > Markdown View, Cycle Markdown View, Sync Scrolling; `markdown.openMode` and a picked mode kept |
| `BrowserFallbackNoticeTest` | The Browser fallback notice once per window, and none on the user guide tab. Regression: a restored Preview tab showed Basic with no notice |
| `HeadingJumpTest` | `file.md#id` from the command line, links, Open Path at Caret and Quick Open |
| `MarkdownOutlineTest`, `OutlineTreeTest` | The Outline dock; heading nesting |
| `ImageReadsTest` | A hung folder's images skipped and read again once it answers; overtaken renders add no read. Regression: an image not tried at the limit was never read |
| `MarkdownImagesTest` | Image sizes and decoding on a worker, and the share of the budget one pane's images take |
| `PreviewMatchTest` | A source match mapped to its rendered text |
| `PreviewLinkAskTest` | The prompt before a preview link opens an address or a file on another computer |
| `SyntaxMenuTest`, `GrammarWiringTest` | The Syntax menu; fold regions, indent rules and bracket matching from the grammar |
| `HighlightComposerTest`, `TokenCacheTest`, `GrammarRulesTest`, `PatternIndentRulesTest` | Background precedence; the token cache; indent rules and the read limit |

### Search and replace

| Class | Covers |
|---|---|
| `ReplaceAllRunTest` | Replace All landing in its own document after a tab switch, canceled by a close, over 10,000 matches as one undo step |
| `FindControllerTest` | The find bar: incremental find, wrap, stale results, Replace and Replace All, the saved history and its limits |
| `SearchControllerTest` | HyperSearch scopes, opening and navigating results, stale matches, reruns, the retained limit, the busy cursor |
| `ResultsCopyTest` | The dock's Copy formats, and a 100,000-match copy built on a worker under the budget |
| `HyperSearchTest`, `HyperSearchWorkTest` | Documents and folders in one set, the match and memory limits, cancel, the UI posts per search |
| `SearchResultsTest` | Result-set notes and commands refused while a set runs |
| `SearchStaleCheckTest` | A file group's stale check past the digest's first block |
| `ReplaceControllerTest` | Replace across files: skipped and changed files, Stop, Restore Replace Run, `replace.backupDays` on a fixed clock, and a file whose save hangs, reported while the run goes on |
| `ReplaceRunReasonTest` | A failed replace or restore row's reason: the message on one line, or the class name for a failure without one (regression: `failed: null`) |

### Workspace and navigation

| Class | Covers |
|---|---|
| `WorkspaceControllerTest` | Listing on expand, Refresh, paging at 500 rows, Reveal Active File, the index's memory charge, Open in Default Application refusing runnable files |
| `BrowserActivationTest` | Listing changes on window activation, and no read while the browser is hidden |
| `WorkspaceIndexTest` | Index listeners, and a Refresh during a build |
| `BrowserListingsTest` | Hidden, empty and unreadable listings, restored expansion, a restored link to `/net` left collapsed (Linux, macOS) |
| `WorkspaceBrowseTest` | Browsing outside the workspace folder, filters, favorites, columns and sort, the session round trip, renames and deletes |
| `WorkspaceSelectionTest` | The row menu over several rows |
| `QuickOpenTest`, `SymbolCacheTest`, `GoToSymbolTest` | Quick Open parsing and ranking; the symbol scan cache; Go to Symbol and `file@symbol` |
| `NavigationHistoryTest` | Go Back and Go Forward positions through edits, closed and deleted files, the 100-position limit |
| `RecentFilesTest` | Recent Files order, links, the 20-file limit, Clean Up on a worker |
| `WindowsJunctionTest` (Windows only) | A hidden system junction that denies listing left out with Hidden off and listed as `Access denied` |
| `WorkspaceFilesTest` | New File, New Folder, Rename and Delete: refusals, open documents moved or left missing, a folder above a watched folder on Windows |
| `BusyGuardTest` | Rename and Delete refused while work on a document under the entry runs |

### Other classes

`CommandLineParserTest`, `HeadingFilesTest`, `WildcardExpansionTest`,
`LaunchTerminalTest`,
`StartupRequestTest` (session ownership), `SettingsLocationTest`,
`WindowGeometryTest`, `ThemeControllerTest`, `PaletteTest`,
`ThemeColorsTest`, `FontFilesTest`, `AboutInfoTest`, `UiTextTest`,
`MnemonicsTest` (`Mnemonics.literal` doubling every `&` and writing out
bidirectional controls, round-tripping through `Mnemonics.plain`),
`PseudoBundleTest` (the `en-XA` pseudo bundle), `RecentLogTest`
(`linesSince` after the buffer drops lines),
`EventLoopWatchdogTest` and `NoticeQueueTest` cover the rest, and
`ManualUiDispatcherTest` the harness dispatcher.
