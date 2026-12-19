# Command line

QCaret's launchers take the options, return the exit statuses and read the JVM
options file below; the [user guide](user-guide.md) covers the editor.

## Options

```text
qcaret [options] [[+<line>[:<column>]] file]...
java -jar qcaret.jar [options] [[+<line>[:<column>]] file]...
```

The options and what each does are in the user guide's
[Command line](user-guide.md#command-line) table.

Options combine: `-ml`, `--opt=value`, `-d2`. A command-line error prints a
message to stderr.

```text
qcaret +120:8 src/Mock.java -r notes.txt
```

## Exit status

| Exit status | Meaning |
|---|---|
| `0` | Normal exit, `-h` or `-v`, or the files went to the running instance |
| `1` | Command-line error: unknown option, bad value, `-n` with `-m`, `+<line>` without a file, a `--settings` path that cannot be a directory; or the window or log could not be set up, with `qcaret: <reason>` on stderr |
| `2` | Java older than 21, an unsupported platform, not started from `qcaret.jar`, or the macOS main-thread relaunch failed |
| `3` | The SWT natives could not be prepared or the display could not start, for example without the GTK libraries |
| `4` | A Java `Error` other than an SWT error on the UI thread, or more than 10 exceptions or SWT errors there within 1 s, ended the run; unsaved text goes to recovery files and the error to a crash file in `logs` ([Sessions and recovery](user-guide.md#sessions-and-recovery)) |

## Windows launchers

On Windows `qcaret` is `qcaret.exe`, or `qcaret.cmd` where Windows blocks the
`.exe`. Both print `-h`, `-v` and error messages only when the output is
redirected or piped, as in `qcaret.cmd -v | more`.

`qcaret.exe`:

- Runs QCaret in its own process and exits with the statuses above.
- A batch file that runs it waits until QCaret closes, unless the launch hands
  its files to a running QCaret; `start "" qcaret.exe` returns at once.
- Copied out of its folder, it shows that it cannot find Java or
  `<folder>\lib\qcaret.jar` and exits 1; run it from the QCaret folder or a
  shortcut to it.

`qcaret.cmd`:

- Exits 0 once Java starts.
- Passes a file name dropped on it or typed after it as given, including `&`,
  `^`, `%` and `!`, and runs nothing in it.
- Started from a command prompt opened with `cmd /q`, it cannot read its
  arguments: it prints
  `qcaret.cmd could not read its arguments through "<file>".` and starts
  nothing.
- A batch file that runs `call qcaret.cmd` keeps its echo setting.
- A program reading its output through a pipe reaches the end once the QCaret
  window opens; QCaret's later output is discarded.

A file name with characters outside the Windows code page for non-Unicode
programs, such as a Japanese name on an English system:

| Launch | Result |
|---|---|
| Dropped on `qcaret.exe` or `qcaret.cmd`, or passed to either by a program or shortcut | Opens |
| Typed after `qcaret.exe` at a command prompt | Opens |
| Typed after `qcaret.cmd` at a command prompt | Opens under console code page 65001 (`chcp 65001`); under another code page, not opened, and a status bar notice names it with `?` in place of the characters |
| `java -jar qcaret.jar`, quoted | Not opened; a status bar notice names it with `?` in place of the characters |
| `java -jar qcaret.jar`, unquoted | Java reads `?` as a wildcard: no file named at that launch opens, and a status bar notice names the pattern |

- Help > Show Log keeps the notice's text as a warning.
- While QCaret runs, a launch with that notice opens its own window beside the
  running one.
- `qcaret.cmd` does not start from a folder whose path holds `;`.
- Neither launcher starts from a folder outside the code page (see
  [Known issues](user-guide.md#known-issues)).

## JVM options file

`qcaret.exe` and, on Linux, `bin/qcaret` pass the options in `qcaret.vmoptions`
to Java after their own (`--enable-native-access=ALL-UNNAMED
-XX:MaxRAMPercentage=50`), so an `-Xmx` there sets the maximum heap:

```text
# Maximum heap for large files
-Xmx8g
```

| Launcher | Files read, in order |
|---|---|
| `qcaret.exe` | `qcaret.vmoptions` beside `qcaret.exe` |
| `bin/qcaret` on Linux | `qcaret.vmoptions` in the install folder, the parent of `bin` (`/opt/qcaret/qcaret.vmoptions` for the `.deb` and `.rpm`); then `$XDG_CONFIG_HOME/qcaret/qcaret.vmoptions`, by default `~/.config/qcaret/qcaret.vmoptions`, except in a portable folder |

- A later option wins, so on Linux the per-user file wins over the install
  folder's.
- No launcher reads the file from the current directory.
- `qcaret.cmd`, `java -jar` and the macOS app read no options file, and the
  `qcaret.l4j.ini` of QCaret 0.1.0 is not read.
- On macOS QCaret keeps `-XX:MaxRAMPercentage=50`. Started from a terminal
  through `qcaret`, Java also reads the `JAVA_TOOL_OPTIONS` variable, as in
  `JAVA_TOOL_OPTIONS=-Xmx8g qcaret`, and prints `Picked up JAVA_TOOL_OPTIONS`
  on standard error.
- The Windows uninstaller keeps a `qcaret.vmoptions` in the install folder; the
  `.deb` and `.rpm` do not own the file, so removing the package leaves it.

File format:

- UTF-8, with or without a BOM.
- One option per line, as written: no quoting and no variable expansion.
- Spaces and tabs around a line are dropped; blank lines and lines starting
  with `#` are skipped.
- At most 65,536 bytes, 4,096 bytes a line and 256 options.
- On Windows each option must fit the code page for non-Unicode programs.

The memory options are checked before Java starts, and a value out of range is
refused, not adjusted:

| Option | Value | Allowed |
|---|---|---|
| `-Xmx` | Digits with an optional `k`, `m`, `g` or `t`, either case | 128m to the physical memory |
| `-Xms` | The same | At most the physical memory, and the last one at most the maximum heap: the last `-Xmx`, else the last `-XX:MaxRAMPercentage`, else 50% of the physical memory |
| `-XX:MaxDirectMemorySize=` | The same | At most the physical memory |
| `-XX:MaxRAMPercentage=`, `-XX:InitialRAMPercentage=` | Digits with an optional fraction | 1 to 90 |

The physical memory is what Windows reports, or `MemTotal` in `/proc/meminfo`
on Linux; both are slightly below the installed amount. When it cannot be read,
the bounds that use it are dropped.

Errors stop the launch:

| Cause | Message |
|---|---|
| The file cannot be read or is over the size limit | `QCaret cannot read <file>: <reason>.` |
| A line over a limit, or a malformed or out-of-range value | `QCaret cannot read <file>, line <n>: <reason>.` |
| Java rejects an option | `qcaret.exe`: `QCaret could not start Java with the options in <file>.`; `bin/qcaret`: Java's own message |

For example
`QCaret cannot read /opt/qcaret/qcaret.vmoptions, line 2: -Xmx64m is out of range: 128m to 15872m.`
For the first two, `qcaret.exe` shows the message in a dialog and `bin/qcaret`
prints it to standard error; both exit 1.

To give QCaret more heap for large files, see [Large files](user-guide.md#large-files).
