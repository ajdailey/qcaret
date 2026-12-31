# qcaret-launcher testing

Tests of [qcaret-launcher](README.md).

Classes tagged `swt` open windows and run under a display (Xvfb under
`xvfb-run`). Surefire plants `java.util.logging.config.file`
(`planted-logging.properties`) so `LogConfiguratorTest` can check that `install`
removes it. Each test that builds `Gui` does so over `RecordingPrograms`, so no
test starts a desktop program.

Every class in the JVM shares `LogConfigurator.RECENT`, which keeps 500 lines.
A test that looks for its own log line takes `RECENT.appended()` first and
reads `RECENT.linesSince(mark)`, so the result does not depend on class order.

| Class | Covers |
|---|---|
| `GuiTest` (`swt`) | The composed application: `--window-*` options and the placement per launch mode, a saved theme, a `BESIDE` launch, a quit during a read, a listener that throws, when the quit releases `SessionLock` |
| `UiFailuresTest` | Which failures keep running and which quit, a browser failure reaching the `BrowserFailures`, the crash file and marker, and a quit that throws or cannot write them |
| `CrashLogTest` | The crash file's name, and a write keeping the newest 10 crash files and leaving other files, and every file of a linked folder |
| `PlatformSetupTest` | A WebView2 data folder behind a link refused |
| `ErrorExitStartTest` | What a start does with the marker, with and without the session, and when the session cannot be copied |
| `ErrorExitGuiTest` (`swt`) | An `Error` from UI tasks through the composed application: status 4, one recovery file and one crash file, the next starts, the skipped session kept as a copy that restores once copied back, or restored by the next start when no copy could be made |
| `StartWithFilesGuiTest` (`swt`) | A start with files over a saved session, as the session's owner and with the session lock held elsewhere, and with files from open-document events |
| `SessionRestoreGuiTest` (`swt`) | `session.restore` off and on, with and without `--session` |
| `BusyCoverageTest` | Every `Workers` submission site in `qcaret-app` listed with what the user sees while it runs. A new site fails until it is listed in `SITES` |
| `PortableRunTest` (`swt`) | Two runs over a portable bundle writing only inside it, the home directory left empty |
| `GtkFallbackTest` (`swt`, Linux) | `SWT_GTK4=1` with GTK 4 unloadable: GTK 3 traits and the fallback WARN; no loadable GTK: status 3 |
| `SigtermTest` (`swt`, Linux) | `Main` as a child process: SIGTERM ends it within the hook's bound with the placement saved |
| `WindowsGuiTest` (`swt`) | Two windows, a file handed over a real loopback exchange, also before the first window opens, and the quit. It does not assert which window takes the file, because a late `SWT.Activate` moves the target; `WindowSetTest` in `qcaret-app` pins that |
| `QuitPromptsGuiTest` (`swt`) | Quit with a dirty document in each of two windows through the real unsaved dialogs |
| `BesideLaunchTest` (`swt`) | A launch beside a primary: one untitled window, the recent files, and the session file and placement unchanged |
| `AbnormalShutdownTest` (`swt`) | A killed process's dirty buffer offered and restored by the next start |
| `BesideRunTest` (`swt`, Linux) | `Main` as a child process, `BESIDE` or `ALONE`: the session file and placement unchanged, and the WARN of a refused handoff in the log file once |
| `StoreFaultsTest` (`swt`) | A start over a malformed, oversized and unknown-version session file, and a remembered charset the runtime lacks |
| `ScreenshotsTest` (`swt`) | Runs only with `-Dqcaret.screenshots=<dir>` (`tools/screenshots.sh`): the README screenshots from generated mock files, in the light and the dark theme |
| `ShutdownHookTest` | The hook's task run directly |
| `DesktopStartNoticeTest` (partly `swt`) | A terminal or CI launch shows nothing; otherwise the box gets the text on a Display that is disposed afterwards |
| `LogConfiguratorTest` | The planted handlers, levels and properties gone after `install`; the format, level mapping and logger-name shortening |
| `RetainingLogManagerTest` | `reset()` keeping the handlers once retained |
| `FileRelayHandlerTest` | Held records written first and once, in order; the bound; a release discarding them |
| `FileLogTest` | The file's location, levels and per-process name, the roll and its failures, and which files prune deletes, none in a linked folder. Regression: a FIFO at the file's name blocked the open until a reader came |
| `HandoffDocumentsTest` (`swt`, one test untagged) | Which launches take the system's files. Untagged: `--help`, `--version` and a usage error load no SWT class (regression: building a `Launcher` loaded SWT's GTK library before `PlatformSetup`) |
| `LauncherTest` | Help, version, exit 1, `user.home` and the WebView2 data folder per system, a failed handoff running `BESIDE`, a launch claiming the lock of a primary that closes |
| `SettingsFolderCheckTest` | Each kind of settings folder, trusted, missing or refused: which end the launch and which start with one WARN |
| `SuccessorWaitTest` | `Launcher.awaitSuccessor`: a claim that throws, each wait bound, an endpoint replaced inside a poll. It waits on log records, never on the clock |
| `UnopenedNamesTest` | What a request keeps after a wildcard expansion, and the message for each case |
| `LauncherProcessTest` | 16 child JVMs against a closing and against a killed primary: one becomes the primary, the rest hand over. Also a primary keeping its lock when it reads or is asked to save over the file, and a child denied native access running `ALONE` |
| `ArchitectureTest` | The [architecture rules](docs/architecture-rules.md), each shown to fail on its fixture |
