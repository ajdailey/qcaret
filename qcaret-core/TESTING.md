# qcaret-core testing

## Harness

Tests run without a display. The test jar carries `testkit` for the other
modules' tests and `qcaret-bench`:

| Class | Contract |
|---|---|
| `Poll.until` | A bounded poll for state another thread produces |
| `TempTrees.delete` | Deletes a tree and retries until a bound, because Windows keeps a file a terminated child process had open delete-pending for a moment |
| `SubstDrive` | On Windows, a free drive letter naming a folder; the test closes it |

Seeded random tests name each case by its seed. One system property runs one
seed: `-Dqcaret.storage.seed=N` (`TextStorageTest`), `qcaret.document.seed`
(`DocumentRandomTest`), `qcaret.prefilter.seed` (`PrefilterTest`) and
`qcaret.linescan.seed` (`LineScanTest`).

Tests that need a symbolic link skip where links are refused, and tests of a
read-only file skip where the user writes read-only files.

## Coverage

### Threads and memory

| Class | Covers |
|---|---|
| `WorkersTest` | Thread names, failure routing, `close` and rejection after it (regression: a rejected `start` was counted as live) |
| `WorkerKindsTest` | CPU steps never stall blocking tasks: `CpuSteps` on the bulk pool, and a cancel or `close` while a step is queued |
| `BulkStepCancelTest` | A cancel ends each file operation whose step waits for the bulk pool |
| `MemoryBudgetTest` | The share and refusals |

### Text storage and documents

| Class | Covers |
|---|---|
| `TextStorageTest` | The rope against a `StringBuilder` under seeded random edits, CR LF across a leaf boundary included |
| `DocumentRandomTest` | Every document invariant after each seeded random step, and undo and redo of all of them |
| `ChangeComposerTest` | Composed random batches equal to the same batches applied in turn |
| `DocumentTest` | Change events, coalescing, groups, dirty state, undo bounds, anchors, selection mapping, block rows |
| `ControlCharsTest` | Which chars draw as boxes, their 2-column width, and their `visible` text |
| `PreeditTest` | Composition text outside undo and the dirty state, its replacement and removal |

### Loading and saving

| Class | Covers |
|---|---|
| `LineEndingStatsTest` | `LineEndingStats.Counter` over text read in random pieces, CR LF split between pieces |
| `DocumentFilesTest` | Byte-exact round trips and refused files. Regressions: a read that stopped after the first block; a plain open of a FIFO that blocked until a writer came |
| `DocumentSaveCancelTest` | A cancel mid-save leaves the old or the new text whole (regression: a partial hard-linked file was left) |
| `StreamingLoadTest` | The block-wise load equal to a whole-array decode wherever a block ends; the reservation raised or refused mid-load |
| `LoadHeapTest` | Loads and reloads at the budget's limit in a 128 MiB child JVM: refused, never out of memory |
| `ReloadTest` | `reload` against a comparison of two whole texts; a file changed between the passes, a cancel, the charge |
| `EncodingDetectorTest` | Every detection step and its precedence |
| `Windows1252Test` | Every byte round-trips, and every alias resolves to `Windows1252` |
| `EncodersTest` | A decode-only charset not writable; the reporting encoder |
| `DeclaredCharsetLoadTest` | Modeline and configured charsets in a load, and an empty file's charset |
| `EditorConfigSuiteTest` | The 173 glob, parser and property cases of editorconfig-core-test, from `cases.tsv` beside its fixtures and BSD-2-Clause license |
| `EditorConfigTest`, `ModelinesTest`, `FileSettingsTest` | The directory walk, malformed, oversized and unreadable files, a link to another computer not followed, each modeline form, a modeline over EditorConfig |

### Files

