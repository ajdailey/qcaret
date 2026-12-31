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
| `HandoffTest` | Client and server over loopback in one JVM: what a handoff carries, token checks, stale endpoints with and without a live lock, the endpoint `HandoffFailedException` names, a killed child JVM releasing the lock, 16 concurrent launches, `ERR` replies, one retry of an exchange dropped before `END` taken once and none after `END`, an owner-only endpoint in a shared settings directory (POSIX and Windows) |
| `EndpointCheckTest` | The owner-only check on `instance.endpoint`: each group or other bit (POSIX), a link, a directory, a file renamed away and back while open (POSIX `ctime`; Windows refuses the rename), a FIFO swapped in before the open refused within 30 s (regression: a plain open blocked until a writer came), a broad allow entry and an `Administrators` owner (Windows) refused with the reason, a deny entry (Windows) accepted |
| `AclCheckTest` | Which ACL entries refuse `instance.endpoint`: an allow entry for another account; deny, audit, alarm and inherit-only entries accepted |
| `HandoffLimitsTest` | Each bound on a peer (`MAX_LINE`, `MAX_REQUEST`, `MAX_OPEN`, `EXCHANGE_BOUND`, `MAX_UNPROVEN`, `MAX_CONNECTIONS`), a malformed line, a request without `END` not taken, and the next launch taken after a dropped peer. A peer that has not proved the token takes no slot. With every unproven place taken, a launch takes the oldest unproven peer's place and is taken, while an authenticated peer waiting for a slot keeps its place and is taken when a slot comes free. A peer stalled 6 s after `PROOF` is still taken (regression: a paged-out launch broke the exchange at a 5 s bound) |
| `RefusalLogTest` | One WARN a minute for failed proofs and closed connections, the next one counting each kind between |
| `ConnectionLimitsTest` | A new connection taking the place of the oldest unproven one once its grace has passed, never of a proven one; the closed one freeing nothing; the wait while every place is proven; a freed place, `stop` or an interrupt ending a wait |
| `HandoffBurstTest` | 100 launches started before the server all taken; an interrupt ending a read at once, its flag kept |
| `AcceptRetryTest` | A handoff taken after three failed accepts (regression: one failure ended the listener); `close`, `stop` and an interrupt ending the pause |
| `EndpointTest` | `instance.endpoint` round trip and every malformed field refused, with the 4,096-byte cap |
| `InstanceServerInterruptTest` | The accept loop and a held handoff returning on an interrupted thread with the flag still set |
| `WindowSetTest` | What the windows share, handoff targets, the one-buffer rule, close and quit |
| `HandoffGroupsTest` | `HandoffGroups` over a recorded timer: one request per quiet time, a request opened alone (`-n`, `--window-*`, `--diff`, another target), per-file options, the hold one request at a time, a quit during the wait |
| `HandoffGroupingTest` | Handoffs through `WindowSet.receiveHandoff` opening as one request ending on the last arrival, a `-n` handoff, a quit during the wait dropping each handoff with a WARN; a request's tabs in list order with the later files smaller, so their loads tend to end first |
| `PristineUntitledTest` | A lone pristine Untitled closing when a request's tab or a handoff lands; a dirty, named or accompanied tab, a restore, a tab move and New keeping it |
| `QuitSequenceTest` | Finish listeners, a quit with the workers closed, window closes racing a quit, one INFO line per quit |
| `WindowCommandsTest` | The Window menu's labels and indexes, Show Window, moving a tab to another window |
| `WindowSessionTest` | Launches and quits during a restore or the recovery dialog, multi-window capture and restore, Clear History in every window and the session file, the notices of a failed write and of a session another instance owns |
| `TabMoveTest` | The state a tab move carries, refusals, saves, copies, transforms, replace runs and word lookups that end after a move, close and quit around a move; the memory budget released once per document |
| `EmptiedWindowTest` | A tab move that takes a window's last tab, with `tabs.closeWindowWithLastTab` off and on: an untitled document or the window closing, only after the move returned; Move to New Window on the only tab and its placement; a refused move or a tab moved back applying no rule |
| `UnsavedTabsMoveTest` | A window close with `session.snapshot` on after a tab moved out: unsaved tabs moving to the other window without a prompt, and the prompt with the setting off |
| `ViewRebindTest` | `DocumentController.stageViews` and `rebindViews`: every tab bound again in order with its view state, split, composition, completion and preview, and tabs changed during staging |
| `DocumentLifecycleTest` | An `OpenDocument` entry moving across windows with its settings, buffer id and grammar, and a rename or close racing the move |
| `QuitPromptsTest` | The quit's unsaved prompts: answers, Cancel, each way a save ends the quit, edits during the saves, Compare at a save conflict |
| `QuitAndCloseSavesTest` | A quit's save racing a window close's save of the same document; a quit with `session.snapshot` on in a window set that does not own the session (`-m`) |
| `LastTabTest` | The untitled document opened after the last tab closes or moves out, `tabs.closeWindowWithLastTab`, and the untitled document left out of the session |
| `TabCloseTest` | The tab shown after each close command, unsaved prompts in tab order, `tabs.closeShowsLastUsed` |
| `AlwaysOnTopTest` | The toggle, its disabled state where unsupported, and the per-window saved flag |

