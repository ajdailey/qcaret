# Markdown preview

The Basic and Browser preview panes and their place in a tab, in
`ui.swt.markdown` and `ui.swt` of [qcaret-ui-swt](../README.md). The controller
side (modes, renders, scroll mapping, links, images) is in
[Documents](../../qcaret-app/docs/documents.md#markdown-preview).

## Tab frame

A tab's control is a horizontal `SashForm`, the frame, holding the editors'
`SashForm` and, from the first mode other than Source, a preview pane on their
right: a `BrowserPane` while the content carries HTML, else a `MarkdownPane`.
An editor split stays inside the editors' sash, so the preview stands right of
both views.

`PreviewSlot` is the tab's `MarkdownPreviewView`:

- Source maximizes the editors; Split shows both, at equal weights the first
  time; Preview maximizes the pane and hides the editors. `SashForm` moves a
  control it does not show to a 0 by 0 box off the frame, and GTK 4 still
  paints that box's children over the pane.
- Entering Preview moves the focus from the editors to the pane, and leaving it
  moves the focus to the focused editor. In Preview, focusing a view
  (`EditorView.focus`, as closing the find bar does) or selecting the tab
  focuses the pane, since the hidden editors would take keys unseen.
- A renderer change swaps the panes and keeps the sash position; the
  `MarkdownPane` stays hidden in the frame, a `BrowserPane` is disposed
  ([Browser lifetime](#browser-lifetime)).

`MarkdownSwitch` adds a separator and three radio items, Source, Split and
Preview, at the toolbar's end while the selected tab is a Markdown tab, and
removes them otherwise. A click sends the item it unchecks a `Selection` event
before the clicked item's own, so only the checked item's event runs the command
and syncs the items; a sync on the first event would uncheck the clicked item.

`MarkdownToolItems` comes and goes with the switch: one `SWT.PUSH` item,
Markdown actions, whose icon carries a down arrow in the toolbar's ink
([Toolbar](main-window.md#toolbar)). A click opens a menu of
`MarkdownToolItems.COMMANDS`: Basic and Browser as radio items, Sync Scrolling
and Outline as check items, Export as HTML and Print Rendered Markdown. The
menu is built when it opens, so each item takes its checked and enabled state
from `CommandStates` then. The item is a `ToolMenu`, which names it for
`ToolBarNames` and lets `ToolbarOverflow` list it as a cascade.

## Browser availability

`BrowserPreview.unavailable` is the one check of the Browser renderer:

| Cause | Reason |
|---|---|
| GTK 4 (`BrowserBehavior.unavailable`, `Gtk4BrowserBehavior`) | `MARKDOWN_BROWSER_GTK4`: WebKitGTK does not start under GTK 4 |
| The WebView2 data folder could not be prepared (`BrowserPreview.withoutData`, set by the launcher before the first window) | `MARKDOWN_BROWSER_DATA` |
| A preview's `Browser` failed to create, a call on it threw `SWTException` or `SWTError`, its start or load bound expired, or a browser failure reached the event loop (`MainWindow.failBrowserPreview`) | `MARKDOWN_BROWSER_FAILED` with the error's message, or `MARKDOWN_BROWSER_TIMEOUT` for a bound |

A failure disables the Browser renderer for the rest of the Display's life.
`PreviewSlot` catches it, shows the content in the `MarkdownPane` and calls
`browserFailed`; the controller posts "Browser preview unavailable; showing
Basic" and renders Basic. View > Markdown View > Browser is disabled with the
reason as its tool tip, or in its label on GTK 4, where SWT drops menu tool
tips (`MenuBehavior.label`). For tests, `MainWindow.setPreviewBrowserFactory`
replaces the `BrowserFactory`, and `setPreviewBrowserDispatcher`
the dispatcher that runs the panes' timers and bounds.

## Browser pane

`BrowserPane` shows `MarkdownHtml.page` through `Browser.setText(page, false)`.
The controller builds the page, the fragment inside `MarkdownPage.page` with
the palette's stylesheet, on a worker for each render, theme switch and zoom
change, so the pane's UI-thread work is the `setText` call.

- JavaScript is off, and the page's content security policy, `default-src
  'none'; style-src 'unsafe-inline'; img-src data:`, loads nothing else. Local
  images arrive embedded as `data:` URIs.
- `setText` must pass `trusted` false: with true, SWT on GTK and cocoa loads
  the page with a `file:///` base, which lets it read local files.
- `MarkdownPage.page` renames each `<meta`, `<link` and `<iframe` tag in the
  fragment to `<wbr` (`InertTags`), so a raw-HTML meta refresh does not
  navigate and a `preconnect` or `dns-prefetch` hint does not connect, also
  from a frame's `srcdoc`. The content policy covers none of these. Edge
  requests the target of a canceled navigation, so a clicked link on win32
  reaches its server once from Edge as well as from the system browser.
- Every navigation is canceled except the page load and the pane's own
  `about:blank#id` scroll. `LinkGestures` sends a canceled navigation within
  1 s after a gesture (primary-button release, Enter or Space on the browser)
  to `linkFollowed`, once per gesture, and drops any other. Both are logged at
  debug.
- On win32 (`BrowserBehavior.followUngestured`, `Win32BrowserBehavior`), every
  canceled top-frame navigation goes to `linkFollowed` and is logged as
  followed `with no gesture`: SWT's Edge with JavaScript off reports no mouse
  or key event to the `Browser`, so the gesture rule would drop every link
  click and Enter. The page starts no navigation by itself: JavaScript is off,
  and `InertTags` leaves no meta refresh and no frame.
- A link to a local file carries `qcaret-file:` in place of `file:`
  (`MarkdownLinks.previewFileUrl`), and `linkFollowed` maps it back: WebKitGTK
  cancels a `file:` navigation from the `about:blank` page before `changing`,
  and passes other schemes to it. A link whose URL commonmark's sanitizer
  refuses, such as `javascript:` or `smb:`, has no `href`.
- WebKitGTK loads `about:blank` without a `changing` event, so a raw-HTML link
  to it replaces the page with an empty one. On GTK
  (`BrowserBehavior.pageChanged`, `Gtk3BrowserBehavior`), a `changed` to
  `about:blank` that is not the pane's own load marks the page replaced, and its
  `completed` loads the shown content's page again, once.
- `scrollToLine` maps a rendered line to its source line and the last element
  starting at or above it (`MarkdownHtml.idAt`), and `scrollToAnchor` takes an
  id; both navigate to `about:blank#id` once the page loaded, and a new page
  returns to the last id. Off GTK (`BrowserBehavior.scrollToAnchor`) neither
  scrolls:
  - win32: SWT's Edge writes `setText` content through `document.write`, and an
    anchor link scrolls inside WebView2 without a navigation event.
  - cocoa: SWT's `setUrl` escapes `#` as `%23`, so WebKit loads the URL as
    another page. The pane cancels that form.
- The browser's own scroll is not reported: with JavaScript off the page
  position cannot be read, so Split follows the editor and not the reverse,
  and only while Sync Scrolling is on.
- Each `setText` arms a start bound of 60 s (`LoadBound.START_BOUND_MILLIS`),
  which covers the WebView2 start of a new browser control on win32. The page's
  own navigation (`changing` on `about:blank`) replaces it with a load bound of
  15 s (`LOAD_BOUND_MILLIS`), and `completed` meets either. Expiry takes the
  failure path of a throwing call.
- A failure raised while the pane's own browser call is on the stack runs after
  that call returns, since on cocoa an SWT timer runs inside the nested run loop
  of a native call.

### Browser lifetime

A closed preview's `Browser` is disposed after its first `completed` event or
a bound. When a `BrowserPane`'s root is disposed before that event, its
`Dispose` listener, which runs before the root's children are released, hands
the browser to `BrowserRetirement`:

- The browser moves to a hidden shell from `MainWindow.iconShell`, one per
  Display, that is never opened, so the tab or window closes at once.
- It is disposed after its first `completed` event, or 60 s after the move
  without one (`BrowserRetirement.BOUND_MILLIS`, equal to the start bound).
  The hidden shell is disposed with its last browser.
- Quit calls `BrowserPreview.awaitClosedBrowsers` before disposing the
  Display: it dispatches events until no browser is held, so quit waits at most
  the bound after the last window closes.
- A pane closed by the Display's own dispose, as after a quit that threw,
  disposes its browser at once.

SWT's Edge creates the WebView2 controller after the `Browser` constructor
returns and adds the listener that closes it once the controller exists. A
dispose before then can hang the UI thread in `DestroyWindow`. The rule applies
on every platform.

| Platform | Engine | `setText(page, false)` base | `file:` image from the page |
|---|---|---|---|
| GTK 3 | WebKitGTK 4.1 | `about:blank` | Not loaded, with or without the policy |
| cocoa | WebKit | `about:blank`; SWT ignores `file:` navigations from untrusted text | Loaded without the policy, blocked by it |
| win32 | WebView2 | A temporary `file:` page written with `document.write` | Loaded without the policy, blocked by it |

## Pane

`MarkdownPane` is a read-only, wrapping `StyledText` with a notice row above it
for the size notice and its Render button. The `StyledText` holds the display
text of a `MarkdownDisplayMap` ([Tables](#tables)). The text's `GridData` has
zero width and height hints, so a layout gives it the space left and never
calls its `computeSize`, which measures every line of a wrapping `StyledText`;
without the hints a renderer switch held the UI thread for seconds at 1 MiB.
Nothing is styled ahead of painting:

| Listener | Class | Per painted line |
|---|---|---|
| `LineStyleListener` | `MarkdownStyler` | Fonts and colors from `MarkdownSpans`; code lines in the monospace family with token colors and the code padding as indent; a wrapped line's indent under its own text; quote and list indent with bullet, number or checkbox; the bold header row and a laid-out table row's indent and tab stops; glyph metrics for image chars and padding chars |
| `LineBackgroundListener` | `MarkdownStyler` | The code shade on code and front matter lines and on a laid-out table's header row |
| `PaintObjectListener` | `MarkdownPainter` | An image, or a box with the file name for one that did not decode |
| `Paint` | `MarkdownPainter` | Code block boxes, quote bars (an alert's in its kind's color), rules, the line under level 1 and 2 headings, table borders; the pane background over the header row's shade outside the table |

UI-thread work per new render is the separator spacing and display map
(`BlockSpacing.of`, `MarkdownDisplayMap`, one pass over the text each), the
table keys, the text change (`TextDelta`), the scroll restore and styling of
the lines in view. The wrapping `StyledText` measures a line's height once, and
both ways of changing its text measure lines:

| Call | Lines measured |
|---|---|
| `setText`, then the scroll restore | Every line above the top line |
| One `replaceTextRange` of the span between the common prefix and suffix | The lines between the top line and the far end of the span; the rest keep their height |

`TextDelta` takes the call that measures fewer; a first show from an empty pane
is a `setText`. Table layout runs in its own turns ([Tables](#tables)).

After a replace the pane restyles the lines in view with `redrawRange`, since a
span change can restyle text the replace kept. After a `setText` it does not,
because `redrawRange` would measure each line in view a second time. Do not
split a first show into the lines in view and a later append: the append costs
more than the `setText` it replaces.

The pane reports a new top line from `Paint` as a rendered line;
`scrollToLine` and `selectRendered` record the line they leave at the top, so
the controller's own scroll, and a table layout that keeps the top line, is not
reported back. Sync Scrolling (`markdown.syncScroll`) is the controller's rule
([Documents](../../qcaret-app/docs/documents.md#markdown-preview)).
`selectRendered` (a find match in Preview) sets the selection, which scrolls it
into view, and leaves the focus where it is; the `BrowserPane` has no selection
and only scrolls.

The text has 24 px side margins (`SIDE_MARGIN`), 2 px between lines
(`LINE_SPACING`), an 8 px bottom margin and no top margin: `getTopIndex`
returns the first fully visible line, and a line scrolled under a top margin
would read as the next one. Space between blocks is in the separator lines
([Block spacing](#block-spacing)), so it adds no line and moves no line index.

The `StyledText` binds `SWT.MOD1 | 'a'` (Ctrl+A, Cmd+A on macOS) to
`ST.SELECT_ALL`, and its `VerifyKey` listener runs `MarkdownPane.copy` for
each key bound to `ST.COPY`. The context menu holds Copy and Select All; on
macOS VoiceOver's VO+Shift+M opens it below the caret
(`AccessibleLabels.openMenuOnAction`, see
[Keyboard context menus](main-window.md#keyboard-context-menus)). The editor's
Select All is an editor-scope `Keymap` binding, not a menu accelerator or
window key, so in Split the key selects only the focused side.

`MarkdownFonts` (body, bold, italic, six heading sizes, a smaller size for
subscript and superscript, and the editor font's family for code, all scaled by
the zoom) belongs to the pane and is disposed with it. `setPalette` recolors in
place on a theme switch.

## Block spacing

`BlockSpacing` (`app.editor`) gives an empty separator line between two blocks
extra pixels; `MarkdownDisplayMap` shows each such line as one zero-width
`TableWrap.PAD`, and `PadGlyphs` sets that char's glyph metrics to the body
font's ascent and descent plus the extra pixels. A block with no separator
beside it, such as a code block on the first line or inside a tight list item,
gets no space on that side.

| Separator | Pixels added |
|---|---|
| Before a heading | 4 at the bottom |
| After a level 1 or 2 heading | 6 at the top; the heading's rule is drawn below them |
| Before and after a code block | 8 at the bottom and at the top, inside the box |

`MarkdownPainter` draws a code block as a box from the line's text start into
the right margin by the code padding, at most half the margin, since code wraps
at the right margin. The box encloses every visual row of a wrapped code line,
the document's last line included: that line's height is
`getLinePixel(lineCount)` less its line spacing, since `getLineHeight(offset)`
gives one visual row.

Code lines are indented by the code padding, 12 px scaled by the zoom. A
wrapped code line's continuation adds the width of the line's leading spaces
and tabs (`CodeIndent`), so it starts under the line's own text. The display
text shows a code line's leading spaces as no-break spaces
(`MarkdownDisplayMap.INDENT`; Copy gives the rendered spaces), since the widget
breaks after a space and a long first word would leave the indent alone on a
visual line. A leading tab still breaks there, and so does the indent on macOS.

Do not use `StyledText.setLineSpacingProvider` for block spacing: SWT resets the
cache of each line whose spacing differs and redraws the whole widget.

## Zoom

`MarkdownPane.setZoom` takes `markdown.previewZoom` in percent; `PreviewSlot`
passes it to a pane created later. The pane:

1. Builds `MarkdownFonts` again at the size and gives the widget the body font.
   A line is never shorter than the widget font's height, so a smaller body font
   alone would keep the old line height.
2. Calls `TableColumns.fontsChanged`, which drops every table's cached cell
   and word widths, then `TableColumns.reset` with the content and map shown,
   so each table is measured in the new fonts and laid out again.
3. Scrolls the top rendered line back to the top, then disposes the replaced
   fonts.

The table cell padding, the row padding and the code padding scale by the zoom
(`MarkdownFonts.scaled`). Images keep their size. Print builds its own fonts and
does not zoom.

The Browser pane's page carries the size in its stylesheet:
`MarkdownPage.stylesheet` scales every pixel length, and heading and code sizes
follow the body font in `em` and percent. `PreviewWheel` sends a wheel turn with
Ctrl (Command on macOS) over the text or the browser control to
`ApplicationController.wheelZoom`; whether a `Browser` reports the wheel on each
platform is not checked.

## Tables

`MarkdownDisplayMap` (`app.editor`) is the text the pane shows: the render's
text with each laid-out table row replaced by its display lines and each padded
separator holding one `TableWrap.PAD`. It maps offsets and lines both ways; a
display char a row adds (a tab, a line break, the padding char) maps to the
rendered offset after the piece before it. The controller sees rendered offsets
and lines only, and every widget offset or line crosses the map:

| Call site | Map |
|---|---|
| `MarkdownStyler.style`, `background` | Display line to rendered line; each display piece takes its rendered chars' styles, shifted to display offsets |
| `MarkdownPainter.paint` | Rendered lines of code blocks, quotes, rules, headings and table rows to display lines |
| `MarkdownPainter.paintObject`, click, link cursor | Display offset to rendered offset |
| Copy, from its keys and the context menu | The selection to the rendered range from its first to its last copied char; a control char copies as its `<XX>` text |
| `selectRendered`, `showImage` | Rendered offsets to display offsets; a match across a cell's break selects its part before the break (`displayRange`) |
| `scrollToLine`; the top line `previewScrolled` reports | Rendered line to its first display line, and back |

### Layout steps

`TableColumns` lays out each table in UI turns of at most 200 cells and 8 ms
(`CELLS_PER_TURN`, `TableTurns.TURN_MILLIS`), tables in view first;
`TableTurns` schedules the turns and holds the waiting tables.

1. `MarkdownTableLayout` measures each cell through `SpanWidths`, each span in
   the font `MarkdownStyler` draws it with (code and kbd monospace, bold,
   italic).
2. A table wider than the pane's text width less its quote and list indent has
   its words and the spaces between them measured (`TableWords`) and is fitted
   with `MarkdownTableLayout.fit(words, width, floor, leastPadding)`, the
   first of these that fits:

   | Step | Columns | Padding |
   |---|---|---|
   | 1 | Measured widths, no cell wraps | Narrowed, down to 3 px |
   | 2 | Each its widest word, the rest shared by how far its widest cell exceeds that word | 13 px, then narrowed down to 3 px |
   | 3 | A column whose widest word fits under a common width keeps it; the others take that width, no less than the floor (the wider of `W` and `M` in the header's bold font) | 3 px |
   | 4 | The common width below the floor; a glyph can be wider than its column | Narrowed to 0 first |

   The fitted table is never wider than the pane. The pane does not use step 4:
   when the columns at the floor are wider than the pane with no padding
   (`MarkdownTableLayout.belowFloor`), the table shows as one line,
   `UiText.MARKDOWN_TABLE_TOO_WIDE`. The display map maps every row to that
   line (`TableWrap.notice`), so Sync Scrolling, Outline go-to and Find land on
   it. Copy of the notice alone copies nothing. Print lays out tables to its own
   page width and never shows the notice.
3. `TableWrap` breaks a cell wider than its column at its spaces, and a word
   wider than its column after the longest part that fits, and gives a row as
   many display lines as its tallest cell. Display line `j` holds each cell's
   `j`th segment, tab-separated, with the indent and tab stops that start each
   segment in its column (`TableRowStyle`). `RowSteps` replaces the table's
   lines in the map and the widget through `replaceTextRange`, as many rows per
   step as the last step's rate fits in 4 ms.

### Deferred and repeated layout

A table starting more than one view height below the lines in view, or above
them and never laid out, is measured but waits for the fit and the wrap. Each
paint passes the lines in view to `TableTurns.setView`, which queues the waiting
tables near them. Outline go-to, Sync Scrolling and Find move the view first,
and the layout that follows keeps the top line and the selection.

A width change refits each measured table from its cached widths and lays out
again the tables whose column edges change. A new render keeps the layout and
rows of a table whose text, spans and alignments equal one shown before. Across
a layout the top line keeps its rendered line and its pixel offset, and the
selection its rendered text. The offset is restored after each replace, since on
GTK 4 a replace below the top line moves the view a few pixels without changing
the top index.

Do not show the rows with `setText`: it drops every line height, and the widget
then measures the whole text again in its idle steps. `replaceTextRange` lays
out the new rows and the unmeasured lines between the top line and them.

`MarkdownDisplayMap.replace` edits the display text in place and copies only
the row index, so a step does not copy the whole display text.

### Row geometry

A display line wider than the pane wraps in the widget onto two visual lines, so
the fit keeps the table inside the pane. A row's first and last display lines
end with a zero-width space, `TableWrap.PAD`, whose glyph metrics (`PadGlyphs`)
add the row padding. It must end the line: at a line's start it moves the tab
after it off its stop (GTK 3). Borders follow the display lines' pixel
positions.

## Images

`SwtImageDecoder` decodes on the controller's worker with `ImageLoader`, first
frame only, and scales with `ImageData.scaledTo` to the requested size, no
wider than the pane's text area when the decoder was made. `PaneImages` creates
each `Image` on the UI thread when it arrives and disposes all of them on new
content and with the pane; a result for a request of earlier content is
dropped. A resize to a text area wider than the last decoder's width calls
`MarkdownPreviewInput.paneWidened`, so images decoded before the pane was laid
out, at 1 px, decode again at its width.

## Outline

A heading chosen in the [Outline dock](dialogs-and-docks.md#outline-dock)
scrolls the shown pane through `scrollToLine`; the go-to is in
[Documents](../../qcaret-app/docs/documents.md#outline).

## Printing

File > Print Rendered Markdown prints Basic's styles and table layout without
block spacing or code boxes. `MarkdownStyler.apply` maps a span's bits to a
`TextStyle` for both the pane's `StyleRange` and the printer's `TextLayout`, so
a style change reaches both. The printing classes are in
[Printing](printing.md#rendered-markdown).
