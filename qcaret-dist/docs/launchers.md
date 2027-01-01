# Launchers

The Windows launchers `qcaret.exe` and `qcaret.cmd`, the JVM options file
and file names outside the ANSI code page. The launcher of each bundle is
listed under [Launchers](../README.md#launchers).

## qcaret.exe

`src/windows/launcher/qcaret.c` is compiled once per Windows target by the
pinned llvm-mingw (`dist.xml` target `exe`) and ships in that target's portable
zip and setup. `qcaret.rc` adds the icon, the version resource and
`qcaret.manifest` (`asInvoker`, the DPI awareness of Temurin's `javaw.exe`);
`jni.h` comes from the build JDK and `jni_md.h` from the launcher source.

- Java: `jvm.dll` of the first Java 21 or later of the exe's architecture in
  `runtime`, `%JAVA_HOME%`, then each `%PATH%` folder holding `javaw.exe`. A
  `jvm.dll` of another architecture fails to load, and
  `JNI_GetDefaultJavaVMInitArgs` rejects `JNI_VERSION_21` below Java 21.
  Java runs in the `qcaret.exe` process, so Task Manager shows `qcaret.exe`
  with QCaret's icon and description.
- JVM options: `--enable-native-access=ALL-UNNAMED`, `-XX:MaxRAMPercentage=50`
  and `-Djava.class.path=<system directory>\qcaret-none.jar`, a missing file,
  so the application class loader never searches the current directory; then
  the [JVM options file](#jvm-options-file).
- Class loading: the bootstrap's `Main` loads through a `URLClassLoader` over
  `lib\qcaret.jar`, whose path reaches Java as UTF-16. `main` runs on the first
  thread. The exit status is Java's, or 1 when `main` throws.
- Arguments: the C runtime's split of `GetCommandLineW`, passed as Java
  strings with no ANSI step and no wildcard expansion.
- Folder check: before it reads `qcaret.vmoptions` or looks for Java,
  `qcaret.exe` refuses a folder whose path does not convert to the system ANSI
  code page, because Java 21 converts its paths to that code page. 8.3 short
  names do not help. The message also goes to a redirected standard error, in
  UTF-8.
- Errors, each a dialog and exit 1: a refused folder, no Java, a missing jar
  and a jar that does not load.
- A batch file that runs `qcaret.exe` waits until QCaret exits, unless the
  launch hands its files to a running instance; `start ""` returns at once.

## qcaret.cmd

`qcaret.cmd` runs `lib\qcaret.jar` with `runtime\bin\javaw.exe`, else
`%JAVA_HOME%\bin\javaw.exe`, else `javaw.exe` on `PATH`, with no version or
64-bit check, and with `--enable-native-access=ALL-UNNAMED` and
`-XX:MaxRAMPercentage=50`. Without Java it prints a message, pauses and exits
1.

- Arguments: started as `cmd.exe /c ""<qcaret.cmd>" ..."` (Explorer, a
  shortcut, PowerShell, another program), it takes the arguments from
  `%cmdcmdline%` as the caller wrote them and ends that cmd.exe with `exit`,
  so a command after an unquoted `&` never runs. From a command prompt or a
  batch file it reads `%*` back from an echoed `rem` line through a file in
  `%TEMP%`; where that fails, as under `cmd /q`, it prints the reason and
  exits 1. The calling cmd.exe acts on an unquoted `|`, `<` or `>` before the
  script runs; no file name holds one.
- Hand-over: the script sets `QCARET_CMDLINE` to the argument text and starts
  Java with `-Dqcaret.launcher=cmd` and no arguments; the bootstrap splits the
  variable by the C runtime rules
  ([qcaret-bootstrap](../../qcaret-bootstrap/README.md)). Java reads the
  environment in UTF-16, so a name outside the ANSI code page arrives intact
  and the Java launcher expands no wildcard. At a prompt the read-back uses
  the console code page
  ([Names outside the ANSI code page](#names-outside-the-ansi-code-page)).
- Echo: every line starts with `@`, so a calling batch keeps its echo state.
- Console: `start "" /b` returns at once and gives Java the console's output:
  `-v`, `-h` and errors print when it is redirected or piped, and not in an
  interactive console, as with `qcaret.exe`. The script passes
  `-Dqcaret.terminal=false`, so a refused per-user settings folder, or SWT
  natives that cannot be prepared, also show in a message box, unless `CI` is
  set.
- Pipes: once its window opens QCaret closes both handles (`CmdStreams`), so a
  caller reading a pipe reaches its end while QCaret runs. With any redirect on
  the batch line that runs `qcaret.cmd`, such as `<nul >nul 2>&1`, `start` also
  hands Java the caller's pipe handles, and the pipe ends only when QCaret
  exits. A caller that needs the end while QCaret runs drops the redirect.

## JVM options file

`qcaret.exe` and, outside Darwin, `bin/qcaret` append the options of
`qcaret.vmoptions` to their own. File locations, format and bounds are in
[JVM options file](../../docs/command-line.md#jvm-options-file).

| | `qcaret.exe` | `bin/qcaret` |
|---|---|---|
| Files | `<exe folder>\qcaret.vmoptions` | `<home>/qcaret.vmoptions`, then `${XDG_CONFIG_HOME:-$HOME/.config}/qcaret/qcaret.vmoptions` (an `XDG_CONFIG_HOME` that is not absolute takes the default), skipped when `portable.txt` or `qcaret.conf` is in `<home>` or `<home>/bin`, as `SettingsLocation` marks portable mode |
| Parser | `vmoptions_parse` and `vmoptions_check` in `src/windows/launcher/vmoptions.c`, plain C11 with no Windows header, so `VmOptionsTest` compiles it on the build host; `read_vmoptions` in `qcaret.c` reads the file and refuses an option outside the ANSI code page | Shell functions `read_vmoptions` and `vmoptions_memory`, builtins only. They follow the rules of `vmoptions.c`, except that UTF-8 is not validated and an option passes as its bytes: change both together |
| Physical memory | `GlobalMemoryStatusEx` `ullTotalPhys` | `MemTotal` in `/proc/meminfo` |
| Fault | Dialog `QCaret cannot read <file>[, line <n>]: <reason>.`, exit 1, Java not loaded | The same text on stderr, exit 1, Java not started |
| Option Java rejects | `JNI_CreateJavaVM` fails: dialog `QCaret could not start Java with the options in <file>.`, exit 1 | Java's message and exit status |

`vmoptions_trusted` checks the per-user file before `bin/qcaret` reads it, since
an option such as `-javaagent` runs code before `SettingsFolderCheck` does. The
file and every folder and link on the way must pass the rules of
`PosixFolderTrust`: change both together. The script then reads the resolved
path, so a link swapped after the check has no effect. A refused file is skipped
with a line on stderr, and the script hands the same line to the program as
`-Dqcaret.notice=<line>`, after the files' options; the first window shows it once
(`Launcher.NOTICE_PROPERTY`). An environment variable would reach every program
QCaret starts. The file in the installation folder is not checked,
because who can write it can replace the program.

The options are passed to `JNI_CreateJavaVM` or `exec` only after the whole of
each file is read and checked, so a fault passes none of them. An option
HotSpot refuses only after parsing ends the process itself, with its message on
stderr, exit 1 and no dialog. The macOS app reads no options file: its jpackage
launcher takes the options from `QCaret.cfg`, and ignores `JDK_JAVA_OPTIONS`.

## Names outside the ANSI code page

`qcaret.exe` passes a name outside the ANSI code page to QCaret unchanged, and
so does `qcaret.cmd` unless the name is typed at a prompt under a console code
page other than 65001. The Java launcher (`java -jar`, `javaw -jar`) reads its
arguments in the ANSI code page. The table is for ANSI code page 1252, a CJK
name and a fullwidth `a` (U+FF41).

| Launch | `qcaret.exe`, `qcaret.cmd` | `javaw -jar qcaret.jar` |
|---|---|---|
| Drop or ShellExecute, CJK | Opens the name | Java receives `??.txt` and expands it to every matching file; QCaret opens no file named at that launch and shows a message naming the pattern |
| Open with or quoted, CJK | Opens the name | Not opened; the message names `??.txt` |
| Any form, U+FF41 | Opens the name | Java receives `?.txt`, as in the CJK rows |