| Class | Covers |
|---|---|
| `ProcessLockTest` | One holder at a time across threads and processes, a killed holder, a binding that fails; a symbolic link and a path that is not UTF-8 refused without locking another file |
| `SafeSaveTest` | Permissions, a new file, an external change, a file created or changed before or during the write, a cancel, symbolic and hard links, the held lock file; on Windows, a user-only ACL and an inherited ACL kept |
| `DigestsTest` | A file past the block size |
| `ChecksumsTest` | Known vectors for all four algorithms, a file past three buffers, a cancel, text split across pieces |
| `ChecksumListTest` | Line parsing and writing, escaped names, each `ChecksumCheck` outcome |
| `ChecksumNamesTest` | `ChecksumCheck.checkName` under Windows and Linux traits on every OS; a FIFO and `/dev/zero` unreadable within a bound |
| `SafePathsTest` | The path rules and each refusal's reason; Windows device names; a settings folder or parent folder others can write refused, `acceptUntrusted`, and `passesLink` |
| `SettingsLinksTest` | A settings file's link chain followed only through links and folders the user owns |
| `FolderTrustTest` | `PosixFolderTrust` and `WindowsFolderTrust` on injected and real owners, permissions and ACLs, and the parent checks and walk (regression: a dangling link failed, since `Files.getFileStore` follows the link) |
| `AncestorWalkTest` | On Windows, a link target without a drive checked on the link's drive (`SubstDrive`) |
| `FileUrlsTest` | File URLs from a path's text against `Path.toUri`: every ASCII char, other scripts, folders; Windows drive and network forms on every OS |
| `OsTraitsTest` | Every answer of each system's `OsTraits`, and each class declaring every method itself (no default method) |
| `RegularOpenTest` | Each `RegularOpen` method on files, folders, links and FIFOs, linked and unlinked; on Linux the calls linking, so a JDK that removes a member fails |
| `LocalFilesTest` | Links to a local file followed; another computer, a link loop, a device and a read over its limit refused |
| `LinkHopsTest` | Where each hop leads, and each system's spellings of a network path; on Windows a target without a drive |
| `ReparsePointsTest` | Links and, on Windows, junctions leading away; an entry below one not; a reparse point in its own place taken as the file |
| `JunctionTrailTest` | A junction that leads back up not entered, two that lead to each other entered once, one to another folder entered each time |
| `FileConfinementTest` | Linux and macOS leaving `BrowserData` alone; on Windows, the user's entry, the contents deleted first, and nothing deleted under a DENY entry for the user or behind a junction |
| `ForegroundRightsTest` | Each system's `ForegroundRights` class; on Windows, user32 `AllowSetForegroundWindow` linking |
| `DialogMemoryTest`, `MacDialogMemoryTest` | Each system's `DialogMemory` class; on macOS, the CoreFoundation calls linking and nothing remembered after `forget` |
| `WindowsDeviceNamesTest` | The Windows device and UNC share forms on every OS |
| `RunnableTypesTest` | The `WINDOWS` and `MAC` extensions in either case, and `PATHEXT` entries |
| `FolderEntriesTest` | A listing that fails partway throws its cause |
| `AtomicFilesTest` | Write, replace and retries, each method's handling of a link at the target, a stream larger than the parts forced to disk; on Windows, the ACL and owner of a secret |
| `LogTextTest`, `UtilTest`, `TestkitTest` | The other classes |

### Editing commands

| Class | Covers |
|---|---|
| `LineEditsTest`, `BlockEditsTest`, `MovesTest` | Each command and the selections it leaves; a change that would join a CR and an LF refused and counted |
| `LineTransformsTest`, `LineCleanupTest` | Each line transform: breaks staying in place, the CR LF join rule, one undo step, a cancel |
| `TextCodecTest`, `CodecEditsTest` | Each Encode/Decode rule and refusal; one refused range leaving every range |
| `AutoCloseTest` | The insert, type-over and pair-delete rules per caret |
| `BracketsTest` | Nesting, unmatched brackets, the bounds |
| `WordIndexTest` | The word rules, prefix lookup, whole-word occurrences |
| `CommentEditsTest` | Line and block comment toggles |
| `CaseEditsTest`, `WordDeletesTest`, `TransposeTest` | Each command per caret and range, grapheme clusters kept whole |
| `SelectionExpansionTest` | Expansion from word to text, the scan bound, Select Line, `Occurrences.all` |
| `ParagraphWrapTest` | Filling to the column, indent and comment prefix, paragraph ends |
| `XmlFormatTest`, `JsonFormatTest` | Every fixture keeps its token sequence (`FormatFixture`); layout rules, error positions, limits, a cancel; external DTD and entity files never read, an expansion bomb refused |
| `XmlFragmentTest` | A selection of several top-level XML items: layout, error positions, a declaration or DOCTYPE refused |
| `KeptContentTest` | `FormatResult.kept` for each `KeptContent` kind, and none when an edit or JSON |
| `CaretPathTest` | XML and JSON paths at each caret position, errors before and after the caret, a cancel |
| `NumberSequenceTest` | Steps, zero padding, hex as sign and magnitude, overflow refused, field parsing at both `long` limits |
| `PathAtCaretTest` | Stop chars, quoted paths, `:line:column`, Windows drives and UNC paths, URLs |
| `SecureXmlTest` | Per `SecureXml` method, external DTD and entity files never read and an entity-expansion bomb refused |

### Grammars

| Class | Covers |
|---|---|
| `FirstCharsTest` | First-char filters that only widen, so no built-in rule loses a match |
| `BuiltInGrammarsTest` | One sample per built-in grammar with its tokens, embedded HTML languages, here documents; every grammar but plain text names a category |
| `SyntaxEngineTest` | Tokens and fold regions after seeded random edits between stopped passes equal to a new engine's (regressions: an edit before a stopped frontier, and one between a CR and an LF) |
| `FoldRegionsTest` | Each grammar's sections and region markers on a sample, `fold="false"`, `FoldRegions.merge` |
| `TokenizerTest` | States across lines and every limit; spans nested, with captured ends or a body on the next line (regression: each position had its own read count, seconds per line) |
| `GrammarReaderTest` | Every element, a refused DOCTYPE, schema and regex errors, symbol rule groups, folding elements |
| `SymbolScannerTest` | Definitions in comments and strings ignored, the count and line limits, a cancel |
| `SymbolRescanTest` | `rescan` equal to `scanAll` after each of a series of random edits |
| `SymbolRulesTest` | One sample per grammar with symbol rules |
| `GrammarSetTest` | Detection order, one grammar per extension, user grammars, `forLabel` |
| `BoundedCharsTest` | The read bound and cancellation |

