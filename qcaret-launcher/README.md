# qcaret-launcher

Composes the application: parses the command line, configures logging and the
platform, then runs the SWT event loop. It is the only module that configures
java.util.logging (through `slf4j-jdk14`), and its test class path sees every
module except the bootstrap, so it holds the architecture rules.

## Map

| Class | Role |
|---|---|
| `Main` | Entry point; installs logging, calls `Launcher.run`, exits on a nonzero status |
| `Launcher` | Settings directory, platform setup, single-instance handoff, debug log file |
| `PlatformSetup` | `user.home` and the WebView2 data folder |
| `HandoffDocuments` | Files a launch that names none receives as open-document events |
| `Gui` | Composition and the event loop on the UI thread |
| `ShutdownHook` | Quit on SIGTERM, logoff or a parent ending the process |
| `UiFailures`, `ErrorExitStart` | The Display's runtime-exception and error handlers; what a start does after an error exit |
| `LogConfigurator`, `StderrHandler`, `RecentHandler`, `FileRelayHandler`, `LogFileHandler`, `LineFormatter`, `RetainingLogManager` | Logging |
| `FileLog` | The debug log file (`LogFiles`) and pruning |
| `UnopenedNames` | Command-line names a launch does not open, and the message |
| `CmdStreams` | Closes standard output and error under `qcaret.cmd` |

## Exit status

