# qcaret-ui-swt testing

## Harness

Tests tagged `swt` open real windows; each host runs or skips them as in
[GUI tests](../docs/building.md#gui-tests).

- `HangWatchdog`, registered through `META-INF/services`, runs around every
  test class: a test that goes 120 s (`qcaret.test.hangSeconds`) without
  entering `EventLoop.runUntil` or `drain` prints every thread's stack and
  halts the test JVM 5 s later, so a native call that blocks the main thread
  ends the CI job with a stack. The bound restarts at each entry, so a long
  test is not halted for its total time (regression: `PseudoLocaleSurfaceTest`
  halted at 120 s while still progressing on a loaded local host).
- SWT GTK caches window trim in `~/.swt/trims.prefs` (under surefire,
  `target/test-home`, or `target/test-home-gtk4` with `SWT_GTK4=1`). Each
  new `Display` reads it and each dispose writes it, so a trim one test
  records sizes every later shell. `TrimCacheRestore`, registered like
  `HangWatchdog`, restores the file the test JVM started with before and after
  each test, or deletes it when the JVM started with none.
- GTK keeps the dark theme preference for the process, past the `Display` that
  set it. `DarkPreferenceReset`, registered like `HangWatchdog`, turns it off
  after each `swt`-tagged class (regression: `ChromeColorsTest` failed when it
  ran after a class that ended dark).
- `ModalStackingCheck`, registered like `HangWatchdog`, adds an `SWT.Show`
  filter to the Display current on the test thread after `@BeforeEach` and
  fails the test when a shell shows while a visible modal shell does not own
  it. A Display created in the test method itself is not covered, and a test
  marked `@ModalStackingCheck.Stacks` (`WindowIconsTest`, which opens every
  dialog at once to read its icons) is skipped. Only `swt`-tagged tests are
  checked: touching `Display` loads the SWT natives, and under
  `-Dqcaret.target=<target>` the fragment is another platform's, so SWT exits
  the test JVM.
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
  happened" check with no later marker: `MaximizeRoundTripTest` (no event
  marks the window manager's last configure), the print cancel checks in
  `PrintOutputTest` and `MarkdownPrintOutputTest`, `ModalShellsTest`'s
  canceled recheck, `CocoaChromeTest`'s canceled sweep, the cocoa "SWT alone"
  menu calls, `DialogTabsTest`'s key bound, `EditingSurfaceTest`'s ended
  autoscroll, `BrowserPaneTest`'s no-request and no-refresh checks, and the
  `IBusDriver` checks that no commit arrives.
- `IBusDriver` sends a probe key after focusing an editor until the engine
  composes it, then cancels it: the input context's focus reaches the IBus
  daemon over D-Bus with no completion signal, and an earlier key is inserted
  as typed.
- `PostedInput.move` waits for the next SWT MouseMove, which on GTK follows
  X's crossing events (a GtkButton drops a press that comes before its enter
  event).
  `PostedInput.hover` waits only for the cursor location, for a move onto a
  WebKit view, which can take the motion with no SWT MouseMove.
  `BrowserPreviewSurfaceTest` hovers, then clicks a link once WebKit reports the
  link under the pointer as the Browser's status text.
- A `runUntil` condition that prints a control spaces its prints at least 250
  ms apart with `PrintPacing`: win32 `readAndDispatch` runs `asyncExec` runnables
  only on an empty message queue, and a print per check kept the queue from
  emptying, so the decoded image never reached `RestoredPreviewImageTest`'s
  pane within its 30 s bound. A retry loop that stops at the first good print
  (`ControlPrint`) needs no pacing.
- Every test builds its windows over `RecordingPrograms`, which records each
  launch, starts no program and returns false, so the failure notices run. A
  test that reached `SystemPrograms.DESKTOP` would start the desktop's default
  browser, which keeps the test JVM's output open and holds the build after
  the tests end.
- A test's teardown disposes the Display in `finally`: an exception from an
  earlier teardown call otherwise leaves it open, and every later class in the
  JVM fails with `Not implemented [multiple displays]`.
- No test opens a popup under a pump: a win32 popup would block.
- `ControlPrint.of` retries a failed `Control.print` for up to 5 s while
  dispatching events, since GTK 4 prints the last drawn frame and fails while
  a redraw is queued. It also retries an all-black print, which win32 can
  return for a new shell's first print. When no print succeeds, a pixel check
  skips and `ControlPrint.save`, which writes the print as a PNG, fails. On
  cocoa `ControlPrint` prints a shell's children one at a time into images
  filled with the shell background: SWT 3.135 cocoa `Shell.print` never undoes
  the offset it applies for each child, so each later child draws shifted.
  The image is the shell's client area, as the print holds no title bar.
  A child table or tree with a visible header prints its scroll view through
  `CocoaObjc.printFrame`: cocoa `Control.print` draws only the rows, from the
  first, with no header.
