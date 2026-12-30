# qcaret-core testing

## Harness

Tests run without a display. The test jar carries `testkit` for the other
modules' tests and `qcaret-bench`:

| Class | Contract |
|---|---|
| `Poll.until` | A bounded poll for state another thread produces |
| `TempTrees.delete` | Deletes a tree and retries until a bound, because Windows keeps a file a terminated child process had open delete-pending for a moment |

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
| `WorkersTest` | Thread names, failure routing, rejection after close, `tryStart`, and `liveThreads()` 0 after a true `close` while another thread keeps calling `tryStart` (regression: a rejected `start` was counted as live) |
| `WorkerKindsTest` | `CpuSteps` on `qcaret-bulk-1` from a virtual task and inline elsewhere; a task of every kind stays runnable behind `availableProcessors()` spinning `IO` tasks; a cancel or `close` while a step is queued |
| `BulkStepCancelTest` | A cancel while a load, save, `searchFile`, `Checksums.ofFile` or `Digests.of` waits on the only bulk thread ends it with `CancellationException` |
| `MemoryBudgetTest` | The share and refusals |

### Text storage and documents

| Class | Covers |
|---|---|
| `TextStorageTest` | Seeded random edits on the rope, including CR LF across a leaf boundary, against a `StringBuilder`: content, lines, line views, cursors, chunk reads, earlier snapshots |
| `DocumentRandomTest` | Seeded random steps (batches, typing, groups, undo, redo, selections, anchors, block selections, compositions), checking the text, change events, anchors, `PositionMap`, dirty state and selection invariants after each; then every step undone and redone |
| `ChangeComposerTest` | Composed random batches against the same batches applied in turn; a typed run undone through its composed inverse |
| `DocumentTest` | Change events, coalescing, groups, redo discard, dirty state, undo bounds, anchors, selection mapping, block rows, an offset moved out of a CR LF or surrogate pair |
| `ControlCharsTest` | The covered ranges and their edges, the 2-column width, `visible` and `visibleKeepingBreaks` text and offsets |
| `PreeditTest` | Composition text outside undo and the dirty state, its replacement and removal |

### Loading and saving

| Class | Covers |
|---|---|
| `LineEndingStatsTest` | `LineEndingStats.Counter` over text read in random pieces, CR LF split between pieces |
| `DocumentFilesTest` | Every BOM and mixed endings round-tripped byte for byte, binary and unmappable files, a canceled load, a file larger than one 1 MiB read block (regression: the read stopped after the first block), all 256 windows-1252 bytes; on POSIX file systems, a FIFO refused by `estimate` and `load` within 30 s (regression: a plain open blocked until a writer came) |
| `DocumentSaveCancelTest` | A cancel mid-save: a hard-linked file ends with the whole new text (regression: a partial file was left), an atomic save leaves the file as it was |
| `StreamingLoadTest` | The block-wise load against a whole-array decode, with a block boundary at each offset of every multi-byte sequence; detection that fails past the first block; reservation raises and refusals |
| `LoadHeapTest` | Loads, edits and reloads at the budget's limit in a 128 MiB child JVM: wide text behind an ASCII head is refused instead of running out of memory |
| `ReloadTest` | `reload` against a comparison of two whole texts on seeded edits; a file changed between the passes, a cancel, the charge, a span the budget refuses |
| `EncodingDetectorTest` | Every detection step and its precedence |
| `Windows1252Test` | All 256 bytes decoding to one char each and round-tripping; `Charsets` and `Modelines` resolving every alias to `Windows1252` |
| `EncodersTest` | A decode-only charset not writable; the reporting encoder |
| `DeclaredCharsetLoadTest` | A modeline charset past three read blocks, a configured charset under a BOM, an empty file's `emptyCharset` |
| `EditorConfigSuiteTest` | The 173 glob, parser and property cases of editorconfig-core-test, from `cases.tsv` beside its fixtures and BSD-2-Clause license |
| `EditorConfigTest`, `ModelinesTest`, `FileSettingsTest` | The directory walk, malformed, oversized and unreadable files, a link to another computer not followed, each modeline form, a modeline over EditorConfig |

