# Win32 dark mode

Under the dark native setting win32 SWT leaves most controls light
([win32 in theme-and-icons.md](theme-and-icons.md#win32)). `Win32ChromeColors`
colors the main window's surfaces and `Win32DialogColors` colors the dialogs.
The rest of the win32 theme work, the live switch included, is in [theme and icons](theme-and-icons.md).

## Chrome colors

`MainWindow` takes a `ChromeColors` from `PlatformTraits.chromeColors` and calls
it on every platform; `NativeChromeColors` (cocoa) sets nothing and
`GtkChromeColors` sets only the faded disabled icons ([icons in
theme-and-icons.md](theme-and-icons.md#icons)). On win32 `Win32ChromeColors`
colors the main window's own surfaces while `ui.theme`
resolves to dark, at once after a live switch either way, in the neutral grays
of `Win32DialogColors` whatever the `ui.editorColors` scheme: `WINDOW`
(`#202020`, the dark title bar's) as background and `TEXT` (`#ffffff`) as
foreground, a link its link color raised to 4.5:1, and `SWT.INHERIT_DEFAULT` on
each composite so push button corners match. On the light side every such color
is null. `MainWindow` registers the toolbar row (its clip, the `ToolBar` and
the More button's bar), the status bar, the find bar, the load and print rows,
the side sash with every dock under it, and each preview's notice strip; a
control created later under one takes its colors from `SWT.Skin`.

| Control | Under dark |
|---|---|
| `Composite`, `SashForm`, `Label`, `Link`, `ToolBar`, `Canvas` (the memory gauge), check box | `WINDOW` and `TEXT` |
| `Text`, editable `Combo`, `Tree`, `Table` | `FIELD` (`#2b2b2b`) and `TEXT`; a header `WINDOW`; a tree with columns also a 1 px `FIELD` background image |
| Read-only `Combo` | `FACE` (`#333333`, the push button face) and `TEXT` |
| Push and arrow `Button`, `List`, `Spinner`, `ProgressBar`, `StyledText`, `Browser` | Unchanged, not descended into |
| `CTabFolder`, a control with `ChromeColors.PALETTE_COLORED` | Unchanged, not descended into |

Under the dark chrome a check box's enabled label takes `TEXT`. In a window
built under the dark native setting that waits for its rebuild on the light
side, an enabled label takes `COLOR_WIDGET_FOREGROUND`.

A checked tool item draws the checked background of the current native setting
whatever the bar's color, and that background is light under the light setting.
`Win32ChromeColors` passes the current `DialogColors.nativeDark` to
`ToolIcons.lightChecked`, and a checked item given to `applyChecked` (Source,
Split, Preview) then takes `Palette.LIGHT`'s text as its foreground while the
set has the light ink. Check such an item only through `ToolIcons.check`, which
sets the selection and the ink (`MarkdownSwitch`, `ToolbarOverflow`).

After each change `ChromeColors` re-inks the main toolbar's and the Workspace
Browser's `ToolIcons` from the toolbar's background and calls `fadeDisabled`:
every tool item takes the faded copy as its `setDisabledImage`.

### List and combo selection

SWT draws the selected row of a `List` and of a drop-down combo's open list;
QCaret paints neither.

- A `List` created under the dark native setting takes `DarkMode_Explorer` with
  `AllowDarkModeForWindow` off. With it on, Windows 11 draws the selected row
  solid white under white text. The `windows-2025` runner never draws the white
  row, so only a Windows host check shows a regression.
- SWT themes a `List` only at creation, so at a live switch
  `Win32FieldTheme.follow` gives it the new side's theme ([live switch in
  theme-and-icons.md](theme-and-icons.md#live-switch)). A combo's list follows
  at its next drop-down.

## Dialog colors

`DialogColors.apply` runs on every dialog shell: `Dialogs.shell` calls it beside
`inheritIcons`, and `ArchitectureTest.ownedShellsTakeDialogColors` fails on a
`new Shell` elsewhere without it. The main window, colored by `ChromeColors`,
and the completion popup are exempt. GTK and cocoa (`NativeDialogColors`) change
nothing.

Under the dark native setting `Win32DialogColors` sets the colors below, forces
the body color onto children so push button corners match, and colors controls
created after the shell shows from `SWT.Skin`. A control with
`EditorPane.PALETTE_COLORED` keeps the palette. An empty, unfocused single-line
`Text` with a hint takes the `Win32EmptyField` hint ([fields and buttons in
theme-and-icons.md](theme-and-icons.md#fields-and-buttons)).
`Dialogs.background` returns the body color, so About picks the dark logo. A
dialog takes the native setting at its creation; at a live switch an open dialog
is recolored and Preferences is replaced ([live switch in
theme-and-icons.md](theme-and-icons.md#live-switch)).

| Control | Background | Text |
|---|---|---|
| Shell, `Composite`, `Label`, `Link`, `Group`, check box, radio button, `CTabFolder` page | `#202020`, the title bar | White; link color raised to 4.5:1 |
| `Text`, drop-down `Combo`, `List`, `Table` and its header, `Tree`, `Spinner`, `StyledText` | `#2b2b2b` | White |
| Read-only `Combo` | `#333333`, the push button face | White |
| Push button | Native `#333333` face | Native white; disabled `#808080` (`Win32DisabledButton`) |
| `ProgressBar` | `#202020` | Native bar color |
| `Slider` (the Hex Viewer's scroll bars) | Native track | Native |

A table with grid lines calls `Dialogs.gridLines` in place of
`setLinesVisible(true)`; `ArchitectureTest.gridLinesOnlyThroughDialogColors`
fails a `setLinesVisible` call outside `ui.swt.platform`. The win32 list view
draws native grid lines light under dark, and no public API colors them. While
`Win32DialogColors` colors the dialog, the native lines are off and
`Win32GridLines`, an `SWT.Paint` listener, draws them.

SWT draws the header dividers of a table with header colors in a light color
unless the Display data key
`org.eclipse.swt.internal.win32.Table.headerLineColor` holds a color. `apply`
sets it through `Win32HeaderLines` under dark and clears it under light once no
dark dialog is open. The key is Display-wide. `Win32ChromeColors` does not set
it, so the Bookmarks table's header dividers stay light until a dark dialog has
opened. This is a listed Public SWT API exception;
`ArchitectureTest.headerLineKeyOnlyInWin32HeaderLines` keeps the key in that
class. If an SWT upgrade drops the key, the dividers draw light and
`DialogGridLinesTest` fails on win32.

Public API leaves these light or gray: `Spinner` arrow buttons, and disabled
`Text`, `Label` and check box text.
