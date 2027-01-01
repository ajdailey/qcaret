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
  time; Preview maximizes the pane and hides the editors.
- Entering Preview moves the focus from the editors to the pane, and leaving it
  moves the focus to the focused editor. In Preview, focusing a view
  (`EditorView.focus`, as closing the find bar does) or selecting the tab
  focuses the pane, since the hidden editors would take keys unseen.
- A renderer change swaps the panes and keeps the sash position; the
  `MarkdownPane` stays hidden in the frame, a `BrowserPane` is disposed
  ([Browser lifetime](#browser-lifetime)).

`MarkdownSwitch` adds a separator and three radio items, Source, Split and
Preview, at the toolbar's end while the selected tab is a Markdown tab, and
removes them otherwise.

`MarkdownToolItems` comes and goes with the switch: one `SWT.PUSH` item,
Markdown actions, whose click opens a menu of `MarkdownToolItems.COMMANDS`:
Basic and Browser, Sync Scrolling and Outline, Export as HTML and Print
Rendered Markdown.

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
- On cocoa, SWT's WebKit unpacks images in QCaret's own process. An image file is
  embedded only when `Picture` reads its size, up to 268 megapixels a page
  (`PagePictures` in qcaret-app). An SVG is not checked, nor is a `data:` image in
  the document's own HTML.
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
- No engine window opens (`NewWindowRefusal`): SWT's Edge would open a WebView2
  window that no `LocationListener` sees. SWT does not give the requested
  address, so a Ctrl, Shift or middle click for a new window opens nothing. The
  preview's page has no `target`, `formtarget` or `download` attribute
  (`SameFrameLinks`), so a plain click on such a link follows it as any other.
- The engine's own context menu stays, for its Copy. SWT can stop the whole menu
  (`SWT.MenuDetect`), not one item: its download items connect without a prompt.
- On win32 (`BrowserBehavior.followUngestured`, `Win32BrowserBehavior`), every
  canceled top-frame navigation goes to `linkFollowed` and is logged as
  followed `with no gesture`: SWT's Edge with JavaScript off reports no mouse
  event to the `Browser`, and only the keys WebView2 calls accelerators, so the
  gesture rule would drop every link click. The page starts no navigation by
  itself: JavaScript is off, and `InertTags` leaves no meta refresh and no
  frame.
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
- `scrollToLine` maps a rendered line to the last element starting at or above
  its source line (`MarkdownHtml.idAt`), and `scrollToAnchor` takes an id; both
  navigate to `about:blank#id` once the page loaded, and a new page returns to
  the last id. On win32 and cocoa (`BrowserBehavior.scrollToAnchor`) neither
  scrolls.
- The browser's own scroll is not reported: with JavaScript off the page
  position cannot be read, so Split follows the editor and not the reverse,
  and only while Sync Scrolling is on.
- Each `setText` arms a start bound of 60 s (`LoadBound.START_BOUND_MILLIS`),
  which covers the WebView2 start of a new browser control on win32. The page's
  own navigation (`changing` on `about:blank`) replaces it with a load bound of
  15 s (`LOAD_BOUND_MILLIS`), and `completed` meets either. Expiry takes the
  failure path of a throwing call.

| Platform | Engine | `setText(page, false)` base | `file:` image from the page |
|---|---|---|---|
| GTK 3 | WebKitGTK 4.1 | `about:blank` | Not loaded, with or without the policy |
| cocoa | WebKit | `about:blank`; SWT ignores `file:` navigations from untrusted text | Loaded without the policy, blocked by it |
| win32 | WebView2 | A temporary `file:` page written with `document.write` | Loaded without the policy, blocked by it |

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

## Pane

`MarkdownPane` is a read-only, wrapping `StyledText` with a notice row above it
for the size notice and its Render button. The `StyledText` holds the display
text of a `MarkdownDisplayMap` ([Tables](#tables)). `MarkdownStyler` styles and
shades each line as it paints, and `MarkdownPainter` paints images, code block
boxes, quote bars, rules and table borders. Nothing is styled ahead of
painting, so that work follows the lines in view, not the document.

A new render changes the text through `TextDelta`, by the call that measures
fewer lines: `setText`, or one `replaceTextRange` of the span that differs. Do
not split a first show into the lines in view and a later append: the append
costs more than the `setText` it replaces.

The pane reports a new top line from `Paint` as a rendered line;
`scrollToLine` and `selectRendered` record the line they leave at the top, so
the controller's own scroll, and a table layout that keeps the top line, is not
reported back. Sync Scrolling (`markdown.syncScroll`) is the controller's rule
([Documents](../../qcaret-app/docs/documents.md#markdown-preview)).
`selectRendered` (a find match in Preview) sets the selection, which scrolls it
into view, and leaves the focus where it is; the `BrowserPane` has no selection
and only scrolls.

The pane handles Ctrl+A (Cmd+A on macOS) and the copy keys itself. The editor's
Select All is an editor-scope `Keymap` binding, not a menu accelerator or
window key, so in Split the key selects only the focused side. The context menu
holds Copy and Select All; on macOS VoiceOver's VO+Shift+M opens it below the
caret ([Keyboard context menus](main-window.md#keyboard-context-menus)).

`MarkdownFonts` belongs to the pane and is disposed with it. `setPalette`
recolors in place on a theme switch.

## Block spacing

`BlockSpacing` (`app.editor`) gives an empty separator line beside a heading or
code block extra pixels: `MarkdownDisplayMap` shows the line as one zero-width
`TableWrap.PAD`, whose glyph metrics `PadGlyphs` sets. The space adds no line
and moves no line index. A block with no separator beside it, such as a code
block on the first line, gets no space on that side.

A wrapped code line continues under the line's own text (`CodeIndent`), and its
leading spaces show as no-break spaces (`MarkdownDisplayMap.INDENT`; Copy gives
the rendered spaces). A leading tab can still stand alone on a visual line, and
on macOS so can the spaces.

Do not use `StyledText.setLineSpacingProvider` for block spacing: SWT resets the
cache of each line whose spacing differs and redraws the whole widget.

## Zoom

`MarkdownPane.setZoom` takes `markdown.previewZoom` in percent; `PreviewSlot`
passes it to a pane created later. The pane builds its fonts again, measures
and lays out every table again, and scrolls the top rendered line back to the
top. The widget must take the body font: a line is never shorter than the
widget font's height. Images keep their size. Print builds its own fonts and
does not zoom.

The Browser pane's page carries the size in its stylesheet:
`MarkdownPage.stylesheet` scales every pixel length. `PreviewWheel` sends a
wheel turn with Ctrl (Command on macOS) over the text or the browser control to
`ApplicationController.wheelZoom`; whether a `Browser` reports the wheel on
each platform is not checked.

## Tables

`MarkdownDisplayMap` (`app.editor`) is the text the pane shows: the render's
text with each laid-out table row replaced by its display lines and each padded
separator holding one `TableWrap.PAD`. The controller sees rendered offsets and
lines only. Every widget offset or line must cross the map, in styling,
painting, clicks, Copy, Find selection and scrolling.

### Layout steps

`TableColumns` lays out each table in UI turns of at most 200 cells and 8 ms
(`CELLS_PER_TURN`, `TableTurns.TURN_MILLIS`), tables in view first:

1. `MarkdownTableLayout` measures each cell in the fonts `MarkdownStyler` draws
   it with.
2. A table wider than the pane's text width less its indent is fitted to it
   (`MarkdownTableLayout.fit`): the cell padding narrows first, then cells wrap
   at their spaces, then a word wider than its column breaks. The fitted table
   is never wider than the pane.
3. `TableWrap` lays out the rows and `RowSteps` shows them through
   `replaceTextRange`.

A column is at least as wide as the wider of `W` and `M` in the header's bold
font, or as its widest word where that is narrower. When such columns are wider
than the pane with no padding (`MarkdownTableLayout.belowFloor`), the table
shows as one line, `UiText.MARKDOWN_TABLE_TOO_WIDE`; Sync Scrolling, Outline
go-to and Find land on it. Print lays out tables to its own page width and
never shows the notice.

### Deferred and repeated layout

A table starting more than one view height below the lines in view, or above
them and never laid out, is measured but waits for its layout until the view
comes near (`TableTurns.setView`). A width change lays out again the tables
whose column edges change, and a new render keeps the rows of a table equal to
one shown before. Across a layout the top line keeps its rendered line and its
pixel offset, and the selection its rendered text.

Do not show the rows with `setText`: it drops every line height, and the widget
then measures the whole text again in its idle steps. `replaceTextRange` lays
out the new rows and the unmeasured lines between the top line and them.

### Row geometry

A row's first and last display lines end with a zero-width space,
`TableWrap.PAD`, whose glyph metrics (`PadGlyphs`) add the row padding. It must
end the line: at a line's start it moves the tab after it off its stop (GTK 3).

## Images

`SwtImageDecoder` decodes on the controller's worker through `Pictures`, first
frame only, and scales with `ImageData.scaledTo` to the requested size, no
wider than the pane's text area when the decoder was made. `PaneImages` creates
each `Image` on the UI thread when it arrives and disposes all of them on new
content and with the pane; a result for a request of earlier content is
dropped. A resize to a text area wider than the last decoder's width calls
`MarkdownPreviewInput.paneWidened`, so images decoded before the pane was laid
out, at 1 px, decode again at its width.

A file of some kilobytes can unpack to gigabytes. Decode a file of the user's
only through `Pictures`:

- Core `Picture` reads the size from the file's header (PNG, JPEG, GIF, BMP,
  TIFF, WebP, ICO) and looks at no more than 1 MiB of it, whatever it claims. A
  file it cannot read or finds unusual shows as a placeholder, also one of more
  than 134 megapixels or whose header claims more data than the file has, which
  SWT would allocate.
- `Pictures` reserves the heap of the decode and the scaled copy from the
  `MemoryBudget`, behind `PictureMemory`, while it runs; a picture the budget
  cannot hold shows as a placeholder. `Picture` holds the bytes per pixel, measured with SWT 3.136:
  measure them again on an SWT upgrade.
- The toolkit gets one picture of a file: `Picture` cuts a GIF after its first
  frame, unlinks a TIFF's further pages, and makes a file of an animated WebP's
  first frame or an ICO's largest picture. SWT reads WebP on Linux alone, through
  gdk-pixbuf's loader where one is installed.
- A file is refused when a picture in an ICO is larger than its directory entry
  says, or an animated WebP's first frame passes the canvas.
- A JPEG of more than 20 scans is refused, since a decode goes over all pixels
  for each. Counting them looks once at the coded data, beside the 1 MiB.
- `MarkdownImages` shows at most a quarter of the budget in one pane.
- `Pictures.fit` keeps both sides to 32,767 pixels, since cairo takes no longer
  one. An image the toolkit still refuses shows as a placeholder (`PaneImages`).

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
