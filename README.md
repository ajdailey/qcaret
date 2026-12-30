<picture>
  <source media="(prefers-color-scheme: dark)" srcset="qcaret-dist/src/icons/qcaret.svg">
  <img src="qcaret-dist/src/icons/qcaret-light.svg" alt="QCaret logo" width="96" height="96">
</picture>

# QCaret

[![CI](https://github.com/ajdailey/qcaret/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/ajdailey/qcaret/actions/workflows/ci.yml)
[![Coverage](https://raw.githubusercontent.com/ajdailey/qcaret/badges/coverage.svg)](https://github.com/ajdailey/qcaret/actions/workflows/ci.yml?query=branch%3Amain)
[![CodeQL](https://github.com/ajdailey/qcaret/actions/workflows/codeql.yml/badge.svg?branch=main)](https://github.com/ajdailey/qcaret/security/code-scanning)
[![Release](https://img.shields.io/github/v/release/ajdailey/qcaret)](https://github.com/ajdailey/qcaret/releases/latest)
[![License](https://img.shields.io/github/license/ajdailey/qcaret)](LICENSE)
[![Continuous build](https://img.shields.io/github/release-date-pre/ajdailey/qcaret?label=continuous)](https://github.com/ajdailey/qcaret/releases/tag/continuous)

QCaret is a free, open-source programmer's text editor for Windows, macOS and
Linux. It edits with multiple carets and column selections, searches folders
with HyperSearch and replaces in the results, shows a Markdown preview beside
the source, formats and checks XML and JSON, compares documents, records
macros, and restores unsaved edits after a crash. It runs locally, needs no
account and has no telemetry.

QCaret is written in Java 21 with SWT. It makes no network calls on its own:
**Help > Check for Updates...** opens the releases page in the browser, and a
second launch passes its files to the running QCaret over a connection that
stays on the computer. The optional Browser Markdown preview uses the system
web engine (WebKitGTK, WebView2, WebKit) and loads no remote content.

QCaret records and replays editor commands; it runs no scripts or plugins.

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/qcaret-dark.png">
  <img src="docs/images/qcaret-light.png" alt="QCaret main window with the Workspace Browser, a highlighted Java file and search results" width="880">
</picture>

## Features

| Area | Summary | Guide |
|---|---|---|
| Editing | Tabs with undo and redo, line commands, case and indent commands, Transpose, Delete Word, Wrap Paragraph, word completion, bracket matching, auto-close, smart indent, sort (also numeric), duplicate and blank line removal, reverse, whitespace trims, indentation conversion, Encode/Decode Text (Base64, URL, XML entities, JSON strings), Insert Date and Time, Insert Number Sequence, Document Statistics, read-only documents, a command palette, context menus | [Editing](docs/user-guide.md#edit-text) |
| XML and JSON | Pretty Print, Minify and Check Well-Formed of a selection or the document, JSON comments kept unless Strict JSON is on, Copy XML Path and Copy JSON Path | [Format XML and JSON](docs/user-guide.md#format-xml-and-json) |
| Carets | Multiple carets and selections (Mod+click, Mod+drag, a key per row, next occurrence, every occurrence, Skip Occurrence), Expand Selection, Select Line, Undo Selection, block selection by Alt+drag or keys, column selection mode | [Multiple carets](docs/user-guide.md#multiple-carets-and-block-selection) |
| Encodings | Detection from the byte order mark, a declaration or the content; Reopen with Encoding and Save with Encoding; line-ending conversion, also from the status bar; files that would not write back byte for byte open read-only; binary files open read-only after a prompt | [Encodings and line endings](docs/user-guide.md#encodings-and-line-endings) |
| Per-file settings | Tab width, indentation, line ending, encoding and Save cleanup from `.editorconfig` files and vim and Emacs modelines | [Per-file settings](docs/user-guide.md#per-file-settings) |
| Editor display | Right margin line, indent guides, modified-line marks against the saved text, word wrap, whitespace and line-ending marks, split views | [Overview strip and line marks](docs/user-guide.md#overview-strip-and-line-marks), [Split the editor](docs/user-guide.md#split-the-editor) |
| Syntax highlighting | 35 languages and 12 file formats, user grammars, comment commands, folding by brackets, block keywords, section headers, comments and strings, region markers or indentation | [Syntax highlighting](docs/user-guide.md#syntax-highlighting), [Folding](docs/user-guide.md#folding) |
| Markdown preview | Source, Split and Preview per tab; Basic and Browser renderers, tables fitted to the pane, Sync Scrolling, an Outline dock, a zoom of its own, Export as HTML, Print Rendered Markdown; a web link asks before it opens | [Markdown preview](docs/user-guide.md#markdown-preview) |
| Search and HyperSearch | Find bar with incremental find and history; HyperSearch over a document, a selection, the open documents, the workspace folder or a folder and its subfolders, into a results dock that keeps ten sets, marks stale matches and copies matches as `path:line: text` | [Find and replace](docs/user-guide.md#find-and-replace) |
| Replace across files | Replace in a finished result set with a preview, a report per file, backups and a restore | [Replace across files](docs/user-guide.md#replace-across-files) |
| Macros | Record editing and replay it as one undo step, a number of times or to the end of the document; saved macros with a name and a key, kept as text files | [Macros](docs/user-guide.md#macros) |
| Bookmarks and navigation | Bookmarks with comments and a Bookmarks list, Go Back and Go Forward, Go to Line, the overview strip | [Navigate a document](docs/user-guide.md#navigate-a-document) |
| Workspace and Quick Open | A workspace folder per window; a browser that shows any folder, with favorites, a filter, Size and Modified columns, several rows selected at once, drag to open or copy, Search in Folder, New File, New Folder, Rename and Delete; Quick Open over the open documents, the folder's files and Recent Files; Switch Document; Go to Symbol; Open Path at Caret, honoring a `:line` suffix | [Browse a workspace folder](docs/user-guide.md#browse-a-workspace-folder), [Open files](docs/user-guide.md#open-files) |
| Checksums | MD5, SHA-1, SHA-256 and SHA-512 of typed text, files or the selection; Verify Checksums over a `sha256sum` list | [Checksums](docs/user-guide.md#checksums) |
| Compare | Side-by-side read-only comparison of two documents, a document and its file, or two files from the command line | [Compare files](docs/user-guide.md#compare-files) |
| Printing | Page ranges, copies, the selection, line numbers and syntax colors, in the background | [Print a document](docs/user-guide.md#print-a-document) |
| External changes | Each open file checked on a poll and on window activation; a clean document reloads, a dirty one asks: Keep Mine, Reload or Compare | [Files changed by another program](docs/user-guide.md#files-changed-by-another-program) |
| Sessions and recovery | Session restore of windows, tabs, carets, splits, folds, bookmarks and docks; per-file state; recovery files for unsaved buffers after a crash | [Sessions](docs/user-guide.md#sessions-and-recovery) |
| Windows and single instance | Several windows with live tab moves; Always on Top per window; Full Screen; a second launch hands its files to the running QCaret; file associations | [Work with tabs and windows](docs/user-guide.md#work-with-tabs-and-windows) |
| Large files | Loads with progress and Cancel; a file must fit the heap; no file over 2 GiB opens; a status bar memory indicator | [Open large files](docs/user-guide.md#open-large-files) |
| Preferences and themes | Preferences applied without a restart, key bindings, editor font, light, dark and system themes, bundled editor color schemes, theme files | [Customize QCaret](docs/user-guide.md#customize-qcaret) |
| Help | Keyboard Shortcuts, Command-Line Options, the user guide in a tab or the web browser, Tip of the Day, Show Log with a warning marker, debug log file, Report an Issue, Check for Updates (opens the releases page), About and Licenses | [Logs and troubleshooting](docs/user-guide.md#logs-and-troubleshooting) |

The guide's [Menus](docs/user-guide.md#menus) section lists every menu item,
and **Help > Keyboard Shortcuts** lists every key binding.

## Installing

Each release offers a Windows setup, portable zip and tar.gz archives,
`.deb` and `.rpm` packages and a macOS disk image. The
[user guide](docs/user-guide.md#install-qcaret) has the install steps for each;
[docs/installing.md](docs/installing.md) has the install folders, silent setup
and its exit codes, the package repository channels and the Homebrew casks.

On Linux, QCaret needs glibc 2.34 or later: Ubuntu 22.04, Debian 12, RHEL 9,
Fedora 35 or newer. On Debian and Ubuntu, or Fedora and RHEL, install from the
signed package repository, amd64 or arm64, and upgrade with the system's
updates.

Releases, Debian and Ubuntu:

```sh
sudo mkdir -p /etc/apt/keyrings
sudo curl -fsSLo /etc/apt/keyrings/ajdailey-packages.asc https://ajdailey.github.io/packages/ajdailey-packages.asc
sudo curl -fsSLo /etc/apt/sources.list.d/ajdailey.sources https://ajdailey.github.io/packages/ajdailey.sources
sudo apt update && sudo apt install qcaret
```

Releases, Fedora and RHEL:

```sh
sudo curl -fsSLo /etc/yum.repos.d/ajdailey.repo https://ajdailey.github.io/packages/ajdailey.repo && sudo dnf install qcaret
```

Release candidates and releases, Debian and Ubuntu:

```sh
sudo mkdir -p /etc/apt/keyrings
sudo curl -fsSLo /etc/apt/keyrings/ajdailey-packages.asc https://ajdailey.github.io/packages/ajdailey-packages.asc
sudo curl -fsSLo /etc/apt/sources.list.d/ajdailey.sources https://ajdailey.github.io/packages/ajdailey-testing.sources
sudo apt update && sudo apt install qcaret
```

Release candidates and releases, Fedora and RHEL:

```sh
sudo curl -fsSLo /etc/yum.repos.d/ajdailey.repo https://ajdailey.github.io/packages/ajdailey-testing.repo && sudo dnf install qcaret
```

Releases, macOS:

```sh
brew tap ajdailey/tap && brew trust ajdailey/tap
brew install --cask ajdailey/tap/qcaret
```

Release candidates and releases, macOS:

```sh
brew tap ajdailey/tap && brew trust ajdailey/tap
brew install --cask ajdailey/tap/qcaret@beta
```

### First launch

Releases, release candidates and the `continuous` build are signed: the
Windows executables and setups with Authenticode, the macOS apps and disk
images with Developer ID and notarized by Apple, and the Linux packages
through the signed package repository. A downloaded copy can show these
prompts at first launch:

| Platform | First launch |
|---|---|
| Windows | A new release can show SmartScreen's "Windows protected your PC"; choose **More info**, then **Run anyway**. `qcaret.cmd` cannot be signed: from a zip extracted without unblocking it first (**Properties**, **Unblock**), choose **Run** at "The publisher could not be verified". |
| macOS | macOS asks once whether to open an app downloaded from the Internet; choose **Open**. |

A local or container build is not signed. On Windows, choose **More info**,
then **Run anyway** at SmartScreen; on macOS, choose **Open Anyway** in
**System Settings > Privacy & Security**, or run `xattr -dr com.apple.quarantine QCaret.app` before
the first launch. Signing detail is in [docs/ci.md](docs/ci.md); each release
lists the SHA-256 of every archive in `SHA256SUMS`.

## Building

Build with JDK 21 and the Maven wrapper. On Linux the GUI tests need GTK 3 and
a display; `xvfb-run` gives them one, at the screen size CI uses:

```sh
xvfb-run -a -s "-screen 0 1280x1024x24" ./mvnw clean verify
```

[docs/building.md](docs/building.md) covers target builds, the GUI tests,
the split gate, coverage, archives and the container build;
[docs/ci.md](docs/ci.md) covers CI, signing, releases and dependency checks.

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
  all six targets under an installed Java 21, their SWT libraries in `lib/swt`,
  and the scripts `bin/qcaret` and `qcaret.cmd`. On Windows the native installs
  are the setup and the portable zip.
- Each bundle adds a Java runtime for its target, so it needs no installed
  Java. The Linux and Windows bundles hold `portable.txt` and run in
  [portable mode](#settings-folder); the universal zip and the macOS
  bundles hold no marker.
- Linux targets need the system GTK 3 libraries. GTK 4 is an experimental
  opt-in on linux-x86_64: start QCaret with `bin/qcaret --gtk4` or
  `SWT_GTK4=1`; without the GTK 4 libraries it starts on GTK 3 and logs a
  warning.
- On Windows, `qcaret.exe` runs QCaret in its own process, one build per
  architecture, and passes file names as given, also names outside the
  Windows code page for non-Unicode programs. `qcaret.cmd` beside it does the
  same where Windows blocks the `.exe`; rules and limits are in
  [Windows launchers](docs/command-line.md#windows-launchers).
- Releases, release candidates and `continuous` sign `qcaret.exe` and the
  setups with Authenticode; `qcaret.cmd` and local builds carry no signature.
  See [First launch](#first-launch).
- File associations: on Linux run `bin/install-desktop-entry`, on Windows
  the portable zip's `register-associations.cmd`, each per user; the macOS
  bundle declares its document types; the installers and packages register
  them. On Windows the
  script and the setup also add Edit in QCaret to the Explorer right-click
  menu. Details are in
  [qcaret-dist](qcaret-dist/README.md#file-associations).

## Command line

```text
qcaret [options] [[+<line>[:<column>]] file]...
java -jar qcaret.jar [options] [[+<line>[:<column>]] file]...
```

| Option | Effect |
|---|---|
| `-m`, `--multi` | Open in a separate QCaret; without it, the files go to the running QCaret as tabs |
| `-n`, `--new-window` | Open the files in a new window of the running QCaret |
| `-r`, `--read-only`, `-e`, `--encoding <name>` | Open the following files read-only, or in this encoding |
| `+<line>[:<column>]` | Place the caret in the next file |
| `--diff <a> <b>` | Compare two files |
| `--session`, `--no-session` | Restore the previous session, or skip it |
| `-d`, `--debug <level>`, `-l`, `--log` | Log level on stderr; also write the debug log file |
| `--window-width <px>`, `--window-height <px>` | Window size in pixels, without the frame; without them, the remembered size, else 1024 x 768 |
| `--settings <dir>` | Settings folder |

- `qcaret --help` prints every option; the user guide's
  [Command line](docs/user-guide.md#command-line) has the full table.
- [docs/command-line.md](docs/command-line.md) has the exit statuses, the
  Windows launchers' rules and the JVM options file.

## Settings folder

QCaret keeps its settings, session, recovery files, logs and cache in one
folder:

- Per user: Windows `%APPDATA%\QCaret`; Linux `$XDG_CONFIG_HOME/qcaret`, by
  default `~/.config/qcaret`; macOS `~/Library/Application Support/QCaret`.
- Portable: the installation folder, or on Linux `bin`, when `portable.txt` or
  `qcaret.conf` is there.
- The folder given with `--settings <dir>`.

QCaret does not start when another account owns the per-user folder or can
write to it. A portable or `--settings` folder in that state starts with a
warning.

**Help > Open Settings Folder** opens it. The user guide's
[Settings folder](docs/user-guide.md#settings-folder) has the rules and the
files.

## Layout

| Path | Contents |
|---|---|
| `qcaret-bootstrap/` | Entry point of `qcaret.jar`: Java version check, target selection, SWT natives, nested-jar class loader |
| `qcaret-core/` | Threads and the heap budget, paths and safe saves, encodings, the rope storage and the document model, grammars and the tokenizer, search, XML and JSON formatting, the Markdown preview model, the line diff, external change detection, the workspace index; no SWT, no logging dependency |
| `qcaret-app/` | Command line, commands and menus, controllers, the display projection, view contracts, settings, theme, About facts; no SWT |
| `qcaret-ui-swt/` | SWT views: main window and tabs, the editor over `StyledText`, dialogs, theme service; the main toolbar and its icon set (`src/icons/*.svg`), rendered to PNG at build time |
| `qcaret-launcher/` | Composition, logging configuration, architecture rules (`qcaret-launcher/docs/architecture-rules.md`) |
| `qcaret-dist/` | Universal jar, launchers, runtimes, archives, Windows installers and Linux packages; icons |
| `qcaret-bench/` | Benchmarks; not shipped |
| `config/` | Checkstyle, SpotBugs, find-sec-bugs and dependency-check configuration |
| `docker/`, `compose.yaml`, `scripts/` | Container build |
| `.github/` | The `ci`, `codeql`, `dependency-check`, `packages` and `sign-check` workflows, the scripts their steps run, the CodeQL configuration, Dependabot configuration |
| `tools/icons.sh` | Renders the application icon from `qcaret-dist/src/icons/*.svg` |
| `docs/installing.md` | Downloads, Windows setup, silent setup |
| `docs/building.md`, `docs/ci.md`, `docs/distribution.md` | Building, CI, releases, package repository, Homebrew tap |
| `docs/user-guide.md`, `docs/images/guide/` | The user guide and its screenshots; the jar holds both for Help > User Guide, and the build converts them to the page User Guide in Web Browser opens |
| `docs/command-line.md` | Exit statuses, Windows launchers, JVM options file |
| `tools/screenshots.sh`, `docs/images/` | Writes the light and dark screenshots and the user guide's images under Xvfb from generated mock files |

## Documents

| Document | Covers |
|---|---|
| `<module>/README.md` | The module's packages, contracts and links to its topic documents under `<module>/docs/` |
| [`qcaret-core/TESTING.md`](qcaret-core/TESTING.md), [`qcaret-app/TESTING.md`](qcaret-app/TESTING.md), [`qcaret-ui-swt/TESTING.md`](qcaret-ui-swt/TESTING.md), [`qcaret-launcher/TESTING.md`](qcaret-launcher/TESTING.md), [`qcaret-dist/TESTING.md`](qcaret-dist/TESTING.md) | Test strategy and coverage by class |
| [`docs/user-guide.md`](docs/user-guide.md) | The user guide |
| [`docs/command-line.md`](docs/command-line.md) | Usage lines, exit statuses, Windows launchers, JVM options file |
| [`docs/installing.md`](docs/installing.md) | Each download, Windows setup choices, silent setup and exit codes, Homebrew trust, switching package repositories |
| [`docs/building.md`](docs/building.md) | Build commands, GUI tests, split gate, coverage, archives, container build, screenshots |
| [`docs/ci.md`](docs/ci.md) | CI jobs, signing and its setup, releases, code scanning, dependency checks |
| [`docs/distribution.md`](docs/distribution.md) | Package repository, Homebrew tap |
| [`qcaret-dist/docs/windows-setup.md`](qcaret-dist/docs/windows-setup.md) | The NSIS setup and uninstaller |
| [`qcaret-launcher/docs/architecture-rules.md`](qcaret-launcher/docs/architecture-rules.md) | ArchUnit rules, their reasons and fixtures |
| [`qcaret-dist/docs/launchers.md`](qcaret-dist/docs/launchers.md) | `qcaret.exe`, `qcaret.cmd`, the JVM options file, names outside the ANSI code page |
| [`SECURITY.md`](SECURITY.md) | Reporting a vulnerability privately, supported versions |
| [`LICENSE`](LICENSE) | The Apache License 2.0 |
| [`NOTICE`](NOTICE), [`qcaret-dist/src/dist/THIRD-PARTY.txt`](qcaret-dist/src/dist/THIRD-PARTY.txt) | Licenses of shipped components |
