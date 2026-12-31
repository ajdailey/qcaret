# qcaret-launcher

Composes the application: parses the command line, configures logging and the
platform, then runs the SWT event loop. It is the only module that configures
java.util.logging (through `slf4j-jdk14`), and its class path holds
`qcaret-core`, `qcaret-app` and `qcaret-ui-swt`, so its tests hold the
architecture rules.

## Map

| Class | Role |
|---|---|
| `Main` | Entry point; installs logging, calls `Launcher.run`, exits on a nonzero status |
| `Launcher` | Settings directory, platform setup, single-instance handoff, debug log file |
| `SettingsFolderCheck` | The settings folder check at launch: exit 1 for a refused per-user folder, its reason on standard error and in the `StartNotice`; one WARN and `SafePaths.acceptUntrusted` for a refused portable or `--settings` folder or a refused parent folder (`ParentFolderException`) of any folder |
| `PlatformSetup` | `user.home` and the WebView2 data folder, and whether the Browser preview may use the embedded browser |
| `HandoffDocuments` | Files a launch that names none receives as open-document events |
| `Gui` | Composition and the event loop on the UI thread |
| `ShutdownHook` | Quit on SIGTERM, logoff or a parent ending the process |
| `UiFailures`, `PreviewFailures`, `CrashLog`, `ExitNotice`, `ErrorExitStart` | The Display's runtime-exception and error handlers, the Browser preview fallback on a browser failure, the crash file, the exit message box; what a start does after an error exit |
| `LogConfigurator`, `StderrHandler`, `RecentHandler`, `FileRelayHandler`, `LogFileHandler`, `LineFormatter`, `RetainingLogManager` | Logging |
| `FileLog` | The debug log file (`LogFiles`) and pruning |
| `UnopenedNames` | Command-line names a launch does not open, and the message |
| `CmdStreams` | Closes standard output and error under `qcaret.cmd` |
| `StartNotice`, `DesktopStartNotice` | A refused per-user settings folder in `ErrorExitBox` on a Display of its own, before `Gui`; skipped from a terminal or under CI (`LaunchTerminal`), and when the Display cannot start |

## Exit status