### Sessions, recovery and settings

| Class | Covers |
|---|---|
| `SessionStoreTest` | Session file round trip, limits, malformed, oversized and unknown-version files, one WARN per run of failed writes, no write through a link into a folder others can write |
| `SessionOverflowTest` | Each save limit reached by one entry past it: the count left out and the file holding exactly the limit |
| `StartWithFilesTest` | A start with files and `session.snapshot` on: the named files opening after the restore, and their unsaved buffers restored by the next start. The window title naming no restored tab before the named file (also when it is the restored front tab or does not open) and, for two named files with either or both failing, naming only the final tab. Regressions: the title named each restored tab selected before the named file; a File > Open or handoff ending before the launch open ended the hold and wrote its own title |
| `SessionLockTest` | The session lock held by a child JVM and by this one, and refused as a user file |
| `SessionControllerTest` | Restore through real files with marks, splits and the closed-file list; a missing file skipped and named in a notice and a WARN line, not a dialog; a restored file opened read-only named in a notice and an INFO line; debounced and shutdown saves on racing workers; the notices past a limit; the four startup notices shown in turn for 8 s each. Regression: they shared one slot and each replaced the one before |
| `SessionSaveRetryTest` | The retry of a failing timed save, its end once the save succeeds, and no retry armed after `close` or during a quit |
| `SaveBackoffTest` | The retry delay doubling from 2 s to the 60 s cap |
| `RecoveryFileTest` | Recovery file round trip over every buffer size, surrogates, damage |
| `RecoveryStoreTest` | Liveness by lock, age limits, claims of a dead instance's files, a sibling's claim racing `open` (regression: the directory was deleted before `recovery.lock` was taken), a held `recovery.lock` |
| `ErrorExitMarkerTest` | The error exit marker's write, shown, pending and clear states; the crash file name a pending marker holds; no write through a link into a folder others can write |
| `RecoveryControllerTest` | Each recovery lifecycle step, the dialog's choices, failed writes, the snapshot quit, unreadable originals and recovery files, and `recovery.keepDays` on a fixed clock. Regression: a save replaced an unreadable original on Windows without asking |
| `ConfigStoreTest` | `qcaret.conf`: merging stores, every key's round trip and default, invalid values and files, the `.invalid` copy, the 1 MiB cap, a read-only directory, owner-only creation, UTF-8 (with and without a BOM) and ISO-8859-1 files, a save through a link the user owns into the user's folder, and none through a link into a folder others can write, nor an `.invalid` copy of its target; a FIFO as `qcaret.conf` refused within 30 s, without blocking the load |
| `SettingsTest` | The ordered write queue and `refresh`, a read-only directory, `setFrom` |
| `ViewDefaultsTest` | The `ui.*` window defaults for a new window and a start without the session, a View toggle or the browser's Hide button changing its window only and writing the key, and a restored window keeping its own state |
| `NewFileDefaultsTest` | `editor.newLineEnding` and `editor.newEncoding` on New, and their lists in Preferences |
| `PreferencesControllerTest` | Each Preferences setting's effect on the running window, except those tested with their area (`ExternalChangeTest`, `SearchControllerTest` and others), zoom against the Preferences size, Clear History. The theme and font listing gets 120 s instead of 20 s because it scans the host's real font folders (regression: 22.1 s on a loaded Windows runner) |
| `SnapshotDefaultTest`, `SnapshotDefaultFormTest` | `session.snapshot`'s default per settings mode, a stored value winning, and the effective value in Preferences |
| `HelpControllerTest` | Show Log clearing the warning state without a window set |
| `TipSettingsTest` | `help.tipsOnStartup` and `help.nextTip` |
| `InstallPathsTest` | Paths relative to the installation in every mode, written relative when inside it and as given outside it, Windows separators and links |
| `ConfigPathsTest`, `SessionPathsTest` | Every path key of `qcaret.conf` and the session written relative in portable mode and resolved after the installation moves; absolute in per-user mode; an earlier version's absolute paths rewritten once |
| `WorkspaceDefaultTest` | `workspace.default` for a new window and a start without the session, a missing default, a portable session across a move of the installation |

