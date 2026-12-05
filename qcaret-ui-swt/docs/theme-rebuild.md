# Theme rebuild

How `WindowViews` replaces a main window's controls after a native theme
switch on win32, in `ui.swt` of [qcaret-ui-swt](../README.md). The window
itself is in [Main window](main-window.md).

win32 controls read the native theme only when created, so a switch of the
side `ui.theme` resolves to replaces each main window's controls.
`Win32ThemeFollow.showOnWindows` sets the native theme, flushes uxtheme's
cached menu theme (`Win32MenuThemes.flush`) and calls `WindowRebuild.rebuild`,
which `WindowViews` implements; GTK and cocoa never call it
([native controls](theme-and-icons.md#native-controls)).

## Window slot

Each window's controllers hold a `MainWindowSlot`, not the `MainWindow`. The
slot implements `MainView` by forwarding every call to the current window, so
`ApplicationController`, its sub-controllers, their running workers,
navigation history and search results stay across a rebuild. The slot keeps
the busy count and the last dock, editor display, memory, warning, progress
row and Always on Top calls, and `replace` pushes them to the new window. The
new window takes over the old one's `NoticeQueue` (`MainWindow.takeNoticesFrom`):
the notice showing stays with the time it has left, and the waiting ones keep
their order.
`MainWindowSlotTest` calls every `MainView` method by reflection and fails on
one the slot does not forward.

## Steps

`WindowViews` rebuilds one window at a time on later UI turns, and only a
window built under the other side. Each turn does one step, so the longest
block is the window's creation or one tab:

1. Creates a `MainWindow` through `Gui`'s factory, attached to the same
   controller, registered with the event loop and hidden at the old window's
   bounds, and starts `DocumentController.stageViews`.
2. Builds one tab's views in the hidden window per turn (`StagedTabs.step`).
   The old window stays shown, keeps every tab bound and takes all input.
3. Swaps. Reads the old window's bounds, maximized, full screen and minimized
   state, the side, dock and results weights and the Workspace Browser's
   expanded folders, and calls `MainWindowSlot.replace`. Gives the new
   Workspace Browser the text of the path and filter fields
   (`BrowseBar.takeFields`) and the new results dock the old one's expanded
   sets and groups and selected row (`ResultsDock.takeState`). Then
   `DocumentController.rebindViews` closes each tab in the old window and
   attaches its editors to the staged views, with the split arrangement and
   weights, focused pane, top rows, Markdown preview content and an open
   completion list; `HexViewers.rebind` opens each Hex Viewer again. An input
   method composition is first kept as typed text. The swap then opens the new
   shell, reopens the tool windows ([Tool windows](#tool-windows)), hides the
   old shell and the windows it owns, and activates the window that was
   active.
4. Disposes the old shell on the next turn and redraws the frames of the new
   window and the windows it owns (`WindowPlacement.redrawFrame`), since on
   win32 an inactive caption can keep the old shade until activated.

A staged pane follows its document and selections, since `DisplayProjection`
takes one listener per pane. Its `StagedInput` holds the width, viewport,
overview height and modified-line reports the hidden pane would send to the
editor, and forwards the last of each at the swap. Each step first closes the
staged views of a tab that closed, moved to another window, was split or
unsplit, or was moved out of the staged tabs' order, and stages it again later;
a tab opened during the build is staged at its place. The swap adds views for
a tab still without staged ones, so no tab is lost or shown twice.

A hidden window takes the side without a rebuild, a window whose controller is
quitting gets none, and a build under way for either is canceled.

## Holds

The swap waits, checked every 250 ms (`RECHECK_MILLIS`), while
`MainWindowSlot.holdsDialog` reports a modal dialog or prompt (Quick Open and
the command palette included) or a native file, folder or print dialog
(`NativeDialogs`): disposing the shell would answer for the user or drop the
answer. It also waits while any other window shows a modal or native dialog
(`ModalShells.shown`): the new shell could open over it and leave it out of
reach. Staging continues meanwhile.

The create turn and the swap both wait while the window shows a menu bar menu,
cascade or context menu (`ShownMenus`, from `SWT.Show` and `SWT.Hide`) or owns
a visible window `WindowViews.holdWhile` marks as holding input. Preferences,
the recovery dialog and the external change prompt hold while open, since
closing them answers for the user (Later, Keep Mine, Cancel). Other windows
rebuild meanwhile. A switch back during a build disposes the hidden window and
leaves the old one; a later switch starts again.

From `rebuild` until the swap, the old window's selected tab keeps its editor
colors (`WindowViews.replacing`, read by `EditorTab.setPalette`): each
`StyledText` color change resets the line cache over the whole document, and
the four colors of a 3 million line file take 2.3 s on the UI thread (measured,
GTK 3). A window that waits for a menu or a hold takes the colors at once, so
Preferences left open shows the new palette.

## Tool windows

`RebuildState` reads, before the swap, the old window's placement, minimized
and full screen state, the active shell and the modeless windows it owns, and
reopens them on the new window. `WindowPlacement.restore` gives each new
window the bounds of the window it replaces. Under monitor-specific scaling,
SWT's default on win32, `getBounds` and `setBounds` convert through whole
points, so at 150 % an origin or size 1 px above a multiple of 3 px grows by
1 px. `Win32WindowPlacement` compares the two windows' sizes and client area
offsets, which SWT returns in fractional points, and sets the difference with
`SetWindowPos`.

`WindowPlacement.restack` (win32; elsewhere nothing) then stacks the reopened
tool windows in the old ones' order without activating them, and the shell
that was active is activated. Without it they stack in reopen order. The order
comes from `ActivationOrder`, which `WindowViews` creates at startup: shells by
their last `SWT.Activate`, since on win32 a user raises an owned window only by
activating it.

| Window | Reopened with |
|---|---|
| Keyboard Shortcuts | Its keymap and filter text |
| Show Log, other text windows | Title and text |
| User guide | Its file at the last `file:` location the browser showed, anchor included |
| Comparison windows | The `Comparison` |
| Replace reports | The `ReportInput`, which the controller keeps updating |
| Hex Viewers | Opened by `HexViewers.rebind` at the bounds `WindowHexViews.reopenAt` holds |
| Statistics, Checksums, Generate, Tip of the Day | Closed; each controller holds the closed window's display. Closing Statistics or Checksums cancels a running count or checksum run |

A reopened window loses its scroll position and selection. The modal windows
(Manage Macros, Quick Open, the command palette, Search) hold the swap.
