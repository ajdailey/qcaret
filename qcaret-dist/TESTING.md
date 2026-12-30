# qcaret-dist testing

Tests of the [qcaret-dist](README.md) jar, bundles, launchers and installers,
and the CI checks of each archive.

`SmokeTest` (tag `swt`) runs at `integration-test` against the built jar and,
on linux-x86_64, the extracted bundle. Each child runs under `ChildRun`, which
reads its merged output on a thread:

- A wait that ends because the output ended returns only after the thread has
  queued every line, so a child that exits at once keeps its output.
- Each failure message gives the exit code, the time since the start and the
  output read.
- Each run ends by destroying the process's descendants, then the process, so
  the macOS relaunched child does not outlive the build.

| Case | Checks |
|---|---|
| `java -jar qcaret.jar -v` | Prints the manifest version as its first line |
| `-v` through `ExeLoaderProbe` | Started as `qcaret.exe` starts it, through a `URLClassLoader` over a copy of the jar in a folder with a CJK name, prints the same line; skipped where file names cannot hold CJK |
| The jar alone in a folder, `--settings <dir> -v` | Leaves no `cache` in `<dir>`; on Linux the natives are under `XDG_CACHE_HOME` |
| Universal zip on linux-x86_64, `--settings <dir> -v` with a file in place of the per-user cache | Holds `lib/swt/<target>` for all six targets and starts, so it unpacks nothing |
| Jar content | Digests hold no CR and each `natives.` list is in name order, so a Windows build writes the same jar |
| Jar notices | `META-INF/` holds `LICENSE`, `NOTICE` and `THIRD-PARTY.txt` |
| `java -jar qcaret.jar` | Opens a 900 x 600 window at 50,40 (within one point at a fractional zoom, the location clamped into the work area as placement clamps it, and not checked under GTK 4, which cannot move a window), writes no `logs` folder and leaves no `cache/swt` in its settings folder; on Linux the natives are under `XDG_CACHE_HOME` |
| Linux bundle marker | A one-line `portable.txt` and no `qcaret.conf` |
| Linux bundle with `-l`, `PATH` holding only `uname`, `readlink`, `mkdir` and, where installed, `bwrap` | Reports its own `runtime/` as `java.home`, opens the same window, logs `First paint of file text` (the line `qcaret-bench` times), and after SIGTERM leaves one `qcaret-<pid>.log` holding the shutdown hook's line and no other file in `logs` |
| Linux bundle runtime | `runtime/release` lists `jdk.charsets`, `jdk.localedata` and `java.management`; `runtime/bin` holds no `keytool`; every charset the Encoding menu lists is supported (`CharsetProbe`) |
| Linux bundle `bin/qcaret`, stub `runtime/bin/java` | `qcaret -m --gtk4 -- --gtk4` passes `SWT_GTK4=1`, the JVM options, `-jar <home>/lib/qcaret.jar`, `-m`, `--`, `--gtk4` |

The module's other test classes and probes:

| Class | Covers |
|---|---|
| `DesktopEntryTest` (POSIX) | `install-desktop-entry` run from install folders whose names hold a space, `%`, `\`, `"`, `$`, a backtick, `&`, `\|`, `;`, `'` and `(` writes an `Exec` that decodes, by the Desktop Entry rules, to the folder's `bin/qcaret` and `%F`, and that `desktop-file-validate` accepts where installed; the entry has no `StartupNotify` key; `--uninstall` removes the entry |
| `MacCommandLineScriptTest` (Linux, macOS) | `src/macos/qcaret` run against a stub `Contents/MacOS/QCaret` through an absolute link inside a linked folder, a relative link chain and directly runs the stub by its real path in the bundle with the arguments unchanged |
| `VmOptionsTest` (Linux, macOS) | Compiles `vmoptions.c` with `src/test/c/vmoptions_probe.c` by the host `cc` under AddressSanitizer and UndefinedBehaviorSanitizer, and runs it on generated files: order, comments, blank lines, trimming, BOM, CRLF, UTF-8 to UTF-16, the three limits at and over each, invalid UTF-8 in an option and a comment, and each memory bound with 16 GiB and with unknown physical memory, with the exact reason text |
| `LauncherScriptGlibcTest` (Linux) | `src/bin/qcaret` under `/bin/sh`, `dash` and `bash`, each where installed, with a PATH of stubs (`getconf` printing a set value, dialog tools recording their arguments, a `runtime/bin/java` printing `java`): glibc 2.31 and 1.99 print the message and exit 5; the dialog is `zenity`, else `kdialog`, else `xmessage`, and none without `DISPLAY` or `WAYLAND_DISPLAY`; 2.34, 2.39, 2.100 and 3.0 start Java; no `getconf`, empty, musl and malformed output start Java |
| `LauncherScriptShaderCacheTest` (Linux) | `src/bin/qcaret` under `/bin/sh`, `dash` and `bash`, each where installed, against a stub `runtime/bin/java` printing `MESA_SHADER_CACHE_DIR` and `__GL_SHADER_DISK_CACHE_PATH`: both unset in per-user mode and for a `--settings` after `--`; both `<settings>/cache/shaders` for each portable marker, and for `--settings <dir>` and a relative `--settings=<dir>`, which win over a portable marker; `cache/shaders` created owner-only, and not for a missing `--settings` directory; a variable already set, even empty, kept |
| `LauncherScriptVmOptionsTest` (Linux) | `src/bin/qcaret` under `/bin/sh`, `dash` and `bash`, each where installed, against a stub `runtime/bin/java` printing `LC_ALL` and its arguments: both files and their order, `XDG_CONFIG_HOME` unset or relative, the portable markers, quotes, `$`, backquotes and backslashes passed as written, byte lengths under a UTF-8 `LC_ALL`, which reaches Java unchanged, the limits, an unreadable file, and the memory bounds against the host's `MemTotal`; a fault prints one line and Java does not run |
| `NsisFilesTest` | Runs `src/build/NsisFiles.java` with the source launcher on a mock bundle tree and checks the `QCARET_OWNED_NAME` macro: one test per top-level entry, sorted by name, `$` written `$$`; `QCARET_FIND_HELD`: one call per file by relative path, sorted by name; and `QCARET_UNINSTALL_FILES`: a `Delete /REBOOTOK` per file, then an `RMDir /REBOOTOK` per folder, deepest first |
| `NsisScriptTest` | `src/windows/qcaret.nsi`: `CheckDir` calls `CheckProgramFiles` for `$Mode == machine`, the install section calls it before any write, and `OUTSIDE_PROGRAM_FILES_EXIT` equals `check-installer.ps1`'s `$outsideProgramFilesExit` |
| `ChildRunTest` | `CharsetProbe`, which prints and exits at once, run to its exit first: a wait for a line it never prints returns with `charsets missing: 0` read, and the exit code is 0 |
| `CharsetProbe` | Run by the bundle's `java`; fails unless every charset the Encoding menu lists is supported |
| `LauncherProbe` | Run as `lib\qcaret.jar` under `qcaret.cmd` by `check-bundle.ps1`; writes `java.home`, the class path, the JVM options and the arguments, as the bundle's `CmdArguments` reads them, to the file `QCARET_PROBE_OUT` names |

The classes above other than `SmokeTest` are untagged and run in the headless
gate half.

## CI bundle check

The CI `bundle` job runs each archive on its own runner through
`.github/scripts/check-bundle.sh` (Linux, macOS) or `check-bundle.ps1`
(Windows). A Linux or Windows archive must hold `portable.txt` and no
`qcaret.conf`. For the target's bundle and then the universal zip, which runs
on setup-java's JDK (on Windows through `qcaret.cmd`, whose `javaw.exe` child
must be that JDK's) and must unpack no SWT library into an empty per-user cache:

| Check | Linux, macOS | Windows |
|---|---|---|
| Runtime | `os.arch`, `jdk.charsets`, `jdk.localedata`, `java.xml`, `java.management`, no `bin/keytool`; on a macOS bundle `codesign --verify --deep --strict`, and `Resources/bin/qcaret` executable and equal to `src/macos/qcaret`, both launches starting through a link to it | The same, with no `keytool.exe`. `qcaret.exe`: its PE machine, `java.home` in its log (the bundle's `runtime`), a main window owned by the `qcaret.exe` process and no child process. `qcaret.cmd`: the `javaw.exe` child's image (the bundle's `runtime\bin\javaw.exe`, or the JDK's) and PE machine |
| Log read | `-d 1` on stderr | `-l`, `logs\qcaret.log`: neither launcher's output is captured |
| Started | `Main window open`, `Grammars read: 0 skipped`, no `Unhandled failure` or `UI task failed` | The same |
| Handoff | A second `bin/qcaret`, or on macOS the link to `Resources/bin/qcaret`, exits 0; the primary logs `Handoff of 1 files taken` | The same; for `qcaret.cmd` the second launch goes through `javaw.exe`, because `qcaret.cmd` returns before Java ends |
| Native access | Neither launch prints `WARNING: A restricted` | The second `qcaret.exe` prints no `restricted method` warning on stderr; the `qcaret.cmd` child's command line holds `--enable-native-access=ALL-UNNAMED`. Two more handoffs through `java.exe`: with the flag, no warning; without it, the warning, at the foreground grant's first link |
| `qcaret.cmd` | None | Started and Handoff through `qcaret.cmd`, and the argument cases below the table |
| Names outside the ANSI code page | None | A CJK name beside a decoy `zz.txt` and a U+FF41 name beside `a.txt`, through `qcaret.exe` and `qcaret.cmd`, unquoted and quoted, by ShellExecute and from a console batch file under code page 65001, with `-l -d 2`: the log shows `Command-line file: <the name>` and names no decoy. With an instance running, an unquoted `qcaret.exe` launch of the CJK name exits 0, the instance takes the handoff and its title names the file. The CJK name typed after each launcher in a new console under its OEM code page (`cmd /k` running the line given in UTF-16) is recorded, not checked |
| Non-ANSI folder | None | The bundle in `C:\gate\<CJK>\qcaret`, with the short names on that path removed (`fsutil file setshortname`; the volume setting is unchanged): `qcaret.exe` with the runtime in the folder, then with it moved aside and `JAVA_HOME` naming the bundle's runtime, shows the dialog naming the folder and exits 1 once it closes; the second start's redirected standard error holds the same line in UTF-8. Recorded, not checked: a window start through the short paths before the removal and the runtime's `java.exe -version` |
| JVM options file | None | `qcaret.vmoptions` beside the bundle's `qcaret.exe`, UTF-8 with a BOM and CRLF, holding a comment, a blank line, an indented `-Xmx1280m` and `-XX:+PrintFlagsFinal`: `qcaret.exe -v` prints `MaxHeapSize` 1342177280 and then the version. A line over 4096 bytes, `-Xmx64m` and an unknown `-XX` option each show the dialog naming the file, and closing it exits 1. A `qcaret.vmoptions` in the current directory is not read |
| No Java | None | The bundle's `qcaret.exe` alone in a folder, with no `JAVA_HOME` and only `System32` on `PATH`: the dialog names its architecture and the places searched |
| No jar | None | The bundle's `qcaret.exe` alone in a folder, with `JAVA_HOME` naming the bundle's runtime: `QCaret cannot find <jar>.`; with a `lib\qcaret.jar` holding text, `QCaret could not load <jar>.`; closing either exits 1 |
| `call qcaret.cmd` | None | Batch files with echo on and with echo off call `qcaret.cmd` with output captured through a pipe: echo keeps its state after the call, and the pipe ends while QCaret runs |

`qcaret.cmd` argument cases, each name arriving unchanged and `mark.cmd`, which
writes `marker.txt` when run, never running:

- In the bundle, over `LauncherProbe`, from folders named `with space` and
  `amp & pct 100%`: the folder's `runtime` and `lib\qcaret.jar`,
  `--enable-native-access=ALL-UNNAMED`, `-XX:MaxRAMPercentage=50`,
  `-Dqcaret.launcher=cmd`, `-Dqcaret.terminal=false` and 11 quoted arguments
  holding a space, `&`, `^`, `%`, `!`, `(`, `)`, `'` or nothing.
- Through ShellExecute, as Explorer drops them: unquoted `<folder>\a&mark`,
  `c^d.txt`, `e!f.txt`, `g%h%.txt` with `h` defined, `(p).txt`, a name
  holding U+00E9, and a quoted `"x y&mark.txt"`.
- At a command prompt (`cmd /d` reading standard input): `a^&mark`, `c^^d.txt`,
  `e!f.txt`, `g%q9z%.txt`, `i^|mark`, `k^>l.txt`, `"x&y.txt"`, `(p).txt` and
  the 11 quoted arguments.
- Without `runtime`, `JAVA_HOME` before `PATH`, and exit 1 without either;
  `-v` prints the version.

A failed handoff opens its own window and does not exit, so each script bounds
the second launch at 60 s.

The same job then checks the installers, disk images and packages on that
runner:

| Script | Checks |
|---|---|
| `check-dmg.sh` | `hdiutil verify`, then `hdiutil attach -readonly -nobrowse`: the volume is named `QCaret`, is `hfs` and passes `fsck_hfs -n`, and holds only `QCaret.app`, `Applications`, a link to `/Applications`, and `.VolumeIcon.icns`, identical to `QCaret.app`'s `QCaret.icns`; Finder flags (`xattr -px com.apple.FinderInfo`) `0x4000` (invisible) on `.VolumeIcon.icns` and `0x0400` (custom icon) on the root folder. Every entry of `QCaret.app` has the zip's type, mode and link target (`stat`) and every file its SHA-256. Runs `check-bundle.sh` with `QCARET_HOME` set to the mounted `QCaret.app`, then detaches |
| `check-linux-packages.sh` | Installs the `.deb` with `apt`: version, `/usr/bin/qcaret` link, no `qcaret.conf` or `portable.txt`, `desktop-file-validate`, `StartupWMClass=QCaret`, every icon. Runs `check-bundle.sh` with `QCARET_HOME=/opt/qcaret` through `/usr/bin/qcaret`, which also requires a main window with `WM_CLASS` `"QCaret", "QCaret"`. Removes the package and checks the files are gone. Then, in `fedora:44` pinned by digest: `dnf install` of the `.rpm`, `rpm -V`, `qcaret -v`, no `qcaret.conf` or `portable.txt`, `dnf remove` |
| `check-notarized.sh` | On a push to `main` or a `v*` tag, the zip's `QCaret.app`: `codesign --verify --deep --strict`, authority a Developer ID Application certificate of team `66629G7K4U`, `spctl -a -vv -t exec` with source `Notarized Developer ID`, `xcrun stapler validate`; the disk image: `codesign --verify --strict`, `spctl -a -vv -t open --context context:primary-signature` with the same source, `xcrun stapler validate`. Other runs print the skip reason |
| `check-signatures.ps1` | The setup and the portable zip's `qcaret.exe`: on a push to `main` or a `v*` tag Valid, signed by the certificate profile's subject ([Signing setup](../docs/ci.md#signing-setup)), timestamped; otherwise `NotSigned`. Lists the signatures of the runtime's `bin` files without failing |
| `installer-screenshots.ps1` | Walks the setup's pages by window message (all-users install with the desktop shortcut ticked, its uninstaller, a portable install, then `/MACHINE /ELEVATED /NOEXPLORERMENU`, which must open on the components page with Back disabled and write no verb) and saves each with `PrintWindow` to `installer-screenshots\`, uploaded as `installer-screenshots-<target>`. After each install an `explorer.exe` must have started `qcaret.exe`, and QCaret must have the shell's token elevation (0 for an unelevated shell; the hosted runners' shell is elevated), and every process from the install folder is stopped and its images released before the walk goes on; the all-users walk must write the common desktop shortcut and the `HKLM` `QCaret.Edit` verb and its uninstaller remove both, and the portable walk writes no shortcut. Every page must show a bitmap control, each with `SS_CENTERIMAGE`; the log gives each control's client size and the window DPI. A setup or uninstaller box for a held file or a running QCaret gets Retry after 2 s, up to 10 times, each logged with the file and time and the first saved as `diag-held.png`; a page that does not settle within 180 s logs every top-level window of the setup or uninstaller process and its child processes, with each control's class, id and text, and saves each as `diag-window-<n>.png` |
| `check-installer.ps1` | The setup's bitmaps and manifests, install, upgrade and uninstall in each scope, the refusals and their exit codes, and the file associations ([below](#check-installerps1)) |

### check-installer.ps1

- Art and manifests: 7-Zip extracts one `welcome-<scale>.bmp` and one
  `header-<scale>.bmp` per scale from the setup, at the sizes `InstallerArt`
  renders. The setup and each installed `uninstall.exe` request `asInvoker`;
  each installed `uninstall.exe` is Valid and timestamped on a signed run,
  else `NotSigned`.
- Each scope, `/MACHINE` then `/USER`: the Installed apps entry with its
  scope's key and DisplayName and no other scope's key, the shortcut target,
  no desktop shortcut, `QCaret.File` in the `OpenWithProgids` of every
  extension `register-associations.cmd` lists with each default handler
  unchanged, a `.cmd` that ShellExecute still runs, no `qcaret.conf` or
  `portable.txt`, no QCaret process from the folder 5 s after setup exits, and
  `check-bundle.ps1` against the installed folder. An install over it with
  `/DESKTOP` removes a stale runtime file, adds no `qcaret.conf` and writes the
  shortcut to that scope's desktop only.
- Running QCaret: with `qcaret.exe` started from the folder, `setup /S` with
  the scope's switch and `uninstall.exe /S _?=<folder>` each exit 7 with the
  message on standard error and leave the folder's files, the entry,
  `QCaret.File` and both shortcuts unchanged.
- Held file: with `LICENSE` held open (share Read), both exit 8 the same way.
- Uninstall: once every QCaret from the folder is stopped and its images
  released, `uninstall.exe /S _?=<folder>` exits 0, leaves only
  `uninstall.exe` in the folder, removes the shortcuts and keys, keeps
  `%APPDATA%\QCaret`, and a `.cmd` still runs. The test then deletes the folder.
- Side by side: the per-user install over a seeded `HKCU` `QCaret` key deletes
  that key; `HKLM` `QCaret` and `HKCU` `QCaret.User` hold their names and
  folders, and each uninstaller, run the same way, removes only its own files
  and key.
- Standard user: `/S /USER` with the caller's profile variables exits 3 with
  its message and writes no entry or `\Programs\QCaret`; with its own it
  installs at medium integrity, unelevated. `uninstall.exe /S _?=<folder>` with
  `LICENSE` held exits 8 with its message and keeps `qcaret.exe`, the entry,
  the verb and the Start menu shortcut. `/S /MACHINE` exits 5 with the message
  on standard error and writes nothing to Program Files. The uninstall around a
  `qcaret.vmoptions` of its own keeps that file with no 10 s wait for the
  folder.
- Portable, `/PORTABLE /DESKTOP`: a one-line `portable.txt`, no `qcaret.conf`,
  registry entry, shortcut or started QCaret; QCaret writes its `-l` log in the
  folder, and an install over it keeps `portable.txt`, `qcaret.conf` and
  `logs\`. The runner's work folder on `D:` gives Users write, so this run also
  covers a portable folder other accounts can write. When `Main window open`
  does not appear, here or for the zip below, `Wait-MainWindow` fails with
  `qcaret.exe`'s exit code, every file under `logs` and `icacls` of the folder.
- Refusals: exit 2 for `/USER` into the portable folder or a folder holding
  only `qcaret.conf`, and for `/PORTABLE` under Program Files. Exit 2 with the
  message on standard error, no folder, file or `HKLM` entry written, for
  `/MACHINE` into a temporary folder, `<Program Files>\..\<temporary
  folder>`, `C:\Program Files2\QCaret` and the Program Files root, which logs
  the `$PROGRAMFILES64` the message names and checks it is
  `%ProgramFiles%`; and for `/MACHINE`, with and without `/D=` under Program
  Files, over a seeded `HKLM` entry naming a folder outside it, whose
  `uninstall.exe` stays. Exit 6 with the
  message on standard error for `C:\gate\<CJK>\qcaret` with no choice,
  `/USER`, `/MACHINE` and `/PORTABLE`, writing no folder or entry;
  `/USER` into `C:\gate\ascii\qcaret` installs.
- Explorer verb: each regular install and uninstall checks the `QCaret.Edit`
  key, its `Icon` and `command`, and that each listed extension's default verb
  (`AssocQueryString` `ASSOCSTR_COMMAND`) is the one read before any install.
  While installed it may also be `OpenWith.exe`, or QCaret's command where the
  type had no command or `OpenWith.exe` before: with no user choice, a type
  whose `OpenWithProgids` gains `QCaret.File` resolves to the Windows app
  picker when it has a program of its own and to `QCaret.File` when it has
  none. `/NOEXPLORERMENU` over a per-user install removes the key, keeps Open
  With and leaves the default verbs as they read with the key.
- `register-associations.cmd` from the portable zip, unpacked into
  `Q & Caret (zip)`: its keys under `HKCU` only, default verbs unchanged, a
  `.cmd` still runs, Edit in QCaret on a `.log`, the verb on a two-file
  selection (`FolderItems.InvokeVerbEx`) hands both files to the running
  QCaret, and `/u` removes every key.
- No uninstall, `/NOEXPLORERMENU` install or `/u` leaves a
  `Software\Classes\*` or `*\shell` key absent before the first install.