### Files

| Class | Covers |
|---|---|
| `ProcessLockTest` | A second acquire in the JVM and in a child JVM, a killed holder, 16 racing threads, a binding that fails; a symbolic link at the lock path, dangling or to a file, refused on the `flock` and channel paths without creating or locking its target, which on Linux checks the running architecture's `O_NOFOLLOW`; on Linux a folder name that is not UTF-8 refused, with no lock file in the folder named with U+FFFD |
| `SafeSaveTest` | Permissions, a new file, an external change, a cancel, symbolic and hard links, the held lock file; on Windows, a user-only ACL and an inherited ACL kept |
| `DigestsTest` | A file past the block size |
| `ChecksumsTest` | Known vectors for all four algorithms, a file past three buffers, a cancel, a surrogate pair split across pieces, an unencodable char |
| `ChecksumListTest` | Line parsing and writing, escaped names, each `ChecksumCheck` outcome |
| `ChecksumNamesTest` | `ChecksumCheck.checkName` under Windows and Linux traits on every OS; on POSIX a FIFO and `/dev/zero` unreadable within a 30 s bound, which a missing regular-file check fails instead of hanging |
| `SafePathsTest` | The path rules; each refusal's `PathFormException` reason; Windows-only device names and trailing dots and spaces; an existing settings folder with group or other write refused, and a `FolderTrust` refusal ending the validation with its reason; a folder under a parent others can write refused with `ParentFolderException` until `acceptUntrusted` |
| `SettingsLinksTest` | A settings file's link chain followed when the user owns it into the user's folders, and `open` reading its target; refused into a folder others can write, and for another owner through an injected `FolderTrust` |
| `FolderTrustTest` | Each system's `FolderTrust` class; `PosixFolderTrust` and `WindowsFolderTrust` on injected owners, permissions and ACL entries (another owner, group or other write, a write entry for another account refused; read and inherit-only entries accepted); `PosixFolderTrust` on a real folder and link; a user name that does not resolve skipping only the owner part, injected and with `user.name` set to a mock name; a dangling link checked without its target (`WindowsFolderTrust` reads a link's file store from its folder, since `Files.getFileStore` follows the link); group write trusted for a group named like the user, injected and on a real folder where the system makes one, and refused for another group name, other write or an unresolved user; real-folder group refusals moved to another of the user's groups (`ForeignGroup`); the parent checks on injected owners, modes and ACLs (root, the sticky bit, a drive root's create-folder entry, each rename right), and the walk on real folders: a parent others can write refused for an existing and a missing child, accepted with the sticky bit, and refused through a link into it |
| `AncestorWalkTest` | On Windows, a link target without a drive checked on the link's drive (`SubstDrive`) |
| `OsTraitsTest` | Every answer of each system's `OsTraits` (the Linux lock kind by architecture), each class declaring every method itself (no default method), `runsInsteadOfOpening`, `onNetwork` for each system's share and automounter forms |
| `RegularOpenTest` | A regular file opening and reading, a missing file as `NoSuchFileException`, a folder refused; on Linux a name that is not UTF-8 opening its own file, not the one named with U+FFFD; a FIFO refused within 30 s (a blocked open fails the test and a writer releases it); on Linux the calls linking, so a JDK that removes a member fails, and an unlinked `PosixRegularOpen` still refusing the FIFO; `openNoFollow` refusing a link and a FIFO, linked and unlinked; `openNoFollowHeld` refusing both, and stopping a rename on Windows; `openAppend` creating an owner-only file, appending, writing with the interrupt flag set, and refusing a link, a folder and a FIFO with and without a reader |
| `LocalFilesTest` | Links to a local file followed through two hops; on Linux and macOS a link to `/net`, absolute or through `..` counted from the real folder, and on Windows a link to a UNC share, refused before it is examined; the path on the other computer that `follow` returns; a link loop ended at 40 hops; a read over its limit and a link to `/dev/zero` refused |
| `LinkHopsTest` | Each hop's result, with local folders standing in for `/net` and devices; a network file walked past its own host, another host refused, also where `/net` is a link; macOS spellings of `/net`; on Windows a target without a drive walked on the link's drive (`SubstDrive`) |
| `FileConfinementTest` | Linux and macOS `placeBrowserData` returning true without touching `BrowserData`; on Windows, a folder without inherited entries and the user at read and execute getting one full-access entry and becoming writable with no `cleared` call, since nothing was deleted, and a second call leaving the ACL unchanged; existing unwritable WebView2 files deleted before the entry is added, and nothing deleted on a second call; a directory inside a granted folder without a user write entry deleted, with no second entry; one `cleared` call for each delete and none otherwise; a DENY write entry for the user returning false with one `failed` call and nothing deleted |
| `ForegroundRightsTest` | Each system's `ForegroundRights` class; on Windows, user32 `AllowSetForegroundWindow` linking |
| `WindowsDeviceNamesTest` | The Windows device and UNC share forms on every OS |
| `RunnableTypesTest` | The `WINDOWS` and `MAC` extensions in either case, among them app packages, disk images, themes, remote desktop files and search connectors, `PATHEXT` entries |
| `AtomicFilesTest` | Write, replace and the move retry; `deleteIfExists`, and on Windows its retry past a handle opened without delete sharing; a write through a link, dangling or not, keeping the link, and a secret and `writeReplacingLink` replacing it; on Windows, `writeOwnerOnly` and `privateDirectory` leaving one ACL entry for the user and the user as owner |
| `LogTextTest`, `UtilTest`, `TestkitTest` | The other classes |

