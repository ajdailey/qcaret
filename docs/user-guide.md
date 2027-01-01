# QCaret User Guide

QCaret is a programmer's text editor for Windows, Linux and macOS. It runs
locally, needs no account and needs no network connection.

- [Network use and privacy](#network-use-and-privacy)
- [Install QCaret](#install-qcaret)
- [Start QCaret](#start-qcaret)
- [Open files](#open-files)
- [Encodings and line endings](#encodings-and-line-endings)
- [Work with tabs and windows](#work-with-tabs-and-windows)
- [Edit text](#edit-text)
- [Multiple carets and block selection](#multiple-carets-and-block-selection)
- [Format XML and JSON](#format-xml-and-json)
- [Find and replace](#find-and-replace)
- [Navigate a document](#navigate-a-document)
- [Browse a workspace folder](#browse-a-workspace-folder)
- [Save and print](#save-and-print)
- [Markdown preview](#markdown-preview)
- [Hex view](#hex-view)
- [Compare files](#compare-files)
- [Checksums](#checksums)
- [Macros](#macros)
- [Syntax highlighting](#syntax-highlighting)
- [Files changed by another program](#files-changed-by-another-program)
- [Sessions and recovery](#sessions-and-recovery)
- [Customize QCaret](#customize-qcaret)
- [Settings folder](#settings-folder)
- [Command line](#command-line)
- [Logs and troubleshooting](#logs-and-troubleshooting)
- [Uninstall QCaret](#uninstall-qcaret)
- [Menus](#menus)

## Network use and privacy

QCaret has no telemetry and no account, and it never checks for updates on its
own. It opens a web address in the system browser only when you choose one of
these:

- **Help > Report an Issue...**
- **Help > Check for Updates...**
- The project link in **Help > About QCaret**
- A web link in a Markdown preview, after a prompt that shows the full address

A Markdown preview link to a file on another computer connects to it only
after the **Open Network File** prompt. Images on another computer do not
load.

A second launch of QCaret passes its files to the running QCaret over a
connection that stays on your computer (see
[Launch QCaret again while it runs](#launch-qcaret-again-while-it-runs)). The
optional Browser Markdown preview uses the system web engine and loads nothing
from the network.

Installing from the package repository or Homebrew uses the network. Every
downloaded file in [Downloads](#downloads) installs without a network
connection, a Linux package only where GTK 3 is already installed.

## Install QCaret

### Downloads

Each release offers these files. `<arch>` is `x86_64` or `aarch64`.

| File | Platform | Install type |
|---|---|---|
| `qcaret-<version>-windows-<arch>-setup.exe` | Windows | Setup: for all users, for you only, or portable |
| `qcaret-<version>-windows-<arch>-portable.zip` | Windows | Portable copy |
| `qcaret-<version>-linux-<arch>.deb` | Debian, Ubuntu | Package |
| `qcaret-<version>-linux-<arch>.rpm` | Fedora, RHEL | Package |
| `qcaret-<version>-linux-<arch>-portable.tar.gz` | Linux | Portable copy |
| `qcaret-<version>-macos-<arch>.dmg` | macOS | Disk image |
| `qcaret-<version>-macos-<arch>.zip` | macOS | App without install |
| `qcaret-<version>.zip` | Any platform with Java 21 installed | The universal `lib/qcaret.jar` with the `bin/qcaret` and `qcaret.cmd` scripts |

On Linux, QCaret needs glibc 2.34 or later: Ubuntu 22.04, Debian 12, RHEL 9,
Fedora 35 or newer. On an older system it shows the glibc it needs and the
glibc it found, and does not start.

Every file except the universal zip includes its own Java runtime. Silent
setup, its switches and exit codes, the install folders and the package
repository channels are in `docs/installing.md` in the QCaret source
repository.

### Install on Windows

1. Run `qcaret-<version>-windows-<arch>-setup.exe`. Setup starts without
   administrator rights.
2. On the **Installation Type** page, choose one:
   - **For all users (administrator rights required)**: installs into
     Program Files. Windows asks for administrator approval when you click
     **Next**.
   - **For me only**: installs into your user profile.
   - **Portable**: copies QCaret into a folder you choose and keeps its
     settings in that folder. Nothing is registered with Windows.

   ![Windows setup: installation type](images/guide/installer-type.png)

3. For all users and for me only, the components page offers
   **Add to Explorer right-click menu**, which adds **Edit in QCaret** to the
   right-click menu of every file. Clear it to leave the menu out.

   ![Windows setup: components page with Add to Explorer right-click menu](images/guide/installer-components.png)

4. Choose the install folder. Setup refuses these folders and shows the reason
   when you click **Install**:
   - A folder whose path holds characters outside the Windows code page for
     non-Unicode programs, such as a profile folder with a Japanese user name
     on an English system. For **For me only**, this can include the default
     folder. Install for all users, or choose a folder without those
     characters.
   - For all users, a folder outside Program Files.
   - For all users and for me only, a folder that holds a portable copy
     (`portable.txt` or `qcaret.conf`).
   - For a portable copy, a folder that holds an installed QCaret, a folder
     under Program Files or Windows, or a folder you cannot write to.

   For a portable copy, choose a folder that only your account can write to.

   ![Windows setup: install folder](images/guide/installer-folder.png)

5. Click **Install**.
6. On the last page, select **Create a desktop shortcut** if you want one (not
   offered for a portable copy). Clear **Run QCaret** if you do not want QCaret
   to start now. QCaret starts without administrator rights.

   ![Windows setup: last page with Run QCaret and the desktop shortcut box](images/guide/installer-finish.png)

7. Click **Finish**.

For all users and for me only, setup adds a Start menu shortcut, QCaret under
**Open With** for text and source files, and an entry in **Installed apps**:
**QCaret** for all users, **QCaret (current user)** for you only.

To install without prompts, use silent setup, described in
`docs/installing.md`.

### Install on Linux from the package repository

The signed package repository serves amd64 and arm64 packages, and the
system's updates then keep QCaret current.

Debian and Ubuntu, releases:

```sh
sudo mkdir -p /etc/apt/keyrings
sudo curl -fsSLo /etc/apt/keyrings/ajdailey-packages.asc https://ajdailey.github.io/packages/ajdailey-packages.asc
sudo curl -fsSLo /etc/apt/sources.list.d/ajdailey.sources https://ajdailey.github.io/packages/ajdailey.sources
sudo apt update && sudo apt install qcaret
```

Fedora and RHEL, releases:

```sh
sudo curl -fsSLo /etc/yum.repos.d/ajdailey.repo https://ajdailey.github.io/packages/ajdailey.repo && sudo dnf install qcaret
```

For release candidates as well as releases, use the testing channel:

- Debian and Ubuntu: in the third command, replace `ajdailey.sources` at the
  end of the address with `ajdailey-testing.sources`.
- Fedora and RHEL: replace `ajdailey.repo` at the end of the address with
  `ajdailey-testing.repo`.

The package installs QCaret in `/opt/qcaret`, puts `qcaret` on the path, and
adds QCaret to the applications menu and under **Open With** for text and
source files.

### Install a downloaded Linux package

QCaret needs the system GTK 3 libraries (`libgtk-3-0t64` or `libgtk-3-0` on
Debian and Ubuntu, `gtk3` on Fedora and RHEL). The package manager installs
them when they are missing and a package source is available.

- Debian and Ubuntu: `sudo apt install ./qcaret-<version>-linux-<arch>.deb`
- Fedora and RHEL: `sudo dnf install ./qcaret-<version>-linux-<arch>.rpm`

The result is the same as an install from the package repository, without the
automatic updates.

### Install on macOS

- **Homebrew**: run the following commands. `qcaret` is then on the path, and
  `brew upgrade` upgrades QCaret.

  ```sh
  brew tap ajdailey/tap && brew trust ajdailey/tap
  brew install --cask ajdailey/tap/qcaret
  ```

  For release candidates as well as releases, install `ajdailey/tap/qcaret@beta`
  instead. The two casks cannot be installed together.
- **Disk image**: open `qcaret-<version>-macos-<arch>.dmg` and drag QCaret
  onto the Applications folder beside it. To run `qcaret` from a terminal,
  link it onto the path:

  ```sh
  sudo ln -s /Applications/QCaret.app/Contents/Resources/bin/qcaret /usr/local/bin/qcaret
  ```

- **Zip**: extract `qcaret-<version>-macos-<arch>.zip` and run `QCaret.app`.

On macOS, settings are per user for every install type (see
[Settings folder](#settings-folder)).

### Use a portable copy

A portable copy keeps its settings, logs and cache in its own folder and
registers nothing with the system.

1. Extract `qcaret-<version>-windows-<arch>-portable.zip` or
   `qcaret-<version>-linux-<arch>-portable.tar.gz` into a folder that only
   your account can write to, such as one in your home or user folder. On
   Windows, **Portable** in setup gives the same result. In a folder other
   accounts can write to, such as one on a shared drive, QCaret logs a
   warning at each start ([Fix a settings folder that QCaret refuses](#fix-a-settings-folder-that-qcaret-refuses)).
2. Run `qcaret.exe` in the `qcaret` folder on Windows, or `qcaret/bin/qcaret`
   on Linux.

The folder holds `portable.txt`, which keeps QCaret's files in the folder. To
upgrade, quit QCaret and extract the newer archive over the old folder: an
archive holds no `qcaret.conf`, so the settings stay.

The universal `qcaret-<version>.zip` runs on every platform with Java 21
installed: run `qcaret/bin/qcaret`, or `qcaret\qcaret.cmd` on Windows. It holds
no `portable.txt`, so it keeps its settings per user.

Keep the `lib` folder together, in the universal zip too: `lib/swt` holds the
system libraries. `qcaret.jar` without it, and the macOS app, unpack their
libraries to your account's cache folder at the first start. That folder must
allow running files: if it is on a file system mounted with `noexec`, QCaret
does not start. On Linux, `XDG_CACHE_HOME` sets another folder.

### Upgrade QCaret

| Install | Upgrade |
|---|---|
| Windows setup | Run the newer setup. It upgrades the existing install in place. For a portable copy, choose **Portable** and the folder that holds it |
| Package repository | The system's updates install the new version (`sudo apt upgrade`, `sudo dnf upgrade`) |
| Downloaded `.deb` or `.rpm` | Install the newer package with the same command |
| Homebrew | `brew upgrade` |
| Disk image | Drag the new QCaret onto the Applications folder and replace the old one |
| Portable copy | Quit QCaret and extract the newer archive over the old folder |

An upgrade keeps your settings. On Windows, setup and the uninstaller stop when
QCaret is running from the install folder: close every QCaret window and click
**Retry**, or click **Cancel** to leave QCaret as it is. When another program
has a file in the install folder open, a second message names the file: close
that program and click **Retry**.

### Open files from the file manager

Installing QCaret never makes it the default program for a file type.

| System | How to open a file in QCaret |
|---|---|
| Windows | Right-click the file and choose **Open With** or **Edit in QCaret**. On Windows 11, **Edit in QCaret** is under **Show more options**. With several files selected, each opens in its own tab of one window |
| Linux | Right-click the file and choose **Open With**, then QCaret |
| macOS | Right-click the file and choose **Open With**, then QCaret, or drop the file on the QCaret icon in the Dock |

Setup adds QCaret under **Open With** for text and source files. When one of
these file types has programs but no default, Windows asks which app to use the
next time you open such a file. When it has no other program, the file opens in
QCaret.

A portable copy registers nothing. To add the file manager entries for your
account only:

- Windows: run `register-associations.cmd` in the QCaret folder. It adds
  **Open With** and **Edit in QCaret**. `register-associations /u` removes
  them.
- Linux: run `bin/install-desktop-entry`. It adds QCaret to the applications
  menu and **Open With**. `bin/install-desktop-entry --uninstall` removes them.
- macOS: `QCaret.app` declares its document types itself.

## Start QCaret

### Start QCaret for the first time

Start QCaret from the Start menu on Windows, the applications menu on Linux, or
the Applications folder on macOS, or run `qcaret` in a terminal.

Releases are signed. A downloaded copy can show one of these prompts at first
start:

| System | Prompt | Action |
|---|---|---|
| Windows | SmartScreen: "Windows protected your PC" | Choose **More info**, then **Run anyway** |
| Windows | "The publisher could not be verified", for `qcaret.cmd` from a zip extracted without unblocking it (**Properties**, **Unblock**) | Choose **Run** |
| macOS | macOS asks whether to open an app downloaded from the Internet | Choose **Open** |

The first start creates the settings folder (see
[Settings folder](#settings-folder)) and opens one window with an untitled
document.

### Main window

![Main window with the workspace browser, a highlighted file, the find bar and search results](images/guide/main.png)

| Part | Shows |
|---|---|
| Title bar | The selected document's name, `*` while it has unsaved changes, and its path |
| Toolbar | New, Open, Save, Save All, Print, Undo, Redo, Cut, Copy, Paste, Find, Replace, HyperSearch, Zoom In and Zoom Out; for a Markdown tab, the preview buttons and the Markdown actions menu. A tool tip names each button's keys. In a narrow window, the **More toolbar buttons** arrow at the end lists the buttons that do not fit. **View > Toolbar** hides the toolbar in every window |
| Tab row | One tab per document. See [Tabs](#tabs) |
| Gutter | Line numbers, bookmarks and fold marks |
| Overview strip | Beside the scroll bar: find matches, HyperSearch matches, bookmarks and an XML or JSON format error across the whole document. Click or drag to scroll there |
| Docks | **View > Workspace Browser**, **Search > Search Results**, **Search > Bookmarks > Bookmarks List** and **View > Markdown View > Outline** |
| Status bar | Notices, the read-only marker, line and column, the selection, encoding, line endings, language and, while a Markdown preview shows, its renderer. Click the language, encoding or line endings to change them. A **Warnings** link appears when QCaret logs a warning and opens **Help > Show Log** |

The window stays usable while QCaret loads, saves, searches or prints. A long
load and a print job show their progress and a **Cancel** button. `Esc` cancels
a save, and **Stop** in the search results stops a search.

### Find a command or key

- **View > Command Palette...** (`Ctrl+Shift+P`, macOS: `Cmd+Shift+P`) finds
  and runs any menu command by name. Commands that cannot run now are gray.
- **Help > Keyboard Shortcuts** (`F1`) lists every key for your platform, with
  a filter and **Copy**. To change a key, see
  [Change key bindings](#change-key-bindings).
- **Help > Tip of the Day** shows a tip about a feature, with its menu path and
  key. **Next Tip** shows the next one. Select **Show tips on startup** to see a
  tip at each start.
- **Help > User Guide** opens this guide in a read-only tab, which the session
  does not keep. **View > Markdown View > Outline** lists its sections.
- **Help > User Guide in Web Browser** opens this guide in the application your
  system opens web pages with.

### Use QCaret with the keyboard or a screen reader

| Keys | Action |
|---|---|
| `F6`, `Shift+F6` | Move the focus to the next or previous region: each editor view, the Markdown preview or hex view, the tab row, then each shown dock. On a Mac keyboard, press `Fn+F6` unless the function keys act as standard function keys |
| `Shift+F10` or the Menu key | Open the context menu of the caret, the selected row or the selected tab. On Linux with GTK 4 only `Shift+F10` works. macOS has no such key: use VoiceOver's `VO+Shift+M` |
| `Ctrl+Tab`, `Ctrl+Shift+Tab` | Move the focus out of the editor, forward or back. `Ctrl+Shift+Tab` from the editor reaches the tab row |
| Arrow keys on the focused tab row | Select a tab and keep the focus on the tab row |

Clicking a tab focuses its editor; clicking the selected tab focuses the tab
row.

A screen reader reads each editor by its tab title, each toolbar button by its
command (on Linux with GTK 4, by its tool tip), the overview strip as
"Overview", the memory indicator as "Memory" with its figures, and the Outline
dock as "Outline" (except on Linux with GTK 4). A search field reads by its
label, and its history button as "Show history".

## Open files

### Open a file

- **File > Open...** (`Ctrl+O`, macOS: `Cmd+O`).
- **File > Recent Files**: the last 20 files. **Open All** opens every listed
  file; **Clean Up** removes entries whose file is gone; **Clear Recent Files**
  empties the list in every window.
- **File > Reopen Closed Tab** (`Ctrl+Shift+T`, macOS: `Cmd+Shift+T`): opens the
  window's last closed tab again, up to 20 back, where the caret was.
  **File > Recently Closed** lists those files.
- [Find a file with Quick Open](#find-a-file-with-quick-open), the
  [workspace browser](#workspace-browser) or the
  [command line](#command-line).
- Drop files on the window. A dropped folder is ignored. On Linux with GTK 4,
  a file dropped from another program does not open.

Each file opens in its own tab, in the order given. A file already open selects
its tab, in any window. **File > New** (`Ctrl+N`, macOS: `Cmd+N`) opens an
untitled document.

A long load shows its progress above the status bar. **Cancel** or `Esc` stops
every running load, and no tab opens. When a network share or drive does not
answer for 5 seconds, the status bar names the file until it answers. The other
files open meanwhile, and its tab appears when the file answers. `Esc` stops
waiting for it.

A file that cannot be opened shows a notice with the reason, such as
`Cannot open CON: the path names a Windows device`. **Open All** skips a
missing or unreadable file and names it in the status bar.

A binary file asks first: **Open in Hex Viewer**, the default, shows its bytes
in a [Hex Viewer](#open-a-file-in-the-hex-viewer) window, and
**Open as Text** shows it read-only as ISO-8859-1 text.

### Open the path at the caret

**File > Open Path at Caret** opens the file whose path is at the caret, such as
`src/Main.java` or `C:\work\notes.txt`.

- A trailing `:line` or `:line:column` goes to that position.
- A trailing `#heading` goes to a Markdown heading (see
  [Open a Markdown file at a heading](#open-a-markdown-file-at-a-heading)).
- A relative path is read from the document's folder, or from the workspace
  folder for an untitled document.
- Put quotes around a path that holds spaces, brackets or punctuation such as
  `,`, `;` or `=`.
- A web address is never opened. A path that names no file shows a notice.

### Open a Markdown file at a heading

Add `#` and the heading's link name to a Markdown file name: `guide.md#setup`
opens `guide.md` with the caret at that heading, at the top of the editor and
the preview. Preview links, the command line, **Open Path at Caret** and Quick
Open accept this form. A file already open has its tab selected and its caret
moved.

The link name follows GitLab's rules: lower case, a space as `-`, punctuation
other than `-` and `_` dropped, and `-1`, `-2` added to repeated headings.

When no heading has that name, or the file is not Markdown, the file opens and
the status bar shows `No heading #<id> in <file>`.

### Open large files

A file opens only when it fits in the memory QCaret sets aside for open
documents, 60% of the maximum Java heap. No file over 2 GiB opens. With nothing
else open, an ASCII file of about half the maximum heap opens, and a file of
non-ASCII text about a quarter of it.

A file that does not fit is not opened. The notice names its size, the memory it
needs and the `-Xmx` value to start QCaret with. Its **Open in Hex Viewer**
button shows the file's bytes instead.

QCaret sets the maximum heap to half of the physical memory. To raise it:

- **Windows and Linux**: create a text file named `qcaret.vmoptions` that holds
  the option, such as `-Xmx8g`, then restart QCaret.

  | Install | File |
  |---|---|
  | Windows | `qcaret.vmoptions` beside `qcaret.exe` |
  | Linux package | `/opt/qcaret/qcaret.vmoptions` (root), or `~/.config/qcaret/qcaret.vmoptions` for your account only |
  | Linux portable copy | `qcaret.vmoptions` in the QCaret folder, the parent of `bin` |

  A value out of range stops the start with a message naming the file and line.
  The file format and limits are in `docs/command-line.md`.
- **macOS**: start QCaret from a terminal with the option in
  `JAVA_TOOL_OPTIONS`, such as `JAVA_TOOL_OPTIONS=-Xmx8g qcaret`.

**View > Memory Indicator** shows, at the right end of every status bar, the
Java heap kept after garbage collection and the maximum heap, as `used/max MB`
over a bar. Its tool tip adds the heap in use now and the memory open documents
hold. Click it to run a garbage collection; the status bar names the memory
freed. The indicator is off by default.

After a file of 500,000 lines or more is read, the window pauses once while the
editor takes its lines, and the status bar shows
`Preparing <name> for display: <n> lines`.

**Note:** A theme or font change, a zoom, and the commands that replace the
whole text (Sort Lines, the clean-up commands in **Edit > Line**, Encode/Decode
Text, Format XML and JSON, line-ending conversion) pause the window: about one to
two seconds for a file of a million lines.

### Reload a file

**File > Reload from Disk** reads the selected document's file again. With
unsaved changes it asks first, and **Undo** brings them back.

## Encodings and line endings

### How QCaret detects the encoding

QCaret takes a file's encoding from the first of these that applies:

1. An encoding you chose for the file with **Reopen with Encoding** or
   **Save with Encoding**.
2. A byte order mark, or the byte pattern of UTF-16 text without one.
3. An XML or HTML declaration or a coding line, then a vim or Emacs modeline,
   then an `.editorconfig` `charset` (see
   [Per-file settings](#per-file-settings)). A declared encoding that does not
   read the file is skipped.
4. The content: UTF-8 when the file is valid UTF-8, otherwise windows-1252.

A new document is UTF-8 with LF line breaks. **Tools > Preferences...**,
**Editor** tab, **Encoding for new documents** and
**Line ending for new documents** change that. They also apply to a file
opened by a name that does not exist yet, to an empty file, and to `Enter` in a
file without line breaks.

### Reopen a file in another encoding

The command is gray while the document has unsaved changes.

1. Select **Encoding > Reopen with Encoding**, or click the encoding in the
   status bar and select **Reopen with Encoding**.
2. Choose the encoding, or **Other** for the full list.

QCaret reads the file again in that encoding and remembers it for the file.
**Automatic Detection** returns the file to detection.

### Save in another encoding

Select **Encoding > Save with Encoding** and choose the encoding. The next save
writes the file in it.

### Convert line endings

Select **Encoding > Line Endings**, then **Windows (CR LF)**, **Unix (LF)** or
**Classic Mac (CR)**, or click the line endings in the status bar. Every line
break converts in one undo step. A file with mixed line endings keeps them until
converted, and `Enter` inserts the ending the file has most of.

### Files that open read-only

A file that cannot be written back byte for byte in its encoding opens
read-only with a notice, and **Save** stays off. To convert it:

- **File > Save As...** writes a converted copy.
- Turn off **Edit > Read-Only**, then **Save** converts the file itself.

A binary file opened with **Open as Text** stays read-only, and QCaret does not
write it.

### Per-file settings

A file takes settings from the `.editorconfig` files in its folder and the
folders above it, up to one with `root = true`, and from vim and Emacs
modelines in its first and last five lines:

| Setting | `.editorconfig` | vim | Emacs |
|---|---|---|---|
| Tab width and indentation | `indent_style`, `indent_size`, `tab_width` | `ts`, `sw`, `sts`, `et`, `noet` | `tab-width`, `indent-tabs-mode` |
| Line ending of a file without line breaks | `end_of_line` | `ff` | a `-unix`, `-dos` or `-mac` coding |
| Encoding | `charset` | `fenc` | `coding` |
| Clean up at save | `trim_trailing_whitespace`, `insert_final_newline` | none | none |

- A modeline wins over `.editorconfig`. Both win over the tab settings QCaret
  remembers for the file and over Preferences.
- `end_of_line` never converts existing line breaks; use
  **Encoding > Line Endings** for that.
- The trim and the final newline happen at each save, as one undo step, so the
  file holds what the window shows.
- An `.editorconfig` section with an invalid pattern is ignored with a warning;
  the other sections still apply.
- An `.editorconfig` that is a symbolic link to another computer is not read,
  unless its folder is on that computer.
- The tab's tool tip names the files and modeline the settings came from.
- After a change to an `.editorconfig`, **File > Reload from Disk** reads the
  settings again.
- **Tools > Preferences...**, **Editor** tab, **Use .editorconfig files** and
  **Use vim and Emacs modelines** turn each source off.

## Work with tabs and windows

### Tabs

| Action | How |
|---|---|
| Close a tab | Middle-click it, click its close button, or `Ctrl+W` (macOS: `Cmd+W`) |
| Close every tab | `Ctrl+Shift+W` (macOS: `Cmd+Shift+W`) |
| Select the next or previous tab | `Ctrl+PgDn`, `Ctrl+PgUp` (macOS: `Cmd+PgDn`, `Cmd+PgUp`), or scroll over the tab row |
| Reorder tabs | Drag a tab |
| List every tab | The arrow at the end of the tab row. It shows the number of tabs that do not fit in the row; choosing a tab selects it and brings it into the row |
| Open a new document | `+` at the end of the tab row |

A tab with unsaved changes is marked, and so is a tab whose file is missing on
disk. A tab's right-click menu offers **Close**, **Close Others**,
**Close to the Left**, **Close to the Right**, **Close All**,
**Copy Full Path**, **Copy File Name**, **Open Containing Folder** and
**Move to New Window**. **File > Close Multiple Tabs** offers the same
closing commands for the selected tab.

Closing the selected tab selects the tab after it, or the one before it when it
was last.

Closing a window's last tab opens an empty untitled document in its place. Two
settings on the **Files** tab of **Tools > Preferences...** change this:

- **Close the window with its last tab**: closes the window instead; in the
  last window, QCaret quits.
- **After closing the shown tab, show the last used tab**: selects the tab you
  used most recently instead of the next one.

### Move a tab to another window

A tab moves with its unsaved changes, undo history, carets, folds and
bookmarks; nothing is read again.

- Drag the tab onto another QCaret window. Over its tab row, the tab lands where
  you drop it; anywhere else, after the last tab.
- Drag the tab outside every QCaret window. A new window opens at the drop
  point.
- Right-click the tab and choose **Move to New Window**, or select
  **Window > Move to New Window**.

Moving a window's last tab out of it acts like closing that tab: an empty
untitled document opens in the window, or, with **Close the window with its
last tab** on, the window closes.

A tab does not move into a window that already shows the same file, or while an
operation on its file runs or a change prompt is open; a notice says so. Search
results stay in their window and still lead to the moved tab.

### Open another window

**Window > New Window** opens another window. Settings, the theme, key bindings,
grammars and Recent Files are shared. Each window has its own tabs, find bar,
workspace folder and search results. A document is open in one tab of one
window at a time.

On macOS, the Window menu starts with **Minimize** (`Cmd+M`) and **Zoom**. While
a tool window such as Preferences or a comparison is in front, the menu bar
keeps the main window's menus, which act on the window that opened it;
**File > Close** (`Cmd+W`), **Minimize** and **Zoom** act on the tool window.

### Split the editor

**View > Split > Split Horizontally** or **Split Vertically** shows the document
in two views, each with its own carets and scroll position.
**View > Split > Focus Other View** moves between them, and **Unsplit** returns
to one view. Each view folds on its own.

### Keep a window on top or full screen

- **View > Always on Top** keeps the window, and its dialogs, above other
  windows. The session restores it per window; a new window starts without it.
  On Linux it needs GTK 3 on X11. Under Wayland or GTK 4 the item is disabled;
  use the window manager's window menu (`Alt+Space` on most desktops).
- **View > Full Screen** (`F11`, macOS: `Ctrl+Cmd+F`) fills the screen with the
  window; the same command returns it. On macOS, the window's green button does
  the same. `Esc` does not leave full screen.

### Close windows and quit

**File > Exit** (`Ctrl+Q`; macOS: **Quit** in the QCaret menu, `Cmd+Q`) closes
every window and quits. Closing the last window quits too. What happens to
unsaved documents depends on [Quit without asking](#quit-without-asking):

- On, the default except in a portable copy or with `--settings`: quitting asks
  nothing, and the next start restores the unsaved documents. Closing a window
  that is not the last moves its unsaved tabs to the window used last and closes
  its saved tabs.
- Off: quitting asks about unsaved documents in every window before anything
  closes. **Cancel** leaves everything open, and a save that fails stops the
  quit. Closing a window asks about its own documents.

## Edit text

### Editing keys

| Windows and Linux | macOS | Action |
|---|---|---|
| `Ctrl+Z` | `Cmd+Z` | Undo, restoring every caret |
| `Ctrl+Shift+Z`, `Ctrl+Y` | `Cmd+Shift+Z` | Redo |
| `Ctrl+X`, `Ctrl+C`, `Ctrl+V` | `Cmd+X`, `Cmd+C`, `Cmd+V` | Cut, copy, paste |
| `Shift+Delete`, `Ctrl+Insert`, `Shift+Insert` | none | Cut, copy, paste |
| `Ctrl+D` | `Cmd+D` | Duplicate the selection, or the line |
| `Ctrl+Shift+L` | `Cmd+Shift+L` | Delete the line |
| `Alt+Up`, `Alt+Down` | `Option+Up`, `Option+Down` | Move the lines up or down |
| `Ctrl+J` | `Cmd+J` | Join lines |
| `Ctrl+Backspace`, `Ctrl+Delete` | `Option+Backspace`, `Option+Delete` | Delete the word before or after each caret |
| `Ctrl+T` | `Ctrl+T` | Transpose: swap the characters around each caret, or rotate the texts of two or more selections |
| `Ctrl+B`, `Ctrl+Shift+B` | `Cmd+B`, `Cmd+Shift+B` | Go or select to the matching bracket |

Typing an opening bracket or quote inserts its closer; the language's grammar
names the pairs. `Enter` and a typed closer indent by the grammar's rules. The
bracket beside the caret and the other occurrences of the word at the caret are
highlighted.

To turn off automatic closers, clear **Auto-close brackets and quotes** on the
**Editor** tab of **Tools > Preferences...**.

A control character other than tab shows as its two hex digits in a small box,
such as `1B`. Caret moves, `Backspace` and `Delete` treat it as one character,
and copy, save and search keep it.

### Sort and clean up lines

These commands act on the selected lines, or on every line, each as one undo
step. `Esc` stops one still running.

- **Edit > Sort Lines**: **Ascending**, **Descending**, **Ignoring Case** or
  **Numerically**. **Numerically** orders lines by the number at their start,
  such as `-2.5` before `10`; lines without a number follow in their order.
- **Edit > Line**: **Remove Duplicate Lines**, **Remove Blank Lines** (a line of
  only spaces and tabs is blank), **Reverse Lines**,
  **Trim Leading Whitespace**, **Trim Trailing Whitespace**,
  **Convert Indentation to Spaces** and **Convert Indentation to Tabs**.
  Converting indentation rewrites only the spaces and tabs at the start of each
  line, at the document's tab width.

In a file that mixes CR and LF line endings, a command can leave some lines
unchanged; the status bar names how many. To change those too, convert the line
endings first ([Convert line endings](#convert-line-endings)).

### Indent and set the tab width

| Windows and Linux | macOS | Action |
|---|---|---|
| `Ctrl+]` | `Cmd+]` | Indent |
| `Ctrl+[`, `Shift+Tab` | `Cmd+[`, `Shift+Tab` | Outdent |
| `Tab` on a selection that holds a line break | `Tab` on a selection that holds a line break | Indent the lines it touches |

**Edit > Tab Width** (2, 4, 8, or **Other...** for 1 to 16) and
**Edit > Indent with Spaces** apply to the selected document. The **Editor** tab
of **Tools > Preferences...** sets the width and indentation a document without
saved settings starts with.

### Change case

| Windows | Linux | macOS | Action |
|---|---|---|---|
| `Ctrl+Shift+U` | none | `Cmd+Shift+U` | Upper case |
| `Ctrl+U` | none | `Cmd+U` | Lower case |

**Edit > Convert Case** also offers **Title Case**, which capitalizes each word,
and **Swap Case**. Each acts on the selections, or the word at each caret. On
Linux, use the menu: the input method takes `Ctrl+Shift+U`.

### Complete words

`Ctrl+Space` (macOS: `Option+Esc`) completes the word at the caret from the
words of the documents open in the window. `Up`, `Down`, `Enter`, `Tab` and
`Esc` work in the list, and typing narrows it.

To open the list automatically, set **Word characters before completion opens** on
the **Editor** tab of **Tools > Preferences...** to the number of characters to
type first.

### Comment out lines

- **Edit > Toggle Line Comment** (`Ctrl+/`, macOS: `Cmd+/`)
- **Edit > Toggle Block Comment** (`Ctrl+Shift+/`, macOS: `Cmd+Option+/`)

Both use the comment markers of the document's language.

### Wrap a paragraph

**Edit > Line > Wrap Paragraph** rewraps the selected lines, or the paragraph at
the caret, to the right margin column (80 by default). Every line keeps the
first line's indent, and a comment paragraph keeps its comment marker, such as
`//` or `#`. A blank line ends a paragraph. **Undo** restores the text in one
step.

### Encode and decode text

**Edit > Encode/Decode Text** converts each selection in place and leaves it
selected. Every selection converts or none does, as one undo step. With nothing
selected, or when a selection is not valid input, the status bar says so,
naming the selection by its number from the top.

| Command | Converts |
|---|---|
| **Base64 Encode**, **Base64 Decode** | The text's UTF-8 bytes to Base64 on one line, and back. Decode skips spaces, tabs and line breaks and accepts missing `=` padding. It refuses characters outside the Base64 alphabet (including the URL-safe `-` and `_`) and bytes that are not UTF-8 text |
| **URL Encode**, **URL Decode** | Percent-encoding of the UTF-8 bytes (RFC 3986): everything except letters, digits and `- . _ ~` becomes `%XX`, a space `%20`. Decode leaves `+` as it is and refuses a `%` without two hex digits or bytes that are not UTF-8 text |
| **Escape XML Entities**, **Unescape XML Entities** | `&`, `<`, `>`, `"` and `'` to `&amp;`, `&lt;`, `&gt;`, `&quot;` and `&apos;`. Unescape also reads the HTML 4.01 named entities, such as `&nbsp;` and `&euro;`, and `&#65;` and `&#x41;` references; anything else stays as it is |
| **Escape JSON String**, **Unescape JSON String** | The selection as the content of a JSON string, without the quotes: `"`, backslash and control characters get backslash escapes. Unescape refuses an unknown escape and an escaped surrogate without its pair |

### Insert the date and time

1. Select **Edit > Insert Date and Time...**.
2. Choose a format. Each shows the current time; the format used last is
   selected.
3. Click **Insert**.

The chosen text replaces every selection, as one undo step. The first format is
set by **Date and time format** on the **Editor** tab of
**Tools > Preferences...**, as a Java `DateTimeFormatter` pattern such as
`yyyy-MM-dd HH:mm`. Month and day names follow the system's language.

### Insert a number sequence

1. Select **Edit > Insert Number Sequence...**.
2. Enter the **Start**, the **Step** and the **Zero-pad to width** value, and
   choose the **Base**: decimal, or hex in upper or lower case. The dialog
   starts from the values used last.
3. Click **OK**.

QCaret writes one number at each caret, in text order, or on each row of a block
selection from the top, replacing selected text, as one undo step.

- The start and the step can be negative and take `0x` before hex digits.
- The width pads with zeros after any minus sign: `-1` at width 3 is `-01`. Hex is
  written with a minus sign, never as two's complement.

![The Insert Number Sequence dialog with a hex sequence](images/guide/number-sequence.png)

### Make a document read-only

**Edit > Read-Only** stops edits to the selected document. The status bar shows
the read-only marker. `-r` on the command line opens files read-only.

### Count lines and words

**Tools > Document Statistics** shows the selected document's lines, words,
characters, characters without spaces and bytes in its encoding, and the same
for the selections.

- A word is a run of characters that are not spaces, tabs or line breaks.
- A character is a Unicode code point, so an emoji counts once.
- A large document shows the percent counted. **Refresh** counts again after an
  edit.

## Multiple carets and block selection

![Three carets with selected occurrences of a word](images/guide/carets.png)

| Windows and Linux | macOS | Action |
|---|---|---|
| `Ctrl`+click | `Cmd`+click | Add a caret, or remove the one clicked |
| `Ctrl`+drag | `Cmd`+drag | Add a selection |
| `Ctrl+Shift+Up`, `Ctrl+Shift+Down` | `Ctrl+Shift+Up`, `Ctrl+Shift+Down` | Add a caret above or below |
| `Ctrl+E` | `Cmd+E` | Select the word, then add its next occurrence |
| `Ctrl+K` | `Cmd+K` | Skip the occurrence added last and select the next one |
| `Alt+Enter` | `Option+Enter` | Select every occurrence of the selection, or of the word at the caret |
| `Ctrl+Shift+Space` | `Ctrl+Cmd+Shift+Right` | Expand the selection: word, quotes, brackets, line, then the whole text |
| `Ctrl+L` | `Ctrl+L` | Select the line; again to add the next line |
| `Alt`+drag, `Ctrl+Alt`+drag | `Option`+drag | Select a block |
| `Alt+Shift`+arrow | `Cmd+Option+Shift`+arrow | Extend a block by one row or column |
| `Alt+Shift`+click | `Option+Shift`+click | Extend a block to the point clicked |
| `Esc` | `Esc` | Drop the extra carets or the block |

- Typing, `Backspace`, `Delete`, caret moves and the Edit commands apply at
  every caret.
- **Copy** joins the selections with the line ending. **Paste** with as many
  lines as selections puts one line at each.
- A block can reach past the end of a short line, and typing there pads the
  line.
- **Selection > Split into Lines** makes one selection per line of each
  selection.
- **Selection > Column Selection Mode** makes a plain drag and `Shift` with an
  arrow key select a block.
- **Selection > Undo Selection** and **Redo Selection** step through the
  caret and selection changes of the view, up to 100, without changing the
  text. An edit starts the history again.
- **Select All Occurrences** selects nothing past 10,000 occurrences.

## Format XML and JSON

### Reformat or check a document

**Edit > Format XML and JSON** acts on each selection, or on the whole document
when nothing is selected:

- **Pretty Print XML**, **Pretty Print JSON**: put each element, member or array
  item on its own line, indented with the document's tab width and
  **Indent with Spaces** setting.
- **Minify XML**, **Minify JSON**: remove that whitespace.
- **Check XML Well-Formed**, **Check JSON Well-Formed**: report whether the
  text is well-formed.

Only whitespace between tags and tokens changes. Attribute spacing, text,
comments, CDATA, escapes and number spelling stay as written, and so do XML text
mixed with tags, text-only elements and `xml:space="preserve"`. Each command is
one undo step, and `Esc` stops one still running.

A document that is not well-formed is not changed. The status bar names the
line, column and reason, the caret moves to the error, and a wavy underline and
an overview strip mark show it until the next edit or successful format. When
Pretty Print or Minify has nothing to change, the status bar says why, naming
the first element whose content stays as written.

- A selection can hold several XML elements without one enclosing element. It
  is formatted as a fragment, each element on its own line at the indent of the
  selection's first line. A fragment cannot hold an XML declaration or a
  DOCTYPE.
- With nothing selected, the document must have one root element.
- QCaret never reads a DTD, schema or entity from a file or the network. An
  internal DTD subset is read.

### JSON comments and strict JSON

JSON can hold `//` and `/* */` comments. Pretty Print keeps each comment where
it stood, Check reports that comments are not standard JSON, and Minify keeps
`/* */` comments and refuses a `//` comment. Trailing commas, single quotes,
unquoted names, `NaN` and `Infinity` are errors.

To treat every comment as an error, select **Format only strict JSON, without
comments** on the **Editor** tab of **Tools > Preferences...**.

### Copy an XML or JSON path

**Edit > Format XML and JSON > Copy XML Path** or **Copy JSON Path** copies the
path of the element, attribute, member or array item at the caret and shows it
in the status bar:

| Format | Example | Rules |
|---|---|---|
| XML | `/catalog/book[2]/@id` | An index from 1 only where siblings share the name; prefixes as written; text, comments and CDATA give the element around them; outside the root element, `/` |
| JSON | `$.items[0].name`, `$['first name']` | Array indexes from 0; a name that is not letters, digits, `_` and `$` (not starting with a digit) is quoted |

Text that is not well-formed before the caret gives the same error as Check;
errors after the caret do not matter.

## Find and replace

### Find in a document

1. Select **Search > Find...** (`Ctrl+F`, macOS: `Cmd+F`). The find bar opens,
   with a selection on one line as its text.
2. Type the text. QCaret finds as you type and highlights every match in view.
3. Press `F3` or `Enter` for the next match, `Shift+F3` or `Shift+Enter` for the
   previous one (macOS also: `Cmd+G`, `Cmd+Shift+G`). The search wraps at the
   ends with a notice.

**Match case**, **Whole word** and **Regex** are toggles. An invalid regular
expression shows its error and the column where it fails. `Esc` closes the bar.

Each field keeps a history. The arrow beside the field or `Down` opens the list;
`Up` and `Down` move through it, and `Enter` or a click puts the entry in the
field. `Esc` closes only the list.

### Replace in a document

1. Select **Search > Replace...** (`Ctrl+H`, macOS: `Cmd+Option+F`). The find bar
   adds the replace row.
2. Enter the text to find and the replacement. A regex replacement can name
   groups with `$1` or `${name}`.
3. Click **Replace** to replace the selected match and go to the next one, or
   **Replace All** to replace every match in the document.

Each is one undo step. **Replace All** keeps running when you switch tabs.
Closing its document cancels it, and an edit to the document before it finishes
cancels it with a notice.

### Search files with HyperSearch

1. Select **Search > HyperSearch...** (`Ctrl+Shift+F`, macOS: `Cmd+Shift+F`).
2. Enter the text and choose where to search:

   | Search in | Reads |
   |---|---|
   | Current document, Selection | The selected document, or the view's selections |
   | Open documents | Every document open in the window |
   | Workspace folder | The window's workspace folder and its subfolders |
   | Folder | The files of one folder |
   | Folder and subfolders | A folder and its subfolders |

3. Optional, for a folder search: in **Files** and **Exclude**, enter masks
   separated by `;`, such as `*.java;*.xml`. Check **Hidden files** to search
   hidden files and folders too.
4. Click **Search**.

![The HyperSearch dialog](images/guide/hypersearch.png)

The matches fill the **Search Results** dock while you work. Open documents are
searched as edited, so a folder search reads unsaved changes, not the file.
The text, folder and **Files** fields keep a history, as in the find bar.

### Search results

- Press `Enter` or double-click a match to open it. `F4` and `Shift+F4` step
  through the set, wrapping at the ends with a notice.
- The dock keeps ten sets, newest first; **Pin** keeps a set past that.
- A set stops at 100,000 matches. Files over 64 MiB, binary and unreadable
  files and very long lines are skipped, and the set's row counts them.
- **Stop** ends a running search and keeps what it found. **Rerun** runs it
  again. **Clear** and **Clear All** remove sets.
- A match in text changed since the search shows as stale. Opening it goes to
  its line with a notice. **Rerun File** searches that file again.

Right-click a row for **Open**, **Copy**, **Copy All Results**, **Rerun**,
**Pin**, **Remove Set**, **Expand All** and **Collapse All**. **Copy** puts one
line per match on the clipboard, as `path:line: text`, for the row's match, file
or set. **Copy All Results** copies every set.

### Replace across files

**Warning:** A file that is not open is rewritten on disk. No undo spans files;
to put files back, use [Undo a replace across files](#undo-a-replace-across-files)
within the backup period.

1. Run a HyperSearch and wait for it to finish.
2. Click **Replace...** in the dock, or select **Search > Replace in Results...**
   (`Ctrl+Shift+H`, macOS: `Cmd+Shift+H`).
3. Enter the replacement. The preview lists every file and match with a check
   box and shows the selected file before and after. Clear the matches to leave
   out.

   ![The replace preview with the before and after view](images/guide/replace.png)

4. Click **Apply**.

**Apply** opens a report of each file: replaced, skipped with the reason,
failed, or not attempted.

- An open document takes the replacement as one undo step and stays unsaved.
- A file that is not open is rewritten, and its original bytes are kept in
  `replace-backups` in the settings folder for 7 days.
- A file changed since the search is skipped.

### Undo a replace across files

Click **Restore Run** in the report, or select
**Search > Restore Replace Run...** and choose the run. QCaret writes the run's
backups back. A file changed since the run is refused. A file whose write failed
partway keeps its backup, and **Restore Run** puts the original back.

**Days a replace run's backups are kept** on the **Search and Workspace** tab
of **Tools > Preferences...** sets the backup period, 1 to 365 days.

## Navigate a document

### Go to a line or symbol

| Windows and Linux | macOS | Action |
|---|---|---|
| `Ctrl+G` | `Cmd+L` | **Search > Go to Line...**: enter `line`, `line:column` or `line,column` |
| `Ctrl+R` | `Cmd+R` | **Search > Go to Symbol...**: list the functions, classes, headings and other definitions of the document |
| `Alt+Left`, `Alt+Right` | `Ctrl+Cmd+Left`, `Ctrl+Cmd+Right` | **Search > Go Back**, **Go Forward** through jumps, across documents |

In **Go to Symbol**, typing narrows the list and `Enter` moves the caret to the
selected definition. Definitions inside comments and strings are left out.

### Bookmark lines

| Windows and Linux | macOS | Action |
|---|---|---|
| `Ctrl+F2` | `Cmd+F2` | Toggle a bookmark on each caret's line |
| `F2`, `Shift+F2` | `F2`, `Shift+F2` | Next and previous bookmark, wrapping |
| `Ctrl+Shift+F2` | `Cmd+Shift+F2` | Edit the line's comment, bookmarking the line |

A bookmark shows as a bar in the gutter, and a bookmark with a comment as a
flag with the comment as its tool tip. Bookmarks follow their lines through
edits.

**Search > Bookmarks > Bookmarks List** shows the document's bookmarks with
**Go To**, **Edit Comment** and **Remove**. Right-click a row for those,
**Copy Line** and **Clear All**. **Search > Bookmarks > Clear Bookmarks**
removes every bookmark of the document.

### Folding

![Collapsed regions with their gutter marks](images/guide/folds.png)

A box in the gutter marks each line that starts a fold region; click it to fold
or unfold. A collapsed region's first line ends in a box with an ellipsis.

| Windows and Linux | macOS | Action |
|---|---|---|
| `Ctrl+Shift+[`, `Ctrl+Shift+]` | `Cmd+Shift+[`, `Cmd+Shift+]` | Fold, unfold |
| `Alt+[`, `Alt+]` | `Cmd+Option+[`, `Cmd+Option+]` | Fold all, unfold all |

**View > Folding > Toggle Fold** folds or unfolds at the caret.

Regions come from the language's brackets, tags, block keywords or section
headers, such as Markdown headings, TOML tables, INI sections, Dockerfile stages
and diff files and hunks, and from indentation otherwise. Multi-line comments
and strings fold in every language, as do Markdown code fences and region
markers: `#region` in C# and VB.NET, `#pragma region` in C and C++, and
`// #region` in JavaScript, TypeScript, Java and Kotlin, each closed by its
`endregion` line (`#End Region` in VB.NET).

An edit inside a collapsed region expands it. A command that puts the caret in
hidden lines, such as a find or **Go to Line**, expands the regions hiding it.

### Overview strip and line marks

![The editor with the right margin, indent guides and modified-line marks](images/guide/guides.png)

| View menu item | Shows |
|---|---|
| **Overview Strip** | Find matches, HyperSearch matches, bookmarks and a format error beside the scroll bar |
| **Right Margin** | A line after column 80, also with word wrap on. **Right margin column** on the **Editor** tab of **Tools > Preferences...** sets another column |
| **Indent Guides** | A faint line at each indent level, at the document's tab width |
| **Modified Line Marks** | Lines added (green) or changed (amber) since the file was opened, saved or reloaded, and a red triangle where lines were removed |

Saving clears the modified-line marks, and so does undoing back to the saved
text. A document or saved text over 100,000 lines or 16,777,216 characters shows
no marks, and the gutter's tool tip says so.

## Browse a workspace folder

### Set the workspace folder

Select **File > Set Workspace Folder...** and choose a folder. Each window has
one workspace folder. It is the scope of HyperSearch's **Workspace folder** and
of Quick Open's file list.

**Default workspace folder** on the **Search and Workspace** tab of
**Tools > Preferences...** sets the workspace folder of a new window and of a
start that restores no session: **Choose** picks it, **Clear** removes it. A
default folder that no longer exists leaves the workspace folder unset.

### Workspace browser

![The workspace browser with a filter, the Size and Modified columns and a row's menu](images/guide/browser.png)

**View > Workspace Browser** shows the workspace folder's tree. New windows
show or hide the browser as you last left it.

- Press `Enter` or double-click a file to open it, or drag it onto any QCaret
  window. A drag to another program copies the file.
- Hover over a row for its full path, size and modified date and time.
- A name with a bidirectional control character, which can reverse how the
  rest of the name reads, shows each one as its code, such as `<U+202E>`. Tab
  titles, the window title, Quick Open, menus and the link prompts show names
  the same way.
- Click a column header to sort by name, size or modified time, and again to
  reverse.
- `Ctrl`+click (macOS: `Cmd`+click) adds or removes a row, and `Shift`+click
  selects a range. **Open**, **Open in Default Application**,
  **Open in Hex Viewer** and dragging take every selected file (on GTK 4, a drag
  takes only the row pressed).

The buttons above the tree:

| Button | Action |
|---|---|
| **Refresh** | List the folder again, keeping the selection, expanded folders and scroll position |
| **Reveal Active File** | Select the current document's file |
| **Parent Folder**, **Home Folder** | Show the folder above, or your home folder |
| **Workspace Folder** | Show the workspace folder again |
| **Favorites** | List your favorite folders, and add or remove the shown one |
| **Hide Browser** | Hide the browser, as **View > Workspace Browser** does |

The browser can show any folder without changing the workspace folder. Type a
path in the path field and press `Enter`: a path relative to the shown folder,
or `~` for your home folder. The filter field takes patterns such as
`*.java;*.md` and applies to files only; it ignores case on Windows and macOS.
**Hidden** lists hidden entries. Each window keeps its shown folder, filter and
**Hidden** setting in the session.

The browser lists the folder again when you switch to a QCaret window or show
the browser. A folder lists its first 50,000 entries. A folder that cannot be
listed shows one row with the reason, such as `Access denied: My Documents`.
On Windows, `My Documents`, `Application Data` and the other compatibility
links in your profile cannot be listed, and show only with **Hidden** checked.

A symbolic link to another computer (a Windows network share, or a path under
`/net` on Linux and macOS) shows as a folder, even when it names a file:

- Listing the folder that holds the link does not connect to that computer.
- Expanding the link connects to it. If the link names a file or cannot be
  reached, it then shows one row with the reason.
- To open a file the link names, use **File > Open...**.
- Quick Open does not list files behind the link.
- A restored session leaves the link collapsed.

The excluded folders (`.git`, `.svn`, `.hg`, `target`, `node_modules` and
`build`) stay out of the browser, Quick Open and folder searches.
**Excluded folders** on the **Search and Workspace** tab of
**Tools > Preferences...** changes the list.

Hidden entries stay out of Quick Open, out of the browser unless **Hidden** is
checked, and out of a folder search unless **Hidden files** is checked in the
HyperSearch dialog.

### Manage files and folders

**Warning:** **Delete** is permanent. Deleted files and folders do not go to
the trash or recycle bin, and there is no undo.

Right-click a row for these commands; right-click empty space to act on the
shown folder itself.

| Command | Action |
|---|---|
| **New File**, **New Folder** | Ask a name and create the entry in the folder; a new file opens in a tab |
| **Rename** (`F2`) | Ask a new name in the same folder; open documents under it follow with their unsaved changes |
| **Delete** (`Delete`; macOS: `Delete` or `Fn+Delete`) | Ask first, naming what goes and how many files and folders a folder holds, then delete |
| **Copy Path** | Copy the path of each selected row, one per line |
| **Search in Folder** | Open HyperSearch on the folder and its subfolders, or on a file's folder |
| **Set as Workspace Folder** | Make the folder the workspace folder |

- A name must be a single file or folder name, and a name already in use is
  refused.
- A link is renamed or deleted as the link; its target stays.
- **Rename** and **Delete** are refused while a save or other file operation on
  the entry runs, or a change prompt about a file in it is open.
- Open documents under a deleted entry stay open, marked missing, and **Save**
  writes them again.
- A folder delete that fails partway stops and says what is left.
- **New File**, **New Folder**, **Set as Workspace Folder** and `Enter` act on
  the row clicked last. **Search in Folder** and **Rename** take one row.

### Open a file in its default application

Right-click a file and choose **Open in Default Application**. For more than 10
files, QCaret asks first. QCaret refuses a file the system would run, with a
notice:

| System | Refused |
|---|---|
| Windows | Programs, scripts, shortcuts, installers, app packages, disk images, themes and other types Windows runs, installs, mounts or applies, such as `.exe`, `.bat`, `.ps1`, `.jar`, `.lnk`, `.url`, `.msix`, `.iso` and `.theme`, and any extension listed in `PATHEXT` |
| Linux | A file with the execute permission |
| macOS | `.command`, `.terminal`, `.tool`, `.jar`, `.webloc`, `.inetloc` and `.fileloc` files, and a file with the execute permission |

Open such a file in QCaret instead.

### Find a file with Quick Open

![Quick Open with a typed query](images/guide/quick-open.png)

1. Select **File > Quick Open...** (`Ctrl+P`, macOS: `Cmd+P`).
2. Type letters of the file name. They match in order and need not be adjacent.
3. Press `Enter` to open the selected file.

Quick Open lists the open documents first, in bold, then the workspace files,
up to 200,000, then Recent Files. With nothing typed, it lists the open
documents and Recent Files.

- `name:line` or `name:line:column` opens the file at that position.
- `guide#setup` opens `guide.md` at that heading.
- `@total` goes to a definition in the current document, and `Shop@total` opens
  `Shop.java` at `total`.

**Window > Switch Document...** (`Ctrl+Shift+O`, macOS: `Cmd+Shift+O`) is the
same list over the open documents only.

## Save and print

### Save a document

**Caution:** On Windows, saving a file that has hard links replaces the file
and splits the link: the file's other names keep the old text.

| Command | Windows and Linux | macOS |
|---|---|---|
| **File > Save** | `Ctrl+S` | `Cmd+S` |
| **File > Save As...** | `Ctrl+Shift+S` | `Cmd+Shift+S` |
| **File > Save All** | none | `Cmd+Option+S` |

A save runs in the background while you keep editing, and `Esc` cancels it,
leaving the file as it was. QCaret writes a temporary file and moves it over the
target, keeping the file's permissions and group (on Windows, its access control
list), and follows a symbolic link.

- On Linux and macOS, POSIX access control lists and extended attributes are
  not kept.
- A file you have no write permission for is not saved, and a message says so.
- A file in a folder you cannot write to is written in place, and so is a file
  with hard links on Linux and macOS, which keeps its links. `Esc` does not stop
  an in-place write once it has begun, and one that fails, for example on a full
  disk, can leave the file partly written: keep the document open and save it
  again.
- **Save As...** onto a file open in another tab closes that tab, after asking
  when it has unsaved changes.
- When the network share or drive does not answer, press `Esc` and use **Save
  As...** to save to another folder. An exit that cannot save there in 5 seconds
  keeps the text, and the next start offers it in **Recover Unsaved Buffers**.

### Save a copy

**File > Save a Copy As...** writes the current text, unsaved changes included,
to another file and leaves the document as it was: same file, same unsaved
changes, same undo history.

- The copy is written as **Save** writes, in the document's encoding and line
  endings, with any trim and final newline from `.editorconfig`, and is added
  to Recent Files.
- Choosing the document's own file saves the document.
- `Esc` cancels a running copy. **File > Exit** waits for it, and a failed copy
  stops the exit. After 30 seconds, **Exit** names each copy still being
  written: **Quit** exits and can leave those files incomplete, **Wait** waits
  another 30 seconds.

### Print a document

**Note:** On Linux with GTK 4, the print dialog does not open. **Print...** and
**Print Selection...** ask for a PDF file name, proposing the document's name
with `.pdf`, and write one copy to it.

1. Select **File > Print...**, or **File > Print Selection...** while text is
   selected. Neither has a default key; to assign one, see
   [Change key bindings](#change-key-bindings).
2. In the system print dialog, choose the printer, copies and pages, and click
   **Print**.

The job prints the document as it stood when you chose the command, with the
file name and `Page N of M` at the top of each page, line numbers when
**View > Line Numbers** is on, and the Light theme's syntax colors on white, in
the editor's font at 10 points. Folded text is included, word wrap is ignored,
and a line wider than the page wraps. Progress and **Cancel** show above the
status bar while you keep editing. A window runs one print job at a time;
closing the window cancels it.

- **Print...** opens on the selection when text is selected. The Windows 11
  dialog has no selection choice; use **Print Selection...** there.
- **Print Selection...** prints only the selection on every platform, and a page
  range counts the selection's pages.
- On macOS, **Save as PDF** in the dialog proposes the document's name with
  `.pdf`.

## Markdown preview

### Switch between source and preview

A tab whose language is Markdown, detected from a `.md` or `.markdown` name or
chosen in **View > Syntax**, shows one of three modes:

| Mode | Shows |
|---|---|
| Source | The editor alone |
| Split | The editor with the preview on its right |
| Preview | The preview alone |

![A Markdown file in Split, the Basic renderer wrapping a table to the preview's width, and the Markdown buttons at the end of the toolbar](images/guide/markdown-basic.png)

To switch, click **Source**, **Split** or **Preview** at the end of the toolbar,
select them in **View > Markdown View**, or press `Ctrl+Shift+M` (macOS:
`Cmd+Shift+M`) to step from Source to Split to Preview and back.

A Markdown file opens in the mode set by **Markdown files open in** on the
**Appearance** tab of **Tools > Preferences...** (Split by default). Once you
pick a mode for a file, it opens in that mode from then on, and a session
restores each tab's mode.

The Markdown actions button after the mode buttons offers **Basic**,
**Browser**, **Sync Scrolling**, **Outline**, **Export as HTML** and
**Print Rendered Markdown**.

![The Markdown actions menu open below its toolbar button](images/guide/markdown-actions.png)

- The preview renders again 0.3 seconds after you stop typing. A document over
  1 MiB of text renders only when you click **Render** above the preview.
- **View > Markdown View > Sync Scrolling**, on by default, scrolls the editor
  and the preview together in Split.
- Find, Replace and HyperSearch act on the source. In Preview, the preview
  scrolls to each match, and the Basic renderer also selects the match's
  rendered text where it appears once in its block. The find bar keeps the
  focus, and closing it returns the focus to the preview. In Split, the match is
  selected in the editor, and the preview follows the editor's scrolling while
  **Sync Scrolling** is on.
- Preview text can be selected and copied. In the Basic preview, `Ctrl+A`
  (macOS: `Cmd+A`) selects all of it and `Ctrl+C` (macOS: `Cmd+C`) copies the
  selection; its context menu has **Copy** and **Select All**.

### Choose the preview renderer

Select **View > Markdown View > Basic** or **Browser**, or click the renderer
name in the status bar. The choice applies to every window.

| Renderer | Shows |
|---|---|
| Basic | QCaret's own view: headings, emphasis, lists and task lists, quotes, alerts, footnotes, tables fitted to the preview's width, code blocks with syntax colors, and local PNG, JPEG, GIF, BMP and TIFF images. An SVG, an image that does not decode and one too large for QCaret's memory show as a box with the file name, a remote image as its alt text and address |
| Browser | A web page in the system's browser control, styled like GitLab, with HTML in the document shown as written. JavaScript is off; local images are embedded, and a remote image shows as a link |

- An image on another computer does not load:
  - Windows: a `\\server\share` path on a share other than the document's.
  - Linux and macOS: a path under `/net/<host>` for another host than the
    document's.
- An image that is not a regular file, such as a device or a pipe, does not
  load either.
- An image of more than 134 megapixels, or one that would take the document's
  images past 268 megapixels, does not load in the Browser preview.
- In place of an image that does not load, the Browser preview shows the alt
  text, and the Basic preview the alt text and path or a box with the file name.
- A paragraph, heading or table cell with more than 1,000 `[` and `{`
  characters, or many thousands of `*`, `_` and `~` characters, shows as
  written, without links or formatting.
- In a very narrow preview, a table shows `Table too wide for this pane` until
  you widen the preview.
- With Browser in Split, scrolling the preview does not move the editor. The
  preview follows the editor, the Outline and find matches on Linux only.
- **Browser** is disabled on Linux with GTK 4, on Windows when QCaret cannot
  set up the browser's data folder, and for the rest of the run after the
  browser control fails to start or a page fails to load in time. Its tool
  tip gives the reason. A saved Browser choice then shows Basic with the notice
  `Browser preview unavailable; showing Basic`.

![The same file in Split with the Browser renderer](images/guide/markdown-browser.png)

### Follow links in the preview

Click a link in the preview:

- A link to a heading or footnote scrolls there. On macOS, it does nothing in
  the Browser preview.
- A local file, as a path relative to the document or a `file:` address, opens
  in QCaret; with `#heading`, at that heading.
- A file on another computer opens after the **Open Network File** prompt,
  which shows the full path. **Cancel** is the default for `Enter` and `Esc`.
  Opening the file connects to that computer with your sign-in. The prompt
  shows for:
  - Windows: a `\\server\share` path on a share other than the document's.
  - Linux and macOS: a path under `/net/<host>` for another host than the
    document's.
  - A symbolic link that leads to another computer, with the path on that
    computer.
  - The Browser preview only: also a file on the document's own share or `/net`
    host.
- On Windows, a link to a device name such as `CON` does nothing.
- An `http`, `https`, `mailto` or `ftp` address opens in the system browser
  after a prompt that shows the full address. **Cancel** is the default for
  `Enter` and `Esc`. In the Basic preview, an address that contains a space or
  a control character does nothing; the Browser preview asks, with a space shown
  as `%20`.
- A link with any other scheme does nothing. Nothing loads without a click.
- The Browser preview never opens a window of its own: a link that asks for a new
  window is followed as any other link.
- The Browser preview's right-click menu is the browser control's own. Its
  commands to save or download a link connect to the address at once, without the
  prompt.

### Navigate with the Outline

**View > Markdown View > Outline** shows the selected Markdown tab's headings as
a tree right of the editor, in any mode.

- Click a heading to move the caret there and put it at the top of the editor
  and the preview. `Enter` or a double click also returns the focus to the
  editor, or to the preview in Preview.
- The arrow keys and typing a heading's first letters move the selection
  without moving the caret, and the selection follows the caret.
- The Outline lists nothing for a document over 1 MiB of text. On a tab that is
  not Markdown it hides, and it returns at the next Markdown tab.

### Zoom the preview

The preview has its own zoom. When the preview had the focus last, `Ctrl+=`,
`Ctrl+-` and `Ctrl+0` (macOS: `Cmd+=`, `Cmd+-`, `Cmd+0`), the toolbar's zoom
buttons and **View > Zoom In**, **Zoom Out** and **Reset Zoom** act on the
preview. `Ctrl`+wheel (macOS: `Cmd`+wheel) over the preview zooms it whatever
has the focus.

Each step is 10 percent, from 50 to 300 percent, and every window's previews
follow. Images keep their size, and printing and export do not zoom.

### Export a Markdown file as HTML

Select **File > Export as HTML...** and choose the file. QCaret writes the
selected Markdown tab, unsaved edits included, as one HTML file in the Light
theme that opens without QCaret or a network.

- Local PNG, JPEG, GIF, BMP, WebP, SVG and TIFF images are embedded. An image
  over 16 MiB, one that would take the embedded images past 64 MiB, or one the
  preview does not load (see
  [Choose the preview renderer](#choose-the-preview-renderer)) shows as its alt
  text.
- An image whose network share or drive does not answer also shows as its alt
  text, and a message says that images are missing. Export again once the share
  answers.
- Remote images become links, and links stay as written.
- Choosing the document's own file writes nothing and says so.

### Print rendered Markdown

**File > Print Rendered Markdown...**, enabled on a Markdown tab, prints the
document as the Basic preview draws it, in the Light theme's colors on white,
in any mode. It opens the same dialog as **File > Print...** (on Linux with
GTK 4, it asks for a PDF file name) and prints the whole document; a page range
applies, a selection does not.

- Each page has the file name and `Page N of M` at the top.
- A table row, code line or image never splits across pages, a heading does not
  end a page, and a table continued on a new page repeats its header row.
- A table wider than the page has its columns narrowed to fit.
- An image that would take the document's image files past 64 MiB, or whose
  network share or drive does not answer, prints as a placeholder, and a message
  says that images are missing. An image too large for QCaret's memory also
  prints as a placeholder.

## Hex view

### Show the bytes of a document

**View > Hex View** shows a tab's bytes in one of three modes:

| Mode | Shows |
|---|---|
| Text | The editor alone |
| Split | The editor with the hex pane on its right |
| Hex | The hex pane alone |

`Ctrl+Shift+X` (macOS: `Cmd+Shift+X`), or **View > Hex View > Cycle Hex View**,
steps from Text to Split to Hex and back.

![A file in Split with the hex pane right of the editor and a selection in both](images/guide/hex-pane.png)

Each row shows its offset in hex, the bytes as two hex digits each, and the same
bytes as text, where a byte outside printable ASCII shows as a dimmed `.`. The
hex pane does not edit bytes.

- The pane shows the bytes **Save** would write: the text in the document's
  encoding, with any byte order mark, unsaved edits included. After an edit the
  rows dim until they update, 0.3 seconds after you stop typing.
- A character the encoding cannot hold shows its replacement bytes in red,
  because **Save** refuses it.
- In Split and Hex, the selection follows the editor's main caret in both
  directions.
- A tab shows the hex pane or the Markdown preview, not both: Split or Hex
  switches a Markdown tab to Source.
- Once you pick a mode for a file, it opens in that mode from then on, and a
  session restores each tab's mode.

**Bytes per row in hex views** on the **Appearance** tab of
**Tools > Preferences...** sets 8, 16 or 32 bytes per row (16 by default).

### Open a file in the Hex Viewer

**File > Open Bytes in Hex Viewer...**, or **Open in Hex Viewer** in the
workspace browser, opens a window with a file's bytes as they are on disk. The
Hex Viewer reads only the part on screen, so a file of any size opens at once.

![A Hex Viewer window over a binary file](images/guide/hex-viewer.png)

- When the file changes on disk, a bar with **Reload** shows.
- A session does not reopen Hex Viewer windows.
- On macOS, while a Hex Viewer is the front window, the menu bar's **Copy**,
  **Select All**, **Find...**, **Replace...**, **Find Next**,
  **Find Previous**, **Go to Line...** and **Close** act on it.

### Hex view keys and commands

These work in a hex pane and a Hex Viewer:

| Windows and Linux | macOS | Action |
|---|---|---|
| Arrow keys, `PgUp`, `PgDn`, `Home`, `End` | The same | Move the caret; with `Shift`, select |
| `Ctrl+Home`, `Ctrl+End` | `Cmd+Up`, `Cmd+Down` | Go to the first or last byte |
| `Tab` | `Tab` | Move between the hex and text columns |
| `Ctrl+C` | `Cmd+C` | Copy the selection from the caret's column: hex pairs such as `4D 5A 90 00`, or text |
| `Ctrl+G` | `Cmd+L` | Go to Offset: a decimal offset, `0x` and hex digits, or `+n` or `-n` bytes from the caret |
| `Ctrl+F` | `Cmd+F` | Open the find bar below the rows |

- Click a byte to put the caret on it; drag or `Shift`+click to select.
- The right-click menu adds **Copy as Hex**, **Copy as Text** and
  **Copy Offset**, which copies the selection's first offset, or the caret's. A
  hex pane's text is the document's characters; a Hex Viewer's is one
  ISO-8859-1 character per byte. A selection over 16 MiB is not copied.
- In the find bar, with **Hex bytes** selected, the pattern is hex pairs with
  `??` for any byte, such as `4D 5A ?? 00`; otherwise it is text in the view's
  encoding. `Enter` and **Next** find forward, `Shift+Enter` and **Previous**
  backward, and `F3` and `Shift+F3` repeat, continuing from the other end.
  `Esc` stops a long search and closes the bar.
- The status line shows the caret's offset and the size, each in hex and
  decimal, and the selection's length.

## Compare files

- **View > Compare > Compare Documents...** compares the selected document with
  another open one.
- **View > Compare > Compare with File on Disk** compares it with its file, as
  does **Compare** in a change prompt.
- `qcaret --diff <a> <b>` compares two files from the command line.

![The comparison window](images/guide/compare.png)

The comparison is a read-only window with the two sides scrolling together.
`F7` and `Shift+F7` step through the differences, and `Esc` closes it.

- A side over 100,000 lines or 16 MiB of text is not compared, and a notice
  says so.
- Past 1,000 added and removed lines, the rest of a comparison shows as
  removed, then added.
- A line over 10,000 characters shows cut, with a notice.

## Checksums

### Generate a checksum

The **Tools** menu has a submenu for each of **MD5**, **SHA-1**, **SHA-256** and
**SHA-512**. MD5 and SHA-1 detect accidental changes only; use SHA-256 or
SHA-512 where someone could alter a file on purpose. An algorithm the Java
runtime does not offer shows disabled, with the reason in its tool tip.

| Command | Result |
|---|---|
| **Generate...** | The hash of the text you type, encoded in UTF-8, with **Copy** |
| **Generate from Files...** | A list of the hashes of the files you choose, in the `sha256sum` format (`<hash>  <name>`), with progress and **Cancel**. **Copy** and **Save As...** take the list |
| **Generate from Selection into Clipboard** | The hash of the selected text as the document saves it: its encoding, no byte order mark, its line breaks. Several selections join with the document's line ending. The notice shows the encoding, line ending and hash |

Files from several folders are named by their path below the common folder,
such as `a/x.txt`. Save the list in that common folder so that
**Verify Checksums** can check it.

### Verify a checksum list

1. Optional: open the checksum list in QCaret and select its tab.
2. Select **Tools > Verify Checksums...**. QCaret checks the list as the
   selected tab shows it, with any unsaved changes. The list of an untitled
   document is checked only once the document is saved.
3. To check another list, click **Choose List...**.

Each file shows `OK`, `FAILED`, `MISSING` or `unreadable` with the reason, and
the totals end the list. Lines that are not checksum lines are listed.

- A line can use `*` before the name. Names are relative to the list's folder;
  an absolute name on a local drive is checked where it points.
- A file behind a folder you cannot open is unreadable, not missing.
- Verify opens only regular files. A folder, pipe or device is unreadable.
- On Windows, a device name (`CON`, `\\.\`, `\\?\`) is unreadable, and so is a
  network name (`\\server\share\...`) unless the list is on that share.

## Macros

### Record and play a macro

1. Select **Macros > Record Macro** (`Ctrl+Shift+R`, macOS: `Cmd+Shift+R`). The
   status bar shows `Recording macro`.
2. Edit the text.
3. Select **Macros > Record Macro** again to stop.
4. Select **Macros > Play Recorded Macro** (`Ctrl+Shift+E`, macOS:
   `Cmd+Shift+E`) to play it once in the selected tab.

![The Macros menu with three saved macros](images/guide/macros-menu.png)

The recording stays until the next recording or until QCaret exits. A run is one
undo step: one **Undo** restores the text and selections from before it, unless
the macro recorded **Undo** or **Redo**.

While a macro runs, its document takes no typing, the window runs only view and
help commands, and `Esc` stops the run. The status bar shows the iteration, such as
`Macro 12 of 50`. A run never wraps a find. It stops at a step that cannot run:
a disabled command, a find with no match, or a command that fails. The notice
names the iteration and the step, and the steps before it stay done.

### Run a macro many times

Select **Macros > Run Multiple Times...**, choose the recorded macro or a saved
one under **Macro**, and enter 1 to 999,999 under **Run this many times**, or
select **Run to the end of the document**.
A run to the end stops when a find finds no match, at the end of the document,
or after a run that did not move the caret closer to the end.

### Save and manage macros

1. Select **Macros > Save Recorded Macro...**.
2. Enter a name: 1 to 64 letters, digits, spaces, `-` and `_`, with no space at
   either end. Names ignore case, and a Windows device name such as `CON` is
   refused.
3. Optional: click the **Key** field and press a key. The key needs `Ctrl`,
   `Alt` or `Cmd`; on Windows and Linux it cannot hold both `Ctrl` and `Alt`;
   and no command or other macro can hold it.
4. Click **OK**.

Saved macros are listed after the separator in the **Macros** menu, with their
keys, and in the Command Palette as `Macros: name`. A macro's key works anywhere
in the window and is listed in **Help > Keyboard Shortcuts**.

**Macros > Manage Macros...** lists the saved macros. Select one to fill its
**Name** and **Key**:

- **Rename** gives it the name typed.
- **Set Key** gives it the key shown; **Clear**, then **Set Key**, removes it.
- **Run** closes the dialog and plays the macro.
- **Delete** asks, then deletes the macro's file.

A file QCaret cannot read shows the reason under **Problem** and is left out of
the Macros menu.

![Manage Macros with a readable macro selected and an unreadable file](images/guide/manage-macros.png)

### What a macro records

A macro records commands, typed text, finds and replaces, and the answers you
gave **Go to Line**, **Tab Width > Other**, **Insert Date and Time** and
**Insert Number Sequence**. It records commands, not keys, so a command chosen
from a menu, a key or the Command Palette replays the same.

These run but are not recorded, and the status bar names each one:

- Mouse clicks, drags, drops and middle-click paste in the text.
- Switching tabs or windows, **Go Back**, **Go Forward**, Quick Open,
  **Go to Symbol** and **Switch Document**.
- **Edit Bookmark Comment** and **Bookmarks List**.
- File commands, printing, **Export as HTML**, Compare, HyperSearch and its
  results, checksums, **Read-Only**, encodings, Preferences and the Macros
  menu's commands.

View and Help commands, such as zoom, theme, word wrap and split, are not
recorded and show no notice. **Paste** pastes the clipboard as it is when the
macro runs, and **Insert Date and Time** inserts the time of the run. The result
also depends on the settings that shape typing: auto-close, the language's
indent rules, tab width, **Indent with Spaces**, folds and the word wrap width.

### Macro files

Each saved macro is a UTF-8 text file, `<name>.qcmacro`, in the `macros` folder
of the [settings folder](#settings-folder). You can write or change one in any
editor; **Manage Macros...** reads the folder again each time it opens. Setting
a key in **Manage Macros...** rewrites the file and drops its comment lines.

```text
qcaret-macro 1
# Quote the line and move to the next.
key Mod+Shift+1
command LINE_START
type "> "
command CARET_DOWN
```

The first line is `qcaret-macro 1`, then one step per line. Lines starting with
`#` and blank lines are skipped. Text is in double quotes with JSON escapes such
as `\"`, `\\`, `\n` and `\t`. A file holds at most 1 MiB. A line QCaret cannot
read makes the whole file unreadable, and **Manage Macros...** shows the line's
number.

| Line | Step |
|---|---|
| `key Mod+Shift+1` | The macro's key, once; `Mod` is `Ctrl`, or `Cmd` on macOS |
| `command CARET_DOWN` | A command, by its internal name. To find a name, record the command, save the macro and open its file |
| `type "text"` | Typed text; auto-close and indent act as when typed |
| `insert "text"` | Text an input method committed |
| `complete "word"` | A word chosen from the completion list |
| `find "text" forward case=on word=off regex=off` | A find: `forward`, `backward`, or `incremental` (forward from the selection's start) |
| `replace "find" "with" case=off word=off regex=off` | Replace; `replace-all` for Replace All |
| `go-to-line 120`, `go-to-line 120:5` | Go to Line, with a column after `:` |
| `tab-width 6` | Tab Width > Other, 1 to 16 |
| `date-time "yyyy-MM-dd"` | Insert Date and Time with a format |
| `number-sequence start=1 step=1 pad=3 base=decimal` | Insert Number Sequence; `pad` is the zero-padded width, `base` is `decimal`, `hexUpper` or `hexLower` |

## Syntax highlighting

QCaret highlights 35 languages and 12 file formats:

| Kind | Grammars |
|---|---|
| Languages | Plain Text, Java, XML, HTML (with embedded JavaScript and CSS), JSON, YAML, SQL, Python, JavaScript, TypeScript, C, C++, Shell Script, PowerShell, Windows Batch, Properties, INI, CSS, Markdown, Go, Rust, C#, Kotlin, Ruby, PHP, Perl, Lua, Groovy, Scala, Swift, Dart, R, Haskell, Objective-C, VB.NET |
| File formats | Dockerfile, Makefile, CMake, TOML, diff and patch, CSV and TSV (one color per column), log files (levels, timestamps, stack traces), HCL and Terraform, Protocol Buffers, GraphQL, nginx configuration |

### Choose a language

QCaret picks the language from the file name, its extension or its first line
(a shebang, `<?xml`, `<!DOCTYPE html>`). To choose another one for the
document, select **View > Syntax** or click the language in the status bar, then
choose from the last five chosen or a category submenu.

A line over 10,000 characters shows without colors. **Longest line with syntax
colors** on the **Editor** tab of **Tools > Preferences...** changes that limit.

### Add a user grammar

1. Write the grammar as an XML file. The format is in
   `qcaret-core/docs/grammars.md` in the QCaret source repository.
2. Put the file in the `grammars` folder of the
   [settings folder](#settings-folder).
3. Select **View > Syntax > Reload Grammars**, or restart QCaret.

A grammar with a built-in grammar's id replaces it, and its `category`
attribute picks its Syntax submenu (**User** without one). An invalid file is
skipped with a notice.

## Files changed by another program

QCaret checks each open file every 5 seconds and when a window activates. On
Windows and Linux, a change in the file's folder also starts a check at once.

| The file on disk | Without unsaved changes | With unsaved changes |
|---|---|---|
| Changed | Reloads | Asks: **Keep Mine**, **Reload** or **Compare** |
| Deleted | Stays open, unsaved, marked missing | The same |
| Back with the same bytes | The mark clears | The mark clears |

- A reload is one undo step and keeps each view's caret line and column. It
  reads the file as an open does, so a new encoding shows; an encoding chosen
  with **Reopen with Encoding** stays.
- When the change does not fit in memory or the file cannot be read as text,
  the tab keeps its text and a notice shows once per change.
- **Keep Mine** makes the next save ask. A save that finds the file changed
  asks: **Overwrite**, **Reload**, **Compare** or **Cancel**.

The **Files** tab of **Tools > Preferences...** sets
**Seconds between checks of open files**, and clearing
**Reload a changed file without asking when the buffer has no unsaved changes**
makes every change ask.

## Sessions and recovery

### Session restore

QCaret restores the last session at start: every window open when QCaret
ended, at its position, with its tabs, carets, scroll, splits, folds,
bookmarks, read-only state, view options, workspace folder and docks. Search
results return as requests; click **Rerun** to fill them. A file that does not
open is skipped and named in a status bar notice and in **Help > Show Log**. A
file that was deleted leaves the session. Any other, such as one on a drive that
is not connected, stays in it with its bookmarks, and the next start tries again.
**File > Forget Unreachable Files...** removes such files from the session. When
more than 128 files do not answer, QCaret does not try the other files in their
folders: they stay in the session, and you can open them yourself.

- A window you close before the last one is not restored. To bring every
  window back, quit with **File > Exit** (macOS: **Quit** in the QCaret menu)
  while they are open.
- A closed file keeps its caret, tab settings, encoding and language for when it
  opens again.
- Files named at the start, by the command line, a double-click in the file
  manager, **Open With** or a drop on the Dock icon, open after the restore in
  the first window.
- A start with `--diff`, `-m` or `--no-session`, or while another QCaret owns
  the session, restores none.
- The session holds at most 32 windows and 256 tabs. Past a limit, the first
  save in a run names what was left out. Unsaved text past a limit is offered at
  the next start in **Recover Unsaved Buffers**.

To start without the session, clear **Restore the session at start** on the
**Files** tab of **Tools > Preferences...**. A start then opens one window,
Recent Files and file positions are kept, and `qcaret --session` restores the
previous run's windows.

### Recover unsaved changes after a crash

While a document has unsaved changes, QCaret writes it to the `recovery` folder
of the settings folder every 30 seconds. After a crash, the next start opens
**Recover Unsaved Buffers**, which lists those buffers with the state of each
original file. It also lists unsaved text of the last session that no tab could
open:

- **Restore** opens the buffer with its unsaved changes and leaves the original
  file alone. When the original changed, cannot be read, or its drive does not
  answer, the next save asks first. **Not checked** means that the original is on
  a network share or no plain file; QCaret reads it only after you choose
  **Restore**.
- **Discard** deletes the recovery file.
- **Later** keeps it for the next start.

A recovery file that cannot be read is listed as damaged and kept. Recovery
files are kept for 30 days after the dialog first lists them. The **Files** tab of **Tools > Preferences...** sets
**Write recovery files every (seconds)** and
**Keep recovery files for (days)**.

### Quit without asking

**Quit without asking; restore unsaved and untitled buffers at the next start**,
on the **Files** tab of **Tools > Preferences...**, is on by default with the
per-user settings folder and off in a portable copy or with `--settings`.

With it on:

- **File > Exit** asks nothing, and the next start restores unsaved and untitled
  buffers.
- Closing one of several windows moves its unsaved tabs to another window.
- An exit during a session restore keeps the tabs that have not opened yet, with
  their unsaved changes, for the next start.

This applies only to the QCaret that owns the session. A start with `--diff`,
`-m` or `--no-session`, or while another QCaret owns the session, asks about
each unsaved document at exit.

### After an internal error

When QCaret closes on an internal error, it asks nothing and keeps every unsaved
buffer for the recovery list. It writes the error to
`logs/crash-<time>-<pid>.log` in the settings folder, keeping the newest 10
such files, and a message box names the error and the file.

The next start shows a status bar notice naming the file, and opens one window
without the session's windows and tabs. Files named on the command line still
open, and **Recover Unsaved Buffers** offers the unsaved buffers. Settings,
Recent Files and file positions are kept. To report the error, see
[Report an issue](#report-an-issue).

That start keeps the earlier session, if it has tabs, with its windows, tabs and
bookmarks, as `logs/session-<time>-<pid>.conf` in the settings folder, and a
notice names the file. QCaret keeps the newest 10, and **Clear History** in
Preferences deletes them.

If QCaret cannot write that file, a notice says so, and QCaret does not save the
windows, tabs and Recent Files of this run. When you exit, it asks about each
unsaved document, and the next start restores the earlier session.

**Warning:** Before you go back to the earlier session, save every document, the
recovered ones too. Going back drops the session that QCaret saves when it
quits, and the text that was unsaved then is lost.

To go back to the earlier session:

1. In **Recover Unsaved Buffers**, click **Restore** for each buffer you want to
   keep.
2. Save every unsaved document.
3. Quit QCaret. Otherwise it saves its own windows over the session.
4. Copy the file over `qcaret_session.conf` in the settings folder.
5. Start QCaret.

## Customize QCaret

### Change preferences

1. Select **Tools > Preferences...** (`Ctrl+,`; macOS: **QCaret > Preferences...**,
   `Cmd+,`).
2. Select a tab. `Ctrl+PgDn` and `Ctrl+PgUp` from a field select the next and
   previous tab.
3. Change the settings and click **OK** or **Apply**.

![Preferences on the Editor tab](images/guide/preferences.png)

Every setting applies to the running windows without a restart.
**Restore Defaults** fills every tab with the default values; nothing changes
until **OK** or **Apply**.

| Tab | Setting | Default | Effect |
|---|---|---|---|
| Editor | Word characters before completion opens | 0 (never) | Word completion opens after this many typed word characters, 0 to 20 |
| Editor | Auto-close brackets and quotes | On | Typing an opening bracket or quote inserts its closer |
| Editor | Longest line with syntax colors (characters) | 10,000 | A longer line shows without syntax colors, 1,000 to 1,000,000 |
| Editor | Tab width for new documents | 4 | Columns per tab stop of a document without saved settings, 1 to 16 |
| Editor | Indent new documents with spaces | Off | Such a document indents with spaces |
| Editor | Right margin column | 80 | The right margin line and the widest line Wrap Paragraph makes, 1 to 1,000 |
| Editor | Date and time format | `yyyy-MM-dd HH:mm` | The first format of Insert Date and Time |
| Editor | Use .editorconfig files, Use vim and Emacs modelines | On | [Per-file settings](#per-file-settings) |
| Editor | Format only strict JSON, without comments | Off | A JSON comment is an error |
| Editor | Line ending for new documents | LF | LF, CRLF, or Platform (CRLF on Windows, else LF) |
| Editor | Encoding for new documents | UTF-8 | Also for a missing file opened by name and an empty file |
| Editor | Editor colors | Follow theme | [Choose editor colors](#choose-editor-colors) |
| View | New windows start with: Word wrap, Whitespace marks, Line ending marks, Workspace browser | Off | What a window not restored from the session starts with. The View menu items, and **Hide Browser** for the browser, also set these |
| View | New windows start with: Overview strip, Line numbers | On | As above |
| View | Every window shows: Toolbar | On | As the View menu item |
| View | Every window shows: Right margin, Indent guides, Modified line marks, Memory indicator | Off | As the View menu items |
| Files | Seconds between checks of open files | 5 | 1 to 3,600 |
| Files | Reload a changed file without asking when the buffer has no unsaved changes | On | [Files changed by another program](#files-changed-by-another-program) |
| Files | Write recovery files every (seconds), Keep recovery files for (days) | 30, 30 | 5 to 600 seconds; 1 to 365 days |
| Files | Quit without asking; restore unsaved and untitled buffers at the next start | On per user; Off in a portable copy or with `--settings` | [Quit without asking](#quit-without-asking) |
| Files | Restore the session at start | On | [Session restore](#session-restore) |
| Files | Close the window with its last tab | Off | Closing the last tab, or moving it to another window, closes the window; in the last window, QCaret quits |
| Files | After closing the shown tab, show the last used tab | Off | Closing the shown tab shows the tab used before it |
| Search and Workspace | Longest line searched (characters) | 1,000,000 | HyperSearch and replace skip and count a longer line, 10,000 to 100,000,000 |
| Search and Workspace | Days a replace run's backups are kept | 7 | 1 to 365 |
| Search and Workspace | Excluded folders | `.git;.svn;.hg;target;node_modules;build` | The workspace browser, Quick Open and folder searches skip them |
| Search and Workspace | Default workspace folder | None | The workspace folder of a window not restored from the session |
| Appearance | Theme | Light | Light, Dark or System |
| Appearance | Editor font size, Editor font | Platform default | 4 to 72 points; [Change the editor font](#change-the-editor-font) |
| Appearance | Markdown preview | Basic | Basic or Browser |
| Appearance | Sync Markdown scrolling in Split | On | A scroll of the editor or the preview scrolls the other |
| Appearance | Markdown files open in | Split | Source, Split or Preview, for a Markdown file without a remembered mode |
| Appearance | Bytes per row in hex views | 16 | 8, 16 or 32 |
| Shortcuts | The command list | Built-in keys | [Change key bindings](#change-key-bindings) |

**Clear History** removes the saved search texts, replacements, folders and
masks, the searches kept in the session, and the session copies that QCaret
keeps [after an internal error](#after-an-internal-error). It keeps the folders
that the file dialogs start in. When another QCaret window owns the session, its
saved searches stay and a notice says so: close that window, then click
**Clear History** again.

When `qcaret.conf` cannot be read, Preferences keeps the running settings and a
notice says so. The next save first copies the file to `qcaret.conf.invalid`.

### Change key bindings

1. Select **Tools > Preferences...**, then the **Shortcuts** tab.
2. Select a command. The filter narrows the list.
3. Click the key field and press the key. While the field has the focus it
   takes every key, including a menu key such as `Ctrl+S`.
4. Click **Add**. **Clear**, **Remove**, **Default Keys** and
   **Restore All Defaults** change or reset the keys.
5. Click **OK** or **Apply**.

**Add** refuses a key that types text, or that another command or a saved macro
holds, and names the holder. A command holds at most eight keys. A changed
command reads `(changed)`. A saved macro's key is set in
**Macros > Manage Macros...**.

### Change the theme

Select **View > Theme**, then **Light**, **Dark** or **System**. Every window
changes at once.

| System | Theme |
|---|---|
| Windows | System follows a change of the Windows setting. The title bar, menu bar, controls and dialogs turn dark. Each window is rebuilt for the new theme, keeping its tabs, unsaved text and running searches; Statistics, Checksums, Generate and Tip of the Day windows close |
| Linux | Native controls turn dark only when the GTK theme has a dark variant; QCaret's own views change either way. System takes the desktop setting at start, and a change applies at the next start |
| macOS | Windows, dialogs and controls change at once, and System follows a change of the macOS setting. Menus follow the macOS setting |

A window with an open dialog or menu finishes the change once it closes.

### Change the editor font

On the **Appearance** tab of **Tools > Preferences...**, choose
**Editor font (monospace)** and **Editor font size**. The list shows the
installed monospace families.

- Only TrueType and OpenType fonts in the system and user font folders are
  listed. Proportional fonts are not offered.
- The font applies to every editor, comparison windows, the replace preview and
  the log and license windows.
- If the chosen family is uninstalled, QCaret logs a warning and uses the
  platform's font until the family returns.

**View > Zoom In** (`Ctrl+=`, macOS: `Cmd+=`), **Zoom Out** (`Ctrl+-`, macOS:
`Cmd+-`) and `Ctrl`+wheel (macOS: `Cmd`+wheel) change the editor's size.
**Reset Zoom** (`Ctrl+0`, macOS: `Cmd+0`) returns to the Preferences size, and
a new size or font in Preferences ends the zoom.

### Choose editor colors

![The Editor colors list](images/guide/editor-colors.png)

**Editor colors** on the **Editor** tab of **Tools > Preferences...** colors the
editors, the tab row, comparison windows and the replace preview. Menus, docks,
dialogs and title bars follow **View > Theme**. A choice applies at once.

| Choice | Colors |
|---|---|
| Follow theme (default) | Light or Dark, following **View > Theme** |
| Light, Dark | Navy text on white; light text on navy |
| Sandstone, Nightwater | Muted accents on warm cream; the same accents on deep teal |
| Garden Light, Garden Dark | Clear accents on light gray; bright accents on charcoal |
| Legal Pad | Black on light yellow |
| Paper | Black on white |
| Midnight | White on black |
| Phosphor | Green on black |
| Graphite | Gray on black |
| Your theme files | See [Create a theme file](#create-a-theme-file) |

Every scheme keeps syntax colors and line numbers at a contrast ratio of at
least 4.5 to 1.

### Create a theme file

A theme file changes colors of Light or Dark.

1. Create a file named `<name>.theme` in the `themes` folder of the
   [settings folder](#settings-folder). A name holds letters, digits, `.`, `_`
   and `-`, and the file is at most 64 KiB. A file named like a scheme, such as
   `paper.theme`, is not listed.
2. Add one line per color, `light.<color> = #RRGGBB` or
   `dark.<color> = #RRGGBB`:

   ```text
   # Harbor. A line starting with # is a comment.
   light.background = #FDFBF5
   light.currentLine = #F3EFE3
   light.token.keyword = #7A3E9D
   light.token.comment = #6B7B5E
   dark.background = #10202E
   dark.gutter = #0C1924
   dark.token.string = #E6C07B
   ```

3. Select the file under **Editor colors**. After later edits to the file,
   click **Apply**.

The `light.` lines apply while the theme is light and the `dark.` lines while it
is dark. A color left out keeps its built-in value. A value that is not
`#RRGGBB` logs one warning and keeps the built-in value; an unknown key is
ignored. A theme file sets colors only: bold, italic and underline stay as built
in.

| Color | Paints |
|---|---|
| `text`, `background` | Plain text and the view behind it |
| `selection`, `selectionText` | Selected text's background and text |
| `currentLine` | The caret line's background |
| `lineNumbers`, `gutter` | Line numbers and the gutter; `gutter` also colors the tab row |
| `caret`, `whitespace` | Carets and whitespace marks |
| `findMatch`, `occurrence`, `bracket` | Backgrounds of a find match, the word at the caret, a matching bracket |
| `tabText` | The hidden-tab count beside the tab list button |
| `overviewFind`, `overviewSearch` | Overview strip marks of a find match and a HyperSearch match |
| `bookmarkComment` | The gutter mark of a bookmark with a comment |
| `diffRemoved`, `diffAdded`, `diffChanged` | Comparison window line backgrounds |
| `rightMargin` | The right margin line |
| `indentGuide` | Indent guides |
| `lineAdded`, `lineChanged`, `lineRemoved` | Modified-line marks of an added line, a changed line and removed lines |
| `token.<role>` | Syntax colors; the role is `comment`, `string`, `escape`, `keyword`, `keyword2`, `type`, `number`, `constant`, `operator`, `delimiter`, `function`, `preprocessor`, `tag`, `attribute`, `heading`, `emphasis`, `link` or `invalid` |

## Settings folder

### Find the settings folder

Select **Help > Open Settings Folder** to open it in the file manager.
**Help > About QCaret** also names it. QCaret uses the first of these that
applies:

| Mode | When | Settings folder |
|---|---|---|
| Explicit | QCaret started with `--settings <dir>` | `<dir>` |
| Portable | `portable.txt` or `qcaret.conf` is in the QCaret folder, the parent of `lib` | The QCaret folder |
| Portable (Linux) | `portable.txt` or `qcaret.conf` is in `bin`, beside the `qcaret` script, and in neither place in the QCaret folder | `bin` |
| Per user | Otherwise | Windows: `%APPDATA%\QCaret`. Linux: `$XDG_CONFIG_HOME/qcaret`, by default `~/.config/qcaret`. macOS: `~/Library/Application Support/QCaret` |

Either file selects portable mode whatever it holds, so an empty `qcaret.conf`
does too. On macOS the app bundle is signed and cannot hold settings; use
`--settings` for a portable setup.

### Files in the settings folder

| File or folder | Contents |
|---|---|
| `qcaret.conf` | Settings, written the first time a setting is saved |
| `qcaret_session.conf` | The session: windows, tabs, docks and Recent Files |
| `recovery` | Recovery files of unsaved buffers ([Recover unsaved changes after a crash](#recover-unsaved-changes-after-a-crash)) |
| `snapshot` | Unsaved buffers kept at exit when Quit without asking is on |
| `logs` | Debug log files, crash files and session copies ([Logs and troubleshooting](#logs-and-troubleshooting)) |
| `macros` | [Macro files](#macro-files) |
| `themes` | Theme files ([Create a theme file](#create-a-theme-file)) |
| `grammars` | User grammars ([Add a user grammar](#add-a-user-grammar)) |
| `replace-backups` | Original files a replace across files rewrote ([Undo a replace across files](#undo-a-replace-across-files)) |
| `cache` | Files QCaret recreates, such as the copy of this guide for the web browser |

To back up your settings, copy `qcaret.conf`, `macros`, `themes` and
`grammars`. QCaret also keeps lock files in the folder; do not delete them while
QCaret runs.

### Fix a settings folder that QCaret refuses

QCaret expects a settings folder that your account owns and no other account
can write to. When the check refuses the folder:

- The per-user folder: QCaret does not start, and prints `qcaret: <reason>`
  naming the account that owns the folder or who can write to it. Started
  from a shortcut, the app menu, a file manager or `qcaret.cmd`, QCaret also
  shows the reason in a message, unless the `CI` environment variable is set.
- A portable copy's folder or a `--settings` folder: QCaret starts and logs a
  warning with the same reason.

To fix the folder, find the reason in the table and start QCaret again:

| Reason | Linux and macOS | Windows |
|---|---|---|
| Another account can write to the folder (`<who> can write <folder>`) | Run `chmod go-w <folder>` | Open the folder's **Properties > Security** and remove write permission for every account other than yours, `SYSTEM` and `Administrators` |
| Another account owns the folder (`<folder> belongs to another account, <account>`) | Use a folder of your own: start QCaret with `--settings <folder>` | Use a folder of your own: start QCaret with `--settings <folder>` |

On Linux and macOS, the check has two limits:

- A group named like your account counts as yours: Ubuntu and other systems
  give each account such a group, and folders you create there are writable by
  it. QCaret trusts the group by its name and does not check who belongs to it.
- The check reads the folder's owner and permission bits, not its access
  control lists (ACLs), so it can miss an account that an ACL lets write to the
  folder. To see them, run `getfacl <folder>` on Linux or `ls -led <folder>` on
  macOS.

QCaret also checks the folders above the settings folder. When another account
can rename or replace one of them, QCaret starts with any kind of settings
folder and logs a warning naming that folder and the account.

- A folder passes when your account or the administrator (root on Linux and
  macOS; `SYSTEM`, `Administrators` or `TrustedInstaller` on Windows) owns it
  and no other account can rename what it holds. A shared folder with the
  sticky bit set, such as `/tmp`, also passes when your account or the
  administrator owns that folder and the next one on the path.
- A link passes when your account or the administrator owns it.
- The warning names only the first folder that fails, counting from the top, so
  fixing it can bring up a warning for the next one.
- To clear the warning, have the folder's owner remove write permission for
  other accounts, or move the settings folder to a folder of your own.

QCaret also checks the folders inside the settings folder, such as `macros`,
`themes`, `grammars` and `recovery`. When another account owns one or can write
to it, QCaret writes nothing there, reads no macros, themes or grammars from
it, and logs a warning or shows a message naming the reason. The folders inside
a settings folder that QCaret uses with a warning, about the folder itself or a
folder above it, have no such check.

A file in the settings folder can be a symbolic link, such as a `qcaret.conf`
kept in a dotfiles folder. QCaret reads and saves through the link only when
your account owns the link and no other account can write to the folder that
holds it or the folder it points into. Otherwise QCaret logs a warning and does
not read or save that file.

### Move a portable installation

Close QCaret, then move or copy the QCaret folder. A portable copy saves paths
inside its folder relative to it, so open tabs, Recent Files, workspace and
browser folders, favorites and HyperSearch folders follow the move. A path
outside the folder is saved in full. Recovery files and replace backups keep
full paths, so after a move a recovered buffer names its file's old location.

## Command line

### Command syntax

```text
qcaret [options] [[+<line>[:<column>]] file]...
java -jar qcaret.jar [options] [[+<line>[:<column>]] file]...
```

On Windows, `qcaret` is `qcaret.exe`. Options combine, as in `-ml`,
`--option=value` and `-d2`. A command-line error prints a message to standard
error. For example:

```text
qcaret +120:8 src/Mock.java -r notes.txt
```

**Help > Command-Line Options** shows the `--help` text. Exit statuses, the
Windows launchers and the JVM options file format are in
`docs/command-line.md` in the QCaret source repository.

### Options

| Option | Effect |
|---|---|
| `-h`, `--help` | Print usage and exit |
| `-v`, `--version` | Print `qcaret <version>` and exit |
| `-d`, `--debug <level>` | Log level on standard error: `1` INFO, `2` DEBUG, `3` or more TRACE, or `error`, `warn`, `info`, `debug`, `trace`; WARN by default. **Show Log** and the `-l` file take a finer level too |
| `-l`, `--log` | Also write the log at DEBUG to `logs/qcaret.log` in the settings folder for this run; a QCaret that is not the running one (`-m`, or a failed handoff) writes `logs/qcaret-<pid>.log` |
| `-m`, `--multi` | Open in a separate QCaret: no handoff, no session, and the window placement is not saved |
| `-n`, `--new-window` | Open in a new window of the running QCaret, placed by any `--window-*` option; cannot be combined with `-m` |
| `-r`, `--read-only` | Open the following files read-only, also a file already open |
| `-e`, `--encoding <name>` | Open the following files in this encoding; a file already open keeps its own |
| `+<line>[:<column>]` | Place the caret in the next file, counting from 1, also in a file already open |
| `file.md#heading` | Place the caret at a Markdown heading, unless `+<line>` is given |
| `--session`, `--no-session` | Restore the previous session's windows, also with `--diff` or with **Restore the session at start** off; or skip the session. A launch handed to the running QCaret ignores both |
| `--diff <a> <b>` | Open the read-only comparison of two files |
| `--window-width <px>`, `--window-height <px>` | Window size in pixels, without the frame, for this run, not saved; without them, the remembered size, else 1024 x 768 |
| `--window-x <px>`, `--window-y <px>` | Window position for this run; ignored on Wayland and under GTK 4 |
| `--settings <dir>` | Use this [settings folder](#settings-folder), created when missing: on Linux and macOS for your account only, on Windows with the permissions of the folder above it. When another account owns the folder or can write to it, QCaret starts and logs a warning |
| `--gtk4` | Linux, `bin/qcaret` only: start with the experimental GTK 4 toolkit (linux-x86_64). Without the GTK 4 libraries QCaret starts on GTK 3 and logs a warning. `java -jar`, `qcaret.exe` and `qcaret.cmd` reject it |
| `--` | End of options; the remaining arguments are files, a `+<line>` too |
| `file` | Opened in a tab. A missing file opens an empty document that saves to that path. Without a file, an untitled document opens |

### Launch QCaret again while it runs

A launch without `-m` hands its files to the QCaret already running with the
same settings folder, and exits. The files open in the window used last, which
comes to the front, or in a new window with `-n`.

- A file a window already shows selects that tab, with any `+<line>` applied.
- Launches close together, such as **Edit in QCaret** on several files, open
  together; the last file's tab shows.
- On macOS, files opened from the Finder or dropped on the Dock icon arrive the
  same way, also when another copy of QCaret is started.
- A launch with `-n`, a `--window-*` option or `--diff` opens on its own.
- One QCaret at a time keeps the session. A launch that cannot hand its files
  over while another QCaret keeps the session opens its own window without the
  session.

## Logs and troubleshooting

### Show the log

**Help > Show Log** shows QCaret's recent log lines and clears the
**Warnings** link in the status bar. **Help > Open Log Folder** opens the
`logs` folder of the settings folder.

### Write a debug log file

1. Select **Help > Debug Log File**. QCaret writes the log at DEBUG to
   `logs/qcaret.log` in the settings folder until you turn it off. The setting
   stays on across restarts.
2. Reproduce the problem.
3. Select **Help > Debug Log File** again to stop.

A QCaret started with `-m`, or one that could not reach the running QCaret,
writes `logs/qcaret-<pid>.log`. The running QCaret deletes those files older
than 7 days when it starts with the debug log on. For one run only, start
QCaret with `-l`.

### Report an issue

**Help > About QCaret** shows the version, the Java runtime and the settings
folder. **Copy Details** copies them, and **Licenses** shows the license
notices.

Select **Help > Report an Issue...**. QCaret copies the About details (version,
runtime and settings folder) to the clipboard and opens the project's issue
page in the browser. Paste the details into the report, and attach the debug log
or crash file if there is one.

### Troubleshooting

| Problem | Action |
|---|---|
| A file is refused as too large | Close other documents, or raise the maximum heap as in [Open large files](#open-large-files) |
| `Cannot open <name>: the path names a Windows device` | Rename the file; Windows reserves names such as `CON` and `nul.txt` |
| A file opens read-only with a notice | It cannot be written back in its encoding. See [Files that open read-only](#files-that-open-read-only) |
| `Browser preview unavailable; showing Basic` | The system web engine did not start, or the platform has none (Linux with GTK 4). On Windows, QCaret also uses Basic when it cannot set up the browser's data folder in the settings folder; **Help > Show Log** names the reason. Use the Basic renderer; restart QCaret to try Browser again |
| `Unsaved changes have no recovery files until QCaret restarts: <reason>. Folder: <folder>` | QCaret cannot use its `recovery` folder, for example because it is a link or another account can change it. Save your work, correct the folder and restart QCaret |
| `Some unsaved changes of an earlier run could not be read; QCaret keeps their files. See the log. Settings folder: <folder>` | The files are in the `recovery` or `snapshot` folder there. **Help > Show Log** names the reason. Give your account access to them and restart QCaret |
| `Still waiting for <name>; its tab appears when the file answers. Esc stops waiting` | The network share or drive that holds the file does not answer. The other tabs open without it, and the saved session keeps its tab. Check the connection to the share |
| `Cannot open <name>: too many other files do not answer`, or a notice that files of the last session were not opened | Check the connection to the network share or drive, then restart QCaret. The files stay in the saved session |
| `The dialog starts in your home folder: <folder> does not answer` | The network share or drive that holds the folder does not answer. Choose a file elsewhere, or check the connection to the share |
| **View > Always on Top** is disabled | Linux under Wayland or GTK 4: use the window manager's window menu (`Alt+Space`) |
| A second launch opens its own window instead of a tab in the running QCaret | The running QCaret's handoff file in the settings folder is not owned by you or is open to other accounts, as with a portable copy in a shared folder. **Help > Show Log** names the reason. Make sure only your account can write to the settings folder |
| `Settings file cannot be read` | QCaret keeps its running settings; the next save copies the file to `qcaret.conf.invalid`. Correct or delete `qcaret.conf` |
| QCaret closed after an internal error | Restart it and restore your buffers from **Recover Unsaved Buffers**. Report the crash file named in the message (see [After an internal error](#after-an-internal-error)) |
| Linux: `QCaret needs glibc 2.34 or later` | The system is older than Ubuntu 22.04, Debian 12 or RHEL 9. Upgrade the system, or run QCaret on a newer one |
| Windows: QCaret does not start from a folder | See [Known issues](#known-issues) |

### Known issues

- Windows: QCaret does not start from a folder whose path holds characters
  outside the Windows code page for non-Unicode programs, such as a profile
  folder with a Japanese user name on an English system. Setup refuses such a
  folder, and `qcaret.exe` started from one shows a message naming the folder
  and exits. Install or extract QCaret into a folder whose path the code page
  can represent.
- Windows: a folder above the folder of an open file cannot be renamed outside
  QCaret while QCaret runs, because Windows reports it in use. Rename it in the
  workspace browser, or close the file first.
- macOS: menus and the menu bar follow the macOS appearance setting, not the
  QCaret theme.
- Linux: GTK 4 is an experimental option on linux-x86_64
  (`bin/qcaret --gtk4`).

## Uninstall QCaret

| Install | Uninstall |
|---|---|
| Windows setup | Open **Settings > Apps > Installed apps**, find **QCaret** (all users) or **QCaret (current user)**, and choose **Uninstall**. Each entry removes only its own install |
| Package repository or downloaded package | Debian and Ubuntu: `sudo apt remove qcaret`. Fedora and RHEL: `sudo dnf remove qcaret` |
| macOS disk image or zip | Delete `QCaret.app` from Applications, and the `/usr/local/bin/qcaret` link if you made one |
| Homebrew | `brew uninstall --cask qcaret` (or `qcaret@beta`). To delete the settings folder too, run `brew uninstall --zap --cask qcaret` instead |
| Portable copy | If you ran `register-associations.cmd` or `bin/install-desktop-entry`, first run `register-associations /u` or `bin/install-desktop-entry --uninstall` in the folder. Then delete the folder, which also deletes the settings in it |

Uninstalling keeps the per-user settings folder. To delete your settings, delete
the folder after uninstalling:

- Windows: `%APPDATA%\QCaret`
- Linux: `~/.config/qcaret`
- macOS: `~/Library/Application Support/QCaret`

The Windows uninstaller and the Linux packages also leave a `qcaret.vmoptions`
you created in the install folder. To remove the package repository, see
`docs/installing.md`.

## Menus

Each menu in order. `;` separates the groups, and a submenu's items are in
parentheses.

| Menu | Items |
|---|---|
| File | New, Open, Reload from Disk; Recent Files (the files; Open All, Clean Up, Clear Recent Files), Reopen Closed Tab, Recently Closed (the files; Open All, Clear Recently Closed), Forget Unreachable Files; Set Workspace Folder, Quick Open, Open Path at Caret, Open Bytes in Hex Viewer; Save, Save As, Save a Copy As, Save All, Export as HTML; Close, Close All, Close Multiple Tabs (Close Others, Close to the Left, Close to the Right); Print, Print Selection, Print Rendered Markdown; Exit |
| Edit | Undo, Redo; Cut, Copy, Paste; Select All; Line (Duplicate, Delete Line, Move Line Up, Move Line Down, Join Lines; Remove Duplicate Lines, Remove Blank Lines, Reverse Lines, Trim Leading Whitespace, Trim Trailing Whitespace, Wrap Paragraph; Convert Indentation to Spaces, Convert Indentation to Tabs), Sort Lines (Ascending, Descending, Ignoring Case, Numerically), Convert Case (Upper Case, Lower Case, Title Case, Swap Case), Encode/Decode Text (Base64 Encode, Base64 Decode; URL Encode, URL Decode; Escape XML Entities, Unescape XML Entities; Escape JSON String, Unescape JSON String), Format XML and JSON (Pretty Print XML, Minify XML, Check XML Well-Formed; Pretty Print JSON, Minify JSON, Check JSON Well-Formed; Copy XML Path, Copy JSON Path); Toggle Line Comment, Toggle Block Comment; Indent, Outdent, Tab Width (2, 4, 8, Other), Indent with Spaces; Complete Word, Insert Date and Time, Insert Number Sequence, Transpose, Delete Word Back, Delete Word Forward; Read-Only |
| Selection | Select Line, Expand Selection, Select to Matching Bracket; Add Caret Above, Add Caret Below, Add Next Occurrence, Skip Occurrence, Select All Occurrences, Split into Lines; Column Selection Mode; Undo Selection, Redo Selection |
| Search | Find, Find Next, Find Previous, Replace; HyperSearch, Next Result, Previous Result, Replace in Results, Restore Replace Run, Search Results; Go to Line, Go to Symbol, Go to Matching Bracket, Go Back, Go Forward; Bookmarks (Toggle Bookmark, Next Bookmark, Previous Bookmark, Edit Bookmark Comment, Clear Bookmarks; Bookmarks List) |
| View | Word Wrap, Show Whitespace, Show Line Endings, Line Numbers, Right Margin, Indent Guides, Modified Line Marks, Overview Strip; Syntax (Reload Grammars), Folding (Fold, Unfold, Toggle Fold; Fold All, Unfold All); Split (Split Horizontally, Split Vertically; Unsplit, Focus Other View), Compare (Compare Documents, Compare with File on Disk); Markdown View (Cycle Markdown View, Source, Split, Preview; Basic, Browser; Sync Scrolling, Outline); Hex View (Cycle Hex View, Text, Split, Hex); Zoom In, Zoom Out, Reset Zoom; Theme (Light, Dark, System), Toolbar, Memory Indicator, Workspace Browser, Always on Top, Full Screen; Command Palette |
| Encoding | Reopen with Encoding (Automatic Detection; the common encodings; Other), Save with Encoding (the common encodings; Other); Line Endings (Windows CR LF, Unix LF, Classic Mac CR) |
| Tools | MD5, SHA-1, SHA-256, SHA-512 (each: Generate, Generate from Files, Generate from Selection into Clipboard); Verify Checksums; Document Statistics; Preferences |
| Macros | Record Macro, Play Recorded Macro, Run Multiple Times; Save Recorded Macro, Manage Macros; the saved macros |
| Window | (macOS: Minimize, Zoom;) New Window, Move to New Window; Next Tab, Previous Tab, Switch Document; Focus Next Region, Focus Previous Region; the open windows and documents |
| Help | User Guide, User Guide in Web Browser, Keyboard Shortcuts, Command-Line Options, Tip of the Day; Show Log, Debug Log File, Open Log Folder, Open Settings Folder; Report an Issue, Check for Updates; About QCaret |

On macOS, About QCaret, Preferences and Quit are in the QCaret menu.

| Context menu | Items |
|---|---|
| Editor text | Undo, Redo, Cut, Copy, Paste, Select All, Toggle Bookmark, Edit Bookmark Comment, Toggle Fold, Open Path at Caret, Format XML and JSON, Encode/Decode Text, Toggle Line Comment, Convert Case |
| Tab | Close, Close Others, Close to the Left, Close to the Right, Close All, Copy Full Path, Copy File Name, Open Containing Folder, Move to New Window |
| Workspace browser row | Open, Open in Default Application, Open in Hex Viewer, New File, New Folder, Rename, Delete, Copy Path, Search in Folder, Set as Workspace Folder |