`Launcher.run` returns the exit status; the user-facing table, with status 2
from the bootstrap, is [Exit status](../docs/command-line.md#exit-status).

| Status | Cause |
|---|---|
| 0 | Help, version, a launch handed to the running instance, or the window closed |
| 1 | Bad command line, a `--settings` path that cannot be a directory, or an `IOException` out of the log or GUI setup |
| 3 | SWT failed to start: its natives failed to load (`LinkageError`) or `SWTError`, from `Display` class initialization or `new Display()`; typically no loadable GTK |
| 4 | `UiFailures` quit the application |

`Main` calls `System.exit` only for a nonzero status, which arises before the
Display exists or, for 4, after the quit. After a normal close `main` returns
and the JVM exits on its own.

## Before the Display

`Launcher` resolves the settings directory (`SettingsLocation.fromSystem`) and
loads `qcaret.conf`. `PlatformSetup` then sets:

| Property | When | Value | Why |
|---|---|---|---|
| `user.home` | Explicit and portable mode, Linux | The settings directory | GTK SWT writes `.swt/trims.prefs` there |
| `org.eclipse.swt.browser.EdgeDataDir` | Windows, every mode | `<settings>/cache/webview2` | An embedded WebView2 browser keeps its data in the settings directory |

With `-l` or `log.debugFile` `Launcher` attaches the debug log file.

### Single-instance handoff

Without `-m`, `Launcher` claims the instance lock
([single instance](../qcaret-app/docs/single-instance.md)). A held lock hands
the launch over and exits 0, before `-l` attaches a log file. A failure to take
the lock logs one WARN and runs on alone (`Handoff.ALONE`); it restores only if
it takes the session lock. An endpoint file the client refuses fails the
handoff as a missing one does. A JDK where `flock` cannot be linked
([`ProcessLock`](../qcaret-core/docs/files-and-encodings.md#process-lock)) is
such a failure; `RecoveryController` then also logs `Recovery files are off`.

Before a handoff the launch calls `ForegroundRights.grantAny`
(`OsTraits.foregroundRights`). On Windows only the foreground process, or one
it permits, brings a window to the front, and a launch from Explorer's Open
With holds that right while the running instance does not: without the grant,
`MainWindow.toFront` only flashes the taskbar button (measured on Windows 11).
`WindowsForegroundRights` calls `AllowSetForegroundWindow(ASFW_ANY)`; a failure
is logged at debug and the handoff goes ahead.

On macOS a Finder Open With can start a second registered copy of the bundle
with no file arguments; the files arrive only as `SWT.OpenDocument` events.
When the lock is held and the launch names no file, diff or session mode,
`HandoffDocuments.beforeHandoff` calls `LaunchDocuments.await` with a wait that
creates a Display without a window, runs `DocumentEventLoop.await`, then
disposes the Display; cocoa (`CocoaLaunchDocuments`) runs the wait and the
launch hands off the collected files, or none. Elsewhere
`NativeLaunchDocuments` returns none without a Display. The wait
ends 200 ms after the last event, or after 1 s without one (`QUIET_MILLIS`,
`FIRST_MILLIS`; unmeasured on a Mac). Those files also open in a `BESIDE` or
new-primary window.

After a failed handoff `Launcher.awaitSuccessor` polls for up to 2 s, so when a
primary quits or dies one launch becomes the primary and the others hand over to
it:

| Poll result | Launch |
|---|---|
| `InstanceServer.claim` succeeds | Primary: restores and saves as any primary |
| A different endpoint appears | Hands off again, at most 3 attempts in all |
| Neither within the 2 s | One WARN, then `Handoff.BESIDE` |

A `HandoffConfigurationException` (user name or `USERPROFILE` check) skips
the poll: one WARN, then `Handoff.BESIDE` at once.

`BESIDE` runs next to the primary: `Gui` reads Recent Files from the session, and
restores and saves no session and no window placement. A primary that never
answers costs a launch 37 s before its window. `-d` and `-l` of a launch
that hands off apply to that process only, and so does `--session`: the running
instance restored its session at its own start.

### Names a launch does not open

On Windows the Java launcher hands a name outside the ANSI code page over with
`?` in place of those characters, and expands an unquoted argument holding `*`
or `?` into the files it matches before `main` runs. `Main` compares the
arguments with `sun.java.command`, which holds them unexpanded
(`WildcardExpansion`); after an expansion `UnopenedNames` drops every file and
`--diff` of the launch, since an expanded name can be another file. A file
argument holding `?` or `*` that is not a valid path is left out by the parser
(`CommandLine.unpassed`). Either way `Launcher` logs the message at INFO and the
first window shows it in a dialog after the session starts. Such a launch never
hands off: with a primary running it runs `BESIDE`, so the message shows in its
own window. `qcaret.cmd` passes the arguments through the environment, where
neither applies (`qcaret-bootstrap`).

Under `qcaret.cmd` `CmdStreams` closes standard output and error once the first
window is open, so a caller reading them through a pipe reaches the end;
`-v`, `-h` and command-line errors print before that.

## Gui

`Gui` reads `qcaret_session.conf` and the theme file `ui.editorColors` names
before the Display. Without `-m`, a start `StartupRequest.restoresSession`
accepts (no `--diff` or `--no-session`, with or without files, or `--session`)
takes `SessionLock`, then restores the session and owns it
(`StartupRequest.ownsSession`); otherwise, or when another instance holds the
lock, only Recent Files and per-file state apply
([session lock](../qcaret-app/docs/sessions-and-recovery.md#session-lock)).
With `session.restore` off and no `--session`, the owning start opens none of
the saved windows
([session restore preference](../qcaret-app/docs/sessions-and-recovery.md#session-restore-preference)).
`run` releases the lock after the Display is disposed, so the quit's last save
comes first. `Gui.run` runs on the calling thread, which becomes the UI thread:

1. `Display.setAppName("QCaret")`, then the Display.
2. `SwtThemeService.open`, before the first Shell, starts the platform's
   `ThemeFollow`: `GtkThemeFollow` sets the native theme for light and dark and
   leaves system to the OS; `Win32ThemeFollow` sets it for every mode, and a
   later change of side rebuilds the main windows through the `WindowViews`
   passed to `setWindowRebuild`; `CocoaThemeFollow` pins the application
   appearance to the resolved side, and `CocoaChrome` recolors the shells.
3. The `WindowSet`, whose documents draw on `MemoryBudget.fromRuntime()`, and
   its factory for later windows; `AppMenu.hook` connects the macOS application
   menu through `MenuBehavior.hookAppMenu` (a no-op except
   `CocoaMenuBehavior`). Then the first `MainWindow` with the resolved
   palette and its `ApplicationController`.
4. The window is placed from the `--window-*` options, else the session's first
   window on a restoring start, else the `window.*` bounds of `qcaret.conf`, and
   maximized when it was maximized and no `--window-*` option is given. It opens
   and logs `Main window open: client area <w>x<h>, location <x>,<y>, size
   <w>x<h>, work area <x>,<y> <w>x<h>, zoom <percent>` at INFO.
5. `ApplicationController.startSession` restores every saved window, then file
   arguments and `--diff` open in the first window through
   `ApplicationController.open`, and a file a restored tab shows has that tab
   selected; without a file, a window left empty opens an untitled document.
   After an error exit the restore skips the saved windows
   ([Error exit](../qcaret-app/docs/sessions-and-recovery.md#error-exit)).

A window close and Exit record the placement unless the run was given `-m` or a
`--window-*` option, or runs beside a primary or without the session
(`rememberWindow`), so a command-line placement applies to that run only. The
loop ends when every main window is disposed; then the Display is disposed and
`run` returns 0.

### Handed files

On the primary instance `InstanceServer.deliverTo` releases the held launches
and every later one to `WindowSet.openHandoff` on the UI thread. Quit closes
the server after the session is written, so a new primary reads the final file,
and before the workers.

`Gui.run` creates `Workers` and calls `InstanceServer.start` as its first steps,
before the session load and the Display; only the `FileLog` setup runs between
`claim` and `start`, and connections made in that gap wait in the socket backlog.
A run that ends before the first window closes the server, which answers held
launches `ERR`.

### Shutdown hook

A JVM shutdown hook covers an exit that skips the ordered quit (SIGTERM,
logoff, a parent ending the process). `ShutdownHook` posts
`WindowSet.quit` through the dispatcher, waits up to 3 s for it to
save and close the workers, logs the threads still running past that bound,
and touches no widget; that quit asks nothing about unsaved documents. It then
closes the `InstanceServer`, removing the endpoint. After an ordered quit `Gui`
removes the hook.

### UI-thread failures

`UiFailures` is the Display's runtime-exception and error handler
(`Display.setRuntimeExceptionHandler`, `setErrorHandler`), which SWT calls for a
failure of a listener, `asyncExec` or timer task; the event loop passes it any
failure out of `readAndDispatch` as well. Each failure is logged at ERROR with
its stack and the loop continues. More than 10 runtime exceptions within 1 s,
or any `Error`, writes `qcaret_error.flag` (`ErrorExitMarker`), runs
`WindowSet.quit` once and makes `Gui.run` return 4. That quit shows no dialog:
dirty buffers go to recovery files. A failure during the quit is logged and
starts no second one. A quit that throws leaves its hidden windows undisposed:
`UiFailures` logs it at ERROR, the event loop ends and `Gui.run` returns 4 with
the marker written. The marker write runs on the UI thread without SWT,
because a dialog or a worker may not run after an `Error`.

### Event loop watchdog

When QCaret's loggers take DEBUG at start (`-d 2` and above, or the debug log
file attached by `-l` or `log.debugFile`), `Gui` starts an `EventLoopWatchdog`
(`qcaret-app`) on a `qcaret-watchdog-` thread. Turning on Help > Debug Log File
later does not start it. It posts a probe through the dispatcher every 250 ms
and logs a WARN with the UI thread's stack when one waits over 100 ms, then an
INFO with the whole delay. It never interrupts the UI thread.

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
`io.github.ajdailey.qcaret` logger takes the finest handler level; every other
logger, including the JDK's own, stays at INFO, so `-d` and the file do not
turn on JDK debug output.

`RetainingLogManager` ignores `reset()` once configured. The JDK's logging
shutdown hook calls `reset()`, which would remove the handlers while
`ShutdownHook` still logs its forced-exit WARN.

The uncaught exception handler logs the throwable with its stack trace.

### Line format

Every handler formats with `LineFormatter` and publishes on the logging thread:
`2026-11-04 12:00:00,123 WARN  [thread] i.g.a.q.l.Launcher - message`, then
the stack trace when there is one. The logger name is cut to 20 characters by
shortening packages from the left. CR, LF, NEL, U+2028 and U+2029 in the
message become `_`, a backstop behind `LogText.oneLine` at the call sites.

### Log file

`LogFileHandler` writes each line with one unbuffered write, so a crash loses
no line and a slow disk holds the thread that logs. It writes no lock file. The
`logs` folder is created owner-only, and on POSIX the file `rw-------`.

From the command-line parse until the attach, `Launcher` holds the file's
records (`LogConfigurator.holdForFile`): `FileRelayHandler` keeps each one,
formatted, at the file's level, up to 1,048,576 characters, and counts the
records past that. The attach writes the kept records first, then one WARN
with the dropped count, so a WARN logged before the file opens, such as a
refused handoff, is in the file once. A launch that hands off, opens no file or
fails to open it discards the kept records and writes no file. The hold does
not change stderr or Show Log.

| Event | Action |
|---|---|
| A write would take the file past 10 MiB | Moves the file to `<name>.1` and starts a new one |
| The move fails | Reopens the file and keeps appending; the move is tried again once the file has grown another 10 MiB, or at the next start. The first failure after a successful move logs a WARN |
| A write or open fails | Detaches the file and logs an ERROR |

### Pruning

`FileLog.fileName` gives `qcaret.log` to the holder of the single-instance
lock and `qcaret-<pid>.log` to any other process, so no two processes roll one
file. The primary, started with the file attached, runs `FileLog.prune` on a
`qcaret-lifecycle-` worker: it deletes each `qcaret-<pid>.log` or `.log.1`
modified more than 7 days ago whose process is not running
(`ProcessHandle.of`).

## Architecture rules

`ArchitectureTest` holds QCaret's ArchUnit rules for every class except the
bootstrap; each rule, its reason and its fixture test are in
[Architecture rules](docs/architecture-rules.md).

## Testing

What each test class covers is in [TESTING.md](TESTING.md).
