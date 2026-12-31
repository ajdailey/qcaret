# Help, themes and fonts

The Help commands, the user guide build, UI text and logs (`app.controller`,
`app.about`, `app.i18n`, `app.log`), and themes and font discovery
(`app.theme`), of [qcaret-app](../README.md).

## Help commands

`HelpController` runs the Help commands; `TipOfTheDay` runs Tip of the Day. A
result that arrives after the window began closing is dropped. Its launches of
a file, folder or address go through `LaunchCursor` ([Busy
cursor](views-and-commands.md#busy-cursor)).

| Item | Behavior |
|---|---|
| Keyboard Shortcuts | Opens the view's filtered table of the `Keymap` |
| Command-Line Options | Shows the usage text |
| User Guide | Opens or selects the window's guide tab (`GuideTab`, [User guide tab](documents.md#user-guide-tab)) |
| User Guide in Web Browser | Copies the guide page to `<settings>/cache/guide.html` on a worker, replacing a symbolic link at that name (`AtomicFiles.writeReplacingLink`), and opens it (below) |
| Tip of the Day | Opens one modeless dialog per window, or raises it (below) |
| Show Log | Shows the `RecentLog` lines and clears the status-bar marker, which a WARN or ERROR line on any thread sets through one posted task at a time |
| Debug Log File | Attaches or detaches the log file on a worker and saves `log.debugFile`; its check follows `LogFiles.attached` |
| Open Log Folder, Open Settings Folder | Create the folder owner-only when missing; a folder another account owns or can write shows `NOTICE_FOLDER_FAILED` with the reason, unless the launch accepted it ([Settings file](settings.md#settings-file)) |
| Report an Issue | Collects the About details on a worker, puts them on the clipboard and opens `AboutInfo.ISSUES_URL` through `MainView.launchUrl` |
| Check for Updates | Opens `AboutInfo.RELEASES_URL` through `MainView.launchUrl`, with `NOTICE_LAUNCH_FAILED` when no application takes it |
| About, Licenses | Read on workers; `showLicenses` shows `LICENSE`, `NOTICE` and `THIRD-PARTY.txt` from the jar through `MainView.showText` |

QCaret opens a web address only for Report an Issue, Check for Updates, the
project link in About and a Markdown preview's web link, which asks first. It
makes no connection itself.

User Guide in Web Browser passes the copied page to `showGuideElsewhere`: the
system's HTML application opens it, else a notice names the file. No guide path
creates a `Browser`. WebKitGTK, which the Markdown Browser renderer starts,
writes `~/.cache/QCaret` and `~/.local/share/QCaret` outside the settings
directory. Do not move them through `XDG_CACHE_HOME` and `XDG_DATA_HOME`: set
before the Display, that hides `~/.local/share/fonts` and passes to launched
programs; set later, it moves nothing because GLib caches both. The shader
caches do move ([Directory contents](settings.md#directory-contents)): only the
graphics drivers read their variables.

`TipList` holds the tips. Each tip shown saves `help.nextTip`, wrapping, so the
next show in any window continues the list. With `help.tipsOnStartup` on, the
dialog opens after the session restore once `RecoveryController.afterOffer`
reports the recovery offer ended, and waits while `MainView.promptShown`
reports a modal dialog in any window. A launch handed to a running instance
shows no tip.

## View settings from the controller

- A theme change pushes the palette and passes the resolved side to
  `ThemeService.preferDark`, which the toolkit's `ThemeFollow` applies: GTK
  restyles the controls in place, cocoa sets the application appearance, and
  win32 rebuilds each main window, moving its tabs through
  `DocumentController.stageViews` and `rebindViews`
  ([Theme rebuild](../../qcaret-ui-swt/docs/theme-rebuild.md)).
- Zoom In, Zoom Out and Reset Zoom (`ZoomCommands`) act on the Markdown preview
  while `MainView.previewFocused` holds, else on the editor font. `PaneFocus`
  records whether an editor or a preview had the focus last; focus in the find
  bar, the toolbar or a dialog leaves the record.
- On the editor (`EditorZoom`) Zoom In and Zoom Out step `editor.fontZoom` one
  point from the size drawn, from 4 to 72; a step back to `editor.fontSize`, or
  to the platform size when that is 0, stores 0. Reset Zoom sets it to 0, the
  Preferences size.
- On the preview they step `markdown.previewZoom` 10 percent, from 50 to 300,
  and Reset Zoom sets 100; the previews draw again at that size
  ([Documents](documents.md#markdown-preview)).
- A wheel turn with Ctrl (Command on macOS) zooms the pane under the pointer,
  whatever has the focus: `EditorPane` and `PreviewWheel` call
  `ApplicationController.wheelZoom` with the pane's kind.
- `PreferencesInput.loadChoices` lists the theme files and the monospace
  families on a `qcaret-io-` worker.

## UI text, About and logs

`UiText` names every string the UI shows; the English bundle
`messages.properties` holds them, and `ArchitectureTest.everyUiTextIsUsed` in
`qcaret-launcher` fails on a constant nothing reads. Text built from parts is
one pattern, never concatenated, so a translation can reorder the parts: a tool
tip with keys is `TOOL_TIP_KEYS`, a command listed outside its menu
`COMMAND_IN_CASCADE`. Text from data (a path, file name, user-chosen name or
message) set on a menu item, label, button, tab or tab tooltip goes through
`Mnemonics.literal`. It doubles each `&`, which SWT otherwise drops, taking the
next character as the mnemonic, and writes out each bidirectional control, so a
name cannot reorder the text after it. `Mnemonics.plain` turns such a widget's
text back, for an accessible name.

`RecentLog` holds the last 500 log lines, each cut at 2,000 chars, for the
launcher's `RecentHandler`. `LogFiles` is the debug log file's contract.
`EventLoopWatchdog` reports UI-thread stalls at `-d 2` and above, or with the
debug log file attached at start. `LOGGING` logs a stall at WARN, or at INFO
when its probe was posted before `windowOpened` or a native dialog holds the UI
thread (`inNativeDialog`).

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

`Palette` is the editor color scheme as toolkit-free `Rgb` values, with a
`TokenStyle` (color, bold, italic, underline) for every `TokenRole`. A grammar
names token types, never colors, and `TokenCache` paints each type with the
role of the same name, so a scheme colors every grammar.

`PaletteTest` holds every scheme to a contrast ratio of 4.5 for text, tokens,
selected text, line numbers and tab labels, and of 3 for the caret, the
bookmark mark and the modified-line marks, on the backgrounds it lists.

`BundledSchemes` start from published terminal palettes and plain pairs. No
palette file is copied.

### Theme files

`ThemeColors` is a theme file, `<settings>/themes/<name>.theme`, of
`light.<color> = #RRGGBB` and `dark.<color> = #RRGGBB` lines;
`docs/user-guide.md` lists the colors.

- A known key with a bad value logs one WARN and keeps the built-in color; any
  other line is ignored.
- A file over 64 KiB, missing or unreadable logs one WARN and sets nothing.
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
worker reads font files instead, with no toolkit. The check is the same on
every platform; only the folders (`OsTraits.fontDirectories`) differ.

A face is monospace when `i`, `W` and `0` have glyphs with one nonzero advance.
Bitmap and Type 1 fonts are not listed.