### Markdown

| Class | Covers |
|---|---|
| `MarkdownRendererTest` | Each block and inline form's rendered text and records, a cancel; the limits `MAX_BLOCK_OPENERS` and `MAX_EMPHASIS_COST` and unclosed HTML tags (regression: repeated input took seconds) |
| `GitLabMarkdownTest` | Each GitLab addition; heading ids against GitLab's documented examples (regression: many headings and TOCs wrote millions of entries) |
| `SourceMapTest` | Rendered to source and back at each block kind |
| `PictureTest` | Image sizes from each format's header; claims past the file, cut files and a JPEG of many scans refused; a WebP's first frame and an ICO's largest picture alone |
| `LinkTargetTest` | Each destination form's classification; device paths, and network paths per system |
| `BidiControlsTest` | Each bidirectional control written out; other text, other format chars included, returned as is |
| `HeadingPathTest` | `name#id` splitting, an existing file named with `#`, `headingSourceLine` against every rendered heading |

### Search and replace

| Class | Covers |
|---|---|
| `TextMatcherTest` | Case folding, anchors, whole word, cancellation, a stack overflow, replacement templates (regression: whole word around an open `\Q` or `(?x)` comment failed with "Unclosed group") |
| `TextSearchTest` | Hits over every break form, ranges, the limit. Regressions: long lines past a range's end were counted; the per-line retry after a stack overflow read into the overflowing line |
| `FileSearchTest` | A generated tree: masks, excluded and hidden directories, open documents left out, each skip, the stamp and SHA-256 of a found file |
| `SearchWorkTest` | The work done after a cancel or once the room ends, and the memory reads hold, bounded on any runner |
| `PrefilterTest` | Every matcher call and `searchFile` give the same matches with and without the literal |
| `FileReadCancelTest` | A cancel in each read stage stops within one block; block-wise reads equal to a whole-file read for each encoding |
| `SearchStepsTest` | `IO` tasks spinning in decode leave a task of every kind runnable |
| `SearchDigestTest` | Only a file with a hit or a skipped line is digested |
| `LineScanTest` | The `String` line scans equal to the char-by-char path, and a cancel in each |
| `FileReplaceTest` | Line endings and encodings kept, each skip, a cancel leaving no backup, restore refusals, a damaged backup, pruning, which leaves foreign files and links alone, and an unreadable backup or run left out alone |
| `FailedReplaceTest` | A failed in-place replace keeps a backup that restores (regression: the backup was deleted with the file cut); the `ulimit -f` cases need `bash` and the `unix` view |
| `LineDiffTest` | Seeded edits against a dynamic-programming longest common subsequence; hunks; the edit bound |
| `NetworkLinkListingTest` | A link to another computer listed with its target unread (regression: its target was read) and left out of `FileIndex`; a folder reached through a network link |
| `WorkspaceWalkTest` | Listing order, hidden and excluded entries, a link cycle, on Windows junctions that lead back up, the index's charge, limit, refusal and cancel |
| `ListingOptionsTest` | `NameFilter` globs and case, `HomeFolder`, hidden entries, sorting |
| `FileOperationsTest` | Create, rename including case-only, a tree delete, a link deleted without its target, a failing delete, `FileIndex.withChange` |

### External change detection

| Class | Covers |
|---|---|
| `FileCheckTest` | Each `FileCheck` result: a touch, other bytes, a racy baseline, a rename over the file, a retargeted link |
| `CheckSlotsTest` | Hung checks of one and of many folders leave slots for the others, the bound over all folders, a check that throws |
| `FileMonitorTest` | The poll, requested checks, directory registration, a throwing listener, `suspend` and `resume` around a parent rename, a directory that does not answer. Regression: it was registered under the lock, and the UI thread waited |

### Hex view model

Large-offset cases use a generated source of 2^40 bytes; no large fixture is
committed.

| Class | Covers |
|---|---|
| `ByteOffsetsTest` | `byteOffset` and `charOffset` against a whole-text encode in every menu charset, surrogate pairs at block boundaries, `update` equal to a full build |
| `EncodedHexSourceTest` | Reads equal to a whole-text encode in every menu charset; replacement bytes and marks |
| `FileHexSourceTest` | A file larger than the cache; a rewrite, rename or delete failing the next read |
| `HexBlocksTest` | Only missing blocks read, eviction and array reuse, a block read before a `clear` dropped, a cancel, offsets past 4 GiB |
| `HexRowsTest` | Columns for each width and offset size, the last partial row, text cells |
| `HexViewportTest` | The scaled scroll bar over 2^36 rows, a width change keeping the top byte, `ensureVisible` |
| `HexPatternTest` | Pair and wildcard parsing, each refusal reason, the 256-byte limit, text in other charsets |
| `ByteSearchTest` | Matches across window and block boundaries, both directions and wraps, progress, a cancel, a match past 4 GiB |
