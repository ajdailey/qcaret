# Theme and icons

`SwtThemeService`, tab colors, `ToolIcons` and `MenuIcons` in `ui.swt`, and
`ChromeColors`, `DialogColors`, `DialogTabs`, `ThemeFollow` and `CocoaChrome` in
`ui.swt.platform`, of [qcaret-ui-swt](../README.md). The palette and theme
modes are in [qcaret-app help and
themes](../../qcaret-app/docs/help-and-themes.md#themes). The win32 main window
and dialog colors and the list and combo selection under dark are in [win32
dark mode](win32-dark.md).

## Native controls

`SwtThemeService` reports `Display.isSystemDarkTheme` with a change event from
`SWT.Settings`, and sets native controls' theme through `ThemeFollow`
(`ui.swt.platform`, one class per platform). On win32 and cocoa
(`ThemeFollow.watch`) `NativeTheme.poll` also reads the setting every 500 ms:
cocoa SWT sends no `SWT.Settings` for an appearance change, and win32 SWT sends
it 2 s late.

| Platform | Native controls | A switch at runtime |
|---|---|---|
| GTK | `setDarkThemePreferred` before the first Shell for light and dark, and at every switch; under System the GTK theme's own setting | Applies at once. The system setting is read once at Display creation, so a desktop change applies at the next start |
| win32 | `setDarkThemePreferred` before the first Shell, under System from `Display.isSystemDarkTheme` at start (`Win32ThemeFollow.start`); controls read it only when created | `Win32ThemeFollow.showOnWindows` brings open windows and dialogs over, then rebuilds every main window ([live switch](#live-switch), [theme rebuild](theme-rebuild.md)) |
| cocoa | `setDarkThemePreferred` pins the application appearance to the side `ui.theme` resolves to, before the first Shell and at each change, System included (`CocoaThemeFollow`) | Applies at once: `CocoaChrome` recolors every shell from the pinned side. Under System the pin follows a system change on the next 500 ms poll |

Pin the cocoa appearance only together with `CocoaChrome`. Cocoa SWT reads its
widget colors once, under the system appearance at Display creation, and
`Display.runSettings` reads them again under that same appearance. A pinned
appearance that differs draws AppKit text in its own appearance over those
backgrounds (white on light gray, black on dark gray) unless `CocoaChrome`
forces the pinned side's colors. SWT has no call that removes a pin, so System
pins the system side and re-pins at each change.

### GTK

GTK SWT refreshes its system colors, repaints every shell and sends
`SWT.Settings` on the first `Display.sleep` after a theme change, so a loop
that never sleeps keeps the startup colors. `Gui`'s loop sleeps when idle.

A GTK `Link` keeps the link color of its creation through a theme change, and
Adwaita's dark link color is too faint on its window background. Each new `Link`
must call `SwtThemeService.colorLink`, and `SwtThemeService` calls
`ThemeFollow.settingsChanged` at each `SWT.Settings`; `GtkThemeFollow` then
gives every link the system link color raised to 4.5:1 on its background
(`Contrast.readable`). win32 and cocoa do nothing there.

A GTK theme with no dark variant ignores `setDarkThemePreferred`, and so does a
named theme that is not installed: GTK falls back to light Adwaita. Native
controls stay light under the dark palette, with dark ink and the light logo,
because both read the native background.

### win32

Under the dark native setting win32 SWT draws only these dark:

| Drawn dark | Drawn light |
|---|---|
| Title bar, menu bar (`#303030`), push button faces (`#333333`) with white labels, read-only `Combo` | `ToolBar`, `Composite`, `Label`, `Link`, `Group`, check box and radio button panels, `Text` and a drop-down `Combo`'s field, `List`, `Table`, `Tree`, `Spinner`, `ProgressBar` |

`ChromeColors` colors the main window's surfaces and `DialogColors` the dialogs
to cover the rest ([win32 dark mode](win32-dark.md)). The classes below fix what
colors alone do not reach. Each one that reaches SWT internals does so through
`Win32ListBox`'s members; if an SWT upgrade drops a member, one WARN is logged,
the native drawing stays, and `Win32ListBoxTest` fails on win32.

#### Popup menus

Popup menus (menu bar menus, cascades, context menus) follow a switch through
`Win32MenuThemes.flush`, which `Win32ThemeFollow.showOnWindows` calls after
`NativeTheme.set`. `FlushMenuThemes` is uxtheme ordinal 136, which no SWT or
public API reaches, linked through `java.lang.foreign`. A link or call that
fails logs one WARN, and menus keep the start side (`NativeTheme.startDark`).

#### Unfocused selection

Under the dark native setting SWT draws the selected row of a table or tree
without focus almost in the field's color. `Win32UnfocusedSelection` draws it
`#747474` with white text in every dark table and tree `Win32DialogColors` and
`Win32ChromeColors` color; a focused one keeps the native color.

#### Fields and buttons

`getBackground` reports the light window color for a push button too, so an icon
inked from it would be dark on dark; icons sit only on tool bars.
`Text.setBackground` and `setForeground` color a field under the dark setting. A
field with the dark theme that holds text draws near-black with dark text under
any light colors once unfocused, so it keeps the dark colors on the light side
until `Win32FieldTheme.clear` removes the theme.

`Win32EmptyField` fills an empty, unfocused `Text` and draws its hint, since the
dark native field draws both in its own colors.

A window switched to the other side waits for its rebuild while modal
Preferences is open ([theme rebuild](theme-rebuild.md)). SWT sets a control's
theme at creation, so `Win32ChromeColors` reads the native setting
(`DialogColors.nativeDark`) at its first use, and `Win32FieldTheme.dark` and
`clear` give that window's fields, combos and buttons the new side's theme.

`CTabFolderRenderer` draws the tab strip's 1 px line in
`SWT.COLOR_WIDGET_NORMAL_SHADOW` with no API to change it, so it stays light
under the dark palette.

#### Header text

Header colors make SWT's win32 header custom draw paint the text without an
ellipsis, so a column narrower than its text clips it. `Win32HeaderText.follow`
runs wherever `Win32ChromeColors` and `Win32DialogColors` set header colors: at
each column resize it sets the column text shortened with `...`, and the whole
text as the column's tool tip. Read the whole text through `HeaderTexts.full`,
as `TableFit.spread` does (`Win32HeaderTextTest`).

#### Live switch

At a change of side, `Win32ThemeFollow.showOnWindows` sets the native theme,
flushes the menu themes, then, before `WindowRebuild.rebuild`, brings the open
windows to the new side while a main window waits for its rebuild behind
Preferences. `Win32FieldTheme.follow` gives a control the window theme SWT gives
it at creation on that side, then redraws its frame (`SWP_FRAMECHANGED`), where
its scroll bars draw:

| Control | Dark | Light |
|---|---|---|
| `Tree`, `Table` | `Explorer`, `AllowDarkModeForWindow` true | `Explorer`, `AllowDarkModeForWindow` false |
| A table's header (`LVM_GETHEADER`), a tree's scrolling parent window (a tree with columns) | `Explorer`, `AllowDarkModeForWindow` true | No theme |
| `Combo` | `CFD`, `AllowDarkModeForWindow` true | No theme |
| `List` | `DarkMode_Explorer`, `AllowDarkModeForWindow` false | No theme |
| `Text`, `Button`, `Slider`, a `Canvas` with scroll bars or a border (`StyledText`) | `Explorer`, `AllowDarkModeForWindow` true | No theme |
| A bordered field, list, table, tree or canvas | `WS_BORDER` | `WS_EX_CLIENTEDGE` |

The table follows SWT 3.136.0 source; unverified on Windows. Check it at an SWT
upgrade.

- Main windows: every `Slider`, `Tree`, `Table` and scrolled `StyledText`
  follows, so the scroll bars, selections and expanders of editors, hex views
  and docks change at once.
- Title bars: `Win32TitleBars.follow` sets the side of every open shell, since
  SWT sets it only at creation.
- Preferences: replaced, because its tab folder (`DialogTabs`) is a `CTabFolder`
  or the native `TabFolder` by the side it was created on. It registers through
  `DialogColors.replaceOnSwitch` (`WindowDialogs`). On a later UI turn a new
  Preferences opens in the old one's place with its unapplied fields and state,
  and the old one is disposed. The replacement waits while a native dialog
  (`NativeDialogs`) or a child shell such as Clear History runs over it.
- Every other dialog: `Win32DialogColors.switched` recolors it in place
  (`restyle`), keeping its content. `NativeDialogColors` does nothing.

Not followed until the window or dialog is rebuilt or reopened: the menu bar (no
public SWT API redraws it in the other side), About's logo, a `Spinner`'s arrows
and a colored push button's corner radius.

#### Dialog tabs

A native `TabFolder` keeps a light tab row and a white frame around the page
under the dark native setting, and no public API colors either. Preferences
takes its folder from `Dialogs.tabs`, which calls `PlatformTraits.dialogTabs`;
`ArchitectureTest.tabFoldersOnlyThroughDialogTabs` fails a `TabFolder` created
outside `ui.swt.platform`.

| Class | When | Folder |
|---|---|---|
| `Win32DialogTabs` | win32 under the dark native setting (`DialogColors.nativeDark`, read when the dialog is built) | A flat `CTabFolder` without a border: tab row, unselected tabs and pages `#202020`, selected tab `#2b2b2b`, tab text `#ffffff` |
| `NativeDialogTabs` | win32 under the light native setting, GTK | The native `TabFolder` |
| `CocoaDialogTabs` | cocoa | The native `TabFolder`, keeping keyboard focus on a control across a tab change |

`CTabFolder` draws the selected tab in its own color only while focus is in the
folder (a known limit), and draws its outline and selection bar in system
colors.

On cocoa a tab change can leave the window as AppKit's first responder, so the
next Ctrl+PageDown reaches no control; `CocoaDialogTabs` then focuses the new
page's first control that takes focus, else a `Canvas` below the pages.

### cocoa

`CocoaThemeFollow.watch` creates `CocoaChrome` with the side SWT read its colors
under; `showOnWindows` pins each new side and passes it to `CocoaChrome.apply`.
While the pinned side differs from the one SWT read, `CocoaChrome` sets each
shell's, table's, tree's, list's and field's colors (read-only `Combo` excepted,
below) to the pinned side, at the change, at `SWT.Show` of a shell and at
`SWT.Skin` of a new control. On the side SWT read it sets those colors to null.

A control a timer creates while a menu tracks gets no `SWT.Skin`, so while any
menu shows `CocoaChrome` also sweeps every shell for controls of a stale side.

Table and tree headers never have null colors: a null header in dark draws blank
labels. `CocoaChrome` gives each header the list background and text color of
the current appearance.

- A control with `EditorPane.PALETTE_COLORED` keeps its colors: the editor,
  Basic Markdown preview, compare and replace preview `StyledText` and the tab
  strip, which the palette owns.
- `CocoaChrome`'s window, list and text colors are constants; a control class
  `style` does not list keeps SWT's colors behind pinned AppKit text, so a new
  control type needs a row there.
- `ReplaceDialog` marks its computing note with a style range, because
  `setForeground(null)` returns a field to the startup color.
- A read-only `Combo` (an `NSPopUpButton`) keeps null colors on every side: SWT
  writes a foreground into its menu's item titles, unreadable in the pinned
  appearance.
- Menus from the menu bar follow the macOS appearance setting, not the QCaret
  theme: pinning them takes internal SWT members and a deprecated AppKit
  selector.

## Palette application

`MainWindow` applies a palette to the `StyledText` colors, the editors' painted
marks (margin, indent guides, modified-line marks) and the tab strip, then
re-inks its `ToolIcons` on the next UI turn, after native controls have
restyled. Only the selected tab's editors take the palette at once; another
tab's take it when the tab is next selected (`EditorTab.setPalette`).

`ui.editorColors` can put the palette on the other side from native controls,
so every surface takes its colors from one of the two, never a mix:

| Colors from | Surfaces |
|---|---|
| `Palette` | Editor text, gutter, caret, overview strip, tab strip, compare window views, replace preview |
| Native theme | Menus, toolbar and its icons, docks, find bar, status bar, dialogs, title bars, About logo; under dark on win32 `ChromeColors` colors the bars and docks, `DialogColors` the dialogs ([win32 dark mode](win32-dark.md)) |

The Search Results match mark is the one palette color on a native background:
`findMatch` with `text` over it.

`ToolIcons` picks dark or light ink from the owner control's background
luminance, not from the palette, and `reink` swaps every applied item's image
when that changes.

## Tab colors

`TabStrip.colorTabs` sets all four `CTabFolder` colors, because the folder
otherwise keeps the system list colors of its creation.

| Tab | Background | Label and close button |
|---|---|---|
| Selected, focus inside the folder | `background` | `text` |
| Selected, focus in a dock or another shell | `gutter` | `text` |
| Unselected | `gutter` | `text` |

`CTabFolder` draws the selection background only while focus is inside the
folder and keeps one selection foreground for both cases, so `text` must read
at 4.5:1 on `gutter` and on `background` in every bundled scheme
(`PaletteTest`). SWT has no setter for the color of the bar on the selected tab.

## Icons

The application icon PNGs under `src/main/resources/.../icons/` are rendered
from `qcaret-dist/src/icons/*.svg` by `tools/icons.sh` and committed. The tool
icons are SVG in `src/icons/` (`currentColor` strokes); `src/build/IconRenderer`
renders each at 16 and 32 px in dark and light ink at `generate-resources`,
with jsvg, a build-only dependency. Every icon carries the same root element
(16 px grid, 1.4 stroke, round caps and joins, no fill) and no child overrides
it; `MenuIconsTest` fails on a difference.

`MenuIcons.icon` maps a command to its icon, for the toolbar and the menus.
`MenuIcons.decorate` shows the icons on the push items of the menu bar and the
editor menu, through a `ToolIcons` of the window's own. `ToolIcons.item` makes
the workspace browser's icons and the toolbar's More button.

Every tool and menu icon comes from `ToolIcons`:
`ArchitectureTest.iconsOnlyThroughToolIcons` fails on a `setImage` call on a
tool item, menu item, button, table or tree item or `CTabItem` anywhere else. A
set takes its ink from one of these sources:

| Source | Constructor | Ink changes |
|---|---|---|
| Native background of a tool bar, for GTK menus too | `ToolIcons(owner)`, `ToolIcons(owner, source)` | `reink`, on `SWT.Settings` and after a palette change |
| The side win32 popup menus show | `ToolIcons(owner, dark)` | Fixed; a theme rebuild creates a new set |
| Palette, for a surface QCaret paints | `ToolIcons(owner, palette)` | `follow(palette)` |

On GTK 4, `ToolIcons.apply` calls `ToolItemSizing.keepIconSize`, which in
`Gtk4ToolItemSizing` turns off shrinking on a tool item's GtkPicture through SWT
internals (`ToolItem.imageHandle`, `GTK4.gtk_picture_set_can_shrink`). Without
it the tool bar lays an image-only item out at its padding and shows no icon. If
an SWT upgrade renames either internal,
`ToolbarAndMenusTest.everyButtonIsWideEnoughForItsIcon` fails in the GTK 4 lane.

| Platform | Item image | Ink | Items without an icon |
|---|---|---|---|
| GTK 3 | `MenuItem.setImage` | Same reading as the toolbar, live switch included | Hold `ToolIcons.blank` in a menu with an icon: GTK 3 SWT reserves no image column, so the label would move |
| GTK 4 | SWT ignores `setImage` | - | - |
| win32 | `MenuItem.setImage` | The side popup menus show (`Win32MenuThemes.shownDark`): the last flushed side, else the start side | Bare; the system reserves the column |
| cocoa | None; the application menu stays native | - | - |

On a dark background `ToolIcons.showState` gives a disabled menu item the image
`MenuBehavior.disabledOnDark` returns, the faded copy on GTK, whose own disabled
image is brighter than an enabled one; `MainMenuBar` and `EditorMenu` must call
it after changing an item. `GtkChromeColors` turns on `ToolIcons.fadeDisabled`
for the main toolbar's and the Workspace Browser's icon sets. Check, radio,
cascade and listing items show no icon: GTK draws a check item's image beside
the indicator, and on Windows 11 SWT draws it in the indicator's place.
