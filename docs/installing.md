# Installing

Install folders, silent setup and its exit codes, package repository channels
and Homebrew casks. The interactive install on each platform is in the
[user guide](user-guide.md#install-qcaret).

## Install folders

| Download | Installs |
|---|---|
| `.deb` (Debian, Ubuntu), `.rpm` (Fedora, RHEL) | `/opt/qcaret`, `/usr/bin/qcaret`, a desktop entry and icons, and **Open With** for the text and source types the desktop entry lists. Requires glibc 2.34 or later (Ubuntu 22.04, Debian 12, RHEL 9, Fedora 35 or newer) and GTK 3: `libc6 (>= 2.34)` and `libgtk-3-0t64` or `libgtk-3-0`, or `glibc >= 2.34` and `gtk3` |
| `-setup.exe`, for all users | `C:\Program Files\QCaret`, or another folder under Program Files |
| `-setup.exe`, for me only | `%LOCALAPPDATA%\Programs\QCaret` |
| `-setup.exe`, portable | A folder you choose outside Program Files and Windows, with `portable.txt`, so the settings stay in that folder. Nothing is registered with Windows. Choose a folder only your account can write to; in any other folder QCaret logs a warning at each start |
| `.dmg` (macOS) | `/Applications/QCaret.app`, dragged there from the disk image |

Uninstalling keeps the settings: `%APPDATA%\QCaret` on Windows,
`~/.config/qcaret` on Linux, `~/Library/Application Support/QCaret` on macOS.

## Windows setup rules

- Setup starts without administrator rights. An install for all users asks for
  administrator approval when **Next** leaves the type page; an install for me
  only or a portable install never asks. The finish page starts QCaret without
  administrator rights.
- The all-users and current-user installs add **Open With** for the extensions
  `register-associations.cmd` lists, and never make QCaret the default program.
- Running setup again upgrades in place, release candidates included. Over a
  portable folder it keeps `portable.txt` and the settings.
- A regular install refuses a folder that holds `portable.txt` or
  `qcaret.conf`.
- Every install type refuses a folder whose path holds characters outside the
  Windows code page for non-Unicode programs, such as a profile folder with a
  Japanese user name on an English system, because QCaret cannot start from
  it.
- The Windows zips hold `register-associations.cmd`. It adds **Open With** for
  the extensions it lists and **Edit in QCaret** for the current user only
  (`HKCU`). `register-associations /u` removes them, with the `*\shell` and `*`
  keys when nothing else is under them.

## Silent setup

Run setup with `/S` and these switches:

| Switch | Effect |
|---|---|
| `/MACHINE`, `/USER`, `/PORTABLE` | Install type. `/MACHINE` requires an administrator command prompt and a folder under Program Files |
| `/DESKTOP` | Desktop shortcut; ignored for portable |
| `/NOEXPLORERMENU` | Leaves out **Edit in QCaret** |
| `/D=<folder>` | Install folder; must come last and be unquoted |

For example, from an administrator command prompt:

```text
qcaret-<version>-windows-x86_64-setup.exe /S /MACHINE /DESKTOP
```

- `/S` alone installs for the current user, or upgrades the all-users install
  when the caller is elevated and one exists.
- Silent setup never starts QCaret.
- `"<folder>\uninstall.exe" /S` uninstalls silently, with the same rule for an
  all-users install.

Silent setup and the silent uninstaller show no UAC prompt. They exit with a
status and write the reason to standard error:

| Exit | Cause |
|---|---|
| 0 | Success |
| 2 | The folder is refused, including an all-users folder outside Program Files or an existing all-users install outside it |
| 3 | Current user only: Windows gives the account no `%LOCALAPPDATA%` |
| 5 | `/MACHINE` from a caller that is not elevated |
| 6 | The folder holds characters outside the code page |
| 7 | QCaret runs from the folder; nothing changed |
| 8 | Another program holds open a file that setup or the uninstaller would change; nothing changed |

`uninstall.exe` returns 7 or 8 only when run as
`"<folder>\uninstall.exe" /S _?=<folder>`.

## Package repository channels

| Channel | Debian and Ubuntu file | Fedora and RHEL file |
|---|---|---|
| Releases | `ajdailey.sources` | `ajdailey.repo` |
| Release candidates and releases | `ajdailey-testing.sources` | `ajdailey-testing.repo` |

The install commands are in the user guide. Each testing file is saved under
the release file's local name, so installing one channel's file replaces the
other's. After a switch back to releases, an installed release candidate stays
until the next release upgrades it.

To remove the repository:

1. Remove QCaret: `sudo apt remove qcaret` or `sudo dnf remove qcaret`.
2. Debian and Ubuntu: delete `/etc/apt/sources.list.d/ajdailey.sources` and
   `/etc/apt/keyrings/ajdailey-packages.asc`. Fedora and RHEL: delete
   `/etc/yum.repos.d/ajdailey.repo`.

Package versions replace `-` with `~`, so `0.2.0-rc1` is `0.2.0~rc1` and sorts
before `0.2.0`.

## Homebrew casks

| Cask | Installs |
|---|---|
| `ajdailey/tap/qcaret` | Releases |
| `ajdailey/tap/qcaret@beta` | Release candidates and releases |

- Homebrew 7 loads a cask from a tap outside Homebrew only once it is trusted.
  `brew install --cask` with the full name trusts that one cask, and
  `brew trust ajdailey/tap` trusts every cask in the tap, so that
  `brew upgrade` upgrades QCaret.
- Each cask links `qcaret` on the path to
  `QCaret.app/Contents/Resources/bin/qcaret`, a script that runs the app.
- The two casks conflict; uninstall one before installing the other.
- `brew uninstall --zap --cask qcaret` (or `qcaret@beta`) removes the app and
  its settings.
