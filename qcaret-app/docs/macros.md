# Macros

A macro is a list of steps recorded from the operations the controllers run,
not from keys or widget events. `app.macro` holds the step model (`MacroStep`,
`Macro`), the text format (`MacroFormat`), the folder (`MacroStore`), name rules
(`MacroNames`), command classes (`Recordability`) and the recorder
(`MacroRecorder`). `MacroHooks`, one per `WindowSet`, owns the recording and
the runs and takes the controllers' hook calls, an editor's through its
`EditorMacros`; `MacroPlayer` runs a macro and `MacroFind` runs its find steps.
`MacroHooks` also holds `SavedMacros`, the last listing of the macros folder.
The Macros menu's commands are `CommandGroup.MACROS` commands; `MacroController`,
one per window, runs the three that open a dialog and a saved macro by name.

## Recording

One recording runs at a time in the process. It belongs to the window that
started it and takes the steps of that window's selected editor; Record Macro
in another window stops it first. Stopping keeps a recording with a step as the
recorded macro, held in `MacroHooks` until a new recording replaces it or the
process ends.

| Hook | Called from | Records |
|---|---|---|
| `commandStarting` | `ApplicationController.execute`: menu, toolbar, palette, window keys | the command, by its class |
| `editorCommand` | `EditorController.execute` for a key the editor runs itself; skipped inside `execute` above | the command, by its class |
| `typed` | `EditorController.type` | `type`; consecutive typed text merges into one step |
| `viewReplaced` | `replaceFromView`, `commitComposition` | `insert` for an input method's commit; a mouse drop or paste is left out with a notice |
| `completed` | `CompletionInput` accepting a word | `complete` |
| `found`, `replaced` | `FindController`: Find Next and Previous, typing in the bar, Replace, Replace All | `find`, `replace`, `replace-all`; consecutive `incremental` finds collapse to the last |
| `lineChosen`, `tabWidthChosen`, `dateTimeChosen`, `sequenceChosen` | the Go to Line, Tab Width, Insert Date and Time and Insert Number Sequence answers | `go-to-line`, `tab-width`, `date-time`, `number-sequence` |
| `mouse` | the editor's mouse selection, block, caret and fold calls | nothing; a notice when the selection changes |
| `notRecorded` | `ApplicationController.execute` when the focused hex pane takes the command | nothing; a notice |

A command is recorded only when `CommandStates` enables it at that moment, so
a key that ran as a no-op (Undo with nothing to undo) leaves no step that would
fail on playback. `Recordability.of` classifies every `CommandId` in a switch
with no `default`:

| Class | Commands, for example | Recording |
|---|---|---|
| `COMMAND` | caret and selection moves, line, case, indent, codec, format and fold commands, Cut, Copy, Paste, Undo, Redo, Esc | a `command` step |
| `OWN_STEP` | Find, Replace, Go to Line, Insert Date and Time, Complete Word | the step its result produces |
| `NOTICE` | file, print, compare, HyperSearch and checksum commands, tab and window switching, Preferences, the Macros menu but Record Macro | nothing; the status bar names the command |
| `SILENT` | view, theme, zoom, split and help commands, Record Macro | nothing |

## Playback

`MacroPlayer` runs one macro against the window's selected editor. It refuses
a macro without steps, a read-only document, and a window that records or runs
a macro.

- A macro without Undo or Redo steps runs as one undo step: a `Document` group
  opens before the first step and closes on every exit path, the window
  closing included. A macro with them runs without the group, since Undo cannot
  run inside an open one.
- While a run is active, `EditorController` drops `type`, `execute`,
  `replaceFromView`, `preeditFromView`, the mouse selection calls and the
  completion choice for every view of the document, and the find bar's search,
  Replace and Replace All do nothing on it. `ApplicationController.execute`
  runs only `SILENT` commands. Esc (`CANCEL`) in a view of the document stops
  the run and cancels its worker commands.
- Steps run in UI turns of at most `MacroPlayer.TURN_NANOS` (8 ms), each turn
  posted through the `UiDispatcher`; one step longer than that is not split.
  After a command step the run resumes through `BusyCounter.whenIdle` on the
  editor's busy cursor, so a sort or codec result applies before the next step.
  A step waits while a rewrap of the run's view is out
  (`FoldScheduling.whenWrapped`), so Up and Down read the new rows.