### Commands and Help

| Class | Covers |
|---|---|
| `ApplicationControllerTest` | The theme save, the quit's placement save, licenses read on a worker, About, the unopened-names notice and its WARN line |
| `CommandDispatchTest` | Every `CommandId` with no document, two selections, and every region collapsed in a split: none throws or leaves an activity running |
| `CommandStatesTest` | Every command's checked and enabled state with no document, a text document and a binary view; the status fields |
| `ShellCommandsTest` | Every command but open and close on a binary view leaving the file and folder unchanged; encoding, line ending and tab commands; Help commands and their failure notices; the zoom bounds |
| `GuideTabTest` | User Guide opens one read-only Basic tab in Preview with Browser chosen, its images read from the jar and nothing written to the settings directory; a second request selects it at a heading; no session tab or dirty buffer holds it; Find and Outline work in it; User Guide in Web Browser launches the written copy |
| `UserGuideCopyTest` | The guide copy replacing a symbolic link at its name, the file the link named unchanged |
| `UserGuidePageTest` | The shipped guide page: every `#` link names a heading anchor, images embedded, no script or other reference, the content security policy first |
| `LicenseNoticesTest` | The Licenses text naming every bundled component at the versions the parent POM pins |
| `KeymapTest` | No stroke bound twice on any platform, each platform's key choices, the lookups, saved macro keys and their conflicts, and the `CONTROL` fold off macOS |
| `ShortcutAddTest` | The shortcut editor's Add and each refusal |
| `CommandIdTest` | Every qualified title, with no cascade title repeated |
| `CommandPaletteTest` | `Fuzzy`, the listed commands, running only an enabled one, and enabled commands above disabled ones of equal score (regression: `o` listed a disabled command first) |
| `MemoryIndicatorTest` | View > Memory Indicator, no read while hidden, a click's collection on a `qcaret-cpu-` worker |
| `MemoryStatusTest` | The shown heap figure for each collector's pools |
| `BusyWorkTest` | The busy indicator through a task's result and failures, and closed workers |
| `BusyOperationsTest` | The busy cursor raised and cleared by About, Open Settings Folder, Reload Grammars, a checksum and a missing workspace folder |
| `LaunchCursorTest` | A taken launch holding the busy cursor until its timer; a refused one leaving it idle |
| `MenuTableTest` | Every command placed once, cascades, radio items, the macOS application and Window menus, unique mnemonics in every menu |
| `ChecksumToolsTest` | Generate, Generate from Files and Verify, including a file past the read buffer, unreadable files, cancel, selection bytes in the document's charset |
| `ChecksumFilesTest` | A checksum list's Save As and its refusals, Verify across folders, unreadable entries (no search permission, a UNC name off the share, a FIFO) |
| `ChecksumSaveOverTabTest` | A checksum list saved over a file open in a tab: a clean tab reloads, a dirty one asks |
| `TipOfTheDayTest` | The Tip of the Day command, wrapping, the startup show and when it waits |
| `TipListTest` | Each tip's key from the keymap and overrides, and every menu path a tip names resolving |
| `ZoomCommandsTest` | The editor and preview zooms, their limits and the wheel |

### Documents

