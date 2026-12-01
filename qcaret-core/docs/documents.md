# Documents

Text storage (`core.buffer`), the document model and its file loads and saves
(`core.document`), editing commands (`core.edit`) and XML and JSON formatting
(`core.format`), of [qcaret-core](../README.md).

## Text storage

`RopeStorage` holds the text: an AVL tree whose nodes each hold one immutable
`String` leaf of at most 2 Ki chars plus the length and line breaks of the
subtree. An edit rebuilds the leaves it touches and copies the path to them.
`snapshot()` returns the current root as an immutable `TextSnapshot` in O(1),
for reading on a worker. `TextStorage` (mutable) and `TextSnapshot` read
through `TextContent`: `CharSequence`, `lineCount`, `lineAt`, `offsetOfLine`,
`lineLength`, `line`, `readChunks`, `lineView` and `cursor`.

Line breaks are LF, CR LF and CR; lines are zero-based. A CR LF pair split
across two leaves is one break: each node counts a trailing CR as a break, and
joining a node that ends with CR to one that starts with LF subtracts one
(`LineBreaks`). Leaf scans use `String.indexOf`, also for CR LF text.

| Read | Use | Cost |
|---|---|---|
| `charAt` | Random access | One descent per leaf change; too slow for a per-char walk of a large text |
| `cursor(offset)` | Sequential per-char reads, forward or back (`TextCursor`) | Copies one leaf at a time into a `char[]`; one descent per leaf |
| `readChunks` | Bulk reads | Passes each leaf range to a `ChunkVisitor` |
| `lineView(line, view)` | One line without copying (`LineView`, reused) | One descent; reads the leaf in place |
| `line(i)` | One line as a `String` | Copies the line |

A `TextCursor` and a `LineView` belong to one thread and read the text version
they were positioned on.

## Document model

`Document` holds the text of one open file: a `RopeStorage`, its revision, undo
history, line ending counts, encoding and dirty state. One thread edits it, the
first to call a mutating method (the UI thread); a mutation from another
thread, or from a listener while it is being notified, throws
`IllegalStateException`. Workers read `snapshot()`, a `DocumentSnapshot`
(revision, undo state, text, encoding, line ending) taken in O(1).

`tabWidth()` (1 to 16, default 4) and `insertSpaces()` are per document; they
change no text.

### Edits and change events

`apply(EditBatch, origin, after)` applies non-overlapping `Replacement`s given
in the current text's coordinates, highest offset first. Each applied batch,
undo step and redo step increments `revision()` (a `long`, never reused) and
fires one `DocumentChange` to `DocumentListener`s: the revision, the cause
(`EDIT`, `UNDO`, `REDO`) and one `TextEdit` per replacement, by ascending
offset in the text before the change, with the removed and inserted text, the
start line and the line breaks in each. Applying the edits highest offset first
to the text before the change reproduces the text after it. A read-only
document refuses `apply`, `undo` and `redo`.

`applyInBlock` applies a batch and leaves the origin model in block mode with
the given block; a line past the new text's end becomes the last line. An undo
or edit that leaves the model's block lines gone leaves block mode.

### Input method composition

`preedit(offset, text)` replaces an input method's composition text outside
undo: the undo state, and so the dirty state, stay as they are, and the change
fires with cause `PREEDIT`, which recovery skips. It replaces only the current
composition; `offset` places a new one, and no call removes other text. Undo,
redo and `beginGroup` remove the composition first. `apply` refuses while one
shows, since the batch's offsets would include it, so callers run
`clearPreedit()` before computing an edit.

### Undo

| Rule | Behavior |
|---|---|
| Step | One batch, or every batch between `beginGroup` and the outermost `endGroup`, which `ChangeComposer` composes into one batch: one revision and one `DocumentChange` on undo and redo |
| Coalescing | A `TYPING`, `BACKSPACE` or `DELETE` batch merges into the previous step of its kind when it continues it at every caret, within 1 s, with no caret move (`SelectionModel.set`), command, undo, redo or save in between. Typed whitespace after a non-whitespace char starts a new step |
| Multi-caret | A batch is one step whatever its replacement count |
| Redo | Discarded by any new step |
| Bounds | `UndoLimits`: 10,000 steps and 64 MiB of removed and inserted text by default; the oldest steps drop first, the newest is always kept |
| Selections | A step records its origin `SelectionModel`'s selections before and after; `undo(target)` and `redo(target)` restore them into `target` |

