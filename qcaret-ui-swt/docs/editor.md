# Editor pane

`EditorPane` and its parts in `ui.swt.editor` of [qcaret-ui-swt](../README.md):
the content adapter, key and mouse input, the gutter, carets, line styles, the
overview strip and the scroll bar.

`EditorPane` is one editor: a `StyledText` over a `ContentAdapter`, the
`StyledTextContent` that serves the display rows of the document's
`DisplayProjection`, then the `OverviewStrip` and a `Slider` as the vertical
scroll bar, in one composite (`control()`). The model is the only authority.

## Content adapter

`ContentAdapter` turns each projection change into one `textChanging` and
`textChanged` pair, so the widget never re-reads the whole text after an edit.
It sends no `textSet`; a loaded document gets a new adapter, read in
`setContent`. `setText` goes to the controller as an edit.

`getLine`, which the widget lays out and paints, gives each row through
`ControlChars.shown`: every control char is U+FFFC, which no toolkit treats as
a line break ([Control chars](#control-chars)). `getTextRange`, which drag and
drop and accessibility read, gives the original chars. `StyledText` builds
every clipboard format from `getLine`, so `OriginalCopy` writes the GTK
selection clipboard again after the widget's own write, with `getLine` giving
the original rows for the length of that copy. The editor's Copy and Cut are
the controller's.

`StyledText` reads the replaced and inserted text through `getTextRange` for
its accessible text event: on Windows on every change, on GTK once an
accessibility client has created the widget's accessible object (read in SWT
3.135). A Fold All or Sort Lines over a large document therefore copies the
whole display text on the UI thread, at the cost of
`DisplayProjection.textRange`.

Between `textChanging` and `textChanged` the selections hold the new offsets
while the projection still serves the old text. On win32 `StyledText` scrolls
inside `textChanging` and paints at once (`RedrawWindow`), so `EditorPane`
skips the current-line background and its `Paint` overlays during a change and
redraws after it; reading the new caret against the old text throws
`IndexOutOfBoundsException`.

### Input method composition

A `replaceTextRange` from the widget, which it calls only for input method
composition text, goes to `EditorInput.preeditFromView`, outside undo. SWT
sends `ImeComposition` on the `IME` widget, and its `StyledText` listener
removes the composition at a commit; the committed chars then arrive as key
events, one per UTF-16 unit (measured on GTK 3 under IBus; read in SWT 3.135
for win32 and cocoa).

- That listener also collapses the widget's selection, so `EditorPane` ignores
  widget caret reports until its own `IME` listener runs, and puts the model's
  selection back once no composition shows.
- A display change reports whole rows, and `StyledText.handleTextChanged` reads
  a change that starts before the composition as text that moved it, so after
  each `replaceTextRange` the pane sets `IME.setCompositionOffset` from the
  model. Without that, a composition past column 0 moves off its offset, and at
  the document's end `showCaret` throws.

The events IBus sends are in [TESTING.md](../TESTING.md#ibus-test).

## Keys

A `VerifyKey` listener converts each key with `SwtKeys.stroke`, runs the
`Keymap`'s editor binding through `EditorInput.execute`, types printable chars
and Tab, and consumes both. Ctrl+Alt (AltGr) and, on macOS, Option produce
typed chars. Insert alone is consumed, so the widget never enters overwrite
mode. Any edit the widget still makes (word delete, middle-click paste, drag
and drop) arrives as `Verify`, is canceled, and goes to
`EditorInput.replaceFromView`; the controller applies it inside the listener,
before `modifyContent` returns.

`StyledText.handleTraverse` traverses focus on Tab with any modifier held,
before the `VerifyKey` listener runs. `TabTraversal`, a `Traverse` listener,
cancels a Tab traversal whose stroke has an editor binding, so Tab and
Shift+Tab (Insert Tab, Outdent) stay in the editor and a rebound stroke follows
the keymap. Ctrl+Tab and Ctrl+Shift+Tab have no editor binding and move focus
out of the editor. Every editor view, split views included, is an
`EditorPane`; the comparison window and the replace preview are read-only
`StyledText`s without the editor keymap.

## Carets and selections

Caret moves are editor bindings, run by the controller at every caret. A plain
click and drag move the widget's caret natively, and each move goes to the
model. The widget holds only the model's primary selection, set again after
every model change and every display change. `EditorPane` ignores caret moves
the widget makes while it applies a change, and a widget report of that
primary (after a resize, say) unless it follows a plain click.

A drag or Shift+click fires `caretMoved` at the new offset before the widget
extends the selection. `EditorPane` skips a report of a non-empty range with
the caret at neither end, or of the model's primary range with only the caret
moved; the widget's `Selection` event that follows reports the extended range.
Sent to the model, the intermediate state would return through
`setSelectionRange` and move the anchor to the wrong end of an upward drag
(`MouseSelectionSurfaceTest`).

### Redraw hold

`EditorPane.holdRedraw(true)` puts the widget under `setRedraw(false)` and
skips the selection sync, `showCaret` and the highlight redraws, recording
which it skipped (`RedrawHold`); text changes still reach the widget. The
release runs each skipped kind once. A macro run holds its view, because each
`StyledText.redraw()` recomputes the text layouts of every visible line even
under `setRedraw(false)`: a typing macro run 1,000 times took 27.6 s without
the hold and 3.2 s with it (`MacroPlaybackProbe`, GTK 3).

`EditorPane.afterPaint` posts a task for the turn after the widget's next
`SWT.Paint`, or after a timeout when it does not paint (`PaintWait`); a macro
run waits on it after each refresh release.

### Mouse gestures

`EditorGestures`, a Display filter, takes the editor's mouse gestures before
the widget sees them (the widget's own Alt+click adds a native selection):

- Alt+drag, and Ctrl+Alt+drag where the window manager takes Alt+drag, select a
  block; Alt+Shift+click and drag extend it; in column selection mode a plain
  drag selects a block.
- Mod+click adds a caret or removes the one clicked, and a drag from that press
  adds a selection to the existing ones (`addSelectionFromView`) once the
  pointer leaves the pressed offset.
- The press fixes the block's anchor as a line and column, so a horizontal
  scroll during the drag keeps the anchor.
- A block or Mod+drag held outside the text area extends toward the pointer
  every 50 ms from a `UiDispatcher.timerExec` timer, and the controller scrolls
  to the caret. Release, focus loss and dispose cancel the timer
  (`cancelTimer`).
- A click in the fold marker column sends `toggleFoldFromView`, so the widget's
  caret stays.

### Column layout

`EditorLayout` is the pane's `ViewLayout`. A printable ASCII row without tabs
maps x to a column at the font's fractional advance from the row's left edge,
while the row's measured width stays within half a column of that advance; any
other row uses the widget's measured glyph positions. A family's bold or italic
face can be wider than its regular face, whose advance `ColumnMetrics`
measures. Past a row's end, columns continue at the fractional advance.

`EditorGestures.selectWord` replaces the widget's double-click word selection
through `EditorInput.selectWordFromView`, which selects `Words.at`, the word
rule of the word moves, Add Next Occurrence and Delete Word. A double click at
or past a wrapped row's right edge selects the row's last word instead of the
trailing space and the virtual break. A double click on a char outside a word
keeps the widget's selection.

## Gutter

`PanePainter` paints the gutter in the widget's left margin from the pane's
paint listener, with the line number on each line's first row; `ColumnMetrics`
places the digits and sizes the margin. It also paints the collapsed-region
boxes, the whitespace and line-ending marks and the secondary carets or block,
and sets the gutter's tooltip.

- `MainWindow.setLineNumbersShown` reaches every pane and the constructor of
  later ones, since a margin change on a loaded document costs O(rows). Hidden
  numbers take their width with them; the bookmark and fold columns stay.
- The two-column fold marker column right of the numbers shows a box with a
  minus on each line that starts a fold region, a plus while it is collapsed. A
  collapsed region's first line ends in a box with an ellipsis.
- Bookmarked lines get a mark on their first row in the bookmark column
  (`EditorPane.BOOKMARK_COLUMN`, 14 px left of the line numbers): a bar in the
  caret color, or for a bookmark with a comment a flag (the bar and a square at
  its top right) in `Palette.bookmarkComment`.
- With the pointer over the gutter left of the fold markers, a commented
  bookmark's line shows its comment as the `StyledText` tooltip. The pane
  follows the document's `Bookmarks` and repaints on each change; a palette
  change recolors the marks.
- `LineChangePainter` draws the modified-line marks (`setLineChangesShown`,
  `showLineChanges`) in the 3 px left of the gap between the gutter and the
  text: a bar on every row of an added (`lineAdded`) or changed (`lineChanged`)
  line, and a triangle (`lineRemoved`) on the top edge of the line after
  removed lines, or the bottom edge of the last line. The marks stay until the
  next result, so they lag an edit by one computation. While a document is over
  the mark limit, the tooltip left of the text says so where no bookmark
  comment shows.
- `ErrorMarkPainter` draws the format error mark (`showErrorMark`): a 2 px
  wavy line along the bottom of each row part of the marked range, one average
  char wide for an empty range at a line end, in the `INVALID` token role's
  color. A line inside a collapsed fold shows none.

## Painting

- The current line's rows get the palette's current-line background
  (`LineBackgroundListener`).
- Secondary selections are line style backgrounds, and secondary carets are 2
  px bars at `getLocationAtOffset` in the palette's caret color, so both follow
  the widget's measured glyphs on any script. Secondary carets in hidden lines
  are not painted. A block's part past a short line's end, and each row's caret
  there, are painted from the line end's measured position at the fractional
  advance.
- Line styles come from `PaneHighlights` and its `HighlightComposer`: syntax
  tokens (`setSyntax`), find matches (`showMatches`), the bracket pair
  (`showBrackets`), word occurrences (`showOccurrences`) and secondary
  selections. A run takes its `TokenRole`'s palette color, bold, italic and
  underline. On the same chars the background of a secondary selection wins
  over a bracket, a bracket over a find match, and a find match over an
  occurrence. `redrawHighlights` repaints after new tokens arrive.
- Show Whitespace paints a dot in each space and an arrow across each tab, and
  Show Line Endings the break's kind (`CRLF`, `LF`, `CR`) after each line's
  last row, in the palette's whitespace color, at `getLocationAtOffset` of each
  run's ends.
- `MarginPainter` draws the right margin line (`setRightMargin`), 1 px in the
  palette's `rightMargin` color, at `leftMargin - horizontalPixel +
  ColumnMetrics.x(column)`, so it stays at the column's x on an ASCII row after
  a scroll, zoom or font change and under word wrap. It draws over the text and
  under the carets, and nothing left of the text area.
- `IndentGuidePainter` draws the indent guides (`setIndentGuides`), 1 px wide
  and one row high in the palette's `indentGuide` color, at columns 0, w, 2w
  and on below a line's indent, where w is the widget's tab width. Each guide
  sits at `getLocationAtOffset` of the char starting its column, so it follows
  tabs, scrolls, zoom and font changes. Only a line's first row has guides. A
  row of blanks takes the levels below both neighbors' indents, at the row
  above's positions, each neighbor sought within 100 rows (`SCAN_ROWS`). A
  row's first 1,000 chars are read (`MAX_INDENT_CHARS`).
- `setBusy` (the editor's counter) and `setWindowBusy` (the window's) show
  `PlatformTraits.busyCursor` over the text and gutter while either is on.
- Each paint that shows another display range reports it through
  `EditorInput.viewportChanged`.

### Control chars

`ControlBoxes` draws each char `ControlChars.boxed` accepts as its
`ControlChars.label` in a box two columns wide, on every platform; the
toolkit's own rendering of these chars never shows. `DiffWindow` and
`ReplaceDialog` use it too, over a `ShownContent`: `ShownContent.install` wraps
a read-only widget's content and runs its copy and cut keys and its selection
clipboard through `OriginalCopy`, so plain text, RTF and HTML hold the original
chars.

- `styles` gives each run of placeholders within one line style one or two
  `StyleRange`s of their own with `GlyphMetrics` of the font's ascent and
  descent, so the row height stays. The run's original chars are its `data`.
- `GlyphMetrics` widths are whole points. win32 lays them out at
  `round(points * zoom / 100)` pixels (`PlatformTraits.layoutZoom`; GTK and
  cocoa lay text out in points), so one fixed width moves the text after each
  box 1 to 1.5 px at 150%. `BoxWidths` mixes narrow boxes and boxes a point
  wider so the run ends within 1 px of two columns per box from the row's
  start, counting the row's earlier boxes (`BoxDriftSurfaceTest`, also run at
  `-Dswt.autoScale=150`).
- A row without U+FFFC keeps its styles array; a row with a real U+FFFC reads
  its original text to tell the two apart.
- A `PaintObjectListener` draws, inside the GC's clipping, the label in the
  editor font from the cell's left edge on the text baseline, and a 1 px
  outline from that edge to the pixel before the cell's right edge, 1 px below
  the row top and 1 px above the row's last pixel. Both take `ControlBoxes.ink`:
  the text color (selection text, a style's foreground) blended over the ground
  under the cell (the selection, a style's background such as a find match, the
  current line, else the editor's) at `ALPHA` `0xA6`, or the text color itself
  where that blend is under 3:1 contrast (possible with a theme file). The
  geometry and alpha match QLogg.
- `StyledText` measures each `GlyphMetrics` style with a pass over its row, so
  a row's paint costs its boxes times its length; `RowBreaks` ends a row at 128
  control chars ([display projection](../../qcaret-app/docs/display-projection.md)).
- The caret steps over the cell as one char, and a click inside it lands at
  the nearer edge (`TextLayout` trailing).

### Primary caret

The primary caret is an SWT `Caret` with a 2 px image one line high, rebuilt on
a font, zoom or palette change and disposed with the widget. The platform
composites the image over the text, so `CaretInk` picks the image color that
shows the caret color over the current line:

| Platform | Operator |
|---|---|
| GTK 3, cocoa | Difference |
| win32 | XOR |
| GTK 4 | Over |

Under difference, a channel the background cannot reach shows the nearest
value: the dark palette's amber shows red 0xdd for 0xf3.

`CaretPlacement` (`PlatformTraits.caretPlacement`) creates the primary caret
and places the secondary carets `PanePainter` draws.
`StyledText.getPointAtOffset` takes the trailing edge of
`TextLayout.getPreviousOffset(offset, MOVEMENT_CLUSTER)`, and SWT 3.135's cocoa
`TextLayout` steps one char there, so after `e` and U+0301 it lands one char
right. `CocoaCaretPlacement` places a caret after a cluster of more than one
char (`BreakIterator`; SWT steps over a surrogate pair itself) at the left edge
of the next char's `getTextBounds`, or at a row's end at the cluster's right
edge, rounded up. Its primary caret overrides `Caret.setBounds`, which every
SWT caret move reaches on cocoa. A caret on another row than the cluster, at a
wrapped row's start, keeps SWT's place. `NativeCaretPlacement` (win32, GTK)
keeps SWT's place (`CaretPlacementTest`).

## Fonts and widget caches

Every resize and font change sends the columns that fit the text area for word
wrap. `setFont` replaces the font in place and measures the advance again.

Setting the font, tabs, margins or the text and background colors makes the
widget reset its per-line cache, O(rows) through a `TreeSet` (about 1 s at 1M
rows). The pane sets them before `setContent`, and a palette change sets only
the colors that differ from the previous palette. The first palette sets all
four `StyledText` colors: a color never set reads the native theme's default,
which GTK 4 changes on a theme switch, so the Light palette's white background
would follow the Dark theme. A theme switch still costs about 1 s per view of a
1M-line document.

## Completion list

`CompletionPopup` is a shell that takes no focus, below the primary caret,
created on show and disposed on hide; the editor keeps the keys, which the
controller routes to the list. A double click chooses a word. When the editor
loses focus to another control, the list closes on the next UI turn.
`EditorPane.setFont` shows an open list again in the new font before the
window disposes the old one.

## Overview strip and scroll bar

The `StyledText` has no native vertical bar, so the strip sits between the text
and a `Slider`. The slider counts rows (one widget line each): maximum the row
count, thumb the rows that fit, selection the top row. It follows the widget on
each paint and resize and after the strip or the wheel scroll, and its own
moves set the top row and return the focus to the text. Page and caret moves
scroll the widget, folding and word wrap change its rows, and the next paint
sets the slider.

`EditorPane` scrolls the text by the wheel's event count in
`MouseVerticalWheel` and consumes the event over the text, the strip and the
slider alike, since a win32 `Slider` and the strip's canvas do not scroll on
the wheel.

`OverviewStrip` (14 px) paints the last `OverviewMarks`: a HyperSearch mark per
pixel row holding a match, a find mark over it, a bookmark tick at the left
edge (a commented bookmark included) and a taller full-width format error mark
over all of them, then a line down its left edge and lines at the first and
last visible line. The colors are the palette's gutter, line-number,
`overviewFind`, `overviewSearch`, caret and `INVALID` token colors; a palette
change recolors it. A click or drag scrolls the line under the pointer to the
middle of the view. Each resize reports the height, 0 while View > Overview
Strip hides it. Split views have one strip each.