| Class | Covers |
|---|---|
| `DocumentOpenerTest` | Each way a load ends (closed window, budget refusal, failure, cancel) releasing its reservation; `SLOW_PANE_LINES` deferring the pane by a UI turn; at most `OPENED_PER_TURN` opens per UI turn |
| `LargeOpenNoticeTest` | The `LOAD_PREPARING` notice and busy state while a 500,001-line editor is built |
| `DocumentControllerTest` | Open, edit, save, Save As, links, the unsaved prompt, `closeAll`, the heap refusal; reopens and saves held in the codec with edits meanwhile; each way an open ends, leaving nothing for the next; a request's end with its `Opening.Source` and the latest-landed file, null when none opened |
| `OpenFailureTest`, `PathFormTextTest` | The open failure text for each exception and each `PathFormException` reason, Windows device paths included on any host, a failure without a message |
| `SaveRefusalTest` | Save refused for a file that does not round-trip (regression: `ED 40` became `FA 5C`), without write permission, or without an encoder |
| `FileCommandsTest` | Reload from Disk, Recently Closed, encoding detection overrides, tab defaults, the title, drops, Esc on a sort and a comparison |
| `EditingSettingsTest` | Save All, Reopen Closed Tab, Read-Only, the tab settings, Go to Line |
| `EncodingChoicesTest`, `LineConversionTest` | The charset list; the line-ending conversion |
| `FileSettingsControllerTest` | `.editorconfig` and modelines through open, the precedence table, the save cleanup as one undo step, `end_of_line` and `charset` over each kind of file |
| `SaveCleanupTest` | The trim and final-newline table |
| `SaveCopyTest` | Save a Copy As: refusals, the document left dirty, a copy over another tab's file, cancel, and a quit waiting for a copy |
| `OpenAllTest` | Open All in Recent Files and Recently Closed over open, missing and closed files |
| `PrintControllerTest` | Print, Print Selection and Print Rendered Markdown on a platform worker: page ranges, selections, cancel, failures, a second job refused |
| `PrintLayoutTest` | Page breaks, wrapping, tabs, wide and control chars, line numbers, token state across pages |
| `MarkdownPageLayoutTest` | Rendered Markdown pagination: where paragraphs, code, tables and headings break, repeated table headers |
| `HexControllerTest` | The hex pane over an in-memory source: rows read on demand, a stale read dropped, caret and status, Copy and its bound, Go to Offset, Find and Esc, a changed file, a read, copy or find failure without a message |
| `HexHoldTest` | The frame kept while a gated source's reads wait: a jump, a drag over several positions, a larger, smaller, empty or replaced source, a slow, failed or refused read, a changed file, a replaced view, evicted blocks, a click, drag or key during the hold |
| `HexPaneTest` | A tab's hex pane: View > Hex View modes, the mode kept per file and in the session, caret sync over multi-byte chars, rows dimmed until the rebuild, the exclusion with the Markdown preview |
| `HexViewerTest` | Hex Viewer windows: the binary prompt's answers, the too-large refusal's button, Open in Hex Viewer, Reload after a change, closing |
| `HexCursorTest`, `HexOffsetTextTest` | The hex caret's moves, clicks and drags; offset parsing, the status line and Copy as Hex text |
| `HexBytesPerRowTest`, `HexModeSessionTest` | `hex.bytesPerRow` (8, 16 or 32); the hex mode a tab and a remembered file keep |
| `HexTextRebuildTest` | `HexText`'s incremental rebuild against a full `ByteOffsets` build after random edits in UTF-8 and GB18030; the rebuild reuses offsets before the first change, which one edit alone does not exercise |
| `HexRebindTest` | Hex mode and the Hex Viewer surviving a tab move and a window replacement |

### External changes

| Class | Covers |
|---|---|
| `ExternalChangesTest` | A truncate and a later write reported once |
| `ExternalChangeTest` | Reload of a clean document, the prompt for a dirty one with Keep Mine and Overwrite, deleted and returning files, a retargeted link, budget refusals, typing during a reload, Compare from the prompt, `RELOAD_ATTEMPTS` |

Each check in `ExternalChangeTest` runs on window activation; a case that
asserts nothing was reported waits for two finished check passes requested
after the change.

### Editor

