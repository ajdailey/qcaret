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
- Left and Right, with or without Shift, step by grapheme cluster
  (`Moves.clusterLeft`, `clusterRight`): a base char with its combining marks,
  an emoji sequence and a CR LF are one step.
- Copy joins the selections with the line ending; Paste converts line breaks to
  it and, with as many lines as selections, puts one line at each.
- An edit the widget made on its own is mapped from display offsets and applied
  as a command.
- `type` holds a high surrogate until its low one arrives: views send one char
  per key event, and a block's column moves between two lone halves.
- Line, case and indent commands, Delete Word Back and Forward (`WordDeletes`),
  Title Case and Swap Case (`CaseEdits`) and Transpose are `core.edit`
  functions applied as one command each; undo restores every caret.
- `FoldScheduling` runs the projection's rewraps on `qcaret-cpu-` workers, a
  newer request canceling the running one.

## Carets and block selection

- Caret moves apply to every selection; a move without Shift collapses a range
  to its side first. Up, Down and the page keys follow the projection's rows
  (`CaretNavigation`) at each caret's preferred column; a page is the view's
  `ViewLayout.pageRows`.
- Block selection (Alt+Shift with an arrow key, an Alt mouse drag, or Shift
  with an arrow key in column selection mode) moves the block's caret corner;
  columns past a line's end are virtual. In block mode typing, Backspace,
  Delete, cut, copy and paste follow `BlockEdits`, and the block stays a block.
- Add Next Occurrence selects the word at a primary caret, else searches a
  snapshot for the primary's text on a `qcaret-cpu-` worker, with the view
  busy, and adds the match as the new primary, apart from a selection it
  touches (`SelectionSet.apart`); a result for another revision is dropped.
- Esc cancels a running save, comparison, line transform, Encode/Decode
  conversion, format or selection search, and drops the secondary selections
  and the block; with none of these, it closes the find bar.

## Selection commands

`SelectionCommands` holds one view's selection commands.

- Select All Occurrences selects every occurrence of the primary selection's
  text (`Occurrences.all`), or every whole-word occurrence of the word at a
  primary caret (`Occurrences.words`); the occurrence at the old primary stays
  primary. Touching occurrences stay separate selections, so typing over `ab`
  twice in `abab` gives `xx`. Past `MAX_OCCURRENCES` (10,000) it selects
  nothing and shows a notice.
- Skip Occurrence drops the primary and selects the next occurrence of its
  text, wrapping, as the new primary; an occurrence already selected becomes
  the primary. At a caret it runs Add Next Occurrence.