### Editing commands

| Class | Covers |
|---|---|
| `LineEditsTest`, `BlockEditsTest`, `MovesTest` | Each command at one and several selections with the selections it leaves; virtual-space padding; a change that would join a CR and an LF refused and counted; cluster moves |
| `LineTransformsTest`, `LineCleanupTest` | Sort, duplicates, blank removal, reverse, trim and indentation conversion: breaks staying in place, the CR LF join rule, one undo step, a cancel past the check interval |
| `TextCodecTest`, `CodecEditsTest` | Each Encode/Decode rule and refusal reason, round trips, ranges kept selected, one refused range leaving every range, a cancel |
| `AutoCloseTest` | The insert, type-over and pair-delete rules per caret |
| `BracketsTest` | Nesting, unmatched brackets, the bounds |
| `WordIndexTest` | The word rules, prefix lookup, whole-word occurrences |
| `CommentEditsTest` | Line and block comment toggles |
| `CaseEditsTest`, `WordDeletesTest`, `TransposeTest` | Each command per caret and range, grapheme clusters kept whole, one undo step, null when nothing changes |
| `SelectionExpansionTest` | Expansion from word to text, the scan bound, Select Line, `Occurrences.all` |
| `ParagraphWrapTest` | Filling to the column, indent and comment prefix, paragraph ends, one undo step, a cancel |
| `XmlFormatTest`, `JsonFormatTest` | Through `FormatFixture`, every formatted fixture keeps its token sequence. Layout per rule, selections, error positions, external DTD and entity files never read, an expansion bomb, deep nesting, a 4 MiB input, the output limit, a cancel |
| `XmlFragmentTest` | A selection of several top-level XML items: layout, error positions, a declaration or DOCTYPE refused |
| `KeptContentTest` | `FormatResult.kept` for each `KeptContent` kind, and none when an edit or JSON |
| `CaretPathTest` | XML and JSON paths at each caret position, errors before and after the caret, a cancel |
| `NumberSequenceTest` | Steps, zero padding, hex as sign and magnitude, overflow refused, field parsing at both `long` limits |
| `PathAtCaretTest` | Stop chars, quoted paths, `:line:column`, Windows drives and UNC paths, URLs |
| `SecureXmlTest` | Per `SecureXml` method, external DTD and entity files never read and an entity-expansion bomb refused |

