# Platform traits

`PlatformTraits` and the seams in `ui.swt.platform` of
[qcaret-ui-swt](../README.md): how the toolkit is chosen, the values, the seam
interfaces and the ArchUnit rules that confine platform code.

Every platform difference in the view layer goes through `PlatformTraits`,
answered by `Win32Traits`, `CocoaTraits`, `Gtk3Traits` and `Gtk4Traits`; the
GTK pair share `GtkTraits`. A value a view class needs is a `PlatformTraits`
method; behavior that differs is a seam interface whose implementation a
`PlatformTraits` method returns. A seam QLogg also has carries the same names
in both apps.

## Toolkit choice

`LoadedToolkit` chooses `PlatformTraits.PLATFORM` when the interface is first
used: from `SWT.getPlatform()`, and on GTK from the version SWT records in
`org.eclipse.swt.internal.gtk.version`. `LoadedToolkit` initializes `Display`
first, whose static initializer loads SWT's GTK library and records the
version, so the choice holds before a `Display` exists. SWT 3.135.0 falls back
in both directions (`OS` static initializer):

| Requested | Fails to load | SWT loads | `LoadedToolkit` |
|---|---|---|---|
| GTK 4 (`SWT_GTK4=1`) | GTK 4 | GTK 3 | `Gtk3Traits` and a WARN |
| GTK 3 | GTK 3 | GTK 4 | `Gtk4Traits`, no WARN |
| Either | Both | Nothing | `Gtk3Traits`, the `LinkageError` or `SWTError` logged at DEBUG; the launcher's `Gui` then ends the launch with exit status 3 |

## Values

| Method | win32 | cocoa | GTK 3 | GTK 4 | Caller |
|---|---|---|---|---|---|
| `name` | `win32` | `cocoa` | `gtk` | `gtk` | `MainWindow.toolkitDescription` |
| `monospaceFamily`, `monospaceSize` | Consolas 10 | Menlo 12 | Monospace 10 | Monospace 10 | `Dialogs.monospaceName`, `monospaceSize` |
| `caretBlend` | XOR | difference | difference | over | `CaretInk.platform` |
| `toolkitVersion` | empty | empty | `GTK` and the GTK version | As GTK 3 | `MainWindow.toolkitDescription` |
| `shownBackground` | `getBackground` | `getBackground` | A drawn pixel of a visible control | As GTK 3 | `ToolIcons.reink` |
| `macKeys`, `linuxKeys` | -, - | yes, - | -, yes | -, yes | `Gui`, `PreferencesDialog`, `WorkspaceDock`: `Keymap.defaults`, key names, Backspace deleting in the workspace browser on macOS |
| `busyCursor` | `CURSOR_APPSTARTING` | `CURSOR_WAIT` | `CURSOR_APPSTARTING` | `CURSOR_APPSTARTING` | `WindowBusyCursor`, `EditorPane` |
| `layoutZoom` | A numeric `swt.autoScale`, else the monitor's zoom | 100 | 100 | 100 | `ControlBoxes`, `Win32HeaderText` |

## Seams

A seam is an interface in `ui.swt.platform` with one class per platform where
the behavior differs, which a `PlatformTraits` method returns; a stateless seam
also has a `PLATFORM` constant. Callers call every method on every platform; a
class implements each method, with an empty body where nothing happens, and no
default method carries behavior.

