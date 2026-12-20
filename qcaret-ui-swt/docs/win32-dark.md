# Win32 dark mode

Under the dark native setting win32 SWT leaves most controls light
([win32 in theme-and-icons.md](theme-and-icons.md#win32)). `Win32ChromeColors`
colors the main window's surfaces, `Win32ComboListSelection` and
`Win32ListSelection` paint the selected row of a combo's list and of a `List`,
and `Win32DialogColors` colors the dialogs. The rest of the win32 theme work,
the live switch included, is in [theme and icons](theme-and-icons.md).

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
| `Text`, `Tree`, `Table` | `FIELD` (`#2b2b2b`) and `TEXT`; a header `WINDOW`; a tree with columns also a 1 px `FIELD` background image |
| Read-only `Combo` | `FACE` (`#333333`, the push button face) and `TEXT` |
| Push and arrow `Button`, editable `Combo`, `List`, `Spinner`, `ProgressBar`, `StyledText`, `Browser` | Unchanged, not descended into |
| `CTabFolder`, a control with `ChromeColors.PALETTE_COLORED` | Unchanged, not descended into |

The tree background image is there because win32 SWT fills a sorted column's
cells and the area below the last row in the background plus 8 per channel
(`Tree.getSortColumnPixel`) unless the tree has a background image: the
Workspace Browser's sorted Name column would draw `#333333` on `FIELD`. The
image leaves the dark native selection (`#626262`) unchanged.

Under the dark chrome a check box's enabled label takes `TEXT`. On the light
side under the dark native setting (a window waiting for its rebuild) an
enabled label takes `COLOR_WIDGET_FOREGROUND`, since the dark native box draws
it near-white without colors; a disabled label stays light gray. win32
`ToolBar` passes its foreground, or an item's own first, to text items (Source,
Split, Preview) through `NMTBCUSTOMDRAW.clrText`.

A checked tool item draws the checked background of the current native setting
whatever the bar's color, read at each paint: `#455160` under the dark setting,
`#c0c0c0` under the dark setting on the light side, `#cce8ff` under the light
setting. `Win32ChromeColors` passes the current `DialogColors.nativeDark` to
`ToolIcons.lightChecked` at each `add` and `apply`. `TEXT` on `#cce8ff` is
1.27:1, so under the light setting, while the set takes the light ink, a checked
item given to `applyChecked` (Source, Split, Preview) takes `Palette.LIGHT`'s
text (`#1b2e44`) as its foreground. Check such an item only through
`ToolIcons.check`, which sets the selection and the ink (`MarkdownSwitch`,
`ToolbarOverflow`). The main toolbar has no checked icon item.

After each change `ChromeColors` re-inks the main toolbar's and the Workspace
Browser's `ToolIcons` from the toolbar's background and calls `fadeDisabled`:
every tool item takes the faded copy (40% opacity) as its `setDisabledImage`.
SWT's own disabled copy (`ImageColorTransformer`) maps the light ink `#d4d4d4`
to `#e1e1e1`, brighter than the enabled icon, so a disabled item would look
enabled; `ChromeColorsTest` checks the contrast of each. Menu icons take the ink
of the side the popup menus show (`MenuBehavior.ink`, `Win32MenuBehavior`,
`Win32MenuThemes.shownDark`).

### Combo list selection

Under the dark native setting Windows 11 draws the selected and hover row of a
drop-down combo's open list solid `#ffffff` under white text; no window theme or
`WM_CTLCOLORLISTBOX` answer changes it (`Win32ComboLeverProbe`). Every combo
comes from `Dialogs.combo`, which calls `ComboListSelection.PLATFORM.draw`; the
GTK and cocoa classes do nothing. `Win32ComboListSelection` subclasses the list
window and paints the selected row over the native one. Disposing the control
restores the window procedure. A `SWT.SIMPLE` combo is left native. If an SWT
upgrade drops a member, one WARN is logged, the native selection stays and
`Win32ListSelectionTest` fails on win32.

| Class | Lists hooked | Row painted | When painted |
|---|---|---|---|
| `Win32ComboListSelection` | Every combo's drop-down list | `Palette.DARK`'s selection with white text in a colored dialog; `COLOR_LIST_SELECTION` and `COLOR_LIST_SELECTION_TEXT` in an uncolored dialog while `DialogColors.nativeDark` holds | After each `WM_PAINT` and `WM_TIMER`, after each selection move, into the `WM_PRINTCLIENT` DC |

The hook reads at each message whether its dialog is colored, so it follows a
dialog recolored at a live switch ([live switch in
theme-and-icons.md](theme-and-icons.md#live-switch)). The painted row covers the
native focus outline.

The combo's opening slide renders the list through `WM_PRINT` and
`WM_PRINTCLIENT` and shows it before any `WM_PAINT`, so the hook posts the list
a private message (`WM_APP + 0xf42`) when it shows and invalidates the list
when that arrives; a combo `SWT.Selection` on the open list (a keyboard move)
invalidates it too. A combo in a shell `apply` never ran on (a main window;
QCaret's has none) paints the dark row while `DialogColors.nativeDark` holds.
`Win32DialogColors.dialog` tells the two cases apart: `apply` marks every shell
it runs on.

SWT 3.135.0 gives a combo's list `DarkMode_Explorer` at each drop-down under the
dark native setting (`Combo.updateDropDownTheme`) and never removes it, and the
themed list draws the white-on-white row under light too: after Light -> Dark ->
Light, a light-created Preferences combo opened under dark shows no selected
row. Outside a colored dialog, `ListHook.before` clears the theme
(`AllowDarkModeForWindow` false, `SetWindowTheme` with no theme) at the list's
first message under light after one under dark.

### List selection

Windows 11 draws the selected row of a `List` the same way under the dark
native setting, and the `List` keeps its light selection after a live switch to
dark. Every `List` comes from `Dialogs.list`
(`ArchitectureTest.listsOnlyThroughDialogs`), which calls
`ListSelection.PLATFORM.draw`; the GTK and cocoa classes do nothing.
`Win32ListSelection` subclasses the list window and paints the selected row over
the native one. Disposing the control restores the window procedure.
Like the combo hook, it reads at each message whether its dialog is colored.

| Class | Lists hooked | Row painted | When painted |
|---|---|---|---|
| `Win32ListSelection` | Every single-selection `List` in a dialog; `SWT.MULTI` lists stay native | `#626262` with focus, `Win32UnfocusedSelection.BACKGROUND` (`#747474`) without, white text | After each `WM_PAINT`, into the `WM_PRINTCLIENT` DC, after any message that moves the selection or focus |

## Dialog colors

`DialogColors.apply` runs on every dialog shell: `Dialogs.shell` calls it beside
`inheritIcons`, and `ArchitectureTest.ownedShellsTakeDialogColors` fails on a
`new Shell` elsewhere without it. The main window and the completion popup keep
native colors. GTK and cocoa (`NativeDialogColors`) change nothing.

Under the dark native setting `Win32DialogColors` sets the colors below, forces
the body color onto children so push button corners match, and colors controls
created after the shell shows from `SWT.Skin`. A control with
`EditorPane.PALETTE_COLORED` keeps the palette. An empty, unfocused single-line
`Text` with a hint takes the `Win32EmptyField` hint ([fields and buttons in
theme-and-icons.md](theme-and-icons.md#fields-and-buttons)): the dialog filters,
the key capture field and Preferences' Default workspace folder. `Dialogs.background` returns the body
color, so About picks the dark logo. A dialog takes the native setting at its
creation; at a live switch an open dialog is recolored and Preferences is
replaced ([live switch in theme-and-icons.md](theme-and-icons.md#live-switch)).
Quick Open's and the command palette's filters and a find field's history list
are dialog controls.

| Control | Background | Text |
|---|---|---|
| Shell, `Composite`, `Label`, `Link`, `Group`, check box, radio button, `TabFolder` page | `#202020`, the title bar | White; link color raised to 4.5:1 |
| `Text`, drop-down `Combo`, `List`, `Table` and its header, `Tree`, `Spinner` | `#2b2b2b` | White |
| Read-only `Combo` | `#333333`, the push button face | White |
| Push button | Native `#333333` face | Native white; disabled `#808080` (`Win32DisabledButton`) |
| `ProgressBar` | `#202020` | Native bar color |
| `Slider` (the Hex Viewer's scroll bars) | Native track | Native |

- A disabled push button reads as enabled under the dark theme, so
  `Win32DisabledButton` fills its face inside 3 points of the edge with
  `#333333` and draws the label in `#808080` (3.2:1) from `SWT.Paint`; main
  window push buttons with the dark theme take it from `Win32ChromeColors`.
- A forced background makes a read-only combo draw its text in the foreground
  color, black by default, so it gets explicit colors.
- SWT fills a `Slider`'s track with any background it has or inherits, so a
  slider takes no colors and its parent takes `SWT.INHERIT_DEFAULT`, which keeps
  the shell's forced body color off it.

A table with grid lines calls `Dialogs.gridLines` in place of
`setLinesVisible(true)`; `ArchitectureTest.gridLinesOnlyThroughDialogColors`
fails a `setLinesVisible` call outside `ui.swt.platform`. The win32 list view
draws native grid lines in `COLOR_3DFACE` (`#f0f0f0` under dark), and no public
API colors them. While `Win32DialogColors` colors the dialog, the native lines
are off and `Win32GridLines`, an `SWT.Paint` listener, draws `#404040` rules
along the last pixel column of each column and one pixel above each shown item's
top after the first (`TableItem.getBounds`). Rules below the last item step by the last two
items' pitch: a multiple of `getItemHeight` drifts at a fractional zoom (a 29 px
row at 150 % is no whole number of points) and crosses the text within a dozen
rows. Elsewhere the native lines show. The Shortcuts page and Keyboard Shortcuts show
grid lines.

SWT draws the header dividers of a table with header colors in `COLOR_3DFACE`
unless the Display data key
`org.eclipse.swt.internal.win32.Table.headerLineColor` holds a color. `apply`
sets it through `Win32HeaderLines`: `#404040` under dark, cleared under light
once no dark dialog is open. The key is Display-wide, and only a dark dialog's
tables have header colors. This is a listed Public SWT API exception;
`ArchitectureTest.headerLineKeyOnlyInWin32HeaderLines` keeps the key in that
class. If an SWT upgrade drops the key, the dividers draw light and
`DialogGridLinesTest` fails on win32.

Public API leaves these light or gray: `Spinner` arrow buttons; disabled
`Text`, `Label` and check box text, in system gray (`#6d6d6d` on a field,
`#808080` on the body); the Guide's page, which its HTML colors.