### Grammars

| Class | Covers |
|---|---|
| `FirstCharsTest` | First-char filters that only widen: lookbehinds, assertions, every built-in rule matching only where the filter tries it |
| `BuiltInGrammarsTest` | One sample per built-in grammar with its tokens, embedded HTML languages, here documents; every grammar but plain text names a category |
| `SyntaxEngineTest` | Seeded random edits between stopped passes, then every line's tokens and fold regions against a new engine. Two cases pin defects it found: an edit before a stopped frontier, and an edit between a CR and an LF shifting later lines by one too few |
| `FoldRegionsTest` | Each grammar's sections and region markers on a sample, unpaired markers, markers in comments, `fold="false"`, `FoldRegions.merge` |
| `TokenizerTest` | States across lines, the line limit, a runaway regex and a stack overflow left plain, a cancel, nested and captured-end spans, the derive and depth limits, `bodyNextLine`; a 10,000-char line of C# `$`, CSS `[` or Markdown `[` stopping at the line's read count (regression: each position had its own count, seconds per line) |
| `GrammarReaderTest` | Every element, a refused DOCTYPE, schema and regex errors, symbol rule groups, folding elements |
| `SymbolScannerTest` | Definitions in comments and strings ignored, the count and line limits, a cancel |
| `SymbolRescanTest` | `rescan` equal to `scanAll` after each of 150 random edit steps to a 4,000-line text |
| `SymbolRulesTest` | One sample per grammar with symbol rules |
| `GrammarSetTest` | Detection order, one grammar per extension, user grammars, `forLabel` |
| `BoundedCharsTest` | The read bound and cancellation |

### Markdown

| Class | Covers |
|---|---|
| `MarkdownRendererTest` | Each block and inline form's rendered text and records, control chars widened under their ranges, CR LF and CR input equal to LF, a cancel before and between blocks, a 256 KiB input; a block over `MAX_BLOCK_OPENERS` brackets shown as written and one at the limit parsed (regression: `[[a](b)` repeated parsed in seconds); a block over `MAX_EMPHASIS_COST` shown as written, and 2,000 bold words and 40,000 identifier underscores in one block parsed (regression: `a**b_c* ` repeated parsed in seconds); 200,000 unclosed `<kbd>` before as many `</sub>` within 30 s (regression: each close tag scanned every open tag) |
| `GitLabMarkdownTest` | Heading ids against GitLab's documented examples, tables of contents and their entry limit (regression: 1,500 headings and TOCs wrote 2.25 million entries), `>>>` quotes, footnotes, alerts, front matter, image size |
| `SourceMapTest` | Rendered to source and back at each block kind |
| `LinkTargetTest` | Each destination form's classification, percent decoding; a device path without a path under the Windows names; on Linux and macOS, `/net` marked `network`; on Windows, UNC and `file://host` paths off the document's share |
| `BidiControlsTest` | Each bidirectional control written out; other text, other format chars included, returned as is |
| `HeadingPathTest` | `name#id` splitting, an existing file named with `#`, `headingSourceLine` against every rendered heading |

### Search and replace

