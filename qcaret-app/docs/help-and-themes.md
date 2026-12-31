# Help, themes and fonts

The Help commands, the user guide build, UI text and logs (`app.controller`,
`app.about`, `app.i18n`, `app.log`), and themes and font discovery
(`app.theme`), of [qcaret-app](../README.md).

## Help commands

`HelpController` runs the Help commands; `TipOfTheDay` runs Tip of the Day. A
result that arrives after the window began closing is dropped. Every launch of
a file, folder or address goes through `LaunchCursor`: when an application takes
it, the busy cursor shows for `LaunchCursor.MILLIS` (1,000 ms) on a
`UiDispatcher` timer, since nothing reports when that application's window
appears.

| Item | Behavior |
|---|---|
| Keyboard Shortcuts | Opens the view's filtered table of the `Keymap` |
| Command-Line Options | Shows the usage text |
| User Guide | Opens or selects the window's guide tab (`GuideTab`, [User guide tab](documents.md#user-guide-tab)) |
| User Guide in Web Browser | Copies the guide page to `<settings>/cache/guide.html` on a worker, replacing a symbolic link at that name (`AtomicFiles.writeReplacingLink`), and opens it (below) |
| Tip of the Day | Opens one modeless dialog per window, or raises it (below) |
| Show Log | Shows the `RecentLog` lines and clears the status-bar marker, which a WARN or ERROR line on any thread sets through one posted task at a time |
| Debug Log File | Attaches or detaches the log file on a worker and saves `log.debugFile`; its check follows `LogFiles.attached` |
| Open Log Folder, Open Settings Folder | Create the folder owner-only when missing; a folder another account owns or can write shows `NOTICE_FOLDER_FAILED` with the reason |
| Report an Issue | Collects the About details on a worker, puts them on the clipboard and opens `AboutInfo.ISSUES_URL` through `MainView.launchUrl` |
| Check for Updates | Opens `AboutInfo.RELEASES_URL` through `MainView.launchUrl`, with `NOTICE_LAUNCH_FAILED` when no application takes it |
| About, Licenses | Read on workers; `showLicenses` shows `LICENSE`, `NOTICE` and `THIRD-PARTY.txt` from the jar through `MainView.showText` |

QCaret opens a web address only for Report an Issue, Check for Updates, the
project link in About and a Markdown preview's web link, which asks first. It
makes no connection itself.

User Guide in Web Browser passes the copied page to `showGuideElsewhere`: the
system's HTML application opens it, else a notice names the file. No guide
path creates a `Browser`. WebKitGTK, which the Markdown Browser renderer
starts, writes `~/.cache/QCaret` and `~/.local/share/QCaret` outside the
settings directory. Do not move them through `XDG_CACHE_HOME` and
`XDG_DATA_HOME`: set before the Display, that hides `~/.local/share/fonts` and
passes to launched programs; set later, it moves nothing because GLib caches
both. The shader caches move: `bin/qcaret` sets `MESA_SHADER_CACHE_DIR` and
`__GL_SHADER_DISK_CACHE_PATH`, which only the graphics drivers read, to
`<settings>/cache/shaders`, and programs QCaret launches inherit them.

`TipList` holds the tips as `UiText` patterns, each with the command it names;
the command's first key comes from the window set's `Keymap` at show time, and
a command without a key shows none. Each tip shown saves `help.nextTip`,
wrapping, so the next show in any window continues the list. With
`help.tipsOnStartup` on, the dialog opens after the session restore once
`RecoveryController.afterOffer` reports the recovery offer ended, and waits
while `MainView.promptShown` reports a modal dialog in any window, checking
every 500 ms. A launch handed to a running instance shows no tip.

## View settings from the controller

- A theme change pushes the palette and passes the resolved side to
  `ThemeService.preferDark`, which the toolkit's `ThemeFollow` applies: GTK
  restyles the controls in place, cocoa sets the application appearance, and
  win32 rebuilds each main window, moving its tabs through
  `DocumentController.stageViews` and `rebindViews`
  ([Theme rebuild](../../qcaret-ui-swt/docs/theme-rebuild.md)).
