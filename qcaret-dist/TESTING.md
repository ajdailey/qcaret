# qcaret-dist testing

Tests of the [qcaret-dist](README.md) jar, bundles, launchers and installers,
and the CI checks of each archive.

`SmokeTest` (tag `swt`) runs at `integration-test` against the built jar and,
on linux-x86_64, the universal zip and the extracted bundle. Each child process
runs under `ChildRun`, whose `describe` gives the exit code, the time since the
start and the output read.

| Subject | Guards |
|---|---|
| `java -jar qcaret.jar` | Prints the manifest version first, and opens the main window |
| The start `qcaret.exe` makes (`ExeLoaderProbe`) | The jar runs through a `URLClassLoader`, from a folder with a CJK name |
| SWT natives | The jar alone unpacks them to the per-user cache, never into the settings folder; the universal zip unpacks nothing |
| Jar content | A Windows build writes the same digests and native lists as a Linux one (it wrote CRLF digests and another order); the jar holds the license notices |
| Linux bundle | Runs on its own `runtime/` with no system Java and only the launcher's tools on `PATH`; holds `portable.txt` and no `qcaret.conf`; its runtime has the modules and charsets QCaret needs (`CharsetProbe`) and no `keytool` |
| Linux bundle `bin/qcaret` | `--gtk4` before `--` sets `SWT_GTK4=1`; after `--` it is a file name |

The other test classes are untagged and run in the headless gate half:

| Class | Guards |
|---|---|
| `DesktopEntryTest` (POSIX) | `install-desktop-entry` from folders with special characters in their names writes an `Exec` that names `bin/qcaret`; `--uninstall` removes the entry |
| `MacCommandLineScriptTest` (Linux, macOS) | `src/macos/qcaret`, run directly or through links, starts the app's launcher by its path in the bundle with the arguments unchanged |
| `VmOptionsTest` (Linux, macOS) | `vmoptions.c`, compiled by the host `cc` under AddressSanitizer and UndefinedBehaviorSanitizer: the format, the limits and memory bounds, the reason texts |
| `LauncherScriptGlibcTest` (Linux) | `src/bin/qcaret` below glibc 2.34 prints the message and exits 5; at 2.34 or an unreadable version it starts Java |
| `LauncherScriptShaderCacheTest` (Linux) | `src/bin/qcaret` points the shader caches into a portable or `--settings` folder, owner-only, and keeps a variable already set |
| `LauncherScriptVmOptionsTest` (Linux) | `src/bin/qcaret` reads both options files in order within the limits, and starts no Java after a fault; a per-user file that other accounts can change, also through a link on the way, is skipped with a message, which reaches Java as one argument |
| `NsisFilesTest` | `NsisFiles.java`'s uninstall, held-file and owned-name macros on a mock bundle tree; the install macro is not checked |
| `NsisScriptTest` | `qcaret.nsi` calls `CheckProgramFiles` for an all-users install before any write, and `check-installer.ps1` expects its exit code |
| `HfsPlusVolumeTest`, `UdifTest` | The disk image's HFS+ structures, and its UDIF fields, checksums and chunks |
| `DmgImageTest` | The same tree, listed in any order, gives the same bytes |
| `ChildRunTest` | A child that exits at once keeps its output |

`LauncherProbe` is the stand-in for `lib\qcaret.jar` with which
`check-bundle.ps1` records what `qcaret.cmd` passes to Java.

## CI bundle check

The CI `bundle` job runs each archive on its own runner through
`.github/scripts/check-bundle.sh` (Linux, macOS) or `check-bundle.ps1`
(Windows): the target's bundle, then the universal zip on `setup-java`'s JDK
(on Windows through `qcaret.cmd`). The header comment of each script lists its
checks.