| Class | Covers |
|---|---|
| `TextMatcherTest` | Case folding, whole word around a regex ending inside `\Q` or a `(?x)` comment (regression: the wrapper failed with "Unclosed group"), anchors, cancellation, a stack overflow as a typed failure, replacement templates |
| `TextSearchTest` | Line, column and snippet over every break form, ranges, the limit, skipped long lines and their count (regression: lines read past a range's end were counted), a stack overflow that keeps the hits before it (regression: the per-line retry read into the overflowing line) |
| `FileSearchTest` | A generated tree: masks, excluded and hidden directories, open documents left out, each skip, the stamp and SHA-256 of a found file |
| `SearchWorkTest` | Work after a cancel or after the room ends, bounded without depending on the runner; the memory reads hold |
| `PrefilterTest` | `requiredPrefix` per regex form; every matcher call and `searchFile` with and without the literal give the same matches |
| `FileReadCancelTest` | A cancel at the third block of each read stage, with at most one block after it; block-wise reads equal to a whole-file read for each encoding |
| `SearchStepsTest` | `IO` tasks spinning in decode leave a task of every kind runnable |
| `SearchDigestTest` | Only a file with a hit or a skipped line is digested |
| `LineScanTest` | `TextSearch.search` on a `String` and a `Prefix` against the char-by-char path, breaks at each side of a window end, `skippedLines`, a cancel |
| `FileReplaceTest` | Line endings, encodings, each skip, a 3 MiB file, a cancel leaving no backup, restore refusals, a damaged backup, pruning |
| `FailedReplaceTest` | A replace and a restore under `ulimit -f`, where `bash` and the `unix` view exist: a failed in-place replace keeps a backup that restores (regression: the backup was deleted with the file cut). Direct `writeFailed` calls cover the same on every platform |
| `LineDiffTest` | Seeded edits against a dynamic-programming longest common subsequence; hunks; the edit bound |
| `NetworkLinkListingTest` | A link to `/net` (Linux, macOS) or a UNC share (Windows), direct or through a second link, listed as a directory with the link's own size and time (regression: its target was read); with a local folder standing in for the network, a network and a device target left unread, a link to it left out of `FileIndex`, and a folder reached through a network link following its own links; a broken link and a link loop as files |
| `WorkspaceWalkTest` | Listing order, hidden and excluded entries, a link cycle, the index's charge, limit, refusal and cancel |
| `ListingOptionsTest` | `NameFilter` globs and case, `HomeFolder`, hidden entries, sorting |
| `FileOperationsTest` | Create, rename including case-only, a counted tree delete, a link deleted without its target, a failing delete, `FileIndex.withChange` |

### External change detection

| Class | Covers |
|---|---|
| `FileCheckTest` | Each `FileCheck` result: a touch, other bytes, a truncate and regrow to the same stamp, a racy baseline, a rename over the file (skipped without a file key: NTFS tunneling), a retargeted link |
| `FileMonitorTest` | The poll, requested checks, directory registration and release, a throwing listener, `suspend` and `resume` around a parent rename, `watchServiceByDefault` per system |

### Hex view model

Large-offset cases use a generated source of 2^40 bytes; no large fixture is
committed.

| Class | Covers |
|---|---|
| `ByteOffsetsTest` | `byteOffset` and `charOffset` against a whole-text encode in every menu charset, surrogate pairs at block boundaries, `update` equal to a full build |
| `EncodedHexSourceTest` | Reads equal to a whole-text encode in every menu charset; replacement bytes and marks |
| `FileHexSourceTest` | A file larger than the cache, a rewrite or rename between reads failing the next read, a deleted file |
| `HexBlocksTest` | Only missing blocks read, eviction and array reuse, a block read before a `clear` dropped, a cancel, offsets past 4 GiB |
| `HexRowsTest` | Columns for each width, the offset column past 4 GiB and under a heading, the last partial row, text cells at the printable edges |
| `HexViewportTest` | The scaled scroll bar over 2^36 rows, a width change keeping the top byte, `ensureVisible` |
| `HexPatternTest` | Pair and wildcard parsing, each refusal reason, the 256-byte limit, text in other charsets |
| `ByteSearchTest` | Matches across window and block boundaries, both directions and wraps, progress, a cancel, a match past 4 GiB |
