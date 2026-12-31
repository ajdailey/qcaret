# qcaret-ui-swt

The SWT views: the main window with its tabs, menus and toolbar, the editor
(`ui.swt.editor`), the dialogs and docks, the theme service and the UI
dispatcher. It depends on `qcaret-app`, `qcaret-core` and the build host's SWT
fragment.

The module uses public SWT API except in these `ui.swt.platform` classes,
which `ArchitectureTest` in `qcaret-launcher` excepts by name:

| Class | Reaches |
|---|---|
| `Gtk4ToolItemSizing`, `Win32Stacking`, `CocoaStacking`, `GtkX11Stacking`, `CocoaPrintJobNaming`, `Gtk3NativeNames`, `Win32BrowserBehavior`, `Win32ListBox`, `Win32FieldTheme`, `GtkX11Raise` | SWT internals, by reflection |
| `Win32MenuThemes` | uxtheme, through the foreign-function API |
| `Win32ElevatedDrop` | SWT internals, by reflection; shell32, user32, advapi32 and kernel32, through the foreign-function API |
| `Win32HeaderLines` | The Display data key `org.eclipse.swt.internal.win32.Table.headerLineColor` ([Dialog colors](docs/win32-dark.md#dialog-colors)) |

---

## Map

| Package | Main classes | Detail |
|---|---|---|
| `ui.swt` | `MainWindow`, `TabStrip`, `EditorTab`, `MainToolBar`, status bar, `WindowViews`, `MainWindowSlot`, `FocusCycle`, `PendingFocus`, `ViewFocus`, file drop | [Main window](docs/main-window.md) |
| `ui.swt` | `MainMenuBar`, `EncodingCascade`, `RecentMenus`, `SavedMacroItems`, `AppMenu`, `ToolMenuBars` | [Menus](docs/menus.md) |
| `ui.swt` | `WindowDialogs`, `PreferencesDialog`, `CommandPaletteWindow`, `QuickOpenWindow`, `WorkspaceDock`, `FindBar`, `SearchDialog`, `BookmarksDock`, `OutlineDock`, `DiffWindow`, `ErrorExitBox`, the macro dialogs | [Dialogs and docks](docs/dialogs-and-docks.md) |
| `ui.swt.search` | `ResultsDock`, `ReplaceDialog`, `ReportWindow` | [Dialogs and docks](docs/dialogs-and-docks.md#results-dock) |
| `ui.swt.editor` | `EditorPane`, `ContentAdapter`, `EditorGestures`, `EditorLayout`, `CompletionPopup`, the painters | [Editor pane](docs/editor.md) |
| `ui.swt.platform` | `PlatformTraits` and its win32, cocoa, GTK 3 and GTK 4 classes; each platform seam and its per-platform classes; `SystemPrograms` | [Main window](docs/main-window.md#platform-traits) |
| `ui.swt`, `ui.swt.markdown` | `PrintJob`, `PdfPrinter`, `MarkdownPrinting`, `PrintMeasurer` | [Printing](docs/printing.md) |
| `ui.swt.markdown`, `ui.swt` | `MarkdownPane`, `MarkdownStyler`, `MarkdownPainter`, `BrowserPane`, `BrowserPreview`, `BrowserRetirement`, `LoadBound`, `BrowserFactory`, `PreviewSlot` | [Markdown preview](docs/markdown-preview.md) |
| `ui.swt.hex`, `ui.swt` | `HexPane`, `HexCanvas`, `HexWindow`, `BinaryDialog` | [Hex view](docs/hex-view.md) |
| `ui.swt`, `ui.swt.platform` | `SwtThemeService`, `ChromeColors`, `DialogColors`, `DialogTabs`, `CocoaChrome`, `ToolIcons`, `MenuIcons` | [Theme and icons](docs/theme-and-icons.md), [Win32 dark mode](docs/win32-dark.md) |

## UI thread

Every class here runs on the UI thread, except `SwtImageDecoder` on the
Markdown controller's worker and `PrintJob`, `MarkdownPrinting`, `PrintLines`
and `PrintMeasurer` on the print worker. `SwtUiDispatcher` is the only class
that posts to the Display (`asyncExec`, `timerExec`, `execute`). No code calls
`Display.syncExec` or `syncCall`, and no call in `ui.swt` blocks. The
dispatcher drops submissions after the Display is disposed, and a timer
canceled or posted after disposal does nothing.

- The views read menu and status state from `CommandStates`, never from
  controller or `Document` getters, and send every edit through a controller.
- A dialog opens without a nested event loop; the five calls that run one are
  listed in [Dialogs and docks](docs/dialogs-and-docks.md#nested-event-loops).
- The model is the only authority for the editor's text and selections; the
  `StyledText` holds the display rows and the primary selection.

## Testing

Tests tagged `swt` open real windows and run under `HangWatchdog`. The harness,
coverage by class and the IBus test are in [TESTING.md](TESTING.md).
