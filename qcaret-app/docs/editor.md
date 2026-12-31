# Editor controller

`EditorController`, the overview strip and the Bookmarks list, in
`app.controller` of [qcaret-app](../README.md). The display projection and the
other `app.editor` models are in [Display projection](display-projection.md).

## Edits

`EditorController` runs one editor's `EditorInput` against its document: every
edit is one `Document.apply` with the view's `SelectionModel` as origin, and
undo and redo restore that model. A read-only document ignores edits.

- Typing, Enter (the document's line ending), Backspace and Delete apply at
  every selection and coalesce by kind; Backspace and Delete take a CR LF or a
  surrogate pair whole.
- Copy joins the selections with the line ending; Paste converts line breaks to
  it and, with as many lines as selections, puts one line at each.
- An edit the widget made on its own is mapped from display offsets and applied
  as a command.
- `type` holds a high surrogate until its low one arrives: views send one char
  per key event, and a block's column moves between two lone halves.
- `FoldScheduling` runs the projection's rewraps on `qcaret-cpu-` workers, a
  newer request canceling the running one.

## Carets and block selection

- Caret moves apply to every selection. Up, Down and the page keys follow the
  projection's rows (`CaretNavigation`) at each caret's preferred column.
- In a block selection, columns past a line's end are virtual, and typing,
  Backspace, Delete, cut, copy and paste follow `BlockEdits`; the block stays a
  block.
- Add Next Occurrence searches a snapshot on a `qcaret-cpu-` worker, with the
  view busy; a result for another revision is dropped.
- Esc cancels a running save, Save a Copy As, comparison, line transform,
  Encode/Decode conversion, format, path or selection search, and drops the
  secondary selections and the block; without either, it also closes the find
  bar.

## Selection commands

`SelectionCommands` holds one view's selection commands: Select All
Occurrences, Skip Occurrence, Expand Selection (`SelectionExpansion.expand`)
and Select Line. Past `MAX_OCCURRENCES` (10,000) Select All Occurrences selects
nothing and shows a notice.

On the UI thread the bracket search reaches `EditorController.BRACKET_SCAN`
(16 Ki chars) and a quoted line is at most that long. A text longer than
`SYNC_CHARS` (64 Ki chars), or a bracket pair further away, is searched on a
`qcaret-cpu-` worker with the view busy. The result applies only at the same
revision and selections; a result for an older revision is dropped with a
notice.

`SelectionHistory` keeps Undo Selection and Redo Selection, at most 100 entries
in each direction. Any text change, from any view, clears both directions,
since the entries are offsets in the old text.

## Input method composition

Composition text goes to `Document.preedit`, outside undo, at the primary
selection's start; the selection stays. The view ends the composition and sends
a commit as typed chars, which replace the selection as one undo step. Every
edit removes a composition first. A disposed `EditorController` drops
`preeditFromView` and `type`: GTK takes the focus from a closing tab's widget
after the close, and the input method ends its composition then.

## Grammar-driven commands

Each grammar switch passes the grammar to every view's
`EditorController.setGrammar`, which sets the comment delimiters
(`CommentEdits`), the fold source, the indent rules (`PatternIndentRules`, else
`IndentRules.BRACKETS`) and the `AutoClose` pairs (the grammar's `autoClose`,
else `Pairs.DEFAULT`). A grammar without a line comment toggles a block comment
around each block of lines.

## Folding

`FoldScheduling` holds one view's fold commands, fold region updates and the
folds a restored session puts back.

- Fold All measures its spans on a `qcaret-cpu-` worker, with the view busy,
  against a snapshot and a copy of the rows, and collapses them only if the
  text, rows and offered regions are unchanged, else asks again; a fold command
  meanwhile drops it.
- Folding moves each caret and anchor in hidden lines to the end of the line
  before them. A primary caret that another command puts in hidden lines (find,
  Go to Line, undo) expands the regions hiding it.
- Fold regions come from a `FoldRegionSource` on a `qcaret-cpu-` worker, 300 ms
  after the last change and at once on a tab width change, one run at a time;
  a result for an older revision is dropped. Each view computes its own.

| Grammar | Fold source |
|---|---|
| `brackets`, `markers` or `sections` | The document's `SyntaxHighlighter`; its new regions run the step again |
| Other grammars | `MergedFoldSource` of the highlighter's regions and `IndentFoldSource` at the tab width |
| Plain text | `IndentFoldSource` |

A source with no regions for the snapshot's revision returns null and the
installed regions stay, so an indentation grammar's regions wait for the
highlighter's pass.

## Line transforms

Edit > Sort Lines and the line operations of Edit > Line (Remove Duplicate
Lines, Remove Blank Lines, Reverse Lines, Trim Leading and Trailing Whitespace,
Wrap Paragraph, Convert Indentation to Spaces and to Tabs) run in
`LineTransformRuns`: the edit (`LineTransforms`, `ParagraphWrap`) is computed
on a `qcaret-cpu-` worker and applied on the UI thread as one undo step, with
the view busy from command to apply; a result for an older revision is dropped
with a notice.

### Wrap Paragraph

Wrap Paragraph hard-wraps at `editor.rightMargin`: with a selection, every
paragraph in the touched lines; with carets only, the paragraph at each caret.
A paragraph is a run of non-blank lines that all start, after their indent,
with the grammar's line comment, or none of which does. Every wrapped line
takes the first line's indent and comment.

## Encode/Decode

The Edit > Encode/Decode Text commands run in `CodecRuns` with the line
transforms' worker, busy, stale-result and undo rules; Esc or a newer
conversion cancels the running one. `CodecEdits` converts every non-empty
selection or none; a refused selection leaves the text as it is with a notice.
The rules are in
[Documents](../../qcaret-core/docs/documents.md#editing-commands).

## XML and JSON formatting

Edit > Format XML and JSON holds Pretty Print, Minify and Check Well-Formed for
each format (`Formats`,
[core formatting](../../qcaret-core/docs/documents.md#xml-and-json-formatting)).
`FormatRuns` runs each with the line transforms' worker, busy, cancel,
stale-result and undo rules. `editor.strictJson` limits JSON to RFC 8259;
otherwise comments are accepted. Each range's output is limited to an eighth of
the maximum heap in chars.

A failure changes nothing, moves the caret to the error, marks it
(`FormatErrorMark`) and shows a notice with the format, line, column and
reason. A run with no edit says why (`FormatUnchanged`). Pretty Print and
Minify do nothing on a read-only document; Check runs on any.

Copy XML Path and Copy JSON Path run `CaretPath` at the primary caret
([paths](../../qcaret-core/docs/documents.md#caret-paths)) in `CaretPathRuns`
under the same rules and `editor.strictJson`. An error before the caret shows
the format error notice and leaves the caret and the clipboard as they were.

## Bookmarks

The `Bookmarks` are the document's, shared by its views. Toggle works at every
caret's line, Next and Previous from the primary caret's line. Edit Bookmark
Comment bookmarks the line and sets the comment; a refusal (too long, too many)
shows a notice and changes nothing.

## Brackets and occurrences

- Bracket matching pairs the grammar's `brackets` (`Pairs.DEFAULT` for plain
  text) and skips a bracket whose token is a comment, string or escape
  (`TokenBracketFilter`). A worker search reads a copy of the token cache taken
  when it starts.
- Go to and Select to Matching Bracket seek partners within `BRACKET_SCAN`
  (16 Ki chars) on the UI thread; one further away sends every search to a
  worker, with the view busy, applied only at the same revision and selections.
- One UI turn after a caret move, an edit or a scroll, `EditorHighlights` gives
  the view the bracket beside the primary caret with its partner, and the
  whole-word occurrences of the word at the primary caret in the visible range
  (on a worker, at most 2,000). The partner is sought on the UI thread within
  the visible range plus 16 Ki chars on each side, reading at most
  `BRACKET_REACH` (64 Ki chars), else on a worker. An edit shifts both at once;
  a result for an older revision, or a bracket result after the primary caret
  moved, is dropped.

## Word completion

`CompletionInput` holds one view's completion list and its keys. Complete Word
looks up the word chars before the primary caret, at most 100, in the window's
open documents, the current one first (`WordCompletion`); one match is inserted
at once, more show the list of at most 200 words. With `editor.completionChars`
above 0 the list also opens after that many word chars are typed.

A tab move closes the list. A tab move or the editor's dispose drops the words
of its lookup, also once posted: `CompletionInput.cancelLookup` raises the
lookup generation, and words of an older one do not apply.

## Insert Date and Time

`DateTimeInsert` runs Edit > Insert Date and Time. The chooser lists
`editor.dateFormat` first, then `DateTimeInsert.COMMON`, and selects
`ui.lastDateFormat`. The rows are formatted on a `qcaret-cpu-` worker, since
the first zoned format loads the time-zone rules. The Preferences dialog
refuses an invalid pattern (`Options.validDateFormat`), and an invalid one in
`qcaret.conf` falls back to the default.

## Insert Number Sequence

`NumberSequenceInsert` runs Edit > Insert Number Sequence.
`MainView.askNumberSequence` takes the dialog's fields as a `SequenceForm`
starting from `ui.numberSequence.*`, and a validator that builds the core
`NumberSequence`; the view never parses. The width is 0 to 64. A number outside
`long` leaves the text unchanged with a notice.

## Document statistics

`StatisticsController` runs Tools > Document Statistics in a modeless dialog.
It counts the selected document's text snapshot and its non-empty selections on
a `qcaret-cpu-` worker; Refresh counts again and closing the dialog cancels the
count. A result for an older revision is dropped and the dialog says the
document changed. The Javadoc of `TextStatistics` defines each count.

## Overview strip

Each editor view has an `OverviewUpdater` that computes its strip's
`OverviewMarks` on a `qcaret-cpu-` worker: the find bar's matches (at most
1,000,000) while the bar is open on the selected document, the matches of the
set last navigated or else the newest set, the bookmarks and the format error
line.

- A request waits 150 ms, so an edit burst computes once.
- A result shows only while the document is at its revision and the strip at
  its height. A hidden strip (View > Overview Strip) computes nothing.
- Marks and clicks scale by model lines, so folds change neither.

## Modified-line marks

Each editor view has a `LineChangesUpdater` that computes its gutter marks
(`LineChanges`) while View > Modified Line Marks (`ui.lineChanges`) shows them.

- The baseline is `Document.savedText`: the text of the last
  `Document.markSaved` (a load, save or reload), or the initial text.
  `markUnsaved` keeps it, so a deleted file keeps its last baseline. A document
  restored from a recovery file takes the file on disk (`RecoveredBaseline`, on
  a `qcaret-io-` worker).
- `LineChanges.compute` diffs the saved and current texts by line with
  `LineDiff` on a `qcaret-cpu-` worker.
- A text change waits 250 ms; a save computes at once. A newer request cancels
  the running one, and a result shows only while the document still has its
  revision and saved text.
- A side over 100,000 lines or 16 Mi chars is not compared: the gutter tooltip
  says why.

## Bookmarks list

`BookmarkList` is the model of Search > Bookmarks > Bookmarks List. While shown
it follows the selected document, its edits and its `Bookmarks` changes;
hidden, it reads nothing.

- A read waits 150 ms, then builds the rows on a `qcaret-cpu-` worker from a
  text snapshot: the line, the comment and the line's first 160 chars, at most
  10,000 rows. A result for an older revision is dropped and read again.
- Each listed row reserves 96 bytes plus 2 per char from the `MemoryBudget`;
  rows past a refusal are left out, and the summary says so.
- Go To, Edit Comment, Remove and Copy Line act on the row's bookmark at its
  current line (`Bookmarks.line(key)`).
- A line over 100,000 chars is copied on a `qcaret-cpu-` worker under the busy
  cursor.
