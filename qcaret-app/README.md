# qcaret-app

The application layer without a UI toolkit: command line, commands and menus,
the controllers, the display projection, view contracts, settings, sessions and
recovery, themes, UI strings, About facts and the log ring. It depends on
`qcaret-core`, slf4j-api and commonmark (the Browser preview's and the export's
HTML), never on SWT, so every class is tested without a display. Another
toolkit reuses all of it and supplies `MainView` (with its tabs and editors),
`UiDispatcher` and `ThemeService`; `qcaret-ui-swt` is that toolkit and
`qcaret-launcher` composes the two.

---

## Map

| Package | Contents | Detail |
|---|---|---|
| `app.cli` | `CommandLineParser`, `StartupRequest`, `WildcardExpansion` | [Views and commands](docs/views-and-commands.md) |
| `app.view` | `UiDispatcher`, `MainView` and the views it extends, input models and row types | [Views and commands](docs/views-and-commands.md) |
| `app.command`, `app.controller` | `CommandId`, `Keymap`, `MenuTable`; `CommandStates`, `StatusBarText`, `CommandPalette`, the memory indicator, busy state | [Views and commands](docs/views-and-commands.md) |
| `app.ipc` | Single-instance lock, endpoint and handoff protocol | [Single instance](docs/single-instance.md) |
| `app.controller` | `WindowSet`, `ApplicationController`, `WindowCommands`, `QuitSequence`, `TabTransfer` | [Windows and tabs](docs/windows-and-tabs.md) |
| `app.controller`, `app.print` | `DocumentController` and its parts: open, save, reload, encodings, close, per-file settings, split views; printing | [Documents](docs/documents.md) |
| `app.controller` | `ExternalChanges`, `FileReload`, `CompareController` | [External changes](docs/external-changes.md) |
| `app.controller`, `app.search` | Find bar, HyperSearch, result sets, replace across files | [Search](docs/search.md) |
| `app.controller` | Workspace folder and browser, file index, Quick Open, Go to Symbol, navigation history, Recent Files | [Workspace and navigation](docs/workspace-and-navigation.md) |
| `app.controller` | `EditorController`: edits, carets, folding, bookmarks, completion, and the runs and commands it delegates to | [Editor](docs/editor.md) |
| `app.macro`, `app.controller`, `app.command` | Macro steps, text format and folder, recording, playback, saved macros and their keys | [Macros](docs/macros.md) |
| `app.editor` | `DisplayProjection`, folds, `HighlightComposer`, `TokenCache`, `SmartIndent`, `Bookmarks`, `LineChanges` | [Display projection](docs/display-projection.md) |
| `app.controller`, `app.editor` | Markdown preview, Outline, export, and the Basic pane's layout | [Documents](docs/documents.md#markdown-preview) |
| `app.controller` | Hex view: `HexController` and its parts | [Documents](docs/documents.md#hex-view) |
| `app.controller` | `GrammarLibrary`, `DocumentGrammars`, `SyntaxHighlighter`, the Syntax menu | [Highlighting](docs/highlighting.md) |
| `app.controller` | Tools menu: `ChecksumTools` and its runs | [Tools](docs/tools.md) |
| `app.config`, `app.controller` | Settings directory, `qcaret.conf`, `Settings`, key binding overrides, `ViewPreferences`, `InstallPaths` | [Settings](docs/settings.md) |
| `app.session`, `app.recovery`, `app.controller` | Session file, per-file state, window defaults, recovery files, quit snapshot, `ErrorExitMarker` | [Sessions and recovery](docs/sessions-and-recovery.md) |
| `app.about`, `app.i18n`, `app.log`, `app.theme` | Help commands, the user guide build, `UiText`, `Mnemonics`, About, the log ring; themes and font discovery | [Help and themes](docs/help-and-themes.md) |

## Controller threading

Every controller is confined to the UI thread and never blocks it.
`ArchitectureTest` in `qcaret-launcher` rejects `Future.get`, `Thread.join`,
`Thread.sleep` and `CountDownLatch.await` in `app.controller` and
`app.command`. Controllers read no system property or environment variable and
do not call `OsTraits.current`; platform facts come from the caller.

A blocking call in `app.controller` (the `BLOCKING` list in `ArchitectureTest`:
`Files`, `FileChannel`, `DocumentFiles` loads and saves, the settings, session
and recovery stores, `CpuSteps`, and others) is allowed only:

- in a method annotated `@WorkerThread`;
- in `run` of an anonymous `Runnable` that its creating method passes to
  `Workers`, directly or through a helper of the same class that takes a
  `Runnable`.

A creating method that also creates another anonymous `Runnable` or takes a
method reference does not qualify; annotate that `run` instead. A
`@WorkerThread` method is called only from such code, so annotating a UI-thread
method fails at its caller.

This module runs work on these `Workers` pools:

| Thread prefix | Work |
|---|---|
| `qcaret-cpu-` | Matching (find, HyperSearch in documents, Quick Open, Go to Symbol), line transforms, rewraps and folds, highlighting, overview marks, comparisons, Markdown renders, statistics, text checksums |
| `qcaret-io-` | Path resolution, loads, saves, reloads, directory listings, stamp checks, recovery writes, theme and font files, checksum file lists, macro files |
| `qcaret-compute-` | Image reads and decodes, Export as HTML, on platform threads |
| `qcaret-search-` | HyperSearch folder walks, the workspace file index, replace runs and restores across files |
| `qcaret-bulk-` | The CPU steps of blocking tasks (`CpuSteps`): decode, encode and digest blocks, a load's text build and layout, replace matching, save cleanup, grammar parsing |
| `qcaret-watch-` | External change checks |
| `qcaret-lifecycle-` | Settings and session writes, the end of a quit, Help commands |
| `qcaret-ipc-` | The handoff server's accept and connection tasks |
| `qcaret-print-` | One print job, on a platform thread |
| `qcaret-watchdog-` | `EventLoopWatchdog`, started by the launcher |

Every worker result carries its generation or the document revision it read,
and is dropped on the UI thread when either is stale. Views read menu and
status state from `CommandStates`, never from controller getters.

## Testing

Tests run without a display, over `FakeView` and `ManualUiDispatcher` with real
workers and files. The harness and coverage by class are in
[TESTING.md](TESTING.md).
