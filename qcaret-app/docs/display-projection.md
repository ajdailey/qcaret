# Display projection

The editor models in `app.editor` of [qcaret-app](../README.md): the display
projection and its folds, highlight composition, the token cache, indentation,
column metrics and bookmarks.

## DisplayProjection

`DisplayProjection` maps a document's text to the display text an editor shows:
model lines split into rows at virtual breaks, one display char each, where
word wrap ends a row, a line passes `MAX_ROW_CHARS` (16,384) or a row reaches
`RowBreaks.MAX_ROW_CONTROLS` (128) control chars. A line without breaks maps
one to one. A display offset on a virtual break maps to the model offset of the
break; a model offset at a break maps to the start of the next row.

- The projection answers for the text it last reported: during
  `Listener.changing` for the text before a change, during `changed` for the
  text after it.
- A document change becomes one display change covering the changed lines (all
  of a batch's edits in one range), since `StyledText` shifts its per-line
  caches once per change and a change per edited line multiplies that cost
  with many carets.
- `RowBreaks` places a line's breaks; a surrogate pair is never split. The
  control cap bounds the paint of a row
  ([editor pane](../../qcaret-ui-swt/docs/editor.md#control-chars)).
- `RowIndex` keeps only the lines with breaks. A batch with several line groups
  goes through `replaceAll`, one pass over all entries; a replace per group
  shifts the tail once per group, which dominates a many-caret keystroke on a
  wrapped document.
- A document change recomputes the changed lines' rows on the UI thread. A
  change over 1 Mi chars with wrap on gets only the long-line splits there, and
  the projection asks its owner for a rewrap.
- `textRange` copies through `DisplayText` with one line lookup at the start.
  `StyledText` on Windows reads every change's replaced and inserted text on
  the UI thread ([editor pane](../../qcaret-ui-swt/docs/editor.md)), so a
  lookup per row makes Fold All on a large document take seconds.

### Rewrap

Turning wrap on or off, a new wrap width and, with wrap on, a new tab width
need a rewrap of every line: `rewrapRequest` returns a `Rewrap`, `compute` runs
on a worker from the request's snapshot, and `install` applies it only while
the document is still at that revision. A stale or superseded result is dropped
and the owner asks again.

### Folds

`setFoldRegions` gives the regions a view offers, one per start line; `fold`,
`foldAt`, `unfold`, `foldAll`, `unfoldAll` and `reveal` change the collapsed
set, each as one display change over the lines it affects (`ProjectionFolds`).

`FoldLayer` holds the collapsed regions and the hidden spans they merge into:
region `(a, b)` hides lines `a + 1` to `b`, and line `a` is followed by line
`b`'s delimiter. A display lookup is a binary search over spans and reads no
text. A model offset in hidden text maps to the end of the span's first line;
`visibleOffset` gives a shown offset in either direction.

| Edit | Collapsed region |
|---|---|
| Touches its hidden text, from the end of its first line to the end of its last | Expands |
| Ends at the first line's end, or inserts there without a line break | Kept, unless a CR would join that line's LF; the region follows the edit |
| Leaves its hidden lines without their wrap, under a deferred rewrap (over 1 Mi chars) | Expands |
| `setFoldRegions` with no offered region starting on its first line | Expands; an offered region takes a changed end |

Offered regions follow edits approximately until the next `setFoldRegions`. An
edit over the whole text (Sort Lines) must cost no text lookup per region.

## Highlight composition

`HighlightComposer` composes what one view paints on a row: the syntax tokens'
foreground (`TokenSource`) and one background per char, taken from the first
layer that covers it in the order secondary selection (which also sets the
foreground), bracket pair, find match, word occurrence.

`TokenCache` holds the tokens of the last 2,000 painted lines and shifts them
through each change; `copy` gives a worker the entries held.

`FoldRegionSource` is the fold layer's input: `{start, end}` line pairs per
revision, null while that revision's are not computed. `TokenBracketFilter`
reads a `TokenSource` and leaves comment, string and escape brackets out of
`Brackets` matching.

## Indentation

`PatternIndentRules` finds a grammar's `indent` regexes in at most 1,000 chars
of the line through a `BoundedChars`; a regex that reaches the read bound or
overflows the stack does not match.

`SmartIndent` indents a new line after an opener (`IndentRules.increase`),
takes one level off it after a block-ending statement
(`IndentRules.dedentNext`) and outdents a line when a closer is typed after
only whitespace, from the previous non-blank line within 1,000 lines.
`IndentFoldSource` gives the fold regions of indentation.

## Column metrics

`ColumnMetrics` holds a monospace font's column geometry: the advance is the
measured width of 1,000 digits over 1,000, kept fractional, and column `c`
starts at `round(c * advance)`. The gutter width, the wrap width in columns and
the right margin line use it; text outside printable ASCII, and the indent
guides, are placed at the widget's measured glyph positions.

`Columns` in core counts a `ControlChars` control char (C0 except TAB, DEL, C1)
as 2 columns for the caret column, the status bar, Go to Line, block selection,
vertical moves and wrap; the editor's box is `ColumnMetrics.x(2)` wide.

## Bookmarks

`Bookmarks` holds one document's bookmarks as `Anchor`s at their lines' starts
with `Bias.AFTER`, so a break inserted at that start moves a bookmark down with
its line's text. Each bookmark has an optional comment: one line (`clean` turns
breaks and other control chars into spaces), at most 1,000 chars, at most 1,000
per document; removing the bookmark removes it.

An edit that replaces a bookmarked line with text holding the same line (Move
Line, Sort) keeps its bookmark; an edit that removes the line removes it.
`RemovedBookmarks` keeps the bookmarks of the newest 1,000 such edits, and an
undo or redo that puts the text back restores them with their comments. Toggle,
Clear and Remove are not undoable, and Clear drops the kept ones.
