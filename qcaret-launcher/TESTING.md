# qcaret-launcher testing

Tests of [qcaret-launcher](README.md).

Classes tagged `swt` open windows and run under a display (Xvfb under
`xvfb-run`). Surefire plants `java.util.logging.config.file`
(`planted-logging.properties`) so `LogConfiguratorTest` can check that
`install` removes it. Each test builds `Gui` over `RecordingPrograms`, so no
test starts a desktop program.

Every class in the JVM shares `LogConfigurator.RECENT`, which keeps 500 lines.
A test that looks for its own log line takes `RECENT.appended()` first and
reads `RECENT.linesSince(mark)`, so the result does not depend on class order.

| Class | Covers |
|---|---|
| `GuiTest` (`swt`) | The composed application: a run with a file and `--window-*` options, the placement remembered or left alone per launch mode, a saved theme on the first window, a `BESIDE` launch that restores and saves nothing, a quit during a read, a listener that throws, the quit releasing `SessionLock` only after the session is written, a canceled quit keeping it, and a browser data folder that cannot be prepared. Sizes and locations allow one point at a fractional zoom |
| `UiFailuresTest` | Which failures keep running and which quit, the limit of 10 failures within 1 s, a browser failure reaching the `BrowserFailures`, the crash file and marker, and a quit that throws or cannot write them |
| `CrashLogTest` | The crash file's name, and a write keeping the newest 10 crash files and leaving other files |
| `ErrorExitStartTest` | What a start does with the marker: a restoring start skips the windows, shows the notice and deletes the marker; a start without the session shows a short notice once; without the marker nothing changes |
| `ErrorExitGuiTest` (`swt`) | An `Error` from UI tasks through the composed application: status 4, the marker, one recovery file, one crash file and one exit notice; the next starts, with and without the session; a quit that throws; the skipped session kept as a copy that restores once copied back |
| `StartWithFilesGuiTest` (`swt`) | A start with files over a saved session, as the session's owner and with the session lock held elsewhere, and with files from open-document events |
| `SessionRestoreGuiTest` (`swt`) | `session.restore` off and on, with and without `--session` |
| `BusyCoverageTest` | Every `Workers` submission site in `qcaret-app` listed with what the user sees while it runs: an unlisted or vanished site fails, and so does a busy-cursor or progress row whose call its operation does not make |
| `PortableRunTest` (`swt`) | `Gui` run twice over a portable bundle: the second run keeps the first's theme, every new or changed file lies inside the bundle and the home directory stays empty |
| `GtkFallbackTest` (`swt`, Linux) | A child JVM with `SWT_GTK4=1` and an empty `libgtk-4.so.1` first on `LD_LIBRARY_PATH`, so SWT loads GTK 3: `PlatformTraits.PLATFORM` gives the GTK 3 answers and the fallback WARN is logged |
| `SigtermTest` (`swt`, Linux) | `Main` as a child process, SIGTERM after the window line: the process ends within the hook's bound, saves the placement and logs the hook's INFO line to the file |
| `WindowsGuiTest` (`swt`) | Two windows through the composed application: a file handed over a real loopback exchange, also before the first window opens, the endpoint gone after quit, a start over a two-window session. It does not assert which window takes the file, because a late `SWT.Activate` moves the target; `WindowSetTest` in `qcaret-app` pins that |
| `QuitPromptsGuiTest` (`swt`) | Quit with a dirty document in each of two windows through the real unsaved dialogs: Cancel keeps both windows and both documents dirty; then Save writes one file, Don't Save leaves the other, and both windows close |
| `BesideLaunchTest` (`swt`) | `Launcher.run` while this JVM holds the lock with the endpoint deleted: one untitled window, the session's recent files in the menu, and the session file and placement unchanged |
| `AbnormalShutdownTest` (`swt`) | `CrashChild` types into the untitled document, waits for its recovery file and is killed with `destroyForcibly`; `Gui` started again offers the buffer and restores it dirty |
| `BesideRunTest` (`swt`, Linux) | `Main` as a child process whose handoff fails (`BESIDE`) or whose lock cannot be made (`ALONE`): each opens a window and leaves the session file and placement unchanged; the WARN of a refused handoff is in the log file once |
| `StoreFaultsTest` (`swt`) | A start over a malformed, oversized and unknown-version session file, and a remembered charset the runtime lacks |
| `ScreenshotsTest` (`swt`) | Runs only with `-Dqcaret.screenshots=<dir>` (`tools/screenshots.sh`): the README screenshots from generated mock files, in the light and the dark theme |
| `ShutdownHookTest` | The hook's task run directly |
| `DesktopStartNoticeTest` | A terminal or CI launch shows nothing; otherwise the box gets the text on a Display that is disposed afterwards |
| `LogConfiguratorTest` | The planted handlers, levels and properties gone after `install`; the format, level mapping and logger-name shortening |
| `RetainingLogManagerTest` | `reset()` keeping the handlers once retained |
| `FileRelayHandlerTest` | Held records written first and once, in order; records past the bound dropped and counted in one WARN; a release discarding them |
| `FileLogTest` | The file's location, levels and per-process name, the roll and a failed roll or reopen, a FIFO at the file's name refused (regression: the open blocked until a reader came), which files prune deletes, and a hold's records written once |
| `HandoffDocumentsTest` (`swt`, one test untagged) | Which launches take the system's files, and the files becoming the request's; the events and stop rule are in `DocumentEventLoopTest`. Untagged: `--help`, `--version` and a usage error load no SWT class (regression: building a `Launcher` loaded SWT's GTK library before `PlatformSetup`) |
| `LauncherTest` | Help, version, exit 1 for a bad option or settings path, `user.home` per settings mode on Linux, the WebView2 data folder on Windows; a handoff that fails running `BESIDE`, and a launch claiming the lock of a primary that closes |
| `SettingsFolderCheckTest` | Each kind of settings folder, trusted, missing or refused: a per-user one ending the launch with its reason and notice, a portable or `--settings` one starting with one WARN and accepted with its subfolders, a refused parent folder starting with one WARN, a user lookup failure logging one WARN |
| `SuccessorWaitTest` | `Launcher.awaitSuccessor`: a claim that throws tried again, each wait bound, two polls that read the same before `BESIDE`, and an endpoint replaced between the two reads of one poll. It waits on log records and that step, never on the clock |
| `UnopenedNamesTest` | What a request keeps after a wildcard expansion, and the message for each case |
| `LauncherProcessTest` | 16 `LaunchMain` child JVMs against a closing primary and against a killed one: one `PRIMARY`, 15 `HANDED`, 15 launches received; a wrong count reports each other launch's handoff log. Also a primary that reads its settings directory or is refused a save over its lock keeps it, and a child denied native access is `ALONE` with one WARN |
| `ArchitectureTest` | The [architecture rules](docs/architecture-rules.md), each shown to fail on its fixture |
