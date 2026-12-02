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
(`ThemeFollow.watch`) it also reads the setting every 500 ms: cocoa SWT sends no
`SWT.Settings` for an appearance change, and win32 SWT sends it 2 s after
`WM_SETTINGCHANGE` (`Display.SETTINGS_DELAY`). The service reports a change of
the value only, so the poll and a later `SWT.Settings` apply it once. Listeners
on `SWT.Settings` itself, such as `ToolIcons.reink`, still run at the event.

| Platform | Native controls | A switch at runtime |
|---|---|---|
| GTK | `setDarkThemePreferred` before the first Shell for light and dark, and at every switch; under System the GTK theme's own setting | Applies at once. The system setting is read once at Display creation, so a desktop change applies at the next start |
| win32 | `setDarkThemePreferred` before the first Shell, under System from `Display.isSystemDarkTheme` at start (`Win32ThemeFollow.start`); controls read it only when created | `Win32ThemeFollow.showOnWindows` brings open windows and dialogs over, then rebuilds every main window ([live switch](#live-switch), [theme rebuild](main-window.md#theme-rebuild)) |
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

A `Link` keeps the color of its creation through that refresh, so
`GtkThemeFollow` sets each link's color on `SWT.Settings`. Its `colorLink`
(through `SwtThemeService.colorLink`) also moves that color toward white or
black until it reaches 4.5:1 on the link's background (Adwaita's dark link color is 3.25:1 on
its window background). Every new `Link` calls it.

A GTK theme with no dark variant ignores `setDarkThemePreferred`, and so does a
named theme that is not installed: GTK falls back to light Adwaita, as on an
Ubuntu system whose `/etc/gtk-3.0/settings.ini` names Yaru without Yaru
installed (a CI runner, a container). `SWT.Settings` still fires. Native
controls stay light under the dark palette, with dark ink and the light logo,
because both read the native background.

### win32

Under the dark native setting win32 SWT 3.135.0 draws only these dark
(`Win32DarkInkTest` saves the window and readings to
`target/diagnostics/win32-dark/`):

| Drawn dark | Drawn light |
|---|---|
| Title bar, menu bar (`#303030`), push button faces (`#333333`) with white labels, read-only `Combo` | `ToolBar`, `Composite`, `Label`, `Link`, `Group`, check box and radio button panels, `Text` and a drop-down `Combo`'s field, `List`, `Table`, `Tree`, `Spinner`, `ProgressBar` |

`ChromeColors` colors the main window's surfaces and `DialogColors` the dialogs
to cover the rest. The classes below fix what colors alone do not reach. Each
one that reaches SWT internals does so through `Win32ListBox`'s members; if an
SWT upgrade drops a member, one WARN is logged, the native drawing stays, and
the named test fails on win32.

#### Popup menus

Popup menus (menu bar menus, cascades, context menus) follow a switch through
`Win32MenuThemes.flush`, which `Win32ThemeFollow.showOnWindows` calls after
`NativeTheme.set`. The popup menu theme is process-wide: `setDarkThemePreferred`
reaches `SetPreferredAppMode`, and uxtheme keeps the menus in their first side
until `FlushMenuThemes` runs, which SWT never calls and no public API reaches.
`Win32MenuThemes` calls it as uxtheme ordinal 136 (no exported name) through
`java.lang.foreign` by reflection (a preview API in Java 21), linked once per
process. A link or call that fails logs one WARN, and menus keep the start side
(`NativeTheme.startDark`).

#### List and combo selection

Under the dark native setting Windows 11 draws the selected row of a `List` and
of a combo's open list solid `#ffffff` under white text, so
`Win32ListSelection` and `Win32ComboListSelection` paint the selected row
([combo list selection](win32-dark.md#combo-list-selection), [list
selection](win32-dark.md#list-selection)).

#### Unfocused selection

Under the dark native setting a selected row in a table or tree without focus
draws `#252525` on the `#2b2b2b` field (1.1:1). `Win32UnfocusedSelection` draws
it `#747474` with white text (3.03:1 on the field, text 4.67:1) in every dark
table and tree `Win32DialogColors` and `Win32ChromeColors` color; a focused one
keeps the native `#223e55`.

A tree or table draws its selection, expander and scroll bars in the side of
its window theme, which SWT sets at creation and `Win32FieldTheme.follow` sets
again at each live switch. Where that call failed, the native selection of the
other side reads black on `#333333` or `#17273a`, so on `SWT.EraseItem` such a
tree or table draws a selected row in the palette's `selection` and
`selectionText`, raised to 4.5:1, and clears `SWT.SELECTED` and `SWT.HOT`. Its
native expander keeps the other side's colors.

#### Fields and buttons

`getBackground` reports the light window color for a push button too, so an
icon inked from it would be dark on dark; icons sit only on tool bars.
`Text.setBackground` and `setForeground` color a field under the dark setting,
a disabled field's background included (disabled text stays system gray). The
first color puts the field under the dark Explorer theme for the life of the
control; unfocused and holding text it then draws near-black with dark text
under null and explicit light colors alike.

A field with the dark theme holding text keeps the light side's colors while
the native setting is still dark; an empty one takes the system list colors,
set explicitly. The dark native field draws an empty, unfocused editable field
`#212121` under any colors, so `Win32EmptyField` fills it with its background
from an `SWT.Paint` listener and draws its hint: under dark in
`Win32DialogColors.HINT` (`#9a9a9a`, 5.03:1 on `#2b2b2b`; the native hint is
1.96:1 to 2.74:1), on the light side under the dark native setting in the system
gray raised to 4.5:1. A field is colored again when it becomes empty or takes
text, typed or set through `setText` ([dialogs and
docks](dialogs-and-docks.md#workspace-browser)).

A check box is a plain `Button` with `SWT.CHECK`. Under the dark native setting
win32 draws the box dark and its label near-white; the light chrome gives the
label system text ([chrome colors](#chrome-colors)).

A window switched to the other side waits for its rebuild while modal
Preferences is open ([theme rebuild](main-window.md#theme-rebuild)). SWT sets a
control's theme at creation, so that window's push buttons, check boxes and
field borders keep the old side; a bordered `Text` created under the dark
setting has `WS_BORDER`, under the light one `WS_EX_CLIENTEDGE`.
`Win32ChromeColors` reads the native setting (`DialogColors.nativeDark`) at its
first use and keeps it as the theme of the window's fields and buttons until
`Win32FieldTheme` changes it:

- A window built light, now dark under the dark setting:
  `Win32FieldTheme.dark` on each `Text`, push button, check box and radio
  button sets `AllowDarkModeForWindow` true and `SetWindowTheme` `Explorer`,
  as SWT does at creation, and gives a bordered field `WS_BORDER`
  (`SWP_FRAMECHANGED`).
- A window built or themed dark, now light under the light setting:
  `Win32FieldTheme.clear` removes the theme and restores `WS_EX_CLIENTEDGE`.
  Without it a themed field draws `#212121` under light colors.

`Win32FindRowTest` reads the find row behind Preferences after a light and a
dark start.

The history arrow beside a find field is an owner-drawn `Button` that SWT draws
with the scroll bar theme of the current native setting at each paint
(`Display.hScrollBarThemeAuto`). `CTabFolderRenderer` draws the tab strip's
line under the tabs and around the selected tab in
`SWT.COLOR_WIDGET_NORMAL_SHADOW` (`#a0a0a0`) with no API to change it, so that
1 px line stays light under the dark palette, as do native list header borders.

#### Header text

Header colors make SWT 3.135's win32 header custom draw paint the text with
`DrawText` and no `DT_END_ELLIPSIS`, so a column narrower than its text clips
it. `Win32HeaderText.follow` runs wherever `Win32ChromeColors` and
`Win32DialogColors` set header colors: at each column resize it sets the column
text shortened with `...` to the width less 6 px insets, and the whole text as
the column's tool tip. `HeaderTexts.full` returns the whole text, which
`TableFit.spread` measures (`Win32HeaderTextTest`).

#### Live switch

At a change of side, `Win32ThemeFollow.showOnWindows` sets the native theme,
flushes the menu themes, then, before `WindowRebuild.rebuild`, brings the open
windows to the new side while a main window waits for its rebuild behind
Preferences. `Win32FieldTheme.follow` gives a control the window theme SWT
3.135.0 gives it at creation on that side, then redraws its frame
(`SWP_FRAMECHANGED`), where its scroll bars draw:

| Control | Dark | Light |
|---|---|---|
| `Tree`, `Table` | `Explorer`, `AllowDarkModeForWindow` true | `Explorer`, `AllowDarkModeForWindow` false |
| A table's header (`LVM_GETHEADER`), a tree's scrolling parent window (a tree with columns) | `Explorer`, `AllowDarkModeForWindow` true | No theme |
| `Combo` | `CFD`, `AllowDarkModeForWindow` true | No theme |
| `Text`, `List`, `Button`, `Slider`, a `Canvas` with scroll bars or a border (`StyledText`) | `Explorer`, `AllowDarkModeForWindow` true | No theme |
| A bordered field, list, table, tree or canvas | `WS_BORDER` | `WS_EX_CLIENTEDGE` |

The table follows SWT 3.135.0 source (`createHandle` of `Scrollable`, `Tree`,
`Table`, `Combo` and `Slider`, `OS.setTheme`); unverified on Windows. Unthemed,
a scroll bar keeps the side of its creation until the rebuild.

- Main windows: every `Slider`, `Tree`, `Table` and scrolled `StyledText`
  follows, so the scroll bars, selections and expanders of editors, hex views
  and docks change at once. `Win32FieldTheme.side` records the side, which
  `Win32ChromeColors` reads for its selection override. A tree header window
  keeps the theme of its creation and no member reaches it, so on the light
  side a tree created dark takes the system widget colors in its header.
- Title bars: SWT sets `DWMWA_USE_IMMERSIVE_DARK_MODE` only when it creates a
  shell under the dark setting. `Win32TitleBars.follow` calls
  `Shell.setDarkThemePreferred` on every open shell (main windows, Hex Viewers,
  dialogs, tool windows), then redraws its frame (`SWP_FRAMECHANGED`).
  `Win32TitleBarsTest` checks whether the title bar turns without that redraw.
- Dialogs: `Win32DialogColors.switched` brings each open dialog of the other
  side over. Preferences registers through `DialogColors.replaceOnSwitch`
  (`WindowDialogs`), because its tab folder (`DialogTabs`) is a `CTabFolder` or
  the native `TabFolder` by the side it was created on. On a later UI turn a
  new Preferences opens at the old bounds and stacking place, active only when
  the old one is (`WindowPlacement.openInPlace`), with the old one's fields,
  applied or not, Shortcuts filter, tab and message, and the old one is disposed.
  The replacement waits, checked every 250 ms, while a native dialog
  (`NativeDialogs`) or a child shell such as Clear History runs over it. Every
  other dialog is recolored in place (`restyle`), keeping its content: each
  control follows and takes `style` or `unstyle` colors, and the grid rules,
  unfocused selection, empty-field hint and list and combo hooks read whether
  the dialog is colored at each paint or message. `NativeDialogColors` does
  neither.

Not followed until the window or dialog is rebuilt or reopened: the menu bar
(no public SWT API redraws it in the other side); About's logo, picked at
creation; a `Spinner`'s arrows; a colored push button's corner radius, which SWT
reads at creation (`Button.useDarkModeExplorerTheme`); the Guide's page, which
its HTML colors.

#### Chrome colors

`Win32ChromeColors` colors the main window's surfaces in neutral grays while
`ui.theme` resolves to dark; `NativeChromeColors` (cocoa) sets nothing and
`GtkChromeColors` sets only the faded disabled icons. The control table and the
checked tool item colors are in [win32 dark mode](win32-dark.md#chrome-colors).

#### Dialog colors

`DialogColors.apply` runs on every dialog shell. Under the dark native setting
`Win32DialogColors` colors the dialog, its grid lines and header dividers; GTK
and cocoa (`NativeDialogColors`) change nothing. The color table is in [win32
dark mode](win32-dark.md#dialog-colors).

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

`CTabFolder` draws the selected tab `#2b2b2b` only while focus is in the folder,
and `#202020` while a dialog button holds it (a known limit). It outlines the
selected tab, separates unselected ones and draws its selection bar in system
colors, read in package-private renderer code. Ctrl+PageDown and Ctrl+PageUp
from a page control reach either folder and wrap at the ends; Ctrl+Tab changes
no tab in either, and a mnemonic reaches the shown page's buttons only.
`DialogTabsTest` posts these keys to both folders on win32 and fails where they
differ.

On cocoa SWT hides the old page on a tab change, and when no ancestor of the
focused control takes focus, AppKit's first responder becomes the window
(`NSTabView` takes no focus with Full Keyboard Access off); the next
Ctrl+PageDown then reaches no control. `CocoaDialogTabs` runs on each tab
change: when no visible control has focus, the new page's first control that
takes focus gets it, else a childless 1x1 `Canvas` below the pages, whose page
traversals reach the folder. A page of check boxes (Preferences > View) has no
control that takes focus there.

### cocoa

Cocoa SWT sends no `SWT.Settings` for an appearance change and keeps the colors
it read under the system appearance at Display creation.
`CocoaThemeFollow.watch` creates `CocoaChrome` with that side and applies the
pinned one; `showOnWindows` pins each new side and passes it to
`CocoaChrome.apply`. While the pinned side differs from the one SWT read,
`CocoaChrome` sets each shell's, table's, tree's, list's and field's colors
(read-only `Combo` excepted, below) to the pinned side, at the change, at
`SWT.Show` of a shell and at `SWT.Skin` of a new control, since the docks
replace their tables while open. On the side SWT read it sets those colors to
null, check boxes included.

SWT sends `SWT.Skin` from `readAndDispatch` and layout, neither of which runs
while a menu tracks, so a control a timer creates then keeps the cached side
until the menu closes. `CocoaChrome` records the side it colored each control
for, and colors a control whose record is stale at its `SWT.Show` and, while any
menu shows, at a sweep of every shell each 100 ms through the `UiDispatcher`
timer: timers are the only work that runs during menu tracking (a posted
`asyncExec` and SWT paint events do not). A menu bar sends `SWT.Show` with its
shell and no `SWT.Hide`, so it does not start the sweep.

Table and tree headers never have null colors: a null header in dark draws
blank labels. From `SWT.Skin` at creation on, `CocoaChrome` gives each header
the list background and text color of the current appearance; in the startup
appearance those are the Display's `COLOR_LIST_BACKGROUND` and
`COLOR_LIST_FOREGROUND`. A `Table` header repaints new colors only when shown
again (`redraw` leaves the area right of the last column stale), so after a
change `CocoaChrome` hides and shows a visible one. A `Tree` header repaints at
once.

- A control with `EditorPane.PALETTE_COLORED` keeps its colors: the editor,
  Basic Markdown preview, compare and replace preview `StyledText` and the tab
  strip, which the palette owns.
- `CocoaChrome`'s window, list and text colors are constants measured on macOS
  15; a control class `walk` does not list keeps SWT's colors behind pinned
  AppKit text, so a new control type needs a row there.
- The control types `walk` leaves alone: `Composite`, `SashForm`, `ToolBar`,
  `Label` and push buttons take the forced shell background, and AppKit draws
  their text in the pinned appearance; a `Canvas` paints itself
  (`TabStripButtons` and `OverviewStrip` from the palette, `MemoryGauge`
  raising its ink against the background it inherits); a `Browser` shows its
  page. Unverified on macOS: a `Link` in AppKit's link color, and
  `ProgressBar` and `Slider`, which AppKit draws.
- `ReplaceDialog` marks its computing note with a style range, because
  `setForeground(null)` returns a field to the startup color.
- A read-only `Combo` (an `NSPopUpButton`) keeps null colors on every side. SWT
  writes a Combo's foreground into each item title of its menu, and AppKit draws
  that menu in the pinned appearance, where an explicit white title draws
  `#656565` on `#323232` (2.2:1). With no color the closed title and items draw
  in the native colors of the pinned side.
- AppKit draws menus and the menu bar whole, so they stay readable. Menus from
  the menu bar follow the macOS appearance setting, not the QCaret theme:
  pinning them takes internal SWT members and a deprecated AppKit selector.

## Palette application

`MainWindow` applies a palette to the `StyledText` colors, the editors' painted
marks (margin, indent guides, modified-line marks) and the tab strip, then
re-inks its `ToolIcons` on the next UI turn, after native controls have
restyled. Only the selected tab's editors take the palette at once; another
tab's take it when the tab is next selected (`EditorTab.setPalette`, on
`SWT.Show` of the tab's frame, before it paints). Each `StyledText` color
change resets the widget's line cache over the whole document, so recoloring
hidden tabs would lengthen a theme switch by their length; a window a rebuild
replaces recolors no tab unless the rebuild waits ([theme
rebuild](main-window.md#theme-rebuild)).

`ui.editorColors` can put the palette on the other side from native controls,
so every surface takes its colors from one of the two, never a mix:

| Colors from | Surfaces |
|---|---|
| `Palette` | Editor text, gutter, caret, overview strip, tab strip, compare window views, replace preview |
| Native theme | Menus, toolbar and its icons, docks, find bar, status bar, dialogs, title bars, About logo; under dark on win32 `ChromeColors` colors the bars and docks, `DialogColors` the dialogs ([win32 dark mode](win32-dark.md)) |

The replace preview takes the palette's text and background, because its
removed and added tints derive from the palette background. The one palette
color on a native background is the Search Results match mark, `findMatch` with
`text` over it, a pair `PaletteTest` holds at 4.5:1.

`ToolIcons` picks dark or light ink from the owner control's background
luminance, not from the palette, and `reink` swaps every applied item's image
when that changes. It also listens to `SWT.Settings`, from the Display or from
`CocoaChrome` on the owner. On GTK `getBackground` is stale until that event,
and `MainWindow`'s `reink` runs on the turn before it, so `reink` reads the
background through `PlatformTraits.shownBackground`, which on GTK prints the
visible owner and reads a pixel; a hidden toolbar re-inks when it shows. GTK's
disabled effect brightens an icon on a dark background, so there `showState`
gives a disabled item a copy at 40% opacity.

The tab strip's buttons (`TabStripButtons`) sit on the palette's `gutter`, so
their `ToolIcons(owner, palette)` takes the palette's ink, and
`MainWindow.applyPalette` changes it through `setPalette`, which calls
`follow(palette)`.

About picks its logo from the dialog background (`MainWindow.logoVariant`):
native chrome can differ from the palette in a win32 window waiting for its
rebuild and on a GTK theme with no dark variant.

## Tab colors

`TabStrip.colorTabs` sets all four `CTabFolder` colors, because the folder
otherwise keeps the system list colors of its creation: a white selected tab in
the dark theme, and a white label on a Display created under a dark system
setting.

| Tab | Background | Label and close button |
|---|---|---|
| Selected, focus inside the folder | `background` | `text` |
| Selected, focus in a dock or another shell | `gutter` | `text` |
| Unselected | `gutter` | `text` |

`CTabFolder` draws the selection background only while focus is inside the
folder and keeps one selection foreground for both cases, so `text` must read
at 4.5:1 on `gutter` and on `background` in every bundled scheme
(`PaletteTest`).

The 2 px bar on the selected tab is the `CTabFolder` default: the system's list
selection color, gray with focus outside the folder. SWT has no setter for its
color. A hovered close button is SWT's fixed red.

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
the workspace browser's icons, each a push item alone on a flat `ToolBar`,
inked from the main toolbar's background.

Every tool and menu icon comes from `ToolIcons`:
`ArchitectureTest.iconsOnlyThroughToolIcons` fails on a `setImage` call on a
tool item, menu item, button, table or tree item or `CTabItem` anywhere else. A
set takes its ink from one of two sources:

| Source | Constructor | Ink changes |
|---|---|---|
| Native background of a tool bar or menu | `ToolIcons(owner)`, `ToolIcons(owner, source)`; win32 menus `ToolIcons(owner, nativeDark)` | `reink`, on `SWT.Settings` and after a palette change |
| Palette, for a surface QCaret paints | `ToolIcons(owner, palette)` | `follow(palette)` |

On GTK 4, `ToolIcons.apply` calls `ToolItemSizing.keepIconSize`, which in
`Gtk4ToolItemSizing` turns off shrinking on a tool item's GtkPicture through SWT
internals (`ToolItem.imageHandle`, `GTK4.gtk_picture_set_can_shrink`). SWT
3.135.0 wraps that picture in a box that measures 0 high for any width under
GTK 4.14, so the tool bar lays an image-only item out at its 12 px padding and
shows no icon. If an SWT upgrade renames either internal, the items fall back
to that layout and `ToolbarAndMenusTest.everyButtonIsWideEnoughForItsIcon`
fails in the GTK 4 lane.

| Platform | Item image | Ink | Items without an icon |
|---|---|---|---|
| GTK 3 | `MenuItem.setImage` | Same reading as the toolbar, live switch included | Hold `ToolIcons.blank` in a menu with an icon: GTK 3 SWT reserves no image column, so the label would move 22 px |
| GTK 4 | SWT ignores `setImage` | - | - |
| win32 | `MenuItem.setImage` | The side popup menus show (`Win32MenuThemes.shownDark`): the last flushed side, else the start side | Bare; the system reserves the column |
| cocoa | None; the application menu stays native | - | - |

A disabled GTK menu item shows SWT's disabled copy of its image, which keeps
the alpha and raises the ink's brightness. On a dark background
`ToolIcons.showState` gives it the image `MenuBehavior.disabledOnDark` returns,
the faded copy on GTK; `MainMenuBar` and `EditorMenu` call it after changing an
item. A disabled GTK tool item on a dark background shows the faded copy too:
`GtkChromeColors` turns on `ToolIcons.fadeDisabled` for the main toolbar's and
the Workspace Browser's icon sets. Check, radio, cascade and listing items show
no icon: GTK draws a check item's image beside the indicator, and on Windows 11
SWT draws it in the indicator's place. The tab menu is rebuilt on each show and
carries none.