- `Settings` queues each change for a worker; see
  [Settings](settings.md#running-settings).
- Zoom In, Zoom Out and Reset Zoom (`ZoomCommands`) act on the Markdown
  preview while `MainView.previewFocused` holds, else on the editor font.
  `PaneFocus` records whether an editor or a preview had the focus last; focus
  in the find bar, the toolbar or a dialog leaves the record, and a hidden
  preview counts as not focused.
- On the editor (`EditorZoom`) Zoom In and Zoom Out step `editor.fontZoom` one
  point from the size drawn, from 4 to 72; a step back to `editor.fontSize`, or
  to the platform size when that is 0, stores 0. Reset Zoom sets it to 0, the
  Preferences size. The view changes the font in place. A change of `editor.fontFamily` reaches the view
  through `MainView.setFontFamily`.
- On the preview they step `markdown.previewZoom` 10 percent, from 50 to 300,
  and Reset Zoom sets 100; the previews draw again at that size
  ([Documents](documents.md#markdown-preview)).
- A wheel turn with Ctrl (Command on macOS) zooms the pane under the pointer,
  whatever has the focus: `EditorPane` and `PreviewWheel` call
  `ApplicationController.wheelZoom` with the pane's kind.
- View > Right Margin toggles `ui.rightMargin`; `MainView.setRightMargin`
  passes every editor `editor.rightMargin` while it is on, else 0, and again
  when either setting changes.
- `EditorAids` holds View > Indent Guides (`ui.indentGuides`) and View >
  Modified Line Marks (`ui.lineChanges`), passed through
  `MainView.setIndentGuides` and `MainView.setLineChangesShown` at start and on
  a change, and runs Edit > Line > Wrap Paragraph at `editor.rightMargin`.
- `PreferencesInput.loadChoices` lists the theme files and the monospace
  families on a `qcaret-io-` worker; the dialog appends the files to Editor
  colors and fills the font list when they arrive.
- A change of `ui.theme` calls `MainView.showThemeMode`, so an open
  Preferences dialog shows the setting View > Theme chose.

## UI text, About and logs

`UiText` names every string the UI shows; the English bundle
`messages.properties` holds them, and `ArchitectureTest.everyUiTextIsUsed` in
`qcaret-launcher` fails on a constant nothing reads. Text built from parts is
one pattern, never concatenated, so a translation can reorder the parts: a tool
tip with keys is `TOOL_TIP_KEYS`, a command listed outside its menu
`COMMAND_IN_CASCADE`. Text from data (a path, file name, user-chosen name or
message) set on a menu item, label, button, tab or tab tooltip goes through
`Mnemonics.literal`, which doubles each `&`; SWT otherwise drops a single `&`
and takes the next character as the mnemonic. `Mnemonics.plain` is the
inverse, for text read back from such a widget, such as an accessible name.
`AboutInfo` collects the version, Java, OS,
toolkit and settings directory for About and Copy Details.

`RecentLog` holds the last 500 log lines, each cut at 2,000 chars, for the
launcher's `RecentHandler`. `appended()` counts every line appended, dropped
lines included; `linesSince(mark)` returns the held lines appended after that
count. `LogFiles` is the debug log file's contract.
`EventLoopWatchdog` reports UI-thread stalls at `-d 2` and above, or with the
debug log file attached at start. `LOGGING` logs a stall at WARN, or at INFO
when its probe was posted before `windowOpened` or a native dialog holds the
UI thread (`inNativeDialog`).

## User guide build

The jar holds `docs/user-guide.md` and `docs/images/guide/*.png` under
`app/guide/` for the guide tab (`UserGuide.text`, `UserGuide.image`), and the
build converts the guide to `app/guide/guide.html` for User Guide in Web
Browser. `src/build/GuideRenderer.java` runs at `generate-resources` with
commonmark and its tables extension, which `maven-dependency-plugin` copies to
`target/guide-tools`, so they stay off every class path.

- Each PNG is embedded as a `data:` URI.
- Each heading gets a plain `HtmlInline` `<a id>` with its GitHub anchor; a
  subclass of `HtmlInline` renders as nothing.
- A link leaving the page, a `#link` naming no heading and an image that is not
  a PNG beside the guide fail the build.
- The page carries the Markdown preview's content security policy
  (`MarkdownPage.POLICY`, repeated in `GuideRenderer.POLICY`, which cannot load
  app classes) as a meta tag before the styles, so raw HTML in the guide loads
  nothing remote; `UserGuidePageTest` fails when the two differ.

## Themes

`ThemeMode` is `ui.theme`: light, dark or system. `ui.editorColors` names an
editor color scheme or a theme file (`Appearance.colors`); `EditorSchemes` holds
each scheme's name, Preferences label and palette, in list order: follow, light,
dark, then the nine `BundledSchemes`. A new scheme is an entry in both.
`ThemeController` resolves the `Palette` through `EditorSchemes.palette`: follow
takes `ui.theme`'s side, system following `ThemeService.systemDark` and its
change events, and an unknown name resolves as follow. It pushes a changed
palette to its `PaletteListener`s, and `themeChanged` when `ui.theme` resolves
to the other side (`dark`), which a fixed scheme leaves out of the palette.

`ThemeService.preferDark` takes `ui.theme`'s side only.
`ThemeController.setEditorColors` changes the palette and never native
controls; under the light or dark scheme a system change moves native controls
and leaves the palette.

`Palette` is the editor color scheme as toolkit-free `Rgb` values: text,
background, selection and selected text, current line, gutter and line numbers,
caret, whitespace marks, the find-match, occurrence and bracket backgrounds, the
overview strip's find and HyperSearch marks, the commented-bookmark mark, the
comparison window's rows (`diffRemoved`, `diffAdded`, `diffChanged`), the
hidden-tab count beside the tab list button (`tabText`), the right margin line
(`rightMargin`), the indent guides (`indentGuide`), the modified-line marks
(`lineAdded`, `lineChanged`, `lineRemoved`), and a `TokenStyle` (color, bold,
italic, underline) for every `TokenRole`. A grammar names token types, never
colors, and `TokenCache` paints each type with the role of the same name, so a
scheme colors every grammar. The light and dark defaults derive from the brand
navy `#1B2E44`, cyan `#56C1F0` and amber `#F3B65B`.

`PaletteTest` holds every scheme to these ratios:

| Colors | On | Ratio |
|---|---|---|
| Text, every token | Background, current line, find match, occurrence, bracket | 4.5 |
| Selected text | Selection, gutter | 4.5 |
| Unselected tab label | Gutter | 4.5 |
| Text | Comparison rows | 4.5 |
| Line numbers | Gutter, background | 4.5 |
| Bookmark mark | Gutter | 3 |
| Caret | Background | 3 |
| Modified-line marks | Background, current line | 3 |

`BundledSchemes` start from published terminal palettes and plain pairs; a
color below its floor moves toward black on a light background or white on a
dark one, only as far as the floor needs. Line numbers in every scheme measure
4.75 or more, a margin over their floor. No palette file is copied.

### Theme files

`ThemeColors` is a theme file, `<settings>/themes/<name>.theme`, of
`light.<color> = #RRGGBB` and `dark.<color> = #RRGGBB` lines;
`docs/user-guide.md` lists the colors.

- A known key with a bad value logs one WARN and keeps the built-in color; any
  other line is ignored.
- A file over 64 KiB, missing or unreadable logs one WARN and sets nothing.
- A token color keeps its role's font style.
- `over` lays the colors on a built-in palette and returns that palette itself
  for a side with no colors, so `Palette.LIGHT` and `Palette.DARK` stay the
  values in use without a file.
- A file is chosen in place of a scheme (`Appearance` holds it with follow), so
  the side applied is the one `ui.theme` resolves to.
- `ThemeColors.list` returns at most 256 names, sorted. It leaves out a name
  over 64 chars, and a file named like a scheme in any case, since
  `ui.editorColors` reads a scheme name as the scheme.

`Gui` reads the chosen file before the Display and resolves the first palette
from both settings, so the first paint has its colors. After that
`WindowSet.loadTheme` reads it on a `qcaret-io-` worker when the chosen file
changes and on each Preferences apply that keeps it, and
`ThemeController.setColors` pushes the palette if it differs; a read that a
newer one replaced is dropped. Choosing a scheme clears the file's colors on the
UI thread before the scheme applies.

## Font discovery

`FontFiles` lists the monospace families for Preferences. `Display.getFontList`
and any measuring GC run only on the UI thread (`Device.checkDevice`), so a
worker reads font files instead, with no toolkit. It opens `.ttf`, `.otf`,
`.ttc` and `.otc` files and reads the `cmap`, `hhea`, `hmtx` and `name` tables.
The check is the same on every platform; only the folders differ:

| Platform | Folders |
|---|---|
| Linux | `~/.fonts`, `$XDG_DATA_HOME/fonts`, `fonts` under each `$XDG_DATA_DIRS` |
| Windows | `%WINDIR%\Fonts`, `%LOCALAPPDATA%\Microsoft\Windows\Fonts` |
| macOS | `/System/Library/Fonts`, `/Library/Fonts`, `~/Library/Fonts` |

A face is monospace when `i`, `W` and `0` have glyphs with one nonzero advance.
`post.isFixedPitch` is not read: Noto Color Emoji sets it with no letters, and
FreeMono and Noto Sans Mono CJK leave it clear. A face whose family differs
from its typographic family (name IDs 1 and 16) is one weight of that family
and is left out. Bitmap and Type 1 fonts are not listed.
