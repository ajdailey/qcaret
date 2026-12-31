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

`StyledText` reads the replaced and inserted text through `getTextRange` for its
accessible text event: on Windows on every change, on GTK once an accessibility
client is attached. A Fold All or Sort Lines over a large document therefore
copies the whole display text on the UI thread.

### Input method composition

A `replaceTextRange` from the widget, which it calls only for input method
composition text, goes to `EditorInput.preeditFromView`, outside undo. SWT
sends `ImeComposition` on the `IME` widget, and its `StyledText` listener
removes the composition at a commit; the committed chars then arrive as key
events, one per UTF-16 unit. While a composition shows, `EditorPane` ignores
widget caret reports, and it sets `IME.setCompositionOffset` from the model
after each `replaceTextRange`; without that, a composition past column 0 moves
off its offset.

The events IBus sends are in [TESTING.md](../TESTING.md#ibus-test).

## Keys

A `VerifyKey` listener converts each key with `SwtKeys.stroke`, runs the
`Keymap`'s editor binding through `EditorInput.execute`, types printable chars
and Tab, and consumes both. Ctrl+Alt (AltGr) and, on macOS, Option produce
typed chars. Insert alone is consumed, so the widget never enters overwrite
mode. Any edit the widget still makes (word delete, middle-click paste, drag
and drop) arrives as `Verify`, is canceled, and goes to
`EditorInput.replaceFromView`.

`TabTraversal` keeps a Tab stroke with an editor binding, such as Tab and
Shift+Tab (Insert Tab, Outdent), in the editor. Ctrl+Tab and Ctrl+Shift+Tab
have no editor binding and move focus out of the editor.

## Carets and selections

Caret moves are editor bindings, run by the controller at every caret. A plain
click and drag move the widget's caret natively, and each move goes to the
model. The widget holds only the model's primary selection, set again after
every model change and every display change. `EditorPane` ignores caret moves
the widget makes while it applies a change, and a widget report of that
primary (after a resize, say) unless it follows a plain click.

A drag or Shift+click fires `caretMoved` before the widget extends the
selection. `EditorPane` must skip that report and take the widget's `Selection`
event that follows, or an upward drag ends with its anchor at the wrong end.

### Redraw hold

`EditorPane.holdRedraw(true)` puts the widget under `setRedraw(false)` and
skips the selection sync, `showCaret` and the highlight redraws, recording
which it skipped (`RedrawHold`); text changes still reach the widget. The
release runs each skipped kind once. A macro run holds its view, because each
`StyledText.redraw()` recomputes the text layouts of every visible line even
under `setRedraw(false)`.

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
  adds a selection to the existing ones (`addSelectionFromView`).
- A block or Mod+drag held outside the text area scrolls on a `UiDispatcher`
  timer. Release, focus loss and dispose cancel the timer.
- A click in the fold marker column toggles the fold.

### Column layout

`EditorLayout` is the pane's `ViewLayout`. A printable ASCII row without tabs
maps x to a column at the font's fractional advance; a row whose measured width
does not agree with that advance, and any other row, uses the widget's measured
glyph positions.

`EditorGestures.selectWord` replaces the widget's double-click word selection
through `EditorInput.selectWordFromView`, which selects `Words.at`, the word
rule of the word moves, Add Next Occurrence and Delete Word.

## Gutter

`PanePainter` paints the gutter in the widget's left margin from the pane's
paint listener: the bookmark column (`EditorPane.BOOKMARK_COLUMN`), the line
numbers and the two-column fold marker column. It also paints the
collapsed-region boxes, the whitespace and line-ending marks and the secondary
carets or block, and sets the gutter's tooltip.

- `MainWindow.setLineNumbersShown` reaches every pane and the constructor of
  later ones, since a margin change on a loaded document costs O(rows). Hidden
  numbers take their width with them; the bookmark and fold columns stay.
- The tooltip shows a commented bookmark's comment, or that the document is
  over the modified-line mark limit.
- `LineChangePainter` draws the modified-line marks left of the text. The marks
  stay until the next result, so they lag an edit by one computation.
- `ErrorMarkPainter` draws the format error mark under the marked range. A line
  inside a collapsed fold shows none.

## Painting

- Secondary carets sit at `CaretPlacement.at` and secondary selections are line
  style backgrounds, so both follow the widget's measured glyphs on any script.
- Line styles come from `PaneHighlights` and its `HighlightComposer`: syntax
  tokens (`setSyntax`), find matches (`showMatches`), the bracket pair
  (`showBrackets`), word occurrences (`showOccurrences`) and secondary
  selections. On the same chars the background of a secondary selection wins
  over a bracket, a bracket over a find match, and a find match over an
  occurrence. `redrawHighlights` repaints after new tokens arrive.
- `MarginPainter` draws the right margin line (`setRightMargin`) and
  `IndentGuidePainter` the indent guides (`setIndentGuides`).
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

- `styles` gives each run of placeholders `StyleRange`s with `GlyphMetrics` of
  the font's ascent and descent, so the row height stays. The run's original
  chars are its `data`.
- `GlyphMetrics` widths are whole points, which win32 rounds to pixels. Do not
  use one fixed width: at a fractional zoom it moves the text after each box.
  `BoxWidths` mixes two widths so the run stays on the columns.
- The label and outline take `ControlBoxes.ink`, at least 3:1 contrast on the
  ground under the cell. The geometry and alpha match QLogg.
- A row's paint costs its boxes times its length, so `RowBreaks` ends a row at
  128 control chars ([display
  projection](../../qcaret-app/docs/display-projection.md)).

### Primary caret

The primary caret is an SWT `Caret` with a 2 px image one line high, rebuilt on
a font, zoom or palette change and disposed with the widget. The platform
composites the image over the text, so `CaretInk` picks the image color that
shows the caret color over the current line:

| Platform | Operator |
|---|---|
| GTK 3, cocoa | Difference |
| win32 | XOR (assumed, not measured) |
| GTK 4 | Over |

`CaretPlacement` (`PlatformTraits.caretPlacement`) creates the primary caret
and places the secondary carets `PanePainter` draws. On cocoa SWT places a
caret after a cluster of more than one char, such as `e` and U+0301, one char
right, so `CocoaCaretPlacement` places it; win32 and GTK keep SWT's place.

## Fonts and widget caches

Every resize and font change sends the columns that fit the text area for word
wrap. `setFont` replaces the font in place and measures the advance again.

Setting the font, tabs, margins or the text and background colors makes the
widget reset its per-line cache, O(rows): about 1 s at 1M rows. Set them before
`setContent`; a palette change sets only the colors that differ from the
previous palette. The first palette must set all four `StyledText` colors: a
color never set follows the native theme on GTK 4.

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
count, thumb the rows that fit, selection the top row. Its own moves return the
focus to the text.

`EditorPane` scrolls the text by the wheel's event count in
`MouseVerticalWheel` and consumes the event over the text, the strip and the
slider alike.

`OverviewStrip` paints the last `OverviewMarks` and the first and last visible
line. A click or drag scrolls the line under the pointer to the middle of the
view. Each resize reports the height, 0 while View > Overview Strip hides it.
Split views have one strip each.