`Launcher.run` returns the exit status; the user-facing table, with the bootstrap's
statuses, is [Exit status](../docs/command-line.md#exit-status).

| Status | Cause |
|---|---|
| 0 | Help, version, a launch handed to the running instance, or the last window closed |
| 1 | Bad command line, a `--settings` path that cannot be a directory, a per-user settings directory another account owns or can write (`SettingsFolderCheck`, also shown by `DesktopStartNotice`; a portable or `--settings` one logs one WARN and starts), or an `IOException` out of the log or GUI setup |
| 3 | SWT failed to start: its natives failed to load (`LinkageError`) or `SWTError`, from `Display` class initialization or `new Display()`; typically no loadable GTK |
| 4 | `UiFailures` quit the application ([UI-thread failures](#ui-thread-failures)) |

`Main` calls `System.exit` only for a nonzero status, which arises before the
Display exists or, for 4, after the quit. After a normal close `main` returns
and the JVM exits on its own.

## Before the Display

`Launcher` resolves the settings directory (`SettingsLocation.fromSystem`),
checks it (`SettingsFolderCheck`) and loads `qcaret.conf`. Before the load,
`PlatformSetup` sets, from `OsTraits.current()`:

| Property | When | Value | Why |
|---|---|---|---|
| `user.home` | Explicit and portable mode, Linux | The settings directory | GTK SWT writes `.swt/trims.prefs` there |
| `org.eclipse.swt.browser.EdgeDataDir` | Windows, every mode | `<settings>/cache/webview2`, created and granted to the user | An embedded WebView2 browser keeps its data in the settings directory |

`PlatformSetup.apply` runs on the main thread. When the grant deletes the
WebView2 folder's contents, it logs one INFO line. When the folder cannot be
created or granted, it logs a WARN and returns false, and `Gui` marks the
Display (`BrowserPreview.withoutData`) before the first window: the Browser
preview renderer is then unavailable and a saved Browser choice shows Basic with
its notice.

### Single-instance handoff

Without `-m`, `Launcher` runs the handoff
([single instance](../qcaret-app/docs/single-instance.md)). It creates the
settings directory owner-only if missing. `InstanceServer.claim` either makes
this launch the primary, or `InstanceClient.handOff` sends the launch to the
primary and `run` returns 0, before `-l` attaches a log file. The primary may
still be starting; the client then waits for its first window, up to 35 s. A
failed claim or settings directory logs one WARN and runs `ALONE` at once; it
restores the session unless another instance holds the session lock. A JDK where
`flock` cannot be linked
([`ProcessLock`](../qcaret-core/docs/files-and-encodings.md#process-lock)) is
such a failure; `RecoveryController` then also logs `Recovery files are off`.

The primary groups handed launches arriving within 200 ms of each other into
one request
([handed launches](../qcaret-app/docs/windows-and-tabs.md#handed-launches)) and
opens it once no modal dialog or native dialog shows in any window
([`ModalShells.whenClear`](../qcaret-ui-swt/docs/dialogs-and-docks.md#modal-shells)),
so its window raise and prompts do not cover a modal out of reach.

Before `InstanceClient.handOff` the launch calls `ForegroundRights.grantAny`
(`OsTraits.foregroundRights`): on Windows the primary's raise otherwise only
flashes its taskbar button. A failure is logged at debug and the handoff goes
ahead.

A handing launch that names no file, diff or session mode first calls
`LaunchDocuments.await` through `HandoffDocuments.beforeHandoff`. On cocoa
Finder Open With can start a second copy of the bundle with no arguments and
send the files as `SWT.OpenDocument` once a Display exists, so the wait runs a
Display without a window for up to 1 s, or until 200 ms after the last file, and
the launch hands off what came, possibly nothing. Elsewhere it returns none
without a Display.

After a failed handoff `Launcher.awaitSuccessor` polls every 50 ms, so when a
primary quits or dies one launch becomes the primary and the others hand over to
it. It compares against the endpoint the failed handoff used
(`HandoffFailedException.endpointId`):

| Poll result | Launch |
|---|---|
| `InstanceServer.claim` succeeds | Primary: restores and saves as any primary |
| `claim` throws | Logged at debug, tried again at the next poll: on Windows another launch's read can hold the endpoint file the claim deletes |
| A different endpoint appears | Hands off again, at most 3 attempts in all |
| Neither, with an endpoint file present, for 2 s (`ENDPOINT_WAIT`) | One WARN, then `Handoff.BESIDE` |
| Neither, with no endpoint file, for 10 s (`SUCCESSOR_WAIT`) | The same; the longer bound covers a successor that holds the lock but has not written its endpoint |

A bound ends the wait only at a poll that reads the same as the one before,
since a successor can replace the endpoint inside one poll.

A `HandoffConfigurationException` (user name, `USERPROFILE` or profile ACL
check), or a launch naming more than 256 files, skips the poll: one WARN, then
`Handoff.BESIDE` at once.

`BESIDE` runs next to the primary: `Gui` reads Recent Files from the session, and
restores and saves no session and no window placement.

A launch opens its own window after 4 s when `EndpointCheck` refuses the
endpoint file, and after 37 s when the primary never answers. `-d` and `-l` of a
launch that hands off apply to that process only, and so does `--session`: the
running instance restored its session at its own start. A launch that does not
hand off opens the debug log file when `-l` or `log.debugFile` asks for it.

### Names a launch does not open

On Windows the Java launcher replaces characters outside the ANSI code page with
`?`, and expands an unquoted argument holding `*` or `?` into the files it
matches before `main` runs:

- `Main` finds an expansion through `sun.java.command` (`WildcardExpansion`);
  `UnopenedNames` then drops every file and `--diff` of the launch, since an
  expanded name can be another file.
- The parser leaves out a file argument holding `?` or `*` that is not a valid
  path (`CommandLine.unpassed`).

Either way the first window shows a message. Such a launch never hands off: with
a primary running it runs `BESIDE`, so the message shows in its own window.
`qcaret.cmd` passes the arguments through the environment, where neither applies
(`qcaret-bootstrap`).

Under `qcaret.cmd` `CmdStreams` closes standard output and error once the first
window is open, so a caller reading them through a pipe reaches the end;
`-v`, `-h` and command-line errors print before that. A redirect on the
caller's batch line keeps the pipe open until QCaret exits
([Launchers](../qcaret-dist/docs/launchers.md)).

## Gui

`Gui` runs on the calling thread, which becomes the UI thread. In order, it:

1. Creates `Workers` and starts the primary's `InstanceServer` on them, so
   handoffs are accepted before the Display exists.
2. Without `-m`, on a start `StartupRequest.restoresSession` accepts (no
   `--diff` or `--no-session`, with or without files, or `--session`), takes
   `SessionLock`, then restores the session and owns it
   (`StartupRequest.ownsSession`). Any other start opens no saved window and
   takes Recent Files and per-file state, or Recent Files only when it runs
   `BESIDE` or another instance holds the lock
   ([session lock](../qcaret-app/docs/sessions-and-recovery.md#session-lock),
   which also says when a quit releases it). It then reads
   `qcaret_session.conf`, the error-exit start (`ErrorExitStart`) and the theme
   file `ui.editorColors` names. With `session.restore` off and no `--session`
   the owning start opens none of the saved windows
   ([session restore preference](../qcaret-app/docs/sessions-and-recovery.md#session-restore-preference)).
3. `Display.setAppName("QCaret")`, then the Display. A start that names
   nothing takes the files of the open-document events
   (`LaunchDocuments.collect`).
4. `SwtThemeService.open`, before the first Shell, starts the platform's
   `ThemeFollow`. On win32 a later change of side rebuilds the main windows
   through the `WindowViews` passed to `setWindowRebuild`.
5. The `WindowSet`, whose documents draw on `MemoryBudget.fromRuntime()`, and
   its factory for later windows; `AppMenu.hook` connects the macOS application
   menu through `MenuBehavior.hookAppMenu` (a no-op except
   `CocoaMenuBehavior`). Then the first `MainWindow` with the resolved
   palette and its `ApplicationController`.
6. The window is placed from the `--window-*` options, else the session's first
   window on a restoring start, else the `window.*` bounds of `qcaret.conf`, and
   maximized when it was maximized and no `--window-*` option is given. It opens
   and logs its geometry in a `Main window open` line at INFO, which the bundle
   checks wait for.
7. `ApplicationController.startSession` restores every saved window, then file
   arguments and `--diff` open in the first window through
   `WindowCommands.open` as the `LAUNCH` request, and a file a restored tab
   shows has that tab selected; without a file, a window left empty opens an
   untitled document.
   After an error exit the restore skips the saved windows
   ([Error exit](../qcaret-app/docs/sessions-and-recovery.md#error-exit)).
8. Runs the event loop until every main window is disposed, or until a quit
   `UiFailures` ran throws. After a `UiFailures` quit that did not throw it
   shows the exit message box. Then `BrowserPreview.awaitClosedBrowsers` waits
   for closed Markdown preview browsers to finish their first page, at most 60 s
   ([Browser lifetime](../qcaret-ui-swt/docs/markdown-preview.md#browser-lifetime)),
   and it disposes the Display and returns.

A window close and Exit record the placement unless the run was given `-m` or a
`--window-*` option, or runs beside a primary or without the session
(`rememberWindow`), so a command-line placement applies to that run only.

### Handed files

On the primary, `InstanceServer` holds handed launches until the first window is
open and the command-line files are on their way; then `deliverTo` releases them
in arrival order to `WindowSet.receiveHandoff` on the UI thread. The receiver
answers `ERR` once quit has begun. Quit closes the documents first; after the
session is written and before the workers close, it releases `SessionLock` and
then closes the server, so a new primary reads the final file and takes the
session lock at once. `Gui` also closes the server on exit, including an exit
before the first window (SWT failed to load), so held launches get `ERR` and go
to a successor or their own windows (`awaitSuccessor`).

### Shutdown hook

`Gui` registers a JVM shutdown hook (`ShutdownHook`, thread `qcaret-shutdown`
from `Workers.shutdownHook`) and removes it when the event loop ends. On
SIGTERM, logoff or a parent ending the process, the hook posts `WindowSet.quit`
through the dispatcher and waits up to 3 s for the quit's finish listener; on
timeout it logs the surviving `qcaret-` threads at WARN. It touches no widget.
It then closes the `InstanceServer`, which deletes the endpoint file. That quit
asks nothing about unsaved documents.

### UI-thread failures

`Gui` sets `UiFailures` as the Display's runtime-exception and error handlers
(`Display.setRuntimeExceptionHandler`, `setErrorHandler`), which SWT calls for a
failure of a listener, `asyncExec` or timer task; the event loop passes it any
failure out of `readAndDispatch` as well. Each failure is logged at ERROR with
its stack, so the recent-log warning marker shows.

| Failure | Action |
|---|---|
| Exception or `SWTError` | The loop continues |
| Exception or `SWTError` with a stack frame in `org.eclipse.swt.browser.`, in the failure or a cause | `PreviewFailures` calls `MainWindow.failBrowserPreview` on every open main window: each Browser preview pane shows Basic and the Browser renderer stays unavailable until the Display ends. The loop continues |
| More than 10 exceptions or `SWTError`s within 1 s | Quit |
| Any other `Error` (`VirtualMachineError`, `LinkageError` and the rest) | Quit |

The browser row exists because WebView2 throws its initialization failure
(`Aborting Edge initialization after 5 retries`) from a callback in the event
loop, outside every `BrowserPane` call.

The quit, on the UI thread and in order:

1. `CrashLog` writes the failure's stack to
   `<settings>/logs/crash-<yyyyMMdd'T'HHmmssSSS'Z'>-<pid>.log`, owner-only,
   with or without `-l`, and deletes the crash files past the newest 10. A
   failed write logs a WARN and the quit goes on.
2. `ErrorExitMarker` writes `qcaret_error.flag` in the settings directory,
   holding the crash file's name.
3. `WindowSet.quit` runs once and `Gui.run` returns 4. That quit shows no
   dialog: dirty buffers go to recovery files. A failure during the quit is
   logged and starts no second one.
4. Once the windows have closed, `Gui` shows the `ExitNotice`, by default
   `ErrorExitBox`: a native message box with the error on one line and the
   crash file (`ERROR_EXIT_BOX`), over a hidden shell from
   `MainWindow.iconShell`. A failure to show it logs a WARN.

When the quit throws, `UiFailures` logs it at ERROR and the loop ends at once
with status 4, the crash file and the marker written, and no message box;
disposing the Display disposes the windows left open. The crash file and the
marker are written on the UI thread without SWT, because a dialog or a worker
may not run after an `Error`.

### Event loop watchdog

When QCaret's loggers take DEBUG at start (`-d 2` and above, or the debug log
file attached by `-l` or `log.debugFile`), `Gui` starts an `EventLoopWatchdog`
(`qcaret-app`) on a `qcaret-watchdog-` thread. Turning on Help > Debug Log File
later does not start it. It posts a probe through the dispatcher every 250 ms.

- A probe waiting over 100 ms logs a WARN with the UI thread's stack, then an
  INFO with the whole delay.
- A stall whose probe was posted before the "Main window open" line, or inside a
  native dialog's own code, logs at INFO.
- It never interrupts the UI thread.

## Logging

SLF4J logs through `slf4j-jdk14` to java.util.logging (JUL). `Main` calls
`LogConfigurator.install` before any class logs. It sets
`java.util.logging.manager` to `RetainingLogManager` unless the property is set,
then calls `LogManager.reset()`, which drops what the JDK read from
`$JAVA_HOME/conf/logging.properties` or a `java.util.logging.config.*`
property, and attaches the root handlers:

| Handler | Level | Destination |
|---|---|---|
| `StderrHandler` | `-d`, WARN when absent | Standard error |
| `RecentHandler` | INFO, or `-d` when finer | `LogConfigurator.RECENT` (`RecentLog`); WARN and ERROR lines count as warnings |
| `FileRelayHandler` | DEBUG, or `-d` when finer | The `LogFileHandler` `FileLog` attaches: `<settings>/logs/qcaret.log`; `qcaret-<pid>.log` in a process without the handoff lock |

`-d` maps to JUL as slf4j-jdk14 maps the SLF4J levels: `error` SEVERE, `warn`
WARNING, `info` INFO, `debug` FINE, `trace` FINEST. The
`io.github.ajdailey.qcaret` logger takes the finest handler level. Every other
logger, including the JDK's own, stays at INFO, so `-d` and the file do not
turn on JDK debug output.

`RetainingLogManager` ignores `reset()` once configured. The JDK's logging
shutdown hook calls `reset()`, which would remove the handlers while
`ShutdownHook` still logs its forced-exit WARN.

The uncaught exception handler logs the throwable with its stack trace.

### Line format

Every handler formats with `LineFormatter` and publishes on the logging thread:
`2026-11-04 12:00:00,123 WARN  [thread] i.g.a.q.l.Launcher - message`, then
the stack trace when there is one. CR, LF, NEL, U+2028 and U+2029 in the
message become `_`, a backstop behind `LogText.oneLine` at the call sites.

### Log file

`LogFileHandler` writes each line with one unbuffered write, so a crash loses
no line and a slow disk holds the thread that logs. It writes no lock file. The
`logs` folder is created owner-only, and on POSIX the file `rw-------`. A
symbolic link at the file's name is deleted and the file opened with no link
followed, so a log line never goes where a link points. Any other file there
that is not regular, such as a FIFO, fails the open without blocking.

From the command-line parse until the attach, `FileRelayHandler` holds the
file's records (`LogConfigurator.holdForFile`), up to 1,048,576 characters, and
the attach writes them first, so a WARN logged before the file opens, such as a
refused handoff, is in the file once. A launch that hands off or opens no file
discards them.

| Event | Action |
|---|---|
| A write would take the file past 10 MiB | Moves the file to `<name>.1` and starts a new one |
| The move fails | Reopens the file, keeps appending and logs one WARN |
| A write fails, or the open at a roll | Detaches the file and logs an ERROR |
| The open at the start fails | Logs a WARN; the launch continues without the file |

### Pruning

A primary instance started with the file attached runs `FileLog.prune` on a
`qcaret-lifecycle-` worker. It deletes each regular file in `logs` named
`qcaret-<pid>.log`, or its rolled `.1`, that was modified more than 7 days ago
and whose process is not running. Both checks protect a live instance's file.
`qcaret.log` and other names are never deleted. In a `logs` folder that is a
link, neither this nor `CrashLog` deletes anything.

## Architecture rules

`ArchitectureTest` holds QCaret's ArchUnit rules for every module the
application runs except the bootstrap; each rule, its reason and its fixture
test are in [Architecture rules](docs/architecture-rules.md).

## Testing

What each test class covers is in [TESTING.md](TESTING.md).