| Check | Guards |
|---|---|
| Contents | A Linux or Windows archive holds `portable.txt` and no `qcaret.conf` |
| Runtime | The target's `os.arch`, the modules `jdk.charsets`, `jdk.localedata`, `java.xml` and `java.management`, no `keytool`; the macOS bundle matches its signature |
| Start and handoff | The main window opens, every grammar is read, and no `Unhandled failure` or `UI task failed` is logged; a second launch hands its file over and exits 0; no launch prints a native-access warning |
| Universal zip | Unpacks no SWT library into an empty per-user cache |
| macOS command line | Both launches go through a link to `Resources/bin/qcaret` |
| `qcaret.exe` | Runs Java in its own process with the target's PE machine and the bundle's `runtime` |
| `qcaret.exe` errors | A folder outside the ANSI code page, no Java, no jar or a broken one, and a fault in `qcaret.vmoptions` each show their dialog and exit 1; a `qcaret.vmoptions` in the current directory is not read |
| `qcaret.cmd` | Takes `runtime`, then `JAVA_HOME`, then `PATH`; passes every argument unchanged, and no `&`, `^`, `%` or `!` in a name runs a command; a calling batch keeps its echo state, and its pipe ends while QCaret runs |
| Names outside the ANSI code page | Both launchers open the named file, never the decoy its lossy form matches. The name typed at a console prompt is recorded, not checked |

The same job then checks the installers, disk images and packages on that
runner:

| Script | Guards |
|---|---|
| `check-dmg.sh` | The image verifies and mounts as an HFS+ volume holding only `QCaret.app`, equal to the zip's, the `Applications` link and the volume icon. Runs `check-bundle.sh` on the mounted app |
| `check-linux-packages.sh` | The `.deb` installs with `apt`, passes `check-bundle.sh` from `/opt/qcaret` with the desktop entry's `WM_CLASS`, and is removed whole; the `.rpm` installs, runs `qcaret -v` and is removed in `fedora:44`, pinned by digest |
| `check-notarized.sh` | On a push to `main` or a `v*` tag: `QCaret.app` and the disk image carry the Developer ID signature of team `66629G7K4U` and a stapled ticket, and Gatekeeper accepts both. Other runs print the skip reason |
| `check-signatures.ps1` | The setup and the portable zip's `qcaret.exe`: on a push to `main` or a `v*` tag Valid, signed by the certificate profile's subject ([Signing setup](../docs/ci.md#signing-setup)), timestamped; otherwise `NotSigned`. Lists the signatures of the runtime's `bin` files without failing |
| `installer-screenshots.ps1` | Every setup and uninstaller page of an all-users, a portable and an elevated run shows its bitmap; the finish page starts QCaret through `explorer.exe` with the shell's token elevation. Uploads the pages as `installer-screenshots-<target>`, with `diag-*.png` for a held-file box or a page that does not settle |
| `check-installer.ps1` | The setup's bitmaps and manifests, install, upgrade and uninstall in each scope, the refusals and their exit codes, and the file associations ([below](#check-installerps1)) |

### check-installer.ps1

- Each scope, `/MACHINE` then `/USER`: the Installed apps entry, shortcuts,
  Open With and Explorer verb are written, no default handler changes, no
  QCaret starts, and `check-bundle.ps1` passes on the installed folder. An
  install over it removes a stale runtime file.
- A `.cmd` still runs through ShellExecute after each install and uninstall:
  `QCaret.File` in its `OpenWithProgids` stops it.
- Running QCaret and held file: setup and the uninstaller exit 7 and 8 with
  their messages and change nothing.
- Uninstall: removes every file, shortcut and key it wrote, keeps
  `%APPDATA%\QCaret` and a `qcaret.vmoptions` in the folder, and leaves no
  `Software\Classes\*` or `*\shell` key absent before the first install.
- Side by side: the two scopes have their own entries, and each uninstaller
  removes only its own install; a per-user install deletes the `HKCU` `QCaret`
  key of an earlier version.
- Standard user: installs for itself unelevated; `/S /MACHINE` exits 5, and
  `/S /USER` without a local application data folder exits 3, each writing
  nothing.
- Portable: registers nothing, writes no shortcut, keeps settings and logs in
  the folder, and an install over it keeps them.
- Refusals: exit 2 for a regular install into a portable folder, a portable one
  under Program Files, and `/MACHINE` outside Program Files or over an
  all-users install outside it; exit 6 for a folder outside the ANSI code page
  with every choice. Each `/MACHINE` and exit 6 refusal writes nothing.
- `/NOEXPLORERMENU` over an install removes the verb and keeps Open With.
- `register-associations.cmd`, from a folder with a space, `&` and `(` in its
  name: writes under `HKCU` only, the verb on two selected files hands both to
  the running QCaret, and `/u` removes every key.