| Class | Covers |
|---|---|
| `EditorControllerTest` | Multi-caret typing as one undo step, Enter, Backspace and Delete over CR LF and surrogates, clipboard line endings, read-only, virtual breaks |
| `ControlCharEditingTest` | A control char as one model char and 2 display columns; `MAX_ROW_CONTROLS` |
| `MultiCaretTest` | Caret moves and selection, block selection into virtual space, add caret, line commands restoring every caret on undo, composition |
| `EditorRandomTest` | 1,000 fixed seeds of 300 random commands checked after each step and undone and redone; no command joins a CR and an LF. `-Dqcaret.editor.seed=N` runs one seed, `-Dqcaret.editor.seeds=N` the first N |
| `SplitViewTest` | Two views over one text, arrangement, focus, Unsplit |
| `ProductivityTest` | Typed pairs, line transforms on a worker and their stale results, unchanged-lines notices, bookmarks, bracket matching across `BRACKET_REACH` and `BRACKET_SCAN`, completion |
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
| `MacroPlaybackTest` | Every step kind recorded through the real entry points and replayed, before and after the text format; worker steps; one Undo per run; Esc, failures and the input hold; counted runs and runs to the end |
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
| `DisplayProjectionTest` | The projection against a display text built from `RowBreaks` after 1,500 seeded random edits, wrap on and off; stale rewraps and the large-change fallback |
| `ProjectionWorkTest` | Text reads and lines measured per layout, viewport, fold and edit at two document sizes, independent of the runner |
| `FoldingTest` | The projection with collapsed lines over 80 seeded rounds (`-DfoldRounds=N` runs more); expand rules, offered regions, Fold All results that go stale |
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
| `MarkdownPreviewTest` | `MarkdownPreview` on real workers: when it renders, stale results dropped, scroll sync, link clicks allowed and dropped per renderer (an address with a space dropped), a network file link asking first, also through a symbolic link (regression: both opened unasked), an overtaken file check opening nothing, the Browser renderer's fallback and palette rebuild, the shown images decoded again once after `paneWidened` |
| `MarkdownFindTest` | Find, Replace and HyperSearch on a Markdown tab in Split and Preview |
| `MarkdownHtmlWriterTest`, `MarkdownPageTest`, `InertTagsTest` | The Browser and export HTML, its content security policy and stylesheets, and `<meta`, `<link` and `<iframe` disarmed in the body; the TOC entry limit, and 32,000 TOCs within 10 s (regression: each copied the heading list); an image linked to `/dev/zero` or a FIFO shown as alt text within 30 s (regression: the read filled the heap or blocked the render) |
| `MarkdownExportTest` | File > Export as HTML: the page, images, refusals |
| `MarkdownCommandsTest`, `MarkdownOpenModeTest` | View > Markdown View, Cycle Markdown View, Sync Scrolling; `markdown.openMode` and a picked mode kept |
| `BrowserFallbackNoticeTest` | The Browser fallback notice once per window on a restored or opened preview, none where Browser runs, with Basic saved or on the user guide tab. Regression: a restored Preview tab showed Basic for a saved Browser choice with no notice |
| `HeadingJumpTest` | `file.md#id` from the command line, links, Open Path at Caret and Quick Open |
| `MarkdownOutlineTest`, `OutlineTreeTest` | The Outline dock; heading nesting |
| `MarkdownImagesTest` | Image sizes and decoding on a worker |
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
| `ReplaceControllerTest` | Replace across files: skipped and changed files, Stop, Restore Replace Run, `replace.backupDays` on a fixed clock |
| `ReplaceRunReasonTest` | A failed replace or restore row's reason: the message on one line, or the class name for a failure without one (regression: `failed: null`) |

### Workspace and navigation

| Class | Covers |
|---|---|
| `WorkspaceControllerTest` | Listing on expand, Refresh, paging at 500 rows, Reveal Active File, the index's memory charge, Open in Default Application refusing runnable files |
| `BrowserActivationTest` | Listing changes on window activation, and no read while the browser is hidden |
| `WorkspaceIndexTest` | Index listeners, and a Refresh during a build |
| `BrowserListingsTest` | Hidden, empty and unreadable listings, a link to a file or to nothing expanded to one error row, Reveal past the first page, restored expansion, a restored link to `/net` left collapsed (Linux, macOS) |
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
`EventLoopWatchdogTest` and `NoticeQueueTest` (order, 8 s each, repeats, the
bound, `showNow` and the notice it puts back, `end`, `clear`, a move to another
line) cover the rest, and
`ManualUiDispatcherTest` the harness dispatcher.