- Under a covering window (the `windows-11-arm` runner's first-run screen) a
  win32 print can return an earlier frame of the window, with no recent
  change painted. A check that needs a new state, such as
  `EditingSurfaceTest`'s block at column 150, prints again until it shows
  through `ControlPrint.until`, which prints at most every 250 ms
  (`PrintPacing`) for up to `EventLoop.BOUND` and returns at once on a failed
  print, so a GTK 4 skip stays quick.
- Windows 11 (`windows-11-arm`; `windows-2025` draws neither) shows a new
  shell scaled and blended while its opening animation runs, and draws the
  active window's shadow down to about 80 px below it. A screen read of a
  new shell repeats until it shows the expected state: `DialogGridLinesTest`
  reads until every rule shows, since waiting for two matching reads still
  read no row rule in 2 of 10 runs, and `LiveSwitchTest` reads the replaced
  Preferences page until it shows the theme's side. An area read from the
  screen lies outside the active window's shadow: `LiveSwitchTest` opens the
  Hex Viewer last, in the bottom row.
- A test that reads screen pixels calls `ScreenProbe.assumeShows` first: a
  probe child filled with a known color must read back through `GC.copyArea`,
  or the test aborts with the platform, the color read, the shell's bounds and
  whether it is active. A covering window (the `windows-11-arm` runner's
  first-run screen) and GTK 4 fail the read. A print read checks a known color
  with `ScreenProbe.assumeDrawn`. Screenshot-only copies are unguarded.
- A pixel check reads its image through `Pixels.read`, which takes the image at
  the control's monitor zoom and keeps the first device pixel of each logical
  pixel, so coordinates stay logical and colors exact at 200 %. On cocoa
  `Image.getImageData()` resamples a 200 % image with interpolation, which
  blends fill edges and glyphs.
- Every Display copy, screenshot PNGs included, goes through `Pixels.screen`,
  which copies a screen area and reads it as `Pixels.read` does, at the zoom of
  the monitor holding the area. On a 200 % cocoa display `GC.copyArea` draws
  only into the image's 200 % representation, and `getImageData()` reads the
  untouched 100 % one as white. At 100 % `Pixels.screen` returns what
  `getImageData()` returns.
- A test that posts a press through `notifyListeners` and dispatches events
  before the release drops real `MouseMove` events in a Display filter added
  before the window opens, ahead of `EditorGestures`' filter, as
  `EditingSurfaceTest` does: real pointer motion without `BUTTON1` ends the
  posted drag. A press and release posted with no dispatch between them needs
  no filter.
- `-Dqcaret.screenshots=<dir>` makes the surface tests write PNGs of their
  windows; `-Dqcaret.shots=<dir>` does the same for `TabMoveGuiTest` and
  `TabStripButtonsTest`.
- The root POM sets `GTK_IM_MODULE` from `qcaret.test.im`, by default
  `gtk-im-context-simple`. Under the ibus input method the desktop session's
  `ibus-daemon` holds each key until it answers, and a slow daemon delays
  posted keys past a test's bound. Posted Alt mnemonics fire under the simple
  input method. `IBusSession` sets `ibus` for its driver JVM.

### GTK theme

The module POM sets `XDG_CONFIG_HOME` to `src/test/resources/gtk-config/adwaita`,
so the tests take Adwaita and the dark switch runs on every Linux host. Three
more surefire executions run single classes:

| Execution | Classes | Setting |
|---|---|---|
| `light-only-gtk-theme` | `LightOnlyThemeTest` | A missing GTK theme |
| `autoscale-150` | `TableFitSurfaceTest`, `BoxDriftSurfaceTest`, `HexCanvasSurfaceTest` | `-Dswt.autoScale=150`, which rounds between points and pixels on win32 at any monitor scale; GTK places widgets unscaled |
| `pseudo-locale` | `PseudoLocaleSurfaceTest` | `-Duser.language=en -Duser.country=XA` |

`LightOnlyThemeTest` and `PseudoLocaleSurfaceTest` skip in the default
execution. Every execution keeps `@{qcaret.test.agent}` in its `argLine`, so
`-Pcoverage` measures it ([Coverage](../docs/building.md#coverage)).

### GTK 4

Under GTK 4 the window cannot grow past the screen, `Control.print` draws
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
without WebKitGTK 4.1. `Win32BrowserBehaviorTest` skips when `new Browser`
throws. The Linux CI test jobs and the build image install
`libwebkit2gtk-4.1-0`, so these tests run there.

A real browser's load is never raced against a bound: cocoa and GTK resolve
that race opposite ways. A window built in a test gets `UnboundDispatcher`,
which schedules no bound, each expiry is called directly, and real loads get
90 s.

A test disposes a real browser, or its Display, only after the browser's
first page loaded: `BrowserHosts.awaitCreated` loads an empty page, and a
pane test waits for the pane's own page. WebView2 creates its controller
after the `Browser` constructor returns, and one dispose before then held
`DestroyWindow` past the 120 s hang limit on a Windows CI runner. A test that
closes a pane before its first page loads calls
`BrowserPreview.awaitClosedBrowsers` before disposing the Display, as quit
does.

## Coverage

Each class sits in the package of the code it covers. Rows name what a class
guards; the test methods hold the cases.

### Harness

| Class | Covers |
|---|---|
| `HangWatchdogTest` | The dump names the test and holds the calling thread's stack |
| `TrimCacheRestoreTest` | The trim file restored after a test overwrites it |
| `DarkPreferenceResetTest` | On GTK, a new `Display` light after the one before it preferred dark |
| `ScreenProbeTest` | The probe's read and, on GTK 3 only, its failure under a covering shell (on win32 the probe reads through one) |
| `PixelsTest` | `Pixels.read` sampling on a synthetic 2x image |

### Main window, menus and toolbar

| Class | Covers |
|---|---|
| `MainWindowTest` | The requested client size and position under X11, clamping to the work area, close requests, the dispatcher after disposal |
| `MaximizeRoundTripTest` | A window placed, maximized before `open`, then unmaximized saving its placed client size, and keeping it over two more cycles, through the running platform's `WindowPlacement`. Regression rationale: GTK 3 under Wayland restored it 52 px larger each way, so each session grew the saved window. On GTK 4 a maximized shell reads `getMinimized()` (SWT 3.136.0 reads the surface state with GTK 3 bit values, `GDK.java:206-207`, `Shell.java:2341-2345`), and the test reads either. Skips where no shell maximizes (Xvfb without a window manager) |
| `EncodingCascadeTest` | The Other encoding cascade filled `SLICE` items per UI turn, once, and stopped by a dispose or rebuild mid-fill. Regression: one fill of every charset blocked the GTK 4 UI thread for 1.4 to 2 s at startup |
| `ShellWindowTest` | Command states with no menu shown, one tab menu reused across tabs and drags, a font change keeping the widgets and focus, the status fields, warning marker and log window, the binary prompt's Open as Text, and a secondary caret's pixels at column 150 matching `ColumnMetrics` |
| `ToolbarAndMenusTest` | The toolbar and View > Toolbar; edit keys in the find field (GTK 3); editor and tab menus; no repeated mnemonic in any menu; menu icons across a switch; main menus on cocoa tool windows through `CocoaMenuBehavior`; accessible names of the tab strip, views and toolbar |
| `MarkdownPreviewSurfaceTest` | The preview switch, Split and Preview, sync scrolling each way and off, the Browser item's state and GTK 4 reason, View > Markdown View's items, Ctrl+Shift+M from the preview on GTK 3, Find from Preview with Esc focusing the pane |
| `HeadingJumpSurfaceTest` | A `file.md#id` request opening in Split with the editor and preview at the heading |
| `BrowserPaneTest` | The real browser: the page as built, the `file:` image policy by trust and platform, no remote request under the policy and no connection from a hint, in the body or a `srcdoc` frame (checked against loopback servers; regression: `<link rel=preconnect>` connected), link clicks canceled and forwarded on GTK 3 and win32, the pane's own `about:blank#id` scroll, and every failure and bound path running the failure action once |
| `BrowserRetirementTest` | A preview closed in the event that created its browser: a render without HTML, `MainWindow.failBrowserPreview`, Close and a window dispose each leave the browser in the hidden shell until its first `completed` event; a browser whose page never loads is disposed at the bound and `BrowserPreview.awaitClosedBrowsers` returns. Regression: a dispose while WebView2 still built its controller held `DestroyWindow` past 120 s on a Windows CI runner |
| `BrowserPreviewSurfaceTest` | The Browser renderer in a window: switching to and from Basic, Dark reloading the stylesheet, a throwing factory leaving Basic with the reason shown, `MainWindow.failBrowserPreview` showing Basic without the start bound, and Ctrl+Shift+M from the focused browser on GTK 3 and win32. Regression: on win32 the window's accelerators never see a key pressed in WebView2, so Ctrl+Shift+M and Ctrl+F did nothing with the page focused |
| `ContextMenusTest` | The editor menu's cascades and top items, the status bar's line-ending and encoding popups, the results and bookmarks dock menus by pointer and keyboard, items disabled on an empty table |
| `MemoryGaugeTest` | View > Memory Indicator, the figures and tool tip, a click's freed-heap notice, fill width and color, readable text, the accessible name |
| `MenuIconsTest` | The command-to-icon table, both inks at both sizes, the shared root element, `MenuIcons` per platform |
| `TabMoveGuiTest` | Tab moves by menu and drag over real shells (`PointerProbe` names the drop control), a tab dragged out opening at the drop point inside the work area (not GTK 4), a dragged-out unsaved tab surviving the source window's close |
| `LiveThemeGuiTest` | A rebuild through `Win32ThemeFollow` on every platform carrying the window's state; one tab staged per UI turn; the deferrals; tool windows reopened, on win32 at their bounds and stacking order; resources and listeners flat over 10 switches, leaving out the line layouts each `StyledText` caches, whose number depends on how many paints ran before the count; a modal prompt in one window holding every window's swap. Regression: tool windows reset, closed or reopened out of order |
| `MainWindowSlotTest` | Every `MainView` method, found by reflection, forwarded by the slot, so a method added later fails until the slot forwards it; the notice queue moved once to a replacement window |
| `KeyboardMenuTest` | `KeyboardMenu.below` on the row's bottom edge below a header, `KeyboardMenu.place` requesting a point 6 pt lower on cocoa, Shift+F10 requesting one keyboard menu on GTK. Regression: GTK 4 `getBounds` leaves the header out |
| `FocusCycleGuiTest` | Focus Next and Previous Region through editors, tab row, docks and preview in order and wrapping; two moves in one event-loop turn; F6, Shift+F6, Shift+F10 and tab clicks posted on GTK, and F6 and Shift+F6 posted twice with no wait; a split tab's halves focused on show; `WindowFocusCycle` skipping empty, hidden and disabled regions, selecting a first row, and counting from a `PendingFocus` area until a FocusIn elsewhere. The Shift+F10 case's message lists the events since the window opened. The Markdown case waits for grammar detection before its mode commands. Regression: on GTK 4, Source and Split sent before detection ended left the tab with no preview; a FocusIn inside nested pending areas dropping the innermost and the older ones; on GTK 3 a tool tip under the resting pointer took the posted F6 KeyDown, so the window opens with the pointer parked |
| `ViewFocusGuiTest` | A file shown in the window that is not active: the other window stays active, no activation arrives before a later shell's, and the editor takes the focus when its window is activated; a file handed to that window with its activation events withheld from its listeners: the editor takes the focus through the raise |
| `TabStripGuiTest` | The close button, pointer and keyboard menu requests on the tab row, and drags released over the status bar or a dialog moving nothing |
| `OpenSelectionGuiTest` | A six-file open replacing a pristine Untitled, checked on every UI turn: the strip's selected tab is the controller's, and the shell title matches it. Regression: the title, set one turn after the selection, painted `Untitled 1` beside a file's tab |
| `TabCloseSurfaceTest` | Closing the shown tab selecting the next, else the previous, also after `TabList` repairs and in MRU mode. Fails when `TabStrip` acts on the `Selection` a dispose fires |
| `DeferredDisposalTest` | A control hidden at once and disposed later; one disposed first skipped |
| `TabStripButtonsTest` | 30 tabs in a 700 px window: the buttons and SWT's chevron hidden, the list menu, wheel stepping, New and Close at every width, the icon ink across a theme switch |
| `DialogTextGuiTest` | An `&` escaped in `ErrorDialog`, `HistoryField` accessible names, Keyboard Shortcuts and the palette showing every cell whole on a 1100 x 700 screen |
| `WindowDialogsGuiTest` | Which prompts are modal, which windows are reused or replaced, which are resizable, each prompt's answer, and no window once the shell is disposed |
| `ToolWindowFitGuiTest` | A dialog taller than the work area fitted inside it; HyperSearch's remembered size kept and fitted. GTK 4 checks the size only |
| `AlwaysOnTopWindowTest` | View > Always on Top enabled where `WindowStacking` supports it, its GTK 3 tool tip where not, and the toggle |
| `CaretCommandsSurfaceTest` | Insert Number Sequence's range check and multi-caret insert; View > Full Screen each way with the saved bounds unchanged and a toggle during cocoa's animation |
| `WindowStackingTest` | Each platform's reflected SWT members resolving (fails after an SWT upgrade removes one); on top each way on win32, cocoa and GTK 3 under X11; cocoa tool-window minimize leaving the owner on screen; GTK 4 and Wayland unsupported |
| `PrintJobNamingTest` | Only cocoa's `PrintSupport` naming the job; on macOS the reflected members and the name in the print info |
| `WindowIconsTest` | Dialogs carrying their owner's images without disposing them; on GTK under X11 `_NET_WM_ICON` (skips without `xprop` and `xwininfo`) |
| `WindowBusyCursorTest` | The busy cursor over the shell, editors and owned shells, shells opened while busy, an unowned shell untouched, and an editor's own busy count outlasting the window's |
| `PlatformTraitsTest` | Every value and seam class of the four `PlatformTraits` classes on any host, the running platform's class, no boolean method but the value traits, an unknown platform refused |
| `PlatformBehaviorTest` | Each view-layer platform branch on the running platform against a value derived from `SWT.getPlatform` and `SWT_GTK4` |
| `Win32HeaderTextTest` | Header text shortened with `...` for a narrow column, the whole text as tip, on every toolkit |
| `Win32MenuInkTest` | `Win32MenuBehavior.ink` following the native side the Display started with, then the flushed side after `Win32MenuThemes.flush` |
| `Win32MenuThemesTest` | Every `java.lang.foreign` name and uxtheme ordinal 136 that `Win32MenuThemes` uses resolving, and `flush` each way. Fails after a JDK or Windows change removes one |
| `Win32ElevatedDropTest` | Every `java.lang.foreign` name `Win32ElevatedDrop` uses resolving; on win32 its SWT members, the linked calls and the token read, the GitHub runner reading as elevated, nothing registered unelevated, a throwing hook returning false from `register` without throwing, and a registered shell taking a posted `WM_DROPFILES` until disposal restores SWT's window procedure. Fails after an SWT or JDK change removes a member |
| `Win32BrowserBehaviorTest` | `Win32BrowserBehavior.mnemonic`'s key rule, its reflected SWT members, and Alt+F in a `Browser` posting one menu request. The menu itself is not opened: a win32 menu loop would block the test |
| `WindowPlacementTest` | `GtkWindowPlacement.afterOpen` and `Gtk4WindowPlacement.afterOpen` maximizing; `Win32WindowPlacement.fit`, `pixels` (recovering 150 % rectangles from SWT's whole-point round trip), `restore` and `restack`; each platform's `openInPlace` |
| `ActivationOrderTest` | Shells ordered by last activation, `raised` counting as later, never-activated last, disposed dropped |
| `GtkX11RaiseTest` | The reflected SWT members on Linux, `WindowRaise.PLATFORM`, and on GTK 3 under X11 a later server time from each title rewrite, each call's own time, the title kept, and a raise activating a window behind another; under Xvfb, which has no window manager |
| `Gtk3NativeNamesTest` | The reflected SWT members on Linux, `NativeNames.PLATFORM`, and on GTK 3 set names read back through `AtkNames` |
| `LoadedToolkitTest` | GTK 3 or GTK 4 traits from the recorded GTK version, and the fallback reported only for `SWT_GTK4=1` with GTK 3 |
| `AccessibleNameTest` | Described, grouped and renamed accessible names; `attach` and `attachKeepingRole` per platform |
| `TabTextsTest` | `TabTexts`: the folder's and each tab's name and help with `&` as written, and on GTK 3 the folder's and each tab's ATK name and description AT-SPI reads (`AtkNames`). Regression: VoiceOver read the tab group as `x&&y.csv` |
| `CocoaMenuBehaviorTest` | `popupLocation` moving a point down 6 pt, and the `SWT.OpenDocument` listener passing a fake event's file on, without a display |
| `CocoaAccessibleLabelsTest` | `AXShowMenu` and `AXChildren` on the editor, preview and tab frame, through `objc_msgSend` on cocoa and through the listeners on any host. Writes what SWT alone reports to `target/diagnostics/cocoa-accessible/`. Regression: on macOS 27 the Basic preview's `AXShowMenu` opened nothing, no walk reached a pane, and VoiceOver read the frame as `SWTComposite` |
| `CocoaPaneMenuTest` | cocoa only: repeated `AXShowMenu` on a preview beside an editor opening one menu each time, at the caret line. Regression: on macOS 27 the preview's menu did not open and both menus showed about 20 pt too high |
| `CocoaWindowMenuTest` | cocoa only, in a real window: `AXShowMenu` on the editor, preview, docks and file tabs opening one menu each call at the caret line or selected row; on an unselected tab with the focus in the editor, selecting it, moving the focus to the tab row and opening its menu below it. Regression: on macOS 27 menus opened 34 pt high, intermittently on the docks, only with the pointer over the editor, a tab's action read "action 1", an unselected tab's action opened the selected tab's menu, and it moved the focus and the VoiceOver cursor to the editor |
| `CocoaTabElementsTest` | The per-tab elements through the listeners on any host: `AXChildren` and the hit test answer them, `AXTabs` keeps the child ids, a tab's name and help read `&` as written, and a tab's action selects it before the keyboard `MenuDetect`, leaving the focus on the folder. Regression: an unselected tab's action opened the selected tab's menu, and it moved the focus to the editor; VoiceOver read a tab's help with each `&` doubled |
| `DocumentBehaviorSurfaceTest` | File drop and the load row, Mod+drag, dock weights, Recent and Recently Closed, a file name with `&` shown as written in its tab and in Recent Files, encoding reopen and save charset, the tab width, reload and unfinished-copies prompts, `AppMenu.open`'s guards and its two files grouped into one request, and on an elevated win32 runner a shell with no `DropTarget` and a posted `WM_DROPFILES` opening its file. A real drag is not simulated |
| `SwtUiDispatcherTest` | A canceled timer does not run; cancel after dispose does nothing |
| `BrowserPaneLocationTest` | `BrowserPane.same` fragment matching, including cocoa's `about:blank%23id` |
| `LinkGesturesTest` | Link navigation followed only after a gesture within its time limit, without a browser |
| `BrowserKeysTest` | Delete everywhere and Backspace only on macOS, F2 renaming, a modifier running nothing |
| `DocumentEventLoopTest` | Open-document events queued in order with bad names skipped; `await`'s 200 ms quiet and 1 s limits under a fake clock |
| `PdfPrinterTest` | The GTK 4 PDF dialog's proposed name and the print job name |
| `ChecksumSurfaceTest` | The Tools menu's cascades, Generate and Verify Checksums, and lines added to the empty field keeping its monospace font and a readable color in both themes. Regression: cocoa `Text.append` on an empty field drew Helvetica in black |

### Editor

| Class | Covers |
|---|---|
| `EditorSurfaceTest` | Key edits, undo, redo and Save checked in the model and file; word wrap on a 200,000-line file with no UI stall over 1 s; the unsaved prompt; `Control.print` during `textChanging`; double click past a wrapped row; secondary caret and gutter pixels |
| `EditingSurfaceTest` | Multiple carets by key and Mod+click; block selection by Alt drag, its painting at column 150 and autoscroll; IME composition through `IME` events; Go to Line; Keyboard Shortcuts filter; occurrence commands and regex `\n` over CR LF; the primary caret's pixels in both themes. Every mouse event is posted and real pointer motion is filtered |
| `MouseSelectionSurfaceTest` | Posted drags and Shift selection keeping their anchor in the controller and widget. Without the skip in `EditorPane.fromWidget` the upward drags end with the anchor at the first move's offset |
| `SplitAndFindTest` | Typing in a split, the arrangement switch, unsplit; find bar matches in both views and their pixels in both themes; Esc order; Focus Other View |
| `SyntaxPaneTest` | Token colors and bold, a number's color under a find match, the syntax cascades and recent-first order, Plain Text clearing styles |
| `FoldingSurfaceTest` | Fold marker clicks against the projection, carets over a collapsed region, folds per split view, Enter after an opener |
| `ProductivitySurfaceTest` | Palette commands, word completion, bracket, occurrence and bookmark pixels |
| `FontFamilyTest` | Family scan, fallback, gutter measurement, zoom, the log window following, and the Preferences family and color-scheme controls. Two-family cases skip on a host with fewer |
| `ControlBoxSurfaceTest` | Control chars drawn as boxes in a real editor: columns, row height, outline pixels, find color (sampled at `at.x + 1`, clear of the label digit's antialiased edge at 200 %), clicks, double click, typing ESC, copy and the GTK selection clipboard, and the comparison view |
| `ShownContentTest` | `ShownContent`'s copy key putting the original chars in plain text, RTF and HTML, and the GTK selection clipboard. Regression: `StyledText` builds every format from `getLine`, so both held U+FFFC |
| `BoxDriftSurfaceTest` | Text after a row of boxes within 1 px of its column, also at 150 %. Regression: a whole-point box width moved the following text 1 to 1.5 px on win32 at 150 % |
| `ControlBoxesTest` | Style splitting around boxed runs, box widths at 150 %, 125 % and fractional advances, box contrast of 3:1 on every scheme, without a display |
| `EditorLayoutGridTest` | The measured path for an off-grid row; equal regular and bold advances in every family on the Linux host |
| `EditorTabKeysTest` | Tab and Shift+Tab indenting a selection with focus kept, Ctrl+Tab leaving the editor; GTK 3 and win32 |
| `CaretInkTest` | The caret image color for both palettes |
| `SwtKeysTest` | A `Control+S` key read off macOS: Ctrl+S runs it and its accelerator holds Ctrl, without a display. Regression: `SWT.MOD4` is 0 off macOS, so the binding never matched and its accelerator was the bare key |
| `EditorAdditionsSurfaceTest` | The right margin line through scroll, zoom, wrap, theme and split; Document Statistics; the date format chooser |
| `EditorAidsSurfaceTest` | Indent guides, modified-line marks, the mark-limit tooltip, many selections on one row, whitespace arrows, carets painted only on visible rows |
| `PaintWaitSurfaceTest` | A paint wait's task running after a paint, or after the timeout for a hidden control |
| `RedrawHoldSurfaceTest` | A held pane leaving the widget caret until release, which moves it to the model's caret |
| `FormatErrorMarkSurfaceTest` | The Pretty Print error underline and overview row, cleared by an edit |
| `EditorColorsSurfaceTest` | Editor color schemes applied live in printed pixels and the editor's own background color, mixed with either theme, native controls left alone. Regression rationale: `EditorPane.setPalette` compared each color with the widget getter, which reads the theme default when no color is set, so the Light background (white, equal to the light default) was never set and GTK 4 drew the editor dark after a switch to the Dark theme |

### Docks and dialogs

| Class | Covers |
|---|---|
| `SearchSurfaceTest` | Tree searches into the dock, opening matches, control chars in rows, the overview strip's marks, scrolling and theme, and the find bar's history list |
| `SearchDialogHistoryTest` | HyperSearch's three history fields: list, keys, width, Enter and Esc acting on the list before the dialog, no shared mnemonic. Keys go through a `Traverse` event first, as SWT sends them |
| `PopupSelectionTest` | A `HistoryField` list's highlighted row in `PopupSelection.BACKGROUND` on dark and native on light, from screen pixels |
| `ResultRowsTest` | Row paths through expansion, expansion kept by set id, groups collapsed when a search ends |
| `ResultsDockSurfaceTest` | Row data requested after the model emptied loading nothing. Regression: GTK 4 requested a row while the window closed and the dock threw `IndexOutOfBoundsException` |
| `ReplaceSurfaceTest` | The replace preview, control-char boxes in its diff, unchecking, Apply, the report and restoring a run |
| `BookmarksSurfaceTest` | Bookmark bar and flag pixels, the gutter tooltip, the comment prompt, the Bookmarks list and its actions |
| `TableFitTest` | `TableFit.shares`, `room` and `order` with SWT's rounding at 125 to 175 %. Regression: the dark win32 Bookmarks header clipped Comment to "Commer" at 150 % |
| `TableFitSurfaceTest` | A table narrowed and widened across the header-minimum switch: column total and scroll bar. Regression: widening set Comment before Text and left scroll bars under fitting columns on win32 at 150 % |
| `DockFitSurfaceTest` | Bookmarks and Outline header controls, summary and columns inside the dock at any width. Regression: at 150 % the summaries clipped and a scroll bar showed under fitting columns |
| `PseudoLocaleSurfaceTest` | Every window, menu and dialog in `en-XA`: `PseudoTexts` reports text outside the bundle, lost accents, and controls, columns or headings narrower than their text. Data exemptions name their reason. `-Dqcaret.pseudo.shots=<dir>` saves each dialog |
| `DockShotsTest` | With `-Dqcaret.screenshots`, the three docks after each start and a live switch; on win32 the dark table background |
| `WorkspaceSurfaceTest` | The browser's icon row at default and narrow widths, rows, reveal, Quick Open and its empty list |
| `WorkspaceRelistSurfaceTest` | Refresh and activation keeping the selected and top rows. Regression: rebuilding the rows cleared the selection on cocoa and win32 and scrolled win32 to the top |
| `WorkspaceBrowseSurfaceTest` | Path, Parent, Workspace, filter, Hidden, Favorites and column sorting |
| `WorkspaceFilesSurfaceTest` | Row file operations, F2 rename following an open document, Delete's prompt. Regression: `reveal` refilled a renamed folder empty, so it showed no expand arrow |
| `WorkspaceMultiSelectTest` | Shift and Ctrl clicks through XTest, each press after the pointer motion arrives, the row menu, Open, Copy Path, Delete and drag on several rows |
| `WorkspaceDockLayoutTest` | Directory expansion with the loading row, each expander clicked through XTest at the bounds read after the tree's next paint (a GTK 3 `Display.post` press can overtake the pointer's motion event, and GTK then ignores it), every control and column inside the dock, row tool tips, and a drag to the editor and tab strip by an XTest gesture from `python3` (GTK only; skips without `python3` and libXtst), since SWT's drag detection needs the pointer to move while the UI thread runs |
| `WorkspaceInkTest` | GTK only: the browser icons' ink matching the toolbar's across theme switches and hide and show. Regression: the icon row draws no background, so its print read white and the icons stayed dark-inked on a dark window |
| `TipDialogSurfaceTest` | Tip of the Day's controls; an open modal dialog counting as a prompt |
| `AboutFitTest` | About fitting its content after a live switch each way. Regression: About opened after System to Dark on GTK too small |
| `GoToSymbolSurfaceTest` | Go to Symbol's field, rows and Enter |
| `CompareSurfaceTest` | The change prompt, Compare navigation and scroll following, dark recolor, Reload |
| `PreferencesSurfaceTest` | Field validation, Restore Defaults, the Shortcuts tab's checks, distinct mnemonics per page, Clear History and its failure, the size remembered, pages under 1024 px, the View tab and the default workspace field. Regression: Alt+A toggled Auto-close instead of Apply |
| `KeyCaptureSurfaceTest` | No menu accelerator firing while the Preferences key field has focus, restored after. Regression: on macOS the menu bar took Cmd+S and File > Save ran; on GTK 3 a tool tip under the resting pointer took the posted key, so the window opens with the pointer parked |
| `WheelZoomTest` | The wheel scrolling plain and zooming with `SWT.MOD1`; Reset Zoom |
| `ViewDefaultsSurfaceTest` | `ui.workspaceBrowser`, `ui.wordWrap` and `ui.lineNumbers` applied at attach with the View menu checks to match |
| `FilePollSurfaceTest` | `file.pollSeconds` reloading a clean buffer changed through a hard link, which no Linux directory watch reports |
| `RecoverySurfaceTest` | The recovery dialog; the skipped files of a restore named in the notice with no modal shell under the recovery dialog; a restored split with its top line and fold. Regression: the skipped-files message opened as a modal dialog under the recovery dialog and blocked every window |
| `RestoredPreviewImageTest` | A restored Markdown tab behind the active tab, with Browser saved and its data folder unusable, showing its image once selected |
| `NativeDialogsTest` | The class name `EventLoopWatchdog.NATIVE_DIALOGS` holds |
| `ModalShellsTest` | `ModalShells.owner`, the waits for a modal shell, a native dialog and a disposed window, a closed prompt that never opens, `ModalStackingCheck.violation`, and a slot's change prompt opening after another window's modal closes. Ownership and visibility only: Xvfb has no window manager to stack windows |
| `GuideTabWindowTest` | User Guide with Browser chosen shows the guide in the tab's Basic pane, creates no `Browser` in any shell and writes nothing to the settings directory; User Guide in Browser launches the guide copy through the window's `RecordingPrograms` and names it in a notice |
| `PrintOutputTest` | Printing to a PDF read back with PDFBox: pages, header, lines, wrap, range, selection, copies, Cancel, token colors and control chars. Uses only GTK's Print to File or a Windows printer named PDF, and skips when neither exists |
| `PrintBoxTest` | A boxed control char printed to a PDF as a thin rule around a label on white with 3:1 contrast. Skips where no printer writes a file; on failure writes to `target/diagnostics/print-box/` |
| `MarkdownPrintOutputTest` | Print Rendered Markdown to a PDF: block order, header and Page N of M, a table header repeated on each page, Cancel, plain tabs disabled. Printers and skip as in `PrintOutputTest` |
| `PrintMeasurerTest` | Measuring with `TextLayout` on a `Printer` from a `qcaret-print-` worker; skips without a printer, as on the macOS runners |

### Markdown preview

| Class | Covers |
|---|---|
| `MarkdownPaneTest` | Element styles, control chars, theme recolor, clicks, sliced table measurement, images decoded off the UI thread, a resize wider than the decoder reporting `paneWidened` (regression: images decoded before layout stayed 1 px wide), minimal re-render keeping the top line, styling only lines in view |
| `MarkdownPaneBlocksTest` | Block spacing and padding, wrapped code lines, matches across wrapped cells, a far table laid out on demand and after a resize |
| `MarkdownPaneTableTest` | Cell wrapping at any width, the too-wide notice, padding, copy, navigation below a wrapped table, links in wrapped cells, rows kept through a re-render |
| `MarkdownPaneZoomTest` | Zoom scaling fonts and padding, disposing replaced fonts, relaying out tables with the top line kept |
| `MarkdownToolbarSurfaceTest` | The Markdown actions button and menu, the renderer items and status field, Browser unavailable with its reason |
| `MarkdownZoomSurfaceTest` | Zoom acting on the focused pane, the find bar keeping the target, Ctrl+wheel, a later preview taking the zoom |
| `OutlineSurfaceTest` | The Outline dock following tabs, caret and edits, navigation, theme, sliced fill, placement |
| `PreviewLinkDialogTest` | The web link prompt; the network file prompt with its title and bidirectional controls written out; local links not prompting |
| `ToolbarOverflowSurfaceTest` | Hidden buttons listed under More at any width, no cut button, the menu running and mirroring button state, an Activate during the shell's disposal leaving the released buttons alone |

### Hex view

| Class | Covers |
|---|---|
| `HexSurfaceTest` | The tab's hex pane in each mode, caret and status sync, the binary prompt, Go to Offset, hex find, theme and settings reaching the pane, the View and File items |
| `HexViewerKeysTest` | A Hex Viewer's main menus through `CocoaMenuBehavior` acting on the viewer, posted keys on GTK 3 and win32, Esc in its find field |
| `HexViewerWidthTest` | The find row and status inside the pane at the viewer's minimum width. Regression: they were clipped at win32's 198 px and cocoa's 335 pt minimum |
| `HexCanvasSurfaceTest` | Clicks, a click while the scroll bar is ahead of the rows, drags, keys, find-field keys by host window, horizontal scroll to the offset column, painted colors, column alignment, the keyboard menu. Also runs at `-Dswt.autoScale=150` |
| `HexPaintTimeTest` | With `-Dqcaret.hex.paint=<file>`, the time of 300 off-screen paints of 60 full rows |

### Macros

| Class | Covers |
|---|---|
| `MacroGuiTest` | The Macros menu, recording, saved macro keys (GTK only), Run Multiple Times, Save and Manage Macros, palette rows, and a 1,000-step run painting progress with one status update per hold release |
| `StatusPaintTest` | win32: a status update painting the bar before it returns |
| `StatusFramesTest` | win32: every frame of the status bar during macro progress showing either the old or the new state. Regression: with `StatusPaintTest` passing, a frame showed "Macro 57 of 20,00000" |
| `StatusUpdatesTest` | Status requests coalesced into one posted update, and held until a hold's release |

### Theme

The win32 and cocoa screen-pixel tests below skip where the screen does not
show the window or list.

| Class | Covers |
|---|---|
| `ThemeAndDialogsTest` | The View menu switch, re-inked icons, no restart, the About logo, text windows over modal dialogs; `CocoaChrome` through `CocoaThemeFollow.showOnWindows` on any platform; the settings poll applying a change once |
| `TabColorsGuiTest` | Tab strip pixels through six switches with focus in and out, contrast 4.5:1; on GTK the status bar and logo; on win32 the chrome colors under Graphite and Nightwater. Skips on GTK 4. `ScreenProbe.parkPointer` moves the pointer off first. Regression: a stale tool tip from an earlier test's pointer covered the first tab |
| `LightOnlyThemeTest` | On a missing GTK theme: the dark palette with light chrome, dark ink and the light logo |
| `ToolIconsTest` | A browser icon alone on a flat tool bar, Tab reaching each tool bar, a palette ink |
| `LinkContrastTest` | `SwtThemeService.readable` adjusting an unreadable link and keeping a readable one |
| `DialogColorsTest` | Native dialog colors off win32, the win32 colors per control class under dark, and the `HINT` painted in empty single-line fields at 4.5:1 |
| `CocoaChromeTest` | `CocoaChrome`'s sweep with `SWT.Skin` held, as cocoa holds it while a menu tracks: fields created during and after menus, a stale field at `SWT.Show`, read-only and editable `Combo` colors, on cocoa a table's first row below its header and its top index kept through a side change. Regression: the header covered the first row |
| `CocoaComboListTest` | cocoa only: a read-only `Combo` pinned against `CocoaChrome`'s side showing title and menu items at 4.5:1 each way, except the highlighted row, whose colors macOS draws (4.44:1 dark, 2.76:1 light at 200 %, measured). Regression: items drawn `#656565` on `#323232` under a dark pin |
| `DialogGridLinesTest` | `DialogColors.gridLines`: native lines outside a dark dialog; on win32 `#404040` rules and header dividers from the screen (fails if SWT stops honoring the header line key); `Win32GridLines` rule placement. Regression: rules at multiples of the item height drifted into the text by row 12 at 150 % |
| `DialogTabsTest` | Each platform's `DialogTabs` class and folder, `CocoaDialogTabs` Ctrl+PageDown and Ctrl+PageUp traversal, and on win32 the same keys and mnemonics on both folders (written to `target/diagnostics/dialog-tabs/keys.txt`) |
| `CaretPlacementTest` | A caret after a combining mark placed where the precomposed char's caret is, and the cocoa placement on every toolkit. Regression: SWT 3.135 cocoa drew it one char right |
| `ChromeColorsTest` | `ChromeColors` from the win32 traits on any platform: dark colors and native restore, text fields and editable combos holding text and empty, hints, read-only combos, checked items, selected rows at 4.5:1, a window waiting for its rebuild, and the cocoa and GTK classes changing nothing |
| `Win32DarkBrowserTest` | win32: the Workspace Browser's tree and fields following each switch, the filter field printed in system colors on the light side, its hint at 4.5:1. Regression: a field built dark holding text stayed `#2b2b2b` after Dark -> Light |
| `Win32DarkInkTest` | win32: toolbar and browser icons standing out under dark, after a switch and under light. Writes the window and readings to `target/diagnostics/win32-dark/` |
| `Win32DarkDialogsTest` | win32: every control class, About and each Preferences page on the dark body under dark and System-dark starts; disabled buttons below and enabled above text contrast. Regression: disabled buttons read as enabled under dark. Writes each dialog to `target/diagnostics/win32-dialogs/` |
| `Win32ListBoxTest` | win32: every member `Win32ListBox` reflects on resolves in this SWT |
| `Win32FieldThemeTest` | win32: `Win32FieldTheme.clear` and `dark` on fields, combos, buttons and check boxes, and `follow` on a `List` both ways, with every member they use resolving |
| `Win32FindFieldTest` | win32: the find field in a light-built window behind modal Preferences reading `#2b2b2b` under dark and the system color under light over three round trips. Regression: SWT left the dark field theme on a field colored under dark |
| `Win32FindRowTest` | win32: the find row's button, check box and field dark behind modal Preferences after a switch, light after the switch back. Each start writes its theme to the settings file, which Preferences rereads at opening. Regression: light faces, boxes and borders in a light-built window under dark |
| `LiveSwitchTest` | A switch with Preferences and Keyboard Shortcuts open; on win32 Preferences replaced with its state, and every open window's page, tables, scroll tracks, fields and title bars turning dark and back. Every area is read before asserting. Regression: they kept their creation side until a close, rebuild or restart |
| `Win32DisabledButtonTest` | `Win32DisabledButton.label` dropping each mnemonic marker and keeping a doubled `&` |
| `Win32TitleBarsTest` | win32: `Win32TitleBars.set` turning an open shell's title bar dark and back, and `Shell.setDarkThemePreferred` alone without the frame redraw |
| `Win32ComboLeverProbe` | A probe, not a test: skipped unless `-Dqcaret.a2probe=true` on win32; applies each candidate fix for the dark combo list and appends a reading per fix to `qcaret.a2probe.out`, saving the list to `target/diagnostics/a2probe/`. Asserts nothing |

Run the probe with:

```bat
.\mvnw.cmd -B test -pl qcaret-ui-swt -am -Dtest=Win32ComboLeverProbe -Dsurefire.failIfNoSpecifiedTests=false -Dqcaret.a2probe=true -Dqcaret.a2probe.out=%CD%\a2probe.txt
```

### Resources

`ResourceLeakTest` tracks `DeviceData` over two warm-up rounds and four rounds
that exercise tabs, every menu, the toolbar, both themes, zoom, Preferences,
split and folding, find, the palette, completion, HyperSearch and the replace
preview, bookmarks, the workspace browser, Quick Open, a comparison and the
prompts. Live counts per type must return to the warm-ups', and the theme and
zoom steps must replace the primary caret image. System cursors are excluded:
GTK SWT disposes its cached cursors with the Display on each theme switch, so
the next request allocates another.

### Screenshots

`GuideScreenshotsTest`, `MarkdownGuideShotsTest`, `HexShotsTest` and
`MacroShotsTest` run only with `-Dqcaret.guide.shots=<dir>`
(`tools/screenshots.sh`) and write the user guide's images from generated mock
files; `HexShotsTest` and `MacroShotsTest` also write light and dark pairs to
`-Dqcaret.rm.out=<dir>`. `MacroShotsTest` opens the Macros menu with a posted
Alt+M and runs on GTK 3 only. `MarkdownGuideShotsTest` fails when the Browser
renderer cannot run. `EditorSchemeShotsTest` writes `editor-colors.png` to the
guide folder, and with `-Dqcaret.scheme.shots=<dir>` one PNG per editor color
scheme.

These cases skip on cocoa:

- `GuideScreenshotsTest` after its last dialog (it writes no `browser.png`),
  `MarkdownGuideShotsTest`, `TabStripButtonsTest.screenshotsWithTheMenuOpen`
  and the `screenshotsWhenAsked` cases of `WorkspaceFilesSurfaceTest` and
  `WorkspaceMultiSelectTest` open a menu. AppKit tracks an open menu inside
  `readAndDispatch`, so `EventLoop.runUntil` checks neither its condition nor
  its bound until the menu closes, and `HangWatchdog` halts the JVM.
- `EditorSchemeShotsTest.listShot`: cocoa's `Combo.setListVisible` does not
  open the list.

A shot that prints a shell goes through `ControlPrint`, which prints a cocoa
shell child by child; a single cocoa `Shell.print` of the Compare window showed
only its first row's label.

All but `MacroShotsTest` poll `ShotStates.highlighted` before capturing an
editor: the grammars are loaded and a visible row carries a token role color. A
fixed delay captured a Java file as Plain Text on a loaded host.

With `-Dqcaret.rm.out=<dir>`, `EditorAdditionsShotsTest`,
`EditorAidsShotsTest`, `SelectionCommandsShotsTest`, `TipShotsTest`,
`ChromeShotsTest`, `MarkdownPreviewShotsTest` and `OutlineShotsTest` write their
feature's windows in light and dark. The first two also time page scrolls on a
1,000,000-line file with the feature shown and hidden,
`MarkdownPreviewShotsTest` the UI-thread apply of 100 KiB and 1 MiB documents,
and `OutlineShotsTest` the fill of a 10,000-heading tree.
`MemoryGaugeTest`, `CaretCommandsSurfaceTest`, `FormatErrorMarkSurfaceTest`,
`ChecksumSurfaceTest` and `MarkdownPrintOutputTest` write their windows or
pages there too, and `BrowserPreviewSurfaceTest` writes `browser-light.png`
and `browser-dark.png`.

With `-Dqcaret.screenshots=<dir>` these tests also save PNGs:

| Class | Files |
|---|---|
| `EditingSurfaceTest` | The multi-caret, block and dark-caret windows |
| `FoldingSurfaceTest` | `folding.png` |
| `ProductivitySurfaceTest` | The marks with a bookmark and occurrences, the open palette, a Java file with a collapsed region, occurrences and a matched bracket (`merge.png`) |
| `BookmarksSurfaceTest` | `bookmark-tooltip.png` (the whole screen, so the tooltip shows), `bookmarks-list.png` |
| `ControlBoxSurfaceTest` | `control-boxes-light.png`, `control-boxes-dark.png` |
| `DockShotsTest` | `docks-<start>-<tab>-<side>.png`: the three docks after each start, on the Markdown and the plain tab, and after the switch |
| `WorkspaceSurfaceTest` | `workspace-browser.png`, `quick-open-empty.png`, `quick-open.png` |
| `WorkspaceBrowseSurfaceTest`, `WorkspaceFilesSurfaceTest`, `WorkspaceMultiSelectTest` | The browser with a filter and a size sort, the row menu, the rename dialog and delete prompts, in light and dark |
| `SearchSurfaceTest` | `find-history.png` |
| `SearchDialogHistoryTest` | `hypersearch-history-light.png`, `hypersearch-history-dark.png` |
| `EditorColorsSurfaceTest` | Both mixed theme and editor color combinations |
| `GoToSymbolSurfaceTest` | `go-to-symbol-light.png`, `go-to-symbol-dark.png` |
| `CompareSurfaceTest` | `change-prompt.png`, `diff-view.png` (the whole screen) |
| `ReplaceSurfaceTest` | `replace-preview.png`, `replace-report.png` |
| `RecoverySurfaceTest`, `PreferencesSurfaceTest` | The recovery dialog and the restored split; each Preferences group |
| `DocumentBehaviorSurfaceTest` | `unfinished-copies-light.png`, `unfinished-copies-dark.png` |

## IBus test

`IBusCompositionTest` (tag `swt`) drives a real input method through the GTK 3
path. `IBusSession` starts `Xvfb`, `ibus-daemon` under `dbus-run-session` and
the `IBusDriver` JVM, each with an environment built from nothing and a private
`HOME`, `XDG_*` and display, so key events cannot reach a desktop session.
`GIO_USE_VFS=local` keeps the daemon from activating `gvfsd`, whose
`gvfsd-fuse` mount in the private `XDG_RUNTIME_DIR` outlives the session and
blocks the temp directory's deletion. GLib double-forks what the daemon spawns,
so `close` finds those processes by a mark in `/proc/<pid>/environ`.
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

Events on GTK 3 under IBus 1.5.29, which `eventsMatchEditingSurfaceTest` pins
and the `EditingSurfaceTest` helpers send:

| Step | `ImeComposition` and key events |
|---|---|
| First composition text | `COMPOSITION_SELECTION`, then `COMPOSITION_CHANGED` over the selection |
| Update | `COMPOSITION_CHANGED` over the composition |
| Cancel | One `COMPOSITION_CHANGED` over the composition with empty text; no `COMPOSITION_SELECTION` |
| Commit | That same empty change, then `COMPOSITION_CHANGED` with an empty range, the text and `getCommitCount` equal to its length, then one `KeyDown` per UTF-16 unit with `keyCode` 0 |

The engine commits a composition when the widget loses the focus, and keeps it
through a reload or save that cleared the model's copy, committing at the next
key.