| Seam | win32 | cocoa | GTK 3 | GTK 4 | Caller |
|---|---|---|---|---|---|
| `ChromeColors` (per window) | `Win32ChromeColors`: neutral grays for the window's rows, docks and their controls under dark | `NativeChromeColors`, no-op | `GtkChromeColors`: faded disabled tool items on the light ink | As GTK 3 | `MainWindow` ([Chrome colors](win32-dark.md#chrome-colors)) |
| `DialogColors` | `Win32DialogColors`: dialog colors, field hints, grid lines and header dividers under a dark start | `NativeDialogColors` | As cocoa | As cocoa | `Dialogs.shell`, `Dialogs.gridLines`, `HistoryField`, `DiffWindow` ([Dialog colors](win32-dark.md#dialog-colors)) |
| `DialogTabs` (per dialog) | `Win32DialogTabs` (a `CTabFolder`) under the dark native setting, else `NativeDialogTabs` | `CocoaDialogTabs`: the native `TabFolder`, focus kept across a tab change | `NativeDialogTabs` | As GTK 3 | `Dialogs.tabs` ([Dialog tabs](theme-and-icons.md#dialog-tabs)) |
| `ThemeFollow` | `Win32ThemeFollow`: sets and polls the native theme; a side change recolors and [rebuilds](theme-rebuild.md) | `CocoaThemeFollow`: pins the appearance; polls | `GtkThemeFollow`: switches the GTK theme live; raises link contrast | As GTK 3 | `SwtThemeService` ([Live switch](theme-and-icons.md#live-switch)) |
| `MenuBehavior` | `Win32MenuBehavior`: menu icons in the ink of the shown menu side; reasons in tool tips | `CocoaMenuBehavior`: no menu icons; the application menu; tool window menus; `popupLocation` | `Gtk3MenuBehavior`: padded menu icons; faded disabled icons on dark | `Gtk4MenuBehavior`: no menu icons; a disabled item's reason in its label | `MainMenuBar`, `AppMenu`, `ToolMenuBars`, `MenuIcons`, `ToolIcons`, `StatusMenus`, `ToolbarOverflow`, `MarkdownToolItems` |
| `ToolItemSizing` | `NativeToolItemSizing` | `NativeToolItemSizing` | `NativeToolItemSizing` | `Gtk4ToolItemSizing`: keeps the icon's size through SWT internals | `ToolIcons` ([Icons](theme-and-icons.md#icons)) |
| `KeyBehavior` | `Win32KeyBehavior`: window keys for a key in a `Browser` | `CocoaKeyBehavior`: Option and a key types the character | `Gtk3KeyBehavior` | `Gtk4KeyBehavior`: the window filter runs accelerators and macro keys | `EditorPane.route`, `MainWindow.dispatchWindowKeys` ([Menu bar](menus.md#menu-bar)) |
| `BrowserBehavior` | `Win32BrowserBehavior`: follows a top-frame link with no gesture; Alt mnemonics from the page | `CocoaBrowserBehavior` | `Gtk3BrowserBehavior`: scrolls to anchors; checks for a stray `about:blank` | `Gtk4BrowserBehavior`: as GTK 3; no `Browser` may be created | `BrowserPane`, `LinkGestures`, `BrowserPreview` ([Browser pane](markdown-preview.md#browser-pane)) |
| `GuideDisplay` | `BrowserGuideDisplay` | `BrowserGuideDisplay` | `BrowserGuideDisplay` | `NoticeGuideDisplay`: a notice names the file | `MainWindow.showGuide` |
| `PrintSupport` | `Win32PrintSupport`: notice on an empty printer list | `CocoaPrintSupport`: the empty-list notice; names the job | `Gtk3PrintSupport` | `Gtk4PrintSupport`: a PDF file instead of the dialog | `MainWindow.choosePrinter` ([Printing](printing.md)) |
| `FullScreen` (per window) | `NativeFullScreen` | `CocoaFullScreen` | `NativeFullScreen` | `NativeFullScreen` | `MainWindow` ([Full Screen](main-window.md#full-screen)) |
| `WindowStacking` | `Win32Stacking` | `CocoaStacking` | `GtkX11Stacking` on X11, else `WindowManagerStacking` | `WindowManagerStacking` | `MainWindow`, `MainMenuBar` ([Always on Top](main-window.md#always-on-top)) |
| `WindowRaise` | `NativeRaise`: `forceActive` | `NativeRaise` | `GtkX11Raise` on X11: focus with the X server time; else `NativeRaise` | `NativeRaise` | `MainWindow.toFront` ([Raise](main-window.md#raise)) |
| `WindowPlacement` | `Win32WindowPlacement`: placed again with the measured trim and fitted to the work area | `NativeWindowPlacement` | `GtkWindowPlacement`: no position under Wayland; maximized again after `open`; placed size at the first unmaximize | `Gtk4WindowPlacement`: no position; maximized again after `open` | `MainWindow` ([Placement](main-window.md#placement)), `RebuildState`, `PreferencesDialog.openOver`, `WindowDialogs`, `HexWindow` |
| `NativeNames` | `NoNativeNames` | `NoNativeNames` | `Gtk3NativeNames`: names native widgets through ATK | `NoNativeNames` | `ToolBarNames`, `OutlineDock` ([Accessible names](main-window.md#accessible-names)) |
| `AccessibleLabels` | `NativeAccessibleLabels` | `CocoaAccessibleLabels`: name as description; group role; show-menu action; tab strip children | `NativeAccessibleLabels` | `NativeAccessibleLabels` | `AccessibleName`, `EditorPane`, `MarkdownPane`, `ResultsMenu`, `BookmarksMenu`, `WorkspaceDock`, `TabStrip` ([Keyboard context menus](main-window.md#keyboard-context-menus)) |
| `LaunchDocuments` | `NativeLaunchDocuments` | `CocoaLaunchDocuments`: collects open-document events at start and before a handoff | `NativeLaunchDocuments` | `NativeLaunchDocuments` | `Gui`, `HandoffDocuments` ([qcaret-launcher](../../qcaret-launcher/README.md#single-instance-handoff)) |
| `ElevatedDrop` | `Win32ElevatedDrop`: the classic `WM_DROPFILES` drop when elevated | `NativeElevatedDrop` | `NativeElevatedDrop` | `NativeElevatedDrop` | `MainWindow` ([File drop](main-window.md#file-drop-and-the-load-row)) |
| `CaretPlacement` | `NativeCaretPlacement` | `CocoaCaretPlacement`: a caret after a multi-char cluster at the cluster's right edge | `NativeCaretPlacement` | `NativeCaretPlacement` | `EditorPane`, `PanePainter` |
| `ComboListSelection` | `Win32ComboListSelection`: paints an open combo list's selection | `NativeComboListSelection` | `NativeComboListSelection` | `NativeComboListSelection` | `Dialogs.combo` ([Combo list selection](win32-dark.md#combo-list-selection)) |
| `ListSelection` | `Win32ListSelection`: paints a single-selection list's selected row in a dialog created dark | `NativeListSelection` | `NativeListSelection` | `NativeListSelection` | `Dialogs.list` ([List selection](win32-dark.md#list-selection)) |

`CocoaCaretPlacement` exists because SWT 3.135 cocoa places a caret after a
cluster such as `e` and U+0301 one char to the right.

## Rules

`PlatformTraits.of` builds any platform's traits, so `PlatformTraitsTest`
checks every value and seam class of all four on Linux, and fails on a boolean
`PlatformTraits` method other than `macKeys` and `linuxKeys`. In
`ArchitectureTest` (`qcaret-launcher`):

| Rule | Fails on |
|---|---|
| `platformOnlyInTraits` | A `SWT.getPlatform()` call or an `SWT_GTK4` string outside `ui.swt.platform`, or a `System.getenv` call in `ui.swt` or the launcher outside it |
| `swtInternalNamesOnlyInPlatformClasses` | A string starting `org.eclipse.swt.internal.`, such as a GTK property name, in a class outside that package and the reflection classes |
| `behaviorOnlyThroughSeams` | A call outside `ui.swt.platform` and `core.util.os` of a boolean `PlatformTraits` or `OsTraits` method other than the value traits `macKeys`, `linuxKeys`, `fileNamesIgnoreCase`, `hidden` and `runsInsteadOfOpening` |
| `platformQueriesOnlyInThePlatformPackage` | A call outside `ui.swt.platform` of `Display.getSystemMenu`, `getSystemTray`, `getSystemTaskBar`, `isSystemDarkTheme` or `Program.findProgram`; `SwtThemeService` reads the system setting through `NativeTheme.systemDark` |
| `valueTraitsOnlyInReviewedCallers` | A caller of a boolean or enum value trait not listed in `VALUE_TRAIT_CALLERS` |
| `osNameOnlyInTheOsSeam` | An `os.name` read outside `core.util.os`; `Target` (bootstrap) reads it before the launcher loads |

ArchUnit sees the call, not the condition around it, so a new value-trait
caller is reviewed before it is added to `VALUE_TRAIT_CALLERS`: one that passes
the value on stays, and one that would choose platform code calls a seam
instead.

Operating-system differences outside the views go through `OsTraits`
(`core.util.os`), in
[Operating system](../../qcaret-core/docs/files-and-encodings.md#operating-system).
`MainWindow.system` returns `OsTraits.current()`, which `WorkspaceController`
asks whether Open in Default Application would run a file and `HelpController`
passes to `SettingsLocation.embedsGuide`.
