# Command line

QCaret's exit statuses, Windows launchers and JVM options file. The options are
in the user guide's [Command line](user-guide.md#command-line) section, and
`qcaret --help` prints them.

```text
qcaret [options] [[+<line>[:<column>]] file]...
java -jar qcaret.jar [options] [[+<line>[:<column>]] file]...
```

## Exit status

| Exit status | Meaning |
|---|---|
| `0` | Normal exit, `-h` or `-v`, or the files went to the running QCaret |
| `1` | Command-line error: unknown option, bad value, `-n` with `-m`, `+<line>` without a file, a `--settings` path that cannot be a folder, a per-user settings folder that another account owns or can write to; or the window or log could not be set up, with `qcaret: <reason>` on standard error. A refused per-user settings folder is also shown in a message when QCaret was not started from a terminal or was started through `qcaret.cmd`, unless the `CI` environment variable is set |
| `2` | Java older than 21, an unsupported platform, not started from `qcaret.jar`, or the macOS main-thread restart failed |
| `3` | The display could not start, for example without the GTK libraries, or QCaret's native libraries could not be prepared. On Windows and Linux desktops, a message also names the folder for the libraries |
| `4` | QCaret closed after an internal error. Unsaved text is kept for the recovery list, and the error is written to a crash file in `logs` ([After an internal error](user-guide.md#after-an-internal-error)) |
| `5` | Linux with glibc older than 2.34. QCaret prints `QCaret needs glibc 2.34 or later (Ubuntu 22.04, Debian 12, RHEL 9 or newer). This system has glibc <version>.` on standard error, and shows it in a dialog from the first of `zenity`, `kdialog` and `xmessage` installed |

## Windows launchers

On Windows, `qcaret` is `qcaret.exe`, or `qcaret.cmd` where Windows blocks the
`.exe`. Both print `-h`, `-v` and error messages only when the output is
redirected or piped, as in `qcaret.cmd -v | more`.

`qcaret.exe`:

- Runs QCaret in its own process and exits with the statuses above.
- A batch file that runs it waits until QCaret closes, unless the launch hands
  its files to a running QCaret; `start "" qcaret.exe` returns at once.
- Copied out of its folder, it shows that it cannot find Java or
  `<folder>\lib\qcaret.jar` and exits 1. Run it from the QCaret folder or a
  shortcut to it.

`qcaret.cmd`:

- Exits 0 once Java starts.
- A batch file that runs `call qcaret.cmd` keeps its echo setting.
- Passes a file name dropped on it or typed after it as given, including `&`,
  `^`, `%` and `!`, and runs nothing in it.
- Started from a command prompt opened with `cmd /q`, it cannot read its
  arguments, prints
  `qcaret.cmd could not read its arguments through "<file>".` and starts
  nothing.
- A program reading its output through a pipe reaches the end once the QCaret
  window opens; QCaret's later output is discarded.
- Does not start from a folder whose path holds `;`.

Neither launcher starts from a folder outside the Windows code page for
non-Unicode programs (see [Known issues](user-guide.md#known-issues)).

### File names outside the code page

A file name with characters outside the Windows code page for non-Unicode
programs, such as a Japanese name on an English system:

| Launch | Result |
|---|---|
| Dropped on `qcaret.exe` or `qcaret.cmd`, or passed to either by a program or shortcut | Opens |
| Typed after `qcaret.exe` at a command prompt | Opens |
| Typed after `qcaret.cmd` at a command prompt | Opens under console code page 65001 (`chcp 65001`). Under another code page it does not open, and a status bar notice names it with `?` in place of the characters |
| `java -jar qcaret.jar`, quoted | Does not open; a status bar notice names it with `?` in place of the characters |
| `java -jar qcaret.jar`, unquoted | Java reads `?` as a wildcard: no file named at that launch opens, and a status bar notice names the pattern |

**Help > Show Log** keeps the notice's text as a warning. While QCaret runs, a
launch with that notice opens its own window beside the running one.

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
| `bin/qcaret` on Linux | `qcaret.vmoptions` in the install folder, the parent of `bin` (`/opt/qcaret/qcaret.vmoptions` for the `.deb` and `.rpm`); then `$XDG_CONFIG_HOME/qcaret/qcaret.vmoptions`, by default `~/.config/qcaret/qcaret.vmoptions`, except in a portable copy |

- A later option wins, so on Linux the per-user file wins over the install
  folder's.
- No launcher reads the file from the current folder.
- `qcaret.cmd`, `java -jar` and the macOS app read no options file. QCaret
  0.1.0's `qcaret.l4j.ini` is not read; move its options to `qcaret.vmoptions`.
- On macOS, start QCaret from a terminal through `qcaret` with the options in
  the `JAVA_TOOL_OPTIONS` variable, as in `JAVA_TOOL_OPTIONS=-Xmx8g qcaret`.
  Java then prints `Picked up JAVA_TOOL_OPTIONS` on standard error.
- The Windows uninstaller keeps a `qcaret.vmoptions` in the install folder. The
  `.deb` and `.rpm` do not own the file, so removing the package leaves it.

File format:

- UTF-8, with or without a byte order mark.
- One option per line, as written: no quoting and no variable expansion.
- Spaces and tabs around a line are dropped. Blank lines and lines starting
  with `#` are skipped.
- At most 65,536 bytes, 4,096 bytes a line and 256 options.
- On Windows, each option must fit the code page for non-Unicode programs.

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
the limits that use it are not checked.

Errors stop the launch:

| Cause | Message |
|---|---|
| The file cannot be read or is over the size limit | `QCaret cannot read <file>: <reason>.` |
| A line over a limit, or a malformed or out-of-range value | `QCaret cannot read <file>, line <n>: <reason>.` |
| Java rejects an option | `qcaret.exe`: `QCaret could not start Java with the options in <file>.`; `bin/qcaret`: Java's own message |

For example:
`QCaret cannot read /opt/qcaret/qcaret.vmoptions, line 2: -Xmx64m is out of range: 128m to 15872m.`
For the first two causes, `qcaret.exe` shows the message in a dialog and
`bin/qcaret` prints it to standard error; both exit 1.

To give QCaret more memory for large files, see
[Open large files](user-guide.md#open-large-files).