- Expand Selection widens each selection to the smallest longer range of
  `SelectionExpansion.expand` that holds it: the word, the inside of the quotes
  around it on its line (`"`, `'`, `` ` ``; a backslash escapes), the quotes
  too, the inside of the innermost bracket pair, the brackets too, its lines
  without the last break, the whole text. Brackets skip strings and comments
  as bracket matching does. A line wrapped inside a bracket pair is smaller
  than the pair, so the line comes first there.
- Select Line selects the touched lines with their breaks; a selection that
  already holds them takes the next line too.

On the UI thread the bracket search reaches `EditorController.BRACKET_SCAN`
(16 Ki chars) and a quoted line is at most that long. A text longer than
`SYNC_CHARS` (64 Ki chars), or a bracket pair further away, is searched on a
`qcaret-cpu-` worker with the view busy. The result applies only at the same
revision and selections; an older one is dropped with a notice.

`SelectionHistory` keeps Undo Selection and Redo Selection: the selections and
block before each selection change, at most 100 in each direction. A change
that keeps every anchor of a non-empty selection (a drag, Shift with an arrow
key) extends the previous entry. Any text change, from any view, clears both
directions, since the entries are offsets in the old text.

## Input method composition

Composition text goes to `Document.preedit`, outside undo, at the primary
selection's start; the selection stays. The view ends the composition and sends
a commit as typed chars, which replace the selection as one undo step. Every
edit removes a composition first. A disposed `EditorController` drops
`preeditFromView` and `type`: GTK takes the focus from a closing tab's widget
after the close, and the input method ends its composition then.

## Grammar-driven commands

Each grammar switch passes the grammar to every view's
`EditorController.setGrammar`: comment delimiters, fold source, indent rules
and pairs.

- Toggle Line Comment and Toggle Block Comment apply `CommentEdits` at every
  selection as one undo step; a grammar without a line comment toggles a block
  comment around each block of lines.
- Enter and a typed closer go through `SmartIndent` with the view's
  `IndentRules`: `PatternIndentRules` over the grammar's `indent` regexes, else
  `IndentRules.BRACKETS`. A typed char that `AutoClose` handles does not
  outdent.
- Typing and Backspace follow `AutoClose` with the grammar's `autoClose` pairs,
  else `Pairs.DEFAULT`; a block types plainly.

## Folding

`FoldScheduling` holds one view's fold commands, fold region updates and the
folds a restored session puts back.

- Fold collapses the region the primary caret's line starts, else the innermost
  expanded region holding it; Unfold expands the collapsed region the line
  starts; Toggle Fold does either; Fold All and Unfold All take every region.
- Fold All measures its spans on a `qcaret-cpu-` worker, with the view busy,
  against a snapshot and a copy of the rows, and collapses them only if the
  text, rows and offered regions are unchanged, else asks again; a fold command
  meanwhile drops it.
- Folding moves each caret and anchor in hidden lines to the end of the line
  before them. A primary caret that another command puts in hidden lines (find,
  Go to Line, undo) expands the regions hiding it. Left, Right, the word moves
  and Mod+End step over hidden lines.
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
with a notice. The indentation conversions read the tab width when the command
starts. Lines a transform, Delete Line or Move Lines leaves unchanged to keep a
CR and an LF apart (`Edit.unchanged`) are counted in a notice.

### Wrap Paragraph

Wrap Paragraph hard-wraps at `editor.rightMargin`: with a selection, every
paragraph in the touched lines; with carets only, the paragraph at each caret.
`ParagraphWrap`:

- A paragraph is a run of non-blank lines that all start, after their indent,
  with the grammar's line comment, or none of which does. A line of blanks, or
  of indent, comment and blanks, is blank.
- Every wrapped line starts with the first line's indent, plus the comment and
  its following blanks on a comment paragraph.
- Words are runs of chars other than space and tab, joined by one space. A line
  takes the words that fit the column, a tab counted to the next tab stop and a
  char per code point; a longer word is a line of its own.
- Wrapped lines end in the paragraph's first line break, or the document's line
  ending for a one-line paragraph.
- A selection then spans its wrapped lines; a caret moves to the end of its
  paragraph.

## Encode/Decode

The Edit > Encode/Decode Text commands run in `CodecRuns` with the line
transforms' worker, busy, stale-result and undo rules; Esc or a newer
conversion cancels the running one. `CodecEdits` converts every non-empty
selection or none; a refused selection leaves the text as it is with a notice
naming its index among the ranges and the reason. Carets alone give a notice
and start no worker. The rules are in
[Documents](../../qcaret-core/docs/documents.md#editing-commands).

## XML and JSON formatting

Edit > Format XML and JSON holds Pretty Print, Minify and Check Well-Formed for
each format (`Formats`,
[core formatting](../../qcaret-core/docs/documents.md#xml-and-json-formatting)).
`FormatRuns` runs each with the line transforms' worker, busy, cancel,
stale-result and undo rules. The indent unit is the tab width and Indent with
Spaces; the inserted break is the document's line ending. `editor.strictJson`
limits JSON to RFC 8259; otherwise comments are accepted. Each range's output
is limited to an eighth of the maximum heap in chars.

A failure changes nothing, moves the caret to the error and shows a notice with
the format, line, column (the status bar's, tabs expanded) and reason.
`FormatErrorMark` marks the error through `EditorView.showErrorMark` and as an
`OverviewMarks.ERROR` row: the run of letters, digits and `_-.:` holding the
error offset, else the char there with the run ending at it, since the parser
reports a name joined to what follows (`<bookid="1">`) at the char after the
name. The next document change, error or completed run replaces or clears the
mark. Only the view that ran the command shows it.

A Pretty Print or Minify with no edit shows `FormatUnchanged`'s notice: the
first kept content from `FormatResult.kept` with its line and, for invisible
chars only, the first one's code and Unicode name; else that the text is
already formatted or minified. Check's notice names the format, and says when
JSON has comments or an XML selection parsed as a fragment. Pretty Print and
Minify do nothing on a read-only document; Check runs on any.

Copy XML Path and Copy JSON Path run `CaretPath` at the primary caret
([paths](../../qcaret-core/docs/documents.md#caret-paths)) in `CaretPathRuns`
under the same rules and `editor.strictJson`. The path goes to the clipboard and
a notice; an error before the caret shows the format error notice and leaves
the caret and the clipboard as they were.

## Bookmarks

Toggle works at every caret's line, Next and Previous from the primary caret's
line with wrap-around, and Clear; Next and Previous onto a hidden line expand
the regions hiding it. The `Bookmarks` are the document's, shared by its views.

Edit Bookmark Comment asks for the primary caret's line's comment. The answer
bookmarks the line and sets the comment, an empty one keeps the bookmark
without a comment, and a refusal (too long, too many) shows a notice and
changes nothing. An anchor follows the line while the prompt shows.

## Brackets and occurrences

- Bracket matching pairs the grammar's `brackets` (`Pairs.DEFAULT` for plain
  text) and skips a bracket whose token is a comment, string or escape
  (`TokenBracketFilter`). A line without tokens yet counts every bracket. A
  worker search reads a copy of the token cache taken when it starts.
- Go to Matching Bracket moves each caret beside a bracket past its partner;
  Select to Matching Bracket selects from the bracket to the partner. Partners
  within `BRACKET_SCAN` (16 Ki chars) are sought on the UI thread; one further
  away sends every search to a worker, with the view busy, applied only at the
  same revision and selections. A scroll does not end that search.
- One UI turn after a caret move, an edit or a scroll, `EditorHighlights` gives
  the view the bracket beside the primary caret with its partner, and the
  whole-word occurrences of the word at the primary caret in the visible range
  (on a worker, at most 2,000, shown when there are two or more). The partner
  is sought on the UI thread within the visible range plus 16 Ki chars on each
  side, reading at most `BRACKET_REACH` (64 Ki chars), else on a worker. An
  edit shifts both at once; a result for an older revision, or a bracket result
  after the primary caret moved, is dropped. A moved tab's new view shows both
  at once and computes them again.

## Word completion

`CompletionInput` holds one view's completion list and its keys. Complete Word
looks up the word chars before the primary caret, at most 100, in the window's
open documents, the current one first (`WordCompletion`); one match is inserted
at once, more show the list of at most 200 words, those starting with the typed
prefix first. With `editor.completionChars` above 0 the list also opens after
that many word chars are typed. While it shows, Up and Down move in it, Page Up
and Page Down by 8 rows, Enter and Tab replace the typed prefix at every caret
that ends with it, Esc closes it, typing narrows it, and any other command or a
caret moving off the word closes it.

A tab move closes the list. A tab move or the editor's dispose drops the words
of its lookup, also once posted: `CompletionInput.cancelLookup` raises the
lookup generation, and words of an older one do not apply.

## Insert Date and Time

`DateTimeInsert` runs Edit > Insert Date and Time. The chooser lists
`editor.dateFormat` first, then six common patterns (`DateTimeInsert.COMMON`),
each with the current time, and selects `ui.lastDateFormat`. The rows are
formatted on a `qcaret-cpu-` worker, since the first zoned format loads the
time-zone rules. The chosen format, in the default locale, goes to
`EditorController.insertText`, which replaces every selection as one undo step
(a block takes it on every row) and does nothing on a read-only document.
`Options.validDateFormat` checks a pattern by formatting a fixed UTC time; the
Preferences dialog refuses an invalid one, and an invalid one in `qcaret.conf`
falls back to the default.

## Insert Number Sequence

`NumberSequenceInsert` runs Edit > Insert Number Sequence.
`MainView.askNumberSequence` takes the dialog's fields as a `SequenceForm`
starting from `ui.numberSequence.*`, and a validator that builds the core
`NumberSequence`; the view never parses. The validator refuses a start or step
`NumberSequence.parse` rejects, a width outside 0 to 64 and an unknown base,
and OK is enabled only while it accepts. The answer is saved to
`ui.numberSequence.*`. One number per selection in text order, or per block row
from the top, replaces the selected text as one undo step; a read-only document
is left alone. A number outside `long` leaves the text unchanged with a notice.

## Document statistics

`StatisticsController` runs Tools > Document Statistics in a modeless dialog.
It counts the selected document's text snapshot and its non-empty selections,
in the encoding read with the snapshot, on a `qcaret-cpu-` worker, posting each
new whole percent; Refresh counts again and closing the dialog cancels the
count. A result for an older revision is dropped and the dialog says the
document changed.

| Count (`TextStatistics`) | Definition |
|---|---|
| Lines | Line breaks (LF, CR LF, CR) plus one, per counted range |
| Characters | Code points, line breaks included: a surrogate pair is one, CR LF two |
| Characters without spaces | Code points that are not `Character.isWhitespace`; a no-break space counts |
| Words | Maximal runs of such code points |
| Bytes | The text in the document's charset, plus its BOM for the document; an unencodable char or lone surrogate counts as the replacement bytes; unknown in a charset with no encoder |

Selections are counted one by one and summed, so a word cut by two selections
counts twice. `TextStatistics.Counter` encodes through an 8,192-char buffer,
carrying a surrogate pair split between chunks or buffer fills.

## Overview strip

Each editor view has an `OverviewUpdater` that computes its strip's
`OverviewMarks` on a `qcaret-cpu-` worker: the find bar's matches (at most
1,000,000) while the bar is open on the selected document, the matches of the
set last navigated or else the newest set, the bookmarks and the format error
line.

- A request waits 150 ms, so an edit burst computes once; edits, bookmark
  changes, the find query, the results and the strip's height request it.
- A result shows only while the document is at its revision and the strip at
  its height. A hidden strip (View > Overview Strip) computes nothing.
- Marks and clicks scale by model lines, so folds change neither: a mark on a
  hidden line stays, and a click there scrolls to the fold's first line
  (`DisplayProjection.rowOfLine`).

## Modified-line marks

Each editor view has a `LineChangesUpdater` that computes its gutter marks
(`LineChanges`) while View > Modified Line Marks (`ui.lineChanges`) shows them;
the view reports the toggle through `EditorInput.lineChangesShown`. A split
view computes its own.

- The baseline is `Document.savedText`: the text of the last
  `Document.markSaved` (a load, save or reload), or the initial text.
  `markUnsaved` keeps it, so a deleted file keeps its last baseline. A document
  restored from a recovery file takes the file on disk (`RecoveredBaseline`, on
  a `qcaret-io-` worker); a missing or unreadable file leaves the recovered
  text, so no line is marked.
- `LineChanges.compute` diffs the saved and current texts by line with
  `LineDiff` on a `qcaret-cpu-` worker. In a run of removed lines followed by
  added lines, the added lines pair with the removed ones as changed and the
  rest are added; removed lines alone mark the line after them, or the last
  line.
- A text change waits 250 ms; a save computes at once. A current text that is
  the saved snapshot clears the marks without a worker. A newer request cancels
  the running one, and a result shows only while the document still has its
  revision and saved text.
- A side over 100,000 lines or 16 Mi chars is not compared: the gutter tooltip
  says why. Past `LineDiff.MAX_EDITS` the changed middle of the text is one
  change.

## Bookmarks list

`BookmarkList` is the model of Search > Bookmarks > Bookmarks List. While shown
it follows the selected document, its edits and its `Bookmarks` changes;
hidden, it reads nothing.

- A read waits 150 ms, then builds the rows on a `qcaret-cpu-` worker from a
  text snapshot: the line, the comment and the line's first 160 chars, control
  chars as spaces, at most 10,000 rows. A result for an older revision is
  dropped and read again.
- Each listed row reserves 96 bytes plus 2 per char from the `MemoryBudget`;
  rows past a refusal are left out, and the summary reads "first N of M".
- Go To, Edit Comment, Remove and Copy Line act on the row's bookmark at its
  current line (`Bookmarks.line(key)`); Go To into a collapsed region expands
  it.
- Copy Line copies the whole line without its break; a line over 100,000 chars
  is read on a `qcaret-cpu-` worker under the busy cursor. An empty line copies
  nothing, as the clipboard refuses empty text. Clear All clears the listed
  document's `Bookmarks`.