- The run's view holds its redraws (`EditorView.holdRedraw`) from start to end
  ([redraw hold](../../qcaret-ui-swt/docs/editor.md#redraw-hold)). Every
  `MacroPlayer.REFRESH_NANOS` (100 ms) a refresh turn releases the view, runs no
  step and posts the next turn after the view paints. Without these turns cocoa
  paints neither the editor nor the status bar, and win32 leaves the macro
  progress field unpainted.
- A step fails when its command is disabled, a find or Replace finds no match
  (playback never wraps), a worker command ends with an error notice
  (`EditorMacros.failed`: a stale result, a codec refusal, a format or path
  error), Insert Number Sequence overflows, or the run's tab is closed or no
  longer selected. The run stops there with the completed steps applied, and
  the notice names them: `Stopped at iteration 12 of 50: step 3, Find found no
  match`.
- A counted run ends after its count. A run to the end (count 0) stops when,
  after an iteration, the distance from the primary selection's end to the
  document end is zero or did not decrease; a find with no match ends it as
  done. A completed run shows `Macro ran 3 times`.

A replay reproduces the text and selections only from the same starting text,
selections, clipboard and settings: auto-close, the grammar's indent rules, tab
width, Indent with Spaces, fold state and wrap width.

## Macro files

`MacroStore` keeps one `<name>.qcmacro` file per saved macro in `macros/` under
the settings folder, so portable and `--settings` starts keep them there. It
lists, writes, renames and deletes on a `qcaret-io-` worker and reports on the
UI thread; a write goes to a temporary file that replaces the target. A
`macros/` folder another account owns or can write is refused for listing and
writing, and a macro file that is a link goes through `SettingsLinks.resolve`
([Settings folder trust](../../qcaret-core/docs/files-and-encodings.md#settings-folder-trust)).
Nothing watches the folder.

A name is 1 to 64 letters, digits, spaces, `-` and `_`, with no outer space,
not a Windows device name (`CON`, `NUL`, `COM1`), and unique ignoring case. A
file over 1 MiB, not UTF-8, not `MacroFormat` text, not a valid name, or a
second name equal ignoring case lists as unreadable with its reason, with one
WARN per file name.

The text is UTF-8, LF or CRLF. The first line is `qcaret-macro 1`; `#` lines
and blank lines are skipped; an optional `key Mod+Shift+1` line gives the
macro's key. Strings take JSON string escapes, so control chars, CR, LF and
surrogate pairs round-trip; a string with a lone surrogate is not written. One
line that does not parse refuses the file.

| Line | Step |
|---|---|
| `command CARET_DOWN` | a `COMMAND` class command, by enum name |
| `type "text"` | typed text, replayed one code point per call so auto-close and smart indent act as when keyed |
| `insert "text"` | an input method's commit, replayed as one typed call |
| `complete "word"` | the word replaces the identifier prefix before each caret |
| `find "text" forward case=on word=off regex=off` | `forward`, `backward` or `incremental` |
| `replace "find" "with" case=off word=off regex=off` | Replace; `replace-all` for Replace All |
| `go-to-line 120`, `go-to-line 120:5` | line, and column when not 1 |
| `tab-width 6` | 1 to 16 |
| `date-time "yyyy-MM-dd"` | a `DateTimeFormatter` pattern |
| `number-sequence start=1 step=1 pad=3 base=decimal` | `decimal`, `hexUpper` or `hexLower` |

## Macros menu

| Command | Default key | Enabled | Runs |
|---|---|---|---|
| Record Macro (check) | `Mod+Shift+R` | a document is selected and no run is active; always while this window records | `MacroHooks.toggleRecording` |
| Play Recorded Macro | `Mod+Shift+E` | a recorded macro exists and a saved macro could run (below) | `MacroHooks.playRecorded` |
| Run Multiple Times | none | a recorded or saved macro exists and a saved macro could run | `MacroController.runMultiple`: `MacroDialogs.askRunMacro`, then a run of 1 to 999,999 iterations or to the end |
| Save Recorded Macro | none | a recorded macro exists and the window does not record | `MacroController.saveRecorded`: `askSaveMacro`, then `MacroStore.save` |
| Manage Macros | none | no run is active | `MacroController.manage`: `SavedMacros.reload`, then `showManageMacros` with a `MacroManager` |

A saved macro's menu item, palette row (`Macros: <name>`) and key call
`ApplicationController.runMacro`, enabled by `CommandStates.savedMacroEnabled`:
no recording or run in the window and an editable document selected. The
dialogs' checks are `MacroController.nameProblem` (`MacroNames`) and
`MacroBindings.keyProblem`.

The status bar's macro field (`MacroDialogs.showMacroStatus`) shows `Recording
macro` in the recording window, and `Macro 12 of 50` or, for a run to the end,
`Macro 37, 45%` during a run (`MacroStatus`).

## Saved macros and keys

`SavedMacros` keeps the last `MacroStore.list` of the folder. `reload` lists it
at the start, after Save, Rename, Delete and Set Key, and when Manage Macros
opens; when the readable macros or their keys change, `WindowSet` rebuilds its
keymap with `Keymap.withMacroKeys(MacroKeys)` and gives every window the new
keymap. Setting a key in Manage Macros writes the file from its parsed steps, so
comment lines are dropped.

A macro key is a window key: `SavedMacroItems` sets it as the macro's menu item
accelerator, so the items exist from `MainMenuBar.build` on.
`MacroBindings.macro` resolves a stroke to a macro name:

| Key in the macro file | Result |
|---|---|
| held by a binding of any scope | the binding keeps it; `Keymap.conflicts` lists it, logged at start and on a change |
| held by an earlier macro | the earlier macro keeps it; listed as a conflict |
| types text, or holds Ctrl and Alt off macOS | runs nothing |
| otherwise | runs the macro |

`KeyBehavior.windowTarget` returns a `KeyTarget`, a command or a macro name, for
the main window's Display filter:

| Platform | Filter runs | Through |
|---|---|---|
| GTK 4; win32 with focus in a `Browser` | every window binding, macro keys included | `MacroBindings.windowBindingTarget` |
| GTK 3, cocoa; win32 elsewhere | a command's second keys only; macro keys stay with the menu accelerators | `MacroBindings.windowTarget` |
