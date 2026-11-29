<picture> <source media="(prefers-color-scheme: dark)"
srcset="qcaret-dist/src/icons/qcaret.svg"> <img
src="qcaret-dist/src/icons/qcaret-light.svg" alt="QCaret logo" width="96"
height="96"> </picture>

# QCaret

[![CI](https://github.com/ajdailey/qcaret/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ajdailey/qcaret/actions/workflows/ci.yml)
[![Coverage](https://raw.githubusercontent.com/ajdailey/qcaret/badges/coverage.svg)](https://github.com/ajdailey/qcaret/actions/workflows/ci.yml?query=branch%3Amain)
[![CodeQL](https://github.com/ajdailey/qcaret/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/ajdailey/qcaret/security/code-scanning)
[![Release](https://img.shields.io/github/v/release/ajdailey/qcaret)](https://github.com/ajdailey/qcaret/releases/latest)
[![License](https://img.shields.io/github/license/ajdailey/qcaret)](LICENSE)
[![Continuous build](https://img.shields.io/github/release-date-pre/ajdailey/qcaret?label=continuous)](https://github.com/ajdailey/qcaret/releases/tag/continuous)

QCaret is a cross-platform programmer's text editor, written in Java 21 with
SWT. It has no telemetry or account, never checks for updates on its own
(Help > Check for Updates opens the releases page in the browser), and needs no
network to run; its only socket is a loopback endpoint that passes files from a
second launch to the running instance. The optional Browser Markdown preview
uses the system web engine (WebKitGTK, WebView2, WebKit) and loads no remote
content.

QCaret records and replays editor commands; it runs no scripts or plugins.

<picture> <source media="(prefers-color-scheme: dark)"
srcset="docs/images/qcaret-dark.png"> <img src="docs/images/qcaret-light.png"
alt="QCaret main window with the Workspace Browser, a highlighted Java file and
search results" width="880"> </picture>

## Features

| Area | Summary | Guide |
|---|---|---|
| Editing | Tabs with undo and redo, line commands, case and indent commands, Transpose, Delete Word, Wrap Paragraph, word completion, bracket matching, auto-close, smart indent, sort (also numeric), duplicate and blank line removal, reverse, whitespace trims, indentation conversion, Encode/Decode Text (Base64, URL, XML entities, JSON strings), Insert Date and Time, Insert Number Sequence, Document Statistics, read-only documents, a command palette, context menus | [Editing](docs/user-guide.md#editing) |
| XML and JSON | Pretty Print, Minify and Check Well-Formed of a selection or the document, JSON comments kept unless Strict JSON is on, Copy XML Path and Copy JSON Path | [Formatting XML and JSON](docs/user-guide.md#formatting-xml-and-json) |
| Carets | Multiple carets and selections (Mod+click, Mod+drag, a key per row, next occurrence, every occurrence, Skip Occurrence), Expand Selection, Select Line, Undo Selection, block selection by Alt+drag or keys, column selection mode | [Multiple carets](docs/user-guide.md#multiple-carets-and-block-selection) |
| Encodings | Detection from the byte order mark, a declaration or the content; Reopen with Encoding and Save with Encoding; line-ending conversion, also from the status bar; files that would not write back byte for byte open read-only; binary files open read-only after a prompt | [Encodings](docs/user-guide.md#encodings) |
| Per-file settings | Tab width, indentation, line ending, encoding and Save cleanup from `.editorconfig` files and vim and Emacs modelines | [Per-file settings](docs/user-guide.md#per-file-settings) |
| Editor display | Right margin line, indent guides, modified-line marks against the saved text, word wrap, whitespace and line-ending marks, split views | [Main window](docs/user-guide.md#the-main-window) |
| Syntax highlighting | 35 languages and 12 file formats, user grammars, comment commands, folding by brackets, block keywords, section headers, comments and strings, region markers or indentation | [Syntax highlighting](docs/user-guide.md#syntax-highlighting), [Folding](docs/user-guide.md#folding) |
| Markdown preview | Source, Split and Preview per tab; Basic and Browser renderers, tables fitted to the pane, Sync Scrolling, an Outline dock, a zoom of its own, Export as HTML, Print Rendered Markdown; a web link asks before it opens | [Markdown preview](docs/user-guide.md#markdown-preview) |
| Search and HyperSearch | Find bar with incremental find and history; HyperSearch over a document, a selection, the open documents, the workspace folder or a directory tree, into a results dock that keeps ten sets, marks stale matches and copies matches as `path:line: text` | [Search](docs/user-guide.md#search-and-hypersearch) |
| Replace across files | Replace in a finished result set with a preview, a report per file, backups and a restore | [Replace](docs/user-guide.md#replace) |
| Macros | Record editing and replay it as one undo step, a number of times or to the end of the document; saved macros with a name and a key, kept as text files | [Macros](docs/user-guide.md#macros) |
| Bookmarks and navigation | Bookmarks with comments and a Bookmarks list, Go Back and Go Forward, Go to Line, the overview strip | [Bookmarks](docs/user-guide.md#bookmarks), [Main window](docs/user-guide.md#the-main-window) |
| Workspace and Quick Open | A workspace folder per window; a browser that shows any folder, with favorites, a filter, Size and Modified columns, several rows selected at once, drag to open or copy, Search in Folder, New File, New Folder, Rename and Delete; Quick Open over the open documents, the folder's files and Recent Files; Switch Document; Go to Symbol; Open Path at Caret, honoring a `:line` suffix | [Workspace](docs/user-guide.md#workspace), [Quick Open](docs/user-guide.md#quick-open), [Opening files](docs/user-guide.md#opening-files) |
| Checksums | MD5, SHA-1, SHA-256 and SHA-512 of typed text, files or the selection; Verify Checksums over a `sha256sum` list | [Checksums](docs/user-guide.md#checksums) |
| Compare | Side-by-side read-only comparison of two documents, a document and its file, or two files from the command line | [Compare](docs/user-guide.md#compare) |
| Printing | Page ranges, copies, the selection, line numbers and syntax colors, in the background | [Printing](docs/user-guide.md#printing) |
| External changes | Each open file checked on a poll and on window activation; a clean document reloads, a dirty one asks: Keep Mine, Reload or Compare | [External changes](docs/user-guide.md#external-changes) |
| Sessions and recovery | Session restore of windows, tabs, carets, splits, folds, bookmarks and docks; per-file state; recovery files for unsaved buffers after a crash | [Sessions](docs/user-guide.md#sessions-and-recovery) |
| Windows and single instance | Several windows with live tab moves; Always on Top per window; Full Screen; a second launch hands its files to the running instance; file associations | [Windows](docs/user-guide.md#windows-and-the-running-instance) |
| Large files | Loads with progress and Cancel; a file must fit the heap; no file over 2 GiB opens; a status bar memory indicator | [Large files](docs/user-guide.md#large-files) |
| Preferences and themes | Preferences applied without a restart, key bindings, editor font, light, dark and system themes, bundled editor color schemes, theme files | [Preferences](docs/user-guide.md#preferences) |
| Help | Keyboard Shortcuts, Command-Line Options, the user guide in its own window, Tip of the Day, Show Log with a warning marker, debug log file, Report an Issue, Check for Updates (opens the releases page), About and Licenses | [Help](docs/user-guide.md#help-and-logs) |

Every key binding is listed under Help > Keyboard Shortcuts.

## Building

Build with JDK 21 and the Maven wrapper:

```sh
xvfb-run -a -s "-screen 0 1280x1024x24" ./mvnw clean verify
```

CI runs the GUI tests on a 1280x1024 screen; `qcaret-ui-swt/TESTING.md` names
the ones a 640x480 screen fails.

`verify` runs Spotless, Checkstyle, SpotBugs with find-sec-bugs, the ArchUnit
rules and every test, and builds the universal jar and the bundle for the build
host. Fix formatting with `./mvnw spotless:apply`. Archives are built on Linux
x86_64 only; on any other host each command below builds `qcaret.jar` alone
([Archives](#archives)).

| Command | Builds |
|---|---|
| `./mvnw clean verify` | Universal zip and the host target's bundle |
| `./mvnw clean verify -Dqcaret.target=<target>` | Universal zip and that target's bundle; compiles the UI against that target's SWT fragment and skips the `swt` tests |
| `./mvnw clean verify -Pall-targets` | Universal zip and all six bundles |

### GUI tests

Tests tagged `swt` open windows.

| Host | `swt` tests |
|---|---|
| Linux | Run when `DISPLAY` is set, skipped otherwise. Surefire sets `GDK_BACKEND=x11`, so under `xvfb-run` the windows go to Xvfb even in a Wayland session |
| Windows | Always run |
| macOS | Always run, with `-XstartOnFirstThread` |

### Split gate

`-Dqcaret.gate` splits `verify` into a half that needs no display and a half
that needs one, so builds sharing one Xvfb host serialize only the second. Run
the halves in this order in one tree; together they run every test and check
of a plain `verify` (`-Dqcaret.gate=all`, the default). Any other value fails
at `validate`.

| Command | Runs |
|---|---|
| `./mvnw -B clean verify -Dqcaret.gate=headless` | Spotless, Checkstyle, SpotBugs, the ArchUnit rules and every test not tagged `swt`; builds the jar and bundle |
| `xvfb-run -a ./mvnw -B verify -Dqcaret.gate=gui` | Only the `swt` tests, including the `qcaret-dist` smoke test, over the headless half's build |

### Coverage

`-Pcoverage` runs every test under the JaCoCo agent and writes the line and
branch coverage of the shipped modules (`qcaret-core`, `qcaret-app`,
`qcaret-ui-swt`, `qcaret-launcher`, `qcaret-bootstrap`) to
`qcaret-dist/target/site/jacoco-aggregate/` (`index.html`, `jacoco.xml`).
`qcaret-bench` is left out.

```sh
xvfb-run -a -s "-screen 0 1280x1024x24" ./mvnw clean verify -Pcoverage
```

A run on Linux leaves the Windows and macOS classes partly uncovered. The
profile's `prepare-agent` sets `qcaret.test.agent`, which every surefire
`argLine` reads as `@{qcaret.test.agent}`; an execution whose `argLine` drops it
runs unmeasured.

### Archives

Archives, disk images, installers and packages are written to `dist/`, which
no build step deletes. They are built on Linux x86_64 only, because packaging runs `tar`,
`jlink`, `jmod`, launch4j's x86-64 Linux linker, `rcodesign`, `nfpm`, and
`makensis` unpacked from Ubuntu's `nsis` packages with `dpkg-deb`. On any other
host `qcaret-dist` builds and smoke-tests `qcaret.jar` and writes no archive.

The Temurin JDK archives, `rcodesign`, `nfpm` and the `nsis` packages are
downloaded once into `~/.cache/qcaret-build/` (`-Dqcaret.cache.dir` overrides
it) and checked against pinned SHA-256 digests.

Builds are reproducible: with the same JDK (CI's Temurin 21.0.13.1+2), two
builds of one commit write byte-identical jars, `qcaret.exe`, archives, disk
images, installers and packages, every entry dated
`project.build.outputTimestamp` from the parent POM. The container build writes
the same 15 archives, disk images, installers and packages as CI's unsigned
`package` build for the same `-Drevision`. `.github/scripts/check-reproducible.sh` builds twice and
compares SHA-256.

### Container build

A host with Docker (or Podman with compose) and no JDK builds in the image
`docker/Dockerfile` defines: Temurin 21, git, jq, Xvfb, the X11 utilities,
GTK 3 and 4 and WebKitGTK 4.1. `compose.yaml` holds the mounts and environment
and runs the same `./mvnw`. The default command runs CI's `package` job, and
`check` its Linux `test` job.

```sh
scripts/container.sh               # clean package -Pall-targets,sbom: archives, installers, packages, SBOM into dist/
scripts/container.sh check         # xvfb-run ./mvnw clean verify at 1280x1024, SWT and Browser tests included
scripts/container.sh check -Pcoverage  # the same, plus the coverage report
scripts/container.sh clean         # ./mvnw clean, and empty dist/
scripts/container.sh shell         # a shell in the build image
scripts/container.sh --rebuild     # rebuild the build image first
scripts/container.sh --out DIR     # write the archives to DIR
scripts/container.sh ./mvnw -B spotless:check
scripts/container.sh env SWT_GTK4=1 xvfb-run -a ./mvnw -B verify -pl qcaret-ui-swt,qcaret-launcher,qcaret-dist -am
```

- Any other command runs verbatim in the image at the repository root.
- Windows uses `scripts\container.bat` with the same arguments, from cmd or
  PowerShell; commas, `=` and quoted arguments reach the image as typed. WSL
  uses the Linux script. `container.bat` turns `%Q` inside an argument into
  `1` and drops a `!` from an `--out` path. A double-clicked `container.bat`
  waits for a key before its window closes; a run from cmd or PowerShell never
  waits.
- `QCARET_CONTAINER_DRYRUN=1` prints the output directory and the
  `docker compose run` line, and runs nothing.
- Both scripts stamp the image's `io.github.ajdailey.qcaret.dockerfile-sha256`
  label with the SHA-256 of `docker/Dockerfile` when they build it, and print
  a note when the label differs or is missing, as on an image a plain
  `docker compose build` made. `--rebuild` refreshes it; nothing rebuilds on
  its own.
- The output directory is bind-mounted over `dist/`, so `clean` empties it and
  never removes it.
- The Maven repository and the wrapper's Maven live in the named volume
  `qcaret-maven-repo`; the JDK archives and tools `dist.xml` downloads live in
  `qcaret-build-tools`.
- The `env SWT_GTK4=1` line runs CI's `test-gtk4` job on the experimental
  GTK 4 backend. Its tests use `target/test-home-gtk4` as `user.home`, apart
  from GTK 3's `target/test-home`: SWT caches shell trims there, and GTK 3's
  values misplace GTK 4 shells.
- `check` passes its arguments to `mvnw`. The container builds the coverage
  report but publishes no badge: publishing needs the workflow's
  `contents: write` token.
- On Linux the container runs as the calling user, so files in `dist/` and
  `target/` belong to that user. `container.sh` first runs
  `chmod -R a+rwX` as root on both volumes, so a volume that a root run or an
  older image left root-owned stays writable.
- The service is `linux/amd64`, because packaging runs launch4j's x86-64
  linker; an arm64 host runs it under its engine's emulation.

### Continuous integration

CI builds and tests every push, pull request and `v*` tag on all six targets,
then runs each archive, installer and package on its own target. A push to
`main` or a `v*` tag signs the Windows executables and setups and signs,
notarizes and staples the macOS bundles and disk images; a pushed `v*`
tag drafts a GitHub Release, and publishing it adds the Linux packages to the
package repository. CodeQL scans the Java sources and the workflows on every
push to `main`, every pull request and weekly; it runs only in CI. Jobs,
signing, releases, the package repository, code scanning and dependency checks
are in [docs/ci.md](docs/ci.md).

## Targets

| Target | SWT fragment | Bundle | Installer, package or disk image |
|---|---|---|---|
| linux-x86_64 | `gtk.linux.x86_64` | `qcaret-<version>-linux-x86_64-portable.tar.gz` | `qcaret-<version>-linux-x86_64.deb`, `.rpm` |
| linux-aarch64 | `gtk.linux.aarch64` | `qcaret-<version>-linux-aarch64-portable.tar.gz` | `qcaret-<version>-linux-aarch64.deb`, `.rpm` |
| windows-x86_64 | `win32.win32.x86_64` | `qcaret-<version>-windows-x86_64-portable.zip` | `qcaret-<version>-windows-x86_64-setup.exe` |
| windows-aarch64 | `win32.win32.aarch64` | `qcaret-<version>-windows-aarch64-portable.zip` | `qcaret-<version>-windows-aarch64-setup.exe` |
| macos-x86_64 | `cocoa.macosx.x86_64` | `qcaret-<version>-macos-x86_64.zip` (`QCaret.app`) | `qcaret-<version>-macos-x86_64.dmg` |
| macos-aarch64 | `cocoa.macosx.aarch64` | `qcaret-<version>-macos-aarch64.zip` (`QCaret.app`) | `qcaret-<version>-macos-aarch64.dmg` |

- `qcaret-<version>.zip` holds the universal `lib/qcaret.jar`, which runs on
  all six targets under an installed Java 21, with `bin/qcaret`, `qcaret.exe`
  and `qcaret.cmd`.
- Each bundle adds a Java runtime for its target, so it needs no installed
  Java. The Linux and Windows bundles hold `portable.txt` and run in
  [portable mode](#settings-directory); the universal zip and the macOS
  bundles hold no marker.
- Linux targets need the system GTK 3 libraries. GTK 4 is an experimental
  opt-in on linux-x86_64: start QCaret with `bin/qcaret --gtk4` or
  `SWT_GTK4=1`; without the GTK 4 libraries it starts on GTK 3 and logs a warning. Under GTK 4 Help > User Guide shows no guide window; a notice
  names the guide's file instead.
- On Windows, `qcaret.cmd` is a second launcher beside `qcaret.exe`. It passes
  file names dropped on it or typed after it to QCaret as given, `&`, `^`, `%`
  and `!` included, and runs nothing in them. It also passes names outside the
  Windows code page for non-Unicode programs, which `qcaret.exe` delivers with
  `?` or a look-alike character; limits are in
  [qcaret-dist](qcaret-dist/README.md#launchers).
- Releases, release candidates and `continuous` sign `qcaret.exe` and the
  setups with publisher Adam Dailey; `qcaret.cmd` and local builds carry no
  publisher signature. See [First launch](#first-launch).
- File associations: on Linux run `bin/install-desktop-entry`, on Windows
  `register-associations.cmd`, each per user; the macOS bundle declares its
  document types; the installers and packages register them. On Windows the
  script and the setup also add Edit in QCaret to the Explorer right-click
  menu. Details are in
  [qcaret-dist](qcaret-dist/README.md#file-associations).

### Installing

The installers, packages and disk images hold the same tree as the target's
bundle.

On Debian and Ubuntu, or Fedora and RHEL, install from the signed package
repository, amd64 or arm64, and upgrade with the system's updates.

Releases, Debian and Ubuntu:

```sh
sudo curl -fsSLo /etc/apt/sources.list.d/ajdailey.sources https://ajdailey.github.io/packages/ajdailey.sources && sudo apt update && sudo apt install qcaret
```

Releases, Fedora and RHEL:

```sh
sudo curl -fsSLo /etc/yum.repos.d/ajdailey.repo https://ajdailey.github.io/packages/ajdailey.repo && sudo dnf install qcaret
```

Release candidates and releases, Debian and Ubuntu:

```sh
sudo curl -fsSLo /etc/apt/sources.list.d/ajdailey.sources https://ajdailey.github.io/packages/ajdailey-testing.sources && sudo apt update && sudo apt install qcaret
```

Release candidates and releases, Fedora and RHEL:

```sh
sudo curl -fsSLo /etc/yum.repos.d/ajdailey.repo https://ajdailey.github.io/packages/ajdailey-testing.repo && sudo dnf install qcaret
```

Each testing file is saved under the release file's local name, so running
one command replaces the other's repository. After a switch back to
releases, an installed release candidate stays until the next release
upgrades it. To remove the repository, remove `qcaret`,
then delete `/etc/apt/sources.list.d/ajdailey.sources` or
`/etc/yum.repos.d/ajdailey.repo`.

| Download | Installs |
|---|---|
| `.deb` (Debian, Ubuntu), `.rpm` (Fedora, RHEL) | `/opt/qcaret`, `/usr/bin/qcaret`, a desktop entry with the icon at every size, and Open With for the text and source types its `MimeType` lists. Needs GTK 3: `libgtk-3-0t64` or `libgtk-3-0`, or `gtk3`. Removing the package removes them and keeps the settings in `~/.config/qcaret` |
| `-setup.exe`, for all users | `C:\Program Files\QCaret`; Windows asks for administrator approval when Next leaves the type page |
| `-setup.exe`, for me only | `%LOCALAPPDATA%\Programs\QCaret` |
| `-setup.exe`, portable | A folder you choose and can write to, outside Program Files and Windows, with `portable.txt`, so the settings stay in that folder. Nothing is registered with Windows; delete the folder to remove it |
| `.dmg` (macOS) | Open it and drag `QCaret.app` onto the `Applications` link beside it. Delete `/Applications/QCaret.app` to remove it; the settings stay in `~/Library/Application Support/QCaret` |

The all-users and current-user installs add a Start menu shortcut, Open With
for the extensions `register-associations.cmd` lists (never the default
program), an Installed apps entry, Edit in QCaret on the Explorer right-click
menu of every file unless the components page clears it (on Windows 11 under
Show more options), and a desktop shortcut when chosen on the finish page.
Installed apps lists an all-users install as QCaret and a current-user
install as QCaret (current user). Uninstalling removes them and keeps the
settings in `%APPDATA%\QCaret`.
Running setup again upgrades in place, release candidates included; over a
portable folder it keeps `portable.txt` and the settings. A regular install
refuses a folder holding `portable.txt` or `qcaret.conf`. Setup starts without
administrator rights, and per-user and portable installs never ask for them.
The finish page starts QCaret as the signed-in user, without administrator
rights. The pages are shown in the [user guide](docs/user-guide.md#installing).

Silent setup takes `/S` with `/MACHINE`, `/USER` or `/PORTABLE`, `/DESKTOP`
for the desktop shortcut (ignored for portable), `/NOEXPLORERMENU` to leave out
Edit in QCaret, and `/D=<folder>` last and unquoted; `/S` alone installs for
the current user. It never starts QCaret. It exits 2 when the folder is
refused, and 3 for the current user when Windows gives the account no
`%LOCALAPPDATA%`. `/MACHINE` needs an elevated caller, such as an administrator command
prompt; otherwise setup exits 5 and writes the reason to standard error,
without a UAC prompt. `"<folder>\uninstall.exe" /S` uninstalls silently, with
the same rule for an all-users install.

Package versions replace `-` with `~`, so `0.2.0-rc1` is `0.2.0~rc1` and sorts
before `0.2.0`.

### First launch

Releases, release candidates and the `continuous` build (every push to
`main`) sign `qcaret.exe`, the uninstaller and the setup with Authenticode,
publisher Adam Dailey, and sign `QCaret.app` and the disk image with Developer
ID (team 66629G7K4U), notarized by Apple with the ticket stapled. A
local, container or probe-branch build signs no Windows file and ad-hoc signs
`QCaret.app`. A downloaded copy shows these prompts:

| Platform | First launch |
|---|---|
| Windows, signed | `qcaret.exe` and the setup open with no SmartScreen prompt (measured on one host, Windows 11 build 26300, downloaded through Edge). `qcaret.cmd` carries no signature: "Open File - Security Warning", "The publisher could not be verified"; choose Run. |
| Windows, local build | `qcaret.exe` and the setup: SmartScreen shows "Windows protected your PC" with Unknown publisher (measured on QLogg); choose More info, then Run anyway. `qcaret.cmd` as above. |
| macOS, local build | macOS refuses the first open. Open System Settings > Privacy & Security and choose Open Anyway for QCaret, or run `xattr -dr com.apple.quarantine /Applications/QCaret.app` (or the extracted `QCaret.app`) before the first launch. A `QCaret.app` copied from the disk image keeps the disk image's download mark. |

On Windows, unblock the downloaded zip before extracting it (Properties,
Unblock, or `Unblock-File`): nothing extracted from it then carries the
internet mark, and neither launcher prompts. Neither leaves a console window
open. Measured on Windows 11 26H2 with SmartScreen at its default and Smart App
Control off.

The prompt follows the download mark (the Windows Mark of the Web, the macOS
quarantine attribute), so a copy without it, such as one from removable media,
shows none. The universal jar needs none: `java -jar lib/qcaret.jar` runs under
an installed, signed Java 21. Each release lists the SHA-256 of every archive
in `SHA256SUMS`.

## Command line

```text
qcaret [options] [[+<line>[:<column>]] file]...
java -jar qcaret.jar [options] [[+<line>[:<column>]] file]...
```

| Option | Effect |
|---|---|
| `-h`, `--help` | Print usage and exit 0 |
| `-v`, `--version` | Print `qcaret <version>` and exit 0 |
| `-d`, `--debug <level>` | stderr log level: `1` INFO, `2` DEBUG, `3` and above TRACE, or `error`, `warn`, `info`, `debug`, `trace`; WARN when absent. Show Log (INFO) and the `-l` file (DEBUG) take it when finer. It applies to QCaret's own loggers; the Java runtime's stay at INFO |
| `-l`, `--log` | Also write the log at DEBUG to `logs/qcaret.log` in the settings directory, for this run; a process other than the running instance writes `logs/qcaret-<pid>.log` |
| `-m`, `--multi` | Run as an independent instance: no handoff, no session, and the window placement is not saved |
| `-n`, `--new-window` | Open in a new window of the running instance, placed by any `--window-*` option; cannot be combined with `-m` |
| `-r`, `--read-only` | Open the following files read-only; also applies to a file already open |
| `-e`, `--encoding <name>` | Open the following files in this encoding; a file already open keeps its own |
| `+<line>[:<column>]` | Place the caret in the next file, counting from 1; also applies to a file already open |
| `file.md#heading` | Place the caret at a Markdown heading, unless `+<line>` is given ([Opening at a heading](docs/user-guide.md#opening-at-a-heading)) |
| `--session`, `--no-session` | Restore the previous session, or skip it; by default every start restores it except `--diff`. A launch that hands off to a running instance ignores both |
| `--diff <a> <b>` | Open the read-only comparison of two files |
| `--window-width <px>`, `--window-height <px>` | Client-area size, each independently; overrides the remembered size for this run and is not saved back; default 1024 x 768 |
| `--window-x <px>`, `--window-y <px>` | Window position, as above; ignored on Wayland, where the compositor places windows, and under GTK 4, which cannot move a window |
| `--settings <dir>` | Settings directory, created owner-only; holds `qcaret.conf` and QCaret's SWT native cache |
| `--gtk4` | `bin/qcaret` only: start on SWT's GTK 4 backend by exporting `SWT_GTK4=1`; dropped before Java starts, so `java -jar`, `qcaret.exe` and `qcaret.cmd` reject it. After `--` it is a file name |
| `--` | End of options |
| `file` | Opened in a tab; a missing file opens an empty document that saves to that path. Without a file, an untitled document opens |

Options combine: `-ml`, `--opt=value`, `-d2`. An unknown option or a bad value
prints a message to stderr and exits 1; a Java older than 21 or an unsupported
platform exits 2; an SWT start failure, such as missing GTK libraries, exits 3;
a quit after an internal error exits 4.
After `--`, a `+<line>` is a file name.

Without `-m`, a launch hands its files to the instance running on the same
settings directory and exits 0; any failure opens the files in the launch's own
window. A file another window holds selects that tab, so an instance holds one
buffer per file.

## Settings directory

QCaret keeps its files in the first directory that applies:

| Mode | When | Directory |
|---|---|---|
| Explicit | `--settings <dir>` | `<dir>` |
| Portable | `portable.txt` or `qcaret.conf` exists in the installation directory, the parent of `lib/` | The installation directory |
| Portable (Linux) | `portable.txt` or `qcaret.conf` exists beside the `bin/qcaret` script, and neither in the installation directory | `bin/` |
| Per-user | Otherwise | Linux `$XDG_CONFIG_HOME/qcaret` (default `~/.config/qcaret`), Windows `%APPDATA%\QCaret`, macOS `~/Library/Application Support/QCaret` |

Either file selects portable mode whatever it holds, so an empty `qcaret.conf`
does too. QCaret writes `qcaret.conf` at its first save; an archive never holds
one, so unpacking a newer archive over a portable folder keeps the settings.
The macOS bundle is sealed, so portable use there goes through `--settings`.

| File | Contents |
|---|---|
| `qcaret.conf` | Settings (Java properties, `version=1`); the keys are in [qcaret-app settings](qcaret-app/docs/settings.md#keys) |
| `qcaret_session.conf` | The session: each window's tabs and docks, Recent Files, the state of the last 500 files |
| `recovery/` | Recovery files of unsaved buffers, one directory per running instance |
| `snapshot/` | Unsaved buffers a quit wrote when Quit without asking is on |
| `instance.lock`, `instance.endpoint` | Single-instance lock and handoff endpoint |
| `qcaret_session.lock` | Held by the instance that restores and saves the session |
| `qcaret_error.flag` | Written by a quit after an internal error; the next start that restores the session skips its windows ([Sessions](docs/user-guide.md#sessions-and-recovery)) |
| `logs/` | Debug log files |
| `cache/` | The user guide's copy; with `--settings` or in portable mode, the SWT natives; on Windows, the guide browser's data in `cache\webview2` |
| `grammars/` | User grammars |
| `themes/` | Theme files |
| `replace-backups/` | Original bytes of the files a replace run rewrote |

- In explicit and portable mode on Linux, `user.home` is the settings
  directory, so GTK's `.swt/trims.prefs` lands there too, and User Guide opens
  in the system's HTML application, since WebKitGTK writes under the home
  directory. The one write outside is an empty `~/.config/ibus/bus` from the
  GTK input method module, unless the Markdown preview uses the Browser
  renderer: it runs WebKitGTK, which writes under the XDG cache and data
  directories.
- On Linux and macOS a launch hands its files over only when the settings
  directory belongs to the current user and no one else can write it; otherwise
  every launch opens its own window.

## Layout

| Path | Contents |
|---|---|
| `qcaret-bootstrap/` | Entry point of `qcaret.jar`: Java version check, target selection, SWT natives, nested-jar class loader |
| `qcaret-core/` | Threads and the heap budget, paths and safe saves, encodings, the rope storage and the document model, grammars and the tokenizer, search, XML and JSON formatting, the Markdown preview model, the line diff, external change detection, the workspace index; no SWT, no logging dependency |
| `qcaret-app/` | Command line, commands and menus, controllers, the display projection, view contracts, settings, theme, About facts; no SWT |
| `qcaret-ui-swt/` | SWT views: main window and tabs, the editor over `StyledText`, dialogs, theme service; the main toolbar and its icon set (`src/icons/*.svg`), rendered to PNG at build time |
| `qcaret-launcher/` | Composition, logging configuration, architecture rules |
| `qcaret-dist/` | Universal jar, launchers, runtimes, archives, Windows installers and Linux packages; icons |
| `qcaret-bench/` | Benchmarks; not shipped |
| `config/` | Checkstyle, SpotBugs, find-sec-bugs and dependency-check configuration |
| `docker/`, `compose.yaml`, `scripts/` | Container build |
| `.github/` | CI and CodeQL workflows, the CodeQL configuration, Dependabot and the scripts the CI steps run |
| `tools/icons.sh` | Renders the application icon from `qcaret-dist/src/icons/*.svg` |
| `docs/user-guide.md`, `docs/images/guide/` | The user guide; the build converts it to the page Help > User Guide shows |
| `tools/screenshots.sh`, `docs/images/` | Writes the light and dark screenshots and the user guide's images under Xvfb from generated mock files. `tools/screenshots.sh installer [<run-id>]` runs separately: it needs `gh` and network, and copies the user guide's Windows setup pages from the `installer-screenshots-windows-x86_64` artifact of a CI run, by default the latest successful one on `main` |

## Documents

| Document | Covers |
|---|---|
| `<module>/README.md` | The module's packages, contracts and links to its topic documents under `<module>/docs/` |
| `qcaret-core/TESTING.md`, `qcaret-app/TESTING.md`, `qcaret-ui-swt/TESTING.md` | Test harness and coverage by class |
| `docs/user-guide.md` | The user guide |
| `docs/ci.md` | CI jobs, signing and its setup, releases, dependency checks |
| `NOTICE`, `qcaret-dist/src/dist/THIRD-PARTY.txt` | Licenses of shipped components |