`isDirty()` is the undo state differing from the one `markSaved(snapshot)`
recorded, or the encoding differing from the saved one. Undoing back to the
saved state clears it; once the saved state's step is dropped, undo cannot
clear it. `Document.markUnsaved` makes a document dirty until the next
`markSaved`, for a buffer whose file was deleted; undo cannot make it clean.

### Positions and selections

| Class | Contract |
|---|---|
| `Anchor` | A live offset mapped through every change with its `Bias`: `BEFORE` stays before an insert at it, `AFTER` moves past it. A position inside a removed range goes to the start (`BEFORE`) or the end (`AFTER`) of the inserted text |
| `PositionMap` | `positions().map(revision, offset, bias)` maps an offset from an earlier revision through a log of the last 10,000 batches and at most 1,000,000 replacements; older revisions give `UNMAPPABLE` |
| `Selection` | Anchor, caret and preferred visual column; empty is a caret |
| `SelectionSet` | Immutable, sorted, with one primary; selections that overlap or touch merge when the set is built. A set from `apart` (the occurrence commands) keeps two non-empty selections that only touch apart, and so does every set mapped from it |
| `SelectionModel` | One view's selections, from `Document.newSelectionModel()`, mapped through every change: a caret moves past an insert at it, a range does not grow at either end. `set` is a user move and ends typing coalescing. An offset that `set` or a change leaves inside a CR LF or a surrogate pair moves to the pair's start, so no selection reaches the widget there |
| `BlockSelection` | Lines and visual columns (`Columns`: tabs to the next stop, East Asian wide chars and `ControlChars` control chars 2); `rows` gives one `BlockRow` per line |

A `BlockRow` carries the spaces typing must insert to reach the left column on
a short line. A column edge inside a tab, wide char or control char takes that
char whole. A block as wide as nothing has empty rows, placed before a tab or
wide char its column falls inside. In block mode the `SelectionModel` maps the
block's lines and rebuilds its selections.

### Line endings and encoding

The text keeps every CR, LF and CR LF as read, and a save writes them back
unchanged. `lineEndings()` counts each kind, updated per change from the
replaced range and one char on either side; `isMixed()` drives the status bar's
"Mixed". `lineEnding()`, what Enter inserts, is the most frequent kind at load,
the first seen on a tie, or `LoadOptions.empty` (LF in `LoadOptions.DEFAULTS`)
for a file without breaks. `setEncoding` changes what the next save writes and
makes the document dirty until then.

## Loading and saving

`DocumentFiles.load` and `save` run on a worker (`@WorkerThread`) and check
their `CancellationToken` per block.

### Load estimate and reservation

- `estimate` reads the size and the first 64 KiB and returns a `LoadCost`. A
  char costs 1 byte when the sample is ASCII and 2 otherwise; a UTF-16 or
  UTF-32 BOM divides the char count by 2 or 4. The peak is the text plus the
  load's buffers (at most 5 MiB); the retained cost is the text plus undo
  headroom of the same size, at most `UndoLimits.maxBytes` (64 MiB by default).
  `reserveBytes()` is the larger of the two.
- `LoadReservation.reserve` holds `reserveBytes()` from the `MemoryBudget`.
  `setProgress` passes the file bytes read at each `charge`, on the loading
  thread; a retry with another charset counts from the start.
- During the load, `charge` raises the hold by what the text read so far costs
  over the estimate at that point in the file, since an ASCII sample can hide 2
  bytes per char later. A raise the budget refuses ends the load with
  `LoadTooLargeException`, whose cost is projected from the text read.
- `keep` lowers the hold to `LoadedFile.retainedBytes`, measured from the
  leaves, and hands it to the caller until the document closes; `close`
  releases the rest and belongs in a `finally` block.

### Load

