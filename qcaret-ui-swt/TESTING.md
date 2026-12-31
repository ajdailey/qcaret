# qcaret-ui-swt testing

## Harness

Tests tagged `swt` open real windows; each host runs or skips them as in
[GUI tests](../docs/building.md#gui-tests).

- `HangWatchdog`, registered through `META-INF/services`, runs around every
  test: a test that goes 120 s (`qcaret.test.hangSeconds`) without
  entering `EventLoop.runUntil` or `drain` prints every thread's stack and
  halts the test JVM, so a native call that blocks the main thread ends the CI
  job with a stack. The bound restarts at each entry, so a long test is not
  halted for its total time.
- `TrimCacheRestore`, registered like `HangWatchdog`, restores SWT GTK's window
  trim cache, `~/.swt/trims.prefs`, before and after each test, so a trim one
  test records does not size every later shell.
- `DarkPreferenceReset`, registered like `HangWatchdog`, turns GTK's dark theme
  preference off after each `swt`-tagged class; GTK keeps it for the process.
- `ModalStackingCheck`, registered like `HangWatchdog`, fails a `swt`-tagged
  test when a shell shows while a visible modal shell does not own it. It
  covers the Display `@BeforeEach` created, not one created in the test method.
  Mark a test that opens several dialogs at once `@ModalStackingCheck.Stacks`.
- A test waits on the effect it asserts, never a fixed time, through
  `EventLoop` with `EventLoop.BOUND` (30 s):
  - `runUntil` dispatches events until a condition holds.
  - `drain` dispatches until nothing is pending. A timer or GTK frame
    callback due later is not pending, so wait on its effect with `runUntil`.
  - `awaitPaint` drains, redraws a control and waits for its Paint, then
    drains again; every capture calls it.
  - `awaitScreenChange` polls a screen area against an earlier
    `Pixels.screen` copy, for a native menu, combo list or tooltip, which
    sends no event once drawn.

  A fixed wait stays only for an elapsed time under test or a "nothing
  happened" check with no later marker.
- Post input through `PostedInput`: `move` waits for the next SWT MouseMove,
  since a GtkButton drops a press that comes before its enter event. `hover`
  waits only for the cursor location, for a move onto a WebKit view.
- A `runUntil` condition that prints a control must space its prints with
  `PrintPacing`: win32 `readAndDispatch` runs `asyncExec` runnables only on an
  empty message queue, and a print per check keeps the queue from emptying.
- Every test builds its windows over `RecordingPrograms`, which records each
  launch, starts no program and returns false, so the failure notices run. A
  test that reached `SystemPrograms.DESKTOP` would start the desktop's default
  browser, which keeps the test JVM's output open and holds the build after
  the tests end.
- A test's teardown disposes the Display in `finally`: an exception from an
  earlier teardown call otherwise leaves it open, and every later class in the
  JVM fails with `Not implemented [multiple displays]`.
- No test opens a popup under a pump: a win32 popup would block.
- Print a control through `ControlPrint`. `of` retries a failed or all-black
  print for up to 5 s; when none succeeds, a pixel check skips and `save`,
  which writes a PNG, fails. A check that needs a new state uses `until`, since
  a win32 print under a covering window can return an earlier frame.
- Windows 11 shows a new shell scaled and blended while its opening animation
  runs, and draws the active window's shadow below it. A screen read of a new
  shell must repeat until it shows the expected state (two matching reads are
  not enough), and an area read from the screen must lie outside the active
  window's shadow.
- A test that reads screen pixels calls `ScreenProbe.assumeShows` first: a
  probe child filled with a known color must read back through `GC.copyArea`,
  or the test aborts with the platform and the color read. A covering window
  and GTK 4 fail the read. A print read checks a known color with
  `ScreenProbe.assumeDrawn`.
- A pixel check reads its image through `Pixels.read`, and every Display copy
  goes through `Pixels.screen`. Both keep coordinates logical and colors exact
  at 200 %, where cocoa's `Image.getImageData()` blends fill edges and reads a
  `GC.copyArea` image as white.
- A test that posts a press through `notifyListeners` and dispatches events
  before the release must drop real `MouseMove` events in a Display filter
  added before the window opens, as `EditingSurfaceTest` does: real pointer
  motion without `BUTTON1` ends the posted drag.
- The root POM sets `GTK_IM_MODULE` from `qcaret.test.im`, by default
  `gtk-im-context-simple`. Under the ibus input method the desktop session's
  daemon holds each key until it answers, which can delay posted keys past a
  test's bound. `IBusSession` sets `ibus` for its driver JVM.

### GTK theme

The module POM sets `XDG_CONFIG_HOME` to
`src/test/resources/gtk-config/adwaita`, so the tests take Adwaita and the dark
switch runs on every Linux host. Three more surefire executions run single
classes:

| Execution | Classes | Setting |
|---|---|---|
| `light-only-gtk-theme` | `LightOnlyThemeTest` | A missing GTK theme |
| `autoscale-150` | `TableFitSurfaceTest`, `BoxDriftSurfaceTest`, `HexCanvasSurfaceTest` | `-Dswt.autoScale=150`, which rounds between points and pixels on win32 at any monitor scale; GTK places widgets unscaled |
| `pseudo-locale` | `PseudoLocaleSurfaceTest` | `-Duser.language=en -Duser.country=XA` |

`LightOnlyThemeTest` and `PseudoLocaleSurfaceTest` skip in the default
execution. Every execution must keep `@{qcaret.test.agent}` in its `argLine`,
so `-Pcoverage` measures it ([Coverage](../docs/building.md#coverage)).

### GTK 4

Under GTK 4 the window cannot grow past the screen, `Control.print` can draw
nothing (SWT issue 2819) and `GC.copyArea` from the Display reads white, so the
checks that need them skip there. `EditingSurfaceTest` paints the text into an
image with a Paint event where `Control.print` fails.

### Screen size

CI runs Xvfb at `-screen 0 1280x1024x24`. The first `EventLoop.runUntil` in a
test JVM (`UiLoop.runUntil` in `qcaret-launcher`) prints `Screen: primary
monitor` with the bounds and client area. On a 640x480 screen, tests that open
a window at a set size or position fail for want of room.

### Skips

Every assumption names its reason, which surefire's XML records in the skipped
test case.

Browser tests skip through `BrowserHosts.assumeBrowser`, which creates a
browser with the product's factory and skips with
`BrowserPreview.unavailable`'s reason when that fails, as on a Linux host
without WebKitGTK 4.1. The Linux CI test jobs and the build image install
`libwebkit2gtk-4.1-0`, so these tests run there.

A test must not race a real browser's load against a bound: cocoa and GTK
resolve that race opposite ways. Build the window over `UnboundDispatcher`,
which schedules no bound, call each expiry directly, and give real loads 90 s.

A test disposes a real browser, or its Display, only after the browser's
first page loaded: `BrowserHosts.awaitCreated` loads an empty page, and a
pane test waits for the pane's own page. A dispose while WebView2 still builds
its controller can hang `DestroyWindow` past the hang limit. A test that closes
a pane before its first page loads calls `BrowserPreview.awaitClosedBrowsers`
before disposing the Display, as quit does.

## Coverage

Each class sits in the package of the code it covers. Rows name what a class
guards; the test methods hold the cases. `TabsProbe`, `OpenTabsProbe` and
`MacroPlaybackProbe` are benchmarks, described in
[qcaret-bench](../qcaret-bench/README.md).

### Harness

| Class | Covers |
|---|---|
| `HangWatchdogTest` | The dump names the test and holds the calling thread's stack |
| `TrimCacheRestoreTest` | The trim file restored after a test overwrites it |
| `DarkPreferenceResetTest` | On GTK, a new `Display` light after the one before it preferred dark |
| `ScreenProbeTest` | The probe's skip under a covering shell (GTK 3) and its pass otherwise |
| `PixelsTest` | `Pixels.read` sampling at 200 % |

### Main window, menus and toolbar

| Class | Covers |
|---|---|
| `MainWindowTest` | The requested client size and position under X11, clamping to the work area, close requests, the dispatcher after disposal |
| `MaximizeRoundTripTest` | A window placed, maximized before `open`, then unmaximized saves its placed client size. Regression: GTK 3 under Wayland restored it larger, so each session grew the saved window. Skips where no shell maximizes (Xvfb without a window manager) |
| `EncodingCascadeTest` | The Other encoding cascade filled in slices. Regression: one fill of every charset blocked the GTK 4 UI thread at startup |
| `ShellWindowTest` | The shell's command states, reused tab menu, font change, status fields, warning marker and read-only binary view |
| `ToolbarAndMenusTest` | The toolbar, editor and tab menus, menu icons, tool window menus and accessible names; no repeated mnemonic in any menu |
| `ToolbarOverflowSurfaceTest` | Hidden buttons listed under More at any width, and no cut button |
| `MarkdownPreviewSurfaceTest` | The preview switch and modes, sync scrolling, the Browser item's reason, keys from the preview, Find from Preview |
| `HeadingJumpSurfaceTest` | A `file.md#id` request opens in Split with the editor and preview at the heading |
| `PicturesTest` | Every format decoded; a small file of a gigantic picture, or one scaled to it, refused. Regression: 48 KB filled the heap |
| `BrowserPaneTest` | The real browser: no `file:` or remote request from a page, links canceled and forwarded, no window of the engine's, the pane's own scroll, and each failure path running once. Loopback servers count requests. Regression: `<link rel=preconnect>` connected |
| `BrowserRetirementTest` | A browser closed before its first `completed` event lives in the hidden shell until that event or the bound. Regression: a dispose while WebView2 still built its controller hung `DestroyWindow` |
| `BrowserPreviewSurfaceTest` | The Browser renderer in a window: the switch to and from Basic, theme, failure fallback, keys. Regression: on win32 the window's accelerators never see a key pressed in WebView2 |
| `ContextMenusTest` | The editor menu's cascades, the status bar's popups, and the results and bookmarks dock menus by pointer and keyboard |
| `MemoryGaugeTest` | The memory indicator: its toggle, figures, click, fill and accessible name |
| `MenuIconsTest` | The command-to-icon table, both inks at both sizes, `MenuIcons` per platform |
| `TabMoveGuiTest` | Tab moves by menu and drag over real shells, and a dragged-out unsaved tab surviving the source window's close |
| `LiveThemeGuiTest` | A rebuild through `Win32ThemeFollow` on every platform carrying the window's state, its deferrals, and flat resource counts. Regression: tool windows reset, closed or reopened out of order |
| `MainWindowSlotTest` | Every `MainView` method, found by reflection, forwarded by the slot, so a method added later fails until the slot forwards it |
| `KeyboardMenuTest` | Where a keyboard menu opens, and Shift+F10 requesting one menu on GTK. Regression: GTK 4 `getBounds` leaves the header out |
| `FocusCycleGuiTest` | Focus Next and Previous Region through every region in order, also twice in one event-loop turn |
| `ViewFocusGuiTest` | A file shown in an inactive window leaves the active window alone, and its editor takes the focus once the window activates |
| `TabStripGuiTest` | The close button, menu requests on the tab row, and drags that move nothing |
| `OpenSelectionGuiTest` | A multi-file open: on every UI turn the selected tab and shell title are the controller's. Regression: the title painted `Untitled 1` beside a file's tab |
| `TabCloseSurfaceTest` | Closing the shown tab selects the next, else the previous. Fails when `TabStrip` acts on the `Selection` a dispose fires |
| `DeferredDisposalTest` | A control hidden at once and disposed later |
| `TabStripButtonsTest` | The tab strip's buttons, list menu and wheel stepping with 30 tabs in a 700 px window |
| `DialogTextGuiTest` | An `&` in `ErrorDialog`, `HistoryField` names, and shortcut lists showing every cell whole |
| `WindowDialogsGuiTest` | Which prompts are modal, which windows are reused, replaced or resizable, and each prompt's answer |
| `ToolWindowFitGuiTest` | Dialogs fitted inside the work area; HyperSearch's remembered size |
| `AlwaysOnTopWindowTest` | View > Always on Top per platform, and its toggle |
| `CaretCommandsSurfaceTest` | Insert Number Sequence; View > Full Screen each way with the saved bounds unchanged |
| `WindowStackingTest` | Each platform's reflected SWT members (fails after an SWT upgrade removes one), and always-on-top and minimize per platform |
| `PrintJobNamingTest` | Only cocoa names the job before the dialog; on macOS the reflected members and the name in the print info |
| `WindowIconsTest` | Dialogs carry their owner's images without disposing them; on GTK under X11 `_NET_WM_ICON` (skips without `xprop` and `xwininfo`) |
| `WindowBusyCursorTest` | The busy cursor over the shell, its editors and owned shells, and an editor's own busy count |
| `PlatformTraitsTest` | Every value and seam class of the four `PlatformTraits` classes on any host, and no boolean method but the value traits |
| `PlatformBehaviorTest` | Each view-layer platform branch on the running platform |
| `Win32HeaderTextTest` | Header text shortened with `...` for a narrow column, the whole text as tip |
| `Win32MenuInkTest` | `Win32MenuBehavior.ink` following the native menu side before and after a flush |
| `Win32MenuThemesTest` | Every foreign name and uxtheme ordinal 136 resolving. Fails after a JDK or Windows change removes one |
| `Win32ElevatedDropTest` | The classic drop for an elevated window: its names resolving, registration only when elevated, a failure returning false, SWT's window procedure restored. Fails after an SWT or JDK change removes a member |
| `Win32BrowserBehaviorTest` | Which keys from a browser open a menu, the reflected SWT members, and Alt+F posting one menu request. Do not open the menu: a win32 menu loop would block the test |
| `WindowPlacementTest` | Each platform's `WindowPlacement`: maximizing, fitting, restoring and restacking |
| `ActivationOrderTest` | Shells ordered by last activation |
| `GtkX11RaiseTest` | The reflected SWT members on Linux, and on GTK 3 under X11 a raise activating a window behind another |
| `Gtk3NativeNamesTest` | The reflected SWT members on Linux, and names read back through `AtkNames` |
| `LoadedToolkitTest` | GTK 3 or GTK 4 traits from the recorded GTK version, and the fallback report |
| `AccessibleNameTest` | Accessible names, descriptions and the group role |
| `TabTextsTest` | Tab names and help with `&` as written. Regression: VoiceOver read the tab group as `x&&y.csv` |
| `CocoaMenuBehaviorTest` | The pop-up point and the open-document listener, without a display |
| `CocoaAccessibleLabelsTest` | `AXShowMenu` and `AXChildren` on the editor, preview and tab frame. Writes what SWT alone reports to `target/diagnostics/cocoa-accessible/`. Regression: the Basic preview's `AXShowMenu` opened nothing, and no walk reached a pane |
| `CocoaPaneMenuTest` | cocoa only: repeated `AXShowMenu` on a preview opens one menu each time. Regression: the preview's menu did not open |
| `CocoaWindowMenuTest` | cocoa only, in a real window: `AXShowMenu` on each view, dock and file tab opens its menu in place. Regression: an unselected tab's action opened the selected tab's menu |
| `CocoaTabElementsTest` | The per-tab accessible elements on any host. Regression: a tab's action moved the focus to the editor |
| `DocumentBehaviorSurfaceTest` | File drop, the load row, Mod+drag, Recent and Recently Closed, encodings, the prompts, `AppMenu.open`. A real drag is not simulated |
| `SwtUiDispatcherTest` | A canceled timer does not run; cancel after dispose does nothing |
| `BrowserPaneLocationTest` | `BrowserPane.same` fragment matching, including cocoa's `about:blank%23id` |
| `LinkGesturesTest` | A navigation is followed once after a gesture within its time limit and dropped otherwise; with the win32 rule every top-frame one is followed. Without a browser |
| `BrowserKeysTest` | The Workspace Browser's keys: Delete everywhere, Backspace only on macOS, F2 |
| `DocumentEventLoopTest` | Open-document events collected in order, and `await`'s limits under a fake clock |
| `PdfPrinterTest` | The GTK 4 PDF dialog's proposed name and the print job name |
| `ChecksumSurfaceTest` | The Tools menu's cascades, Generate and Verify Checksums. Regression: cocoa `Text.append` on an empty field drew Helvetica in black |

### Editor

| Class | Covers |
|---|---|
| `EditorSurfaceTest` | Key edits, undo and Save through the model; word wrap on a 200,000-line file with no long UI stall; the unsaved prompt; `Control.print` during `textChanging` |
| `EditingSurfaceTest` | Multiple carets, block selection and its autoscroll, IME composition through `IME` events, Go to Line, occurrence commands, the primary caret's pixels |
| `MouseSelectionSurfaceTest` | Drags and Shift selection keep their anchor. Regression: without the skip in `EditorPane.fromWidget` upward drags end with the wrong anchor |
| `SplitAndFindTest` | Typing in a split, and find bar matches in both views |
| `SyntaxPaneTest` | Token colors, also under a find match, and the syntax menu |
| `FoldingSurfaceTest` | Fold marker clicks, carets over a collapsed region, folds per split view, Enter after an opener |
| `ProductivitySurfaceTest` | The command palette, word completion, and bracket, occurrence and bookmark pixels |
| `FontFamilyTest` | The family scan, fallback, gutter measurement and the Preferences controls. Two-family cases skip on a host with fewer |
| `ControlBoxSurfaceTest` | Control chars drawn as boxes in the editor and the comparison view: columns, colors, clicks, typing, copy |
| `ShownContentTest` | `ShownContent`'s copies hold the original chars in every format. Regression: `StyledText` builds every format from `getLine`, so they held U+FFFC |
| `BoxDriftSurfaceTest` | Text after a row of boxes within 1 px of its column, also at 150 %. Regression: a whole-point box width moved the following text on win32 at 150 % |
| `ControlBoxesTest` | Style splitting, box widths at fractional scales, and box contrast of 3:1 on every scheme, without a display |
| `EditorLayoutGridTest` | Rows off the font's grid mapped by measured positions |
| `EditorTabKeysTest` | Tab and Shift+Tab indenting a selection with focus kept, Ctrl+Tab leaving the editor; GTK 3 and win32 |
| `CaretInkTest` | The caret image color for both palettes |
| `SwtKeysTest` | A `Control+S` key read off macOS: Ctrl+S runs it and its accelerator holds Ctrl, without a display. Regression: `SWT.MOD4` is 0 off macOS, so the binding never matched and its accelerator was the bare key |
| `EditorAdditionsSurfaceTest` | The right margin line, Document Statistics and the date format chooser |
| `EditorAidsSurfaceTest` | Indent guides, modified-line marks and their limit tooltip, whitespace arrows, carets painted only on visible rows |
| `PaintWaitSurfaceTest` | A paint wait's task running after a paint, or after the timeout for a hidden control |
| `RedrawHoldSurfaceTest` | A held pane leaving the widget caret until release, which moves it to the model's caret |
| `FormatErrorMarkSurfaceTest` | The Pretty Print error underline and overview row, cleared by an edit |
| `EditorColorsSurfaceTest` | Editor color schemes applied live, mixed with either theme. Regression: `EditorPane.setPalette` compared colors with the widget getter, so the Light background was never set and GTK 4 drew the editor dark after a switch to the Dark theme |

### Docks and dialogs

| Class | Covers |
|---|---|
| `SearchSurfaceTest` | HyperSearch into the dock, the overview strip and slider, and the find bar's history |
| `SearchDialogHistoryTest` | HyperSearch's three history fields: Enter and Esc act on the list before the dialog. Regression: a native cocoa list kept the process alive after a quit |
| `PopupSelectionTest` | A `HistoryField` list's highlighted row on dark and light, from screen pixels |
| `ResultRowsTest` | Row paths and expansion kept by set id |
| `ResultsDockSurfaceTest` | Row data requested after the model emptied loading nothing. Regression: GTK 4 requested a row while the window closed and the dock threw `IndexOutOfBoundsException` |
| `ReplaceSurfaceTest` | The replace preview, Apply, the report and restoring a run |
| `BookmarksSurfaceTest` | Bookmark marks and tooltip, the comment prompt, the Bookmarks list and its actions |
| `TableFitTest` | `TableFit`'s column shares with SWT's rounding at 125 to 175 %. Regression: the dark win32 Bookmarks header clipped at 150 % |
| `TableFitSurfaceTest` | A table narrowed and widened. Regression: widening left scroll bars under fitting columns on win32 at 150 % |
| `DockFitSurfaceTest` | Bookmarks and Outline controls and columns inside the dock at any width. Regression: at 150 % the summaries clipped |
| `PseudoLocaleSurfaceTest` | Every window, menu and dialog in `en-XA`: no text outside the bundle and none narrower than its control. A data exemption must name its reason |
| `DockShotsTest` | The three docks after each start and a live switch; on win32 the dark table background |
| `WorkspaceSurfaceTest` | The browser's icon row, rows and reveal; Quick Open |
| `WorkspaceRelistSurfaceTest` | Refresh and activation keep the selected and top rows. Regression: rebuilding the rows cleared the selection on cocoa and win32 |
| `WorkspaceBrowseSurfaceTest` | Path, Parent, Workspace, filter, Hidden, Favorites and column sorting |
| `WorkspaceFilesSurfaceTest` | Row file operations, F2 rename following an open document, Delete's prompt. Regression: `reveal` refilled a renamed folder empty, so it showed no expand arrow |
| `WorkspaceMultiSelectTest` | Commands, the row menu and drags on several rows |
| `WorkspaceDockLayoutTest` | Directory expansion, controls inside the dock, row tool tips, and a file drag by XTest from `python3` (GTK only; skips without `python3` and libXtst). Use XTest here: a GTK 3 `Display.post` press can overtake the pointer's motion event |
| `WorkspaceInkTest` | GTK only: the browser icons' ink. Regression: the icons stayed dark-inked on a dark window |
| `TipDialogSurfaceTest` | Tip of the Day's controls; an open modal dialog counting as a prompt |
| `AboutFitTest` | About fits its content after a live switch. Regression: it opened too small after a switch to Dark on GTK |
| `GoToSymbolSurfaceTest` | Go to Symbol's field, rows and Enter |
| `CompareSurfaceTest` | The change prompt, Compare navigation and scroll following, Reload |
| `PreferencesSurfaceTest` | Field validation, Restore Defaults, the Shortcuts tab's checks, distinct mnemonics per page, Clear History. Regression: Alt+A toggled Auto-close instead of Apply |
| `KeyCaptureSurfaceTest` | No menu accelerator fires while the Preferences key field has focus. Regression: on macOS the menu bar took Cmd+S and File > Save ran |
| `WheelZoomTest` | The wheel scrolling plain and zooming with `SWT.MOD1`; Reset Zoom |
| `ViewDefaultsSurfaceTest` | The `ui.*` view defaults applied at attach |
| `FilePollSurfaceTest` | `file.pollSeconds` reloading a clean buffer changed through a hard link, which no Linux directory watch reports |
| `StartFolderSurfaceTest` | Every file and folder dialog waits for its start folder, opens over no dialog opened meanwhile and shows the notice in the dialog that asks. Regression: SWT read the folder on the UI thread and froze the window on a share that did not answer |
| `RecoverySurfaceTest` | The recovery dialog, its selection when a state arrives late, and a restored session. Regression: the skipped-files message opened as a modal dialog under the recovery dialog and blocked every window |
| `RestoredPreviewImageTest` | A restored Markdown tab shows its image where Browser cannot run |
| `NativeDialogsTest` | The class name `EventLoopWatchdog.NATIVE_DIALOGS` holds |
| `ModalShellsTest` | `ModalShells`' owner and waits, `ModalStackingCheck.violation`, and a prompt waiting for another window's modal. Ownership and visibility only: Xvfb has no window manager to stack windows |
| `GuideTabWindowTest` | The user guide tab creates no `Browser`, also with Browser chosen |
| `PrintOutputTest` | Printing to a PDF read back with PDFBox: pages, wrap, range, selection, copies, Cancel, colors. Uses only GTK's Print to File or a Windows printer named PDF, and skips when neither exists |
| `PrintBoxTest` | A boxed control char prints as a thin rule around a readable label. Skips where no printer writes a file; on failure writes to `target/diagnostics/print-box/` |
| `MarkdownPrintOutputTest` | Print Rendered Markdown to a PDF: block order, page headers, repeated table headers, Cancel. Printers and skip as in `PrintOutputTest` |
| `PrintMeasurerTest` | Measuring with `TextLayout` on a `Printer` from a `qcaret-print-` worker; skips without a printer, as on the macOS runners |

### Markdown preview

| Class | Covers |
|---|---|
| `MarkdownPaneTest` | Element styles, clicks, sliced table measurement, images decoded off the UI thread, minimal re-render. Regression: images decoded before layout stayed 1 px wide |
| `MarkdownPaneBlocksTest` | Block spacing, wrapped code lines, a far table laid out on demand |
| `MarkdownPaneTableTest` | Cell wrapping at any width, the too-wide notice, Copy and navigation in a wrapped table |
| `MarkdownPaneZoomTest` | Zoom: scaled fonts, disposed old fonts, tables laid out again |
| `MarkdownToolbarSurfaceTest` | The Markdown actions button and menu, and the renderer choice |
| `MarkdownZoomSurfaceTest` | Zoom acts on the focused pane; Ctrl+wheel on the pane under it |
| `OutlineSurfaceTest` | The Outline dock following tabs, caret and edits, navigation, sliced fill |
| `PreviewLinkDialogTest` | The web link prompt and the network file prompt, with bidirectional controls written out; Cancel opens nothing and local links do not prompt |

### Hex view

| Class | Covers |
|---|---|
| `HexSurfaceTest` | The tab's hex pane in each mode, never beside the Markdown preview; the binary prompt; Go to Offset and find |
| `HexViewerKeysTest` | A Hex Viewer's keys and main menus act on the viewer |
| `HexViewerWidthTest` | The find row and status inside the pane at the viewer's minimum width. Regression: they were clipped at the native minimum on win32 and cocoa |
| `HexCanvasSurfaceTest` | Clicks, drags, keys, horizontal scroll, colors and column alignment. Also runs at `-Dswt.autoScale=150` |
| `HexPaintTimeTest` | With `-Dqcaret.hex.paint=<file>`, writes paint times; asserts none |

### Macros

| Class | Covers |
|---|---|
| `MacroGuiTest` | The Macros menu and dialogs, recording, saved macro keys, and a long run painting its progress |
| `StatusPaintTest` | win32: a status update painting the bar before it returns |
| `StatusFramesTest` | win32: no status bar frame mixes old and new text. Regression: with `StatusPaintTest` passing, a frame showed cut text |
| `StatusUpdatesTest` | Status requests share one posted update, held until a hold's release |

### Theme

The win32 and cocoa screen-pixel tests below skip where the screen does not
show the window or list.

| Class | Covers |
|---|---|
| `ThemeAndDialogsTest` | The View menu switch, re-inked icons, the About logo, text windows over modal dialogs, `CocoaChrome` on any platform |
| `TabColorsGuiTest` | Tab strip and status bar pixels through switches, at 4.5:1 contrast. Skips on GTK 4. Park the pointer with `ScreenProbe.parkPointer` first: a tool tip can cover the first tab |
| `LightOnlyThemeTest` | On a missing GTK theme: the dark palette with light chrome |
| `ToolIconsTest` | A browser icon's tool bar, its tab stop and ink |
| `LinkContrastTest` | `SwtThemeService.readable` adjusting only an unreadable link |
| `DialogColorsTest` | Dialog colors per control class on win32, native elsewhere, and the hint in empty fields |
| `CocoaChromeTest` | `CocoaChrome` coloring controls created while a menu tracks. Regression: the header covered a table's first row |
| `CocoaComboListTest` | cocoa only: a read-only `Combo` readable against `CocoaChrome`'s side. Regression: items were unreadable under a dark pin |
| `DialogGridLinesTest` | `DialogColors.gridLines` per platform; fails if SWT stops honoring the header line key. Regression: rules at multiples of the item height drifted into the text at 150 % |
| `DialogTabsTest` | Each platform's `DialogTabs` folder and its keys |
| `CaretPlacementTest` | A caret after a combining mark sits where the precomposed char's caret is. Regression: SWT cocoa drew it one char right |
| `ChromeColorsTest` | `ChromeColors` from the win32 traits on any platform: dark colors, native restore and readable rows |
| `Win32DarkBrowserTest` | win32: the Workspace Browser follows each switch. Regression: a field built dark holding text stayed dark after Dark -> Light |
| `Win32DarkInkTest` | win32: toolbar and browser icons stand out on either side. Writes to `target/diagnostics/win32-dark/` |
| `Win32DarkDialogsTest` | win32: every control class, About and Preferences readable on the dark body. Regression: disabled buttons read as enabled under dark. Writes to `target/diagnostics/win32-dialogs/` |
| `Win32ListBoxTest` | win32: every member `Win32ListBox` reflects on resolves |
| `Win32FieldThemeTest` | win32: `Win32FieldTheme` each way, with every member it uses resolving |
| `Win32FindFieldTest` | win32: the find field behind modal Preferences follows the theme. Regression: SWT left the dark field theme on a field colored under dark |
| `Win32FindRowTest` | win32: the find row behind modal Preferences follows the theme. Regression: light faces, boxes and borders in a light-built window under dark |
| `LiveSwitchTest` | A switch with Preferences and Keyboard Shortcuts open; on win32 every open window follows. Regression: they kept their creation side until a close, rebuild or restart |
| `Win32DisabledButtonTest` | `Win32DisabledButton.label` drops mnemonic markers and keeps a doubled `&` |
| `Win32TitleBarsTest` | win32: `Win32TitleBars.set` turns an open shell's title bar dark and back |
| `Win32ComboLeverProbe` | A probe, not a test: with `-Dqcaret.a2probe=true` on win32, tries each candidate fix for the dark combo list and writes a reading per fix. Asserts nothing |

Run the probe with:

```bat
.\mvnw.cmd -B test -pl qcaret-ui-swt -am -Dtest=Win32ComboLeverProbe -Dsurefire.failIfNoSpecifiedTests=false -Dqcaret.a2probe=true -Dqcaret.a2probe.out=%CD%\a2probe.txt
```

### Resources

`ResourceLeakTest` tracks `DeviceData` over repeated rounds of the tabs, menus,
themes, zoom, docks and dialogs. Live counts per type must return to the
warm-up's. System cursors are excluded: GTK SWT disposes its cached cursors
with the Display on each theme switch.

### Screenshots

Each property names a folder for PNGs. Without it the tests that read it write
none.

| Property | Writes |
|---|---|
| `qcaret.guide.shots` | The user guide's images, from generated mock files (`tools/screenshots.sh`): `GuideScreenshotsTest`, `MarkdownGuideShotsTest`, `HexShotsTest`, `MacroShotsTest`, `EditorSchemeShotsTest` |
| `qcaret.scheme.shots` | One image per editor color scheme |
| `qcaret.rm.out` | A feature's windows in light and dark; `ChromeShotsTest`, `SelectionCommandsShotsTest` and `TipShotsTest` do nothing else. `EditorAdditionsShotsTest` and `EditorAidsShotsTest` also time page scrolls, `MarkdownPreviewShotsTest` a render's apply and `OutlineShotsTest` a tree's fill |
| `qcaret.screenshots` | The windows of the surface tests |
| `qcaret.shots` | The windows of `TabMoveGuiTest` and `TabStripButtonsTest` |
| `qcaret.pseudo.shots` | Each dialog in the pseudo locale |

`MacroShotsTest` opens the Macros menu with a posted Alt+M and runs on GTK 3
only. `MarkdownGuideShotsTest` fails when the Browser renderer cannot run.

A case that opens a menu must skip on cocoa: AppKit tracks an open menu inside
`readAndDispatch`, so `EventLoop.runUntil` checks neither its condition nor its
bound until the menu closes, and `HangWatchdog` halts the JVM.

Poll `ShotStates.highlighted` before capturing an editor: a fixed delay can
capture a file before its grammar loads.

## IBus test

`IBusCompositionTest` (tag `swt`) drives a real input method through the GTK 3
path. `IBusSession` starts `Xvfb`, `ibus-daemon` under `dbus-run-session` and
the `IBusDriver` JVM, each with an environment built from nothing and a private
`HOME`, `XDG_*` and display, so key events cannot reach a desktop session.
`IBusDriver` opens a real `MainWindow`, sends X key events with `xdotool key`
(XTEST) and writes `target/diagnostics/ibus/results.txt` with each check's
result and its `ImeComposition` and `KeyDown` trace, next to each process's
log.

The engine is `table:cangjie5` from the `ibus-table-cangjie5` package: a table
with no language model. The checks name its characters, and a host whose table
composes `a` differently counts as unavailable.

| Host | Default | `-Dqcaret.ibus.required=true` |
|---|---|---|
| Windows, macOS | Skips | Skips |
| GTK 4 (`SWT_GTK4=1`) | Skips | Fails |
| Linux without `Xvfb`, `dbus-run-session`, `ibus-daemon`, `ibus` or `xdotool` | Skips | Fails |
| Linux where the daemon, the engine or the GTK module does not work, or the first key composes nothing | Skips | Fails |
| Linux with all of them | Runs | Runs |

The `test-ibus` CI job installs the packages and sets the property. To run it
elsewhere, install `dbus ibus ibus-gtk3 ibus-table ibus-table-cangjie5 xdotool`
and run:

```sh
xvfb-run -a ./mvnw -B verify -pl qcaret-ui-swt -am \
  -Dtest=IBusCompositionTest -Dsurefire.failIfNoSpecifiedTests=false \
  -Dqcaret.ibus.required=true
```

Events on GTK 3 under IBus, which `eventsMatchEditingSurfaceTest` pins and the
`EditingSurfaceTest` helpers send:

| Step | `ImeComposition` and key events |
|---|---|
| First composition text | `COMPOSITION_SELECTION`, then `COMPOSITION_CHANGED` over the selection |
| Update | `COMPOSITION_CHANGED` over the composition |
| Cancel | One `COMPOSITION_CHANGED` over the composition with empty text; no `COMPOSITION_SELECTION` |
| Commit | That same empty change, then `COMPOSITION_CHANGED` with an empty range, the text and `getCommitCount` equal to its length, then one `KeyDown` per UTF-16 unit with `keyCode` 0 |