Load holds no copy of the file (at most `Integer.MAX_VALUE - 8` bytes). The
first 64 KiB give the forced charset or `EncodingDetector.candidates` and the
binary check; `BinaryFileException` for a binary file unless
`LoadOptions.asBinary()` (ISO-8859-1, which maps every byte). With
`LoadOptions.modelines` the last 4 KiB are read too, for a modeline charset, and
`LoadOptions.configured` is the EditorConfig charset; both reach detection only
without a forced charset. A file of 0 bytes with neither a forced nor a
configured charset takes `LoadOptions.emptyCharset` when set (reason `EMPTY`),
else detection.

Each candidate takes one `LoadPass`: 1 MiB blocks are digested, decoded
strictly into a `DocumentBuilder` (rope leaves and line-ending counts) and the
chars encoded back against the same bytes. A candidate that fails ends its pass
at the failing byte and the next starts over, so a file in its first candidate
is read once and a windows-1252 file twice. The last candidate's failure is
`TextCodingException` with the byte offset. The windows-1252 fallback never
fails: 0x81, 0x8D, 0x8F, 0x90 and 0x9D read as U+0081, U+008D, U+008F, U+0090
and U+009D and encode back ([Encodings](files-and-encodings.md#encodings)).

- One channel serves every pass, so a file replaced by a rename during the load
  stays the file opened. The digest and text come from the same pass, and a
  write in place between passes is not noticed by the load.
- `LoadedFile.roundTrips` false means the bytes would change on save; the
  caller opens the document read-only and names the encoding. A charset with no
  encoder never round-trips.
- `LoadedFile.baseline` holds the stamp read before the bytes and the SHA-256
  of the bytes read.
- `x-JISAutoDetect` reads the file as one block, charged to the reservation:
  it is the one JDK 21 charset measured to decode split input differently.

### Reload

`reload` compares a file with an open document's text without holding the
file's text and returns a `ReloadedFile`. It reads as a load does, into a
`TextSink` instead of a `DocumentBuilder`.

1. The first pass (`TextDifference.Prefix`) finds the common prefix, the char
   count and the line endings; equal texts end there.
2. The second (`TextDifference.Span`) compares each later char with the current
   text's char at the same distance from the end. A run of equal chars is only
   counted and joins the span when a later char differs, so the run left at the
   end is the common suffix, and the rope builder holds only the span.

A second-pass digest or char count that differs from the first is an
`IOException`: the two passes must describe one file. `roundTrips` comes from
the first pass, as for a load.

`LoadReservation.reload` charges the buffers, the inserted text twice (a
`String` and the rope's leaves) and the removed text once (the undo step's
`String`), the heap `Document.apply` reaches, and the caller holds it until the
span is applied. Charges draw on the budget only past the document's undo
headroom, so a document at the budget limit reloads a span of up to about a
third of its headroom. The span runs from the first difference to the last, so
two edits far apart cost the text between them. A larger span fails with
`LoadTooLargeException`: two copies of a text at the limit do not fit the heap.
The undo step of a span past the headroom stays uncharged once applied.

### Save

Save encodes the snapshot once to find an unmappable char
(`TextCodingException` with the char offset, no file touched), then writes the
BOM and the text through `SafeSave` and returns a `FileBaseline`: the new stamp
and the SHA-256 of the bytes written. The caller passes the stamp to the next
save and the snapshot to `markSaved`.

## Editing commands

`core.edit` holds functions from a `TextContent` and a `SelectionSet` to an
`Edit` (the batch and the selections after it, or null to map them), so a
controller applies each as one `Document.apply`. A line a selection touches
holds part of it; a range ending at a line's start leaves that line out. Each
class's Javadoc gives its commands' rules.

| Class | Commands |
|---|---|
| `LineEdits` | Duplicate, move lines (touching blocks move together), delete lines, join, upper and lower case, indent and outdent, the Tab key, split a range into one selection per line |
| `LineTransforms` | Sort (code unit, descending, ignoring case, numeric), reverse, remove duplicate or blank lines, trim, indentation to spaces or tabs |
| `BlockEdits` | Typing, Backspace, Delete and paste in a `BlockSelection`: a short row is padded with spaces, and paste gives each row one line |
| `Moves`, `Words` | Caret steps by char (a CR LF and a surrogate pair are one) and by grapheme cluster (`Clusters`), smart Home and End, word moves. `Words` is the word rule for moves, double-click, occurrences and Delete Word |
| `CommentEdits` | Toggle line comments, or a block comment per block of lines when the grammar has no line comment; toggle block comments |
| `Occurrences` | The next exact occurrence of a text, wrapping, every occurrence without overlap, whole-word occurrences in a range; none starts or ends inside a CR LF |
| `CaseEdits` | Upper, lower, title and swap case, one code point at a time (the word at a caret) |
| `WordDeletes` | Delete Word Back and Forward at each caret; a line break goes alone, a CR LF as one |
| `Transpose` | Each caret swaps the grapheme clusters on its sides, never across a line break; two or more ranges rotate their texts |
| `SelectionExpansion` | Expand Selection (word, quotes, brackets, lines, text; null when the bracket scan bound ended the search) and Select Line |
| `CodecEdits`, `TextCodec` | Encode/Decode on each non-empty selection: Base64 and RFC 3986 percent-encoding of UTF-8 bytes, XML entities, JSON string escapes |
| `ParagraphWrap` | Wrap Paragraph at a column |
| `AutoClose`, `Pairs` | Auto-closed pairs per caret (`Pairs.DEFAULT` `() [] {} "" ''`); null when no caret uses a pair, so plain typing applies |
| `Brackets` | The partner of the bracket beside a caret within bounds; a `Filter` leaves out brackets (the app passes those in strings and comments); `NONE` or `BEYOND` |
| `NumberSequence` | Insert Number Sequence's numbers; `values` throws `ArithmeticException` when a number leaves `long` |
| `WordIndex` | The distinct words of a text for completion (letter or `_` first, 2 to 100 chars, at most 100,000); prefix lookup ignoring case |

`LineTransforms`, `CodecEdits`, `Occurrences`, `ParagraphWrap`, `Brackets`,
`SelectionExpansion` and `WordIndex` check a `CancellationToken`, for a worker.

A line command never puts a CR directly before an LF, which would join two
breaks into one. Lines it would change that way stay as they are, and
`Edit.unchanged` counts them; when nothing else changes, the batch is empty.
Move Lines, Delete Lines, the `LineTransforms` commands and a `Transpose`
rotation follow this rule. A sort or reverse leaves each break in its place, so
offsets and selections stay, and `SelectionModel` moves one that lands inside a
pair. `NumericKeys` keys a numeric sort on the number at a line's start
(optional sign, ASCII digits, optional fraction, compared as `BigDecimal`);
lines without one follow in their order.

Encode/Decode converts every selection or none: `CodecException` names the
first refused range (1-based). A decode to bytes that are not UTF-8 is refused,
never decoded with replacement chars, and so is an encode of an unpaired
surrogate. `XmlEntities` unescapes the five XML entities, the 252 HTML 4.01
names and numeric references, and leaves any other `&` text as it is.
`JsonStrings` refuses a malformed escape or an escaped surrogate without its
pair.

## Path at the caret

`PathAtCaret.find` (`core.text`) returns the path at a caret in a line's text,
with an optional line and column, and marks a URL; nothing is read from disk.

- A caret between a pair of `"`, `'` or `` ` ``, counted in pairs from the
  line start, takes everything between them.
- Otherwise the run of chars around the caret, or ending at it, stops at
  whitespace, quotes and `< > | ( ) [ ] { } , ; = * ?`; trailing `.` and `:`
  are dropped.
- A trailing `:line` or `:line:column`, from 1, is split off. A single letter
  and a colon is a drive, so `C:\a.txt` keeps its drive; a number past `int`
  stays in the path.
- A run starting with a scheme of two or more chars and `://`, or with
  `mailto:`, `data:`, `javascript:`, `tel:` or `urn:`, is a URL.

## XML and JSON formatting

`Formats.run` in `core.format` runs Pretty Print, Minify or Check for XML or
JSON over each non-empty selection, or the whole text when every selection is a
caret, and returns a `FormatResult`: an `EditBatch` with the selections after
it, or the first `FormatError` (offset, line, UTF-16 column, reason), never
both. An error in any range fails the run. Pretty Print and Minify refuse what
Check reports. The whole text must hold one complete document.

An XML Pretty Print or Minify with neither an edit nor an error sets
`FormatResult.kept` (`KeptContent`, found by `XmlKept`): in the first range
that has one, the first element in text order whose content stays as written
and holds an element, comment or PI beside text (`TEXT`), beside CDATA and no
text (`CDATA`), or under `xml:space="preserve"` (`PRESERVE`); a fragment's top
level holding text reports a null element. It carries the start tag's offset
and line, and for `TEXT` whose chars outside XML whitespace are all spaces,
format or control chars (U+00A0, U+200B), the first of them. Content of text
and CDATA only is not reported: laying it out would change nothing. JSON and
an edit leave `kept` null.

An XML selection holding anything but one top-level element (siblings, or text
beside an element) is a fragment: `XmlCheck` parses it inside a synthetic root
that adds no line, so a parser column on the first line drops the root's
length, and an error past the selection lands at its end. An XML declaration or
a DOCTYPE in a fragment is an error at its position. The fragment's top level
is laid out like an element's content, at the selection's base indent;
non-whitespace text there makes it mixed content, left verbatim.
`FormatResult.fragment` reports a fragment.

Formatting inserts or removes whitespace (space, tab, CR, LF) between tokens
and nothing else: attribute spacing inside a tag, string escapes, number
spelling, comments, PIs, CDATA and the DOCTYPE keep their text. Whitespace
before a range's first token and after its last stays. `FormatLayout` gives the
indent unit, the inserted line break, JSON strictness and the output limit; a
range whose output would pass the limit fails with an error. Each line Pretty
Print inserts into a selection starts with the spaces and tabs that start the
selection's first line. A selection endpoint in a token keeps its place in it;
one in a changed gap moves before the next token. Each range's replacement
leaves out the prefix and suffix that did not change.

| | XML | JSON |
|---|---|---|
| Check | JDK SAX parser over the range as a character stream, not namespace aware | `JsonLayout`: RFC 8259, plus `//` and block comments unless `strictJson` |
| Laid out | The top level and every element content except mixed content (non-whitespace text or CDATA beside anything), text-only content, and elements under `xml:space="preserve"` (`xml:space="default"` resets it); such content stays verbatim to its end tag | Every container |
| Pretty Print | One item per line, one indent per open element; an element holding only whitespace becomes `<a></a>` | One member or element per line, `": "` after a name, `{}` and `[]` kept on one line |
| Minify | Removes the gaps Pretty Print would replace | Removes every gap; keeps block comments and refuses a `//` comment |
| Depth | Two iterative passes | One iterative pass with a byte stack |

`XmlCheck` parses through `SecureXml.checkWellFormed` ([XML
parsers](grammars.md#xml-parsers)): an internal DTD subset is read, nothing
outside the text is. The parser's line and column map to an offset with LF,
CR LF and CR each ending a line, the column counted in UTF-16 code units.

In lenient JSON a comment that followed a line break goes on its own line at
the depth of its container; one on the line of the token before it keeps its
gap; a line comment is always followed by a line break. `FormatResult.comments`
reports a comment. Trailing commas, single quotes, unquoted names, `NaN` and
`Infinity` are errors in both modes.

The run checks its `CancellationToken` on every parser read and every 4,096
output steps.

### Caret paths

`CaretPath.find` returns the path at a caret in the whole text, or the first
error before the caret; malformed text at or after the caret does not count.

| | XML (`XmlPath`) | JSON (`JsonPath`) |
|---|---|---|
| Form | `/a/b[2]/c`, `/a/@name` | `$.a[1].b`, `$['key']` |
| Index | From 1, only where a sibling has the same name, counting siblings after the caret | From 0 |
| Names | Prefixes as written | A name outside `[A-Za-z_$][A-Za-z0-9_$]*` goes in `['...']`, with `'`, backslash and control characters escaped |
| Read | `XmlCheck` over the whole text, as a fragment when it holds more than one root; then `XmlLayout.items`, which splits malformed text up to the first construct that does not end | `JsonLayout.scan`, which hands each token to `JsonPath` and stops at the caret |
| Caret off an element or value | Text, CDATA, a comment or a PI gives the enclosing element; outside every element, `/` | A closing bracket, or a comma or gap after a comma, gives the container; whitespace before the first token or after the last, `$` |

A caret on a tag's `<` is in the tag, one after its `>` is not; a caret
touching the end of a JSON token counts as on it. An XML caret inside a
construct that does not end is an error.
