# Windows setup

The NSIS setup and uninstaller of the Windows targets, built by the
`windows-installer` macro in `dist.xml` from `src/windows/qcaret.nsi`
([installers and packages](../README.md#installers-and-packages)).

`qcaret.nsi` builds an `amd64-unicode` installer for both Windows targets; on
arm64 it runs under x64 emulation and installs the arm64 runtime.

With `-Dqcaret.sign=<cmd>`, dist.xml passes the command as `-DSIGN_UNINSTALLER`
and `-DSIGN_INSTALLER`, which turn on `!uninstfinalize` and `!finalize`:
makensis runs it on the uninstaller before storing it in the setup, then on the
finished setup. Signing and reproducible output are in the qcaret-dist README's
[Signing](../README.md#signing) and
[Reproducible output](../README.md#reproducible-output).

Setup and its uninstaller run unelevated (`RequestExecutionLevel user`,
manifest `asInvoker`); per-user and portable installs never raise UAC.

- Elevation: when setup is not elevated, Next on the type page with For all
  users selected starts setup again through `ExecShell` with the `runas` verb, which
  raises UAC, and exits.
  - The new instance gets `/MACHINE /ELEVATED`, plus `/DESKTOP`,
    `/NOEXPLORERMENU` and `/D=<folder>` when given or chosen. `/ELEVATED`
    skips the welcome, license and type pages: setup opens on the components
    page with Back disabled.
  - A declined prompt keeps the type page and says so.
  - An all-users uninstaller started unelevated starts `uninstall.exe` again
    the same way.
  - A silent all-users install (`/MACHINE`) or uninstall from an unelevated
    caller exits 5 and writes the reason to standard error (the inherited
    handle, else the calling console).
- Default choice: unelevated, an existing per-user install, then an existing
  all-users one (not for `/S`), then the current user; elevated, an existing
  all-users install, then a per-user one, then all users (the current user
  for `/S`).

| Choice | Folder | Writes |
|---|---|---|
| All users (`/MACHINE`) | `$PROGRAMFILES64\QCaret` | `uninstall.exe`; `HKLM` Installed apps entry `...\Uninstall\QCaret`, DisplayName "QCaret" (`DisplayIcon` `qcaret.exe`, publisher, version, size), Start menu `QCaret.lnk` for all users, `QCaret.File` ProgID listed in the `OpenWithProgids` of each extension `register-associations.cmd` lists, `Applications\qcaret.exe`, and the Explorer menu verb |
| Current user (`/USER`) | `$LOCALAPPDATA\Programs\QCaret` | The same under `HKCU` and the user's Start menu, except the Installed apps entry: `...\Uninstall\QCaret.User`, DisplayName "QCaret (current user)" (the `UserEntryName` string) |
| Portable (`/PORTABLE`) | `$DOCUMENTS\QCaret` by default | `portable.txt`, the archives' marker, unless one exists; nothing else |

- Finish page:
  - Run QCaret, checked, starts it through `explorer.exe`, so the running shell
    gives it the signed-in user's unelevated token: an all-users install
    started as administrator does not run QCaret elevated. A silent install
    starts nothing.
  - Create a desktop shortcut, unchecked and hidden for portable; `/DESKTOP`
    selects the shortcut in a silent install. The shortcut goes on the common
    desktop for all users and on the user's desktop for the current user.
    Setup never removes one; the uninstaller does, retrying each shortcut for
    up to 10 s while another process holds it open.
- `qcaret.nsi` repeats the extension list of `register-associations.cmd`;
  `check-installer.ps1` reads the `.cmd` list and fails on an extension setup
  did not register. Neither list holds `.bat` or `.cmd`: a ProgID in their
  `OpenWithProgids` stops ShellExecute running batch files.
- The components page holds one choice, "Add to Explorer right-click menu"
  (the `ExplorerMenu` string), checked; portable skips the page, and
  `/NOEXPLORERMENU` clears it in a silent install.
  - It writes the static verb `Software\Classes\*\shell\QCaret.Edit`
    ("Edit in QCaret").
  - Every regular install deletes the key before the section runs, so
    clearing the choice on an upgrade removes it, and the uninstaller always
    deletes it. Either then deletes `*\shell` and `*` when they hold no value
    or subkey (`DeleteRegKey /ifempty`).
  - A verb under `*` is no type's default verb, so double-click and
    ShellExecute's `open` keep each type's handler.
  - Explorer starts `qcaret.exe` once per selected file, and each launch hands
    its file to the running instance.

## Existing installs and upgrades

- An existing install sets the default folder and the default choice. A
  regular install in another folder of the same scope is uninstalled first.
- Each scope reads only its own key (`UNINSTKEY`, `USER_UNINSTKEY`), and so
  does the uninstaller, which takes its scope from whether `HKLM` `QCaret`
  names its folder. Windows merges two Installed apps entries with the same
  key name, DisplayName and version into one, which then runs only the
  all-users uninstaller.
- A per-user install also reads the `HKCU` `QCaret` key that earlier versions
  wrote, and deletes it.
- A per-user install needs `$LOCALAPPDATA`, which NSIS reads from the shell
  and which is empty when the profile variables name another user's profile.
  The type page refuses For me only with a message; silent setup exits 3 and
  writes the reason to standard error. `/D` does not lift the refusal.
- When `lib\qcaret.jar` exists, setup deletes `lib\` and `runtime\` before
  copying, so an upgrade leaves no file of the older version. Settings,
  `logs\`, `portable.txt` and `qcaret.conf` in a portable folder stay.

## Running QCaret and held files

Before changing anything, setup checks the install folder and the folder of
an install it replaces, and the uninstaller its own folder:

| Check | Detects | Silent exit and standard error line |
|---|---|---|
| `IsRunning`, then `CloseRunning` | A process has loaded `qcaret.exe` or `runtime\bin\server\jvm.dll`, so either launcher counts and a scanner's open handle does not | 7: `QCaret setup: QCaret is running from <folder>. Close QCaret and run setup again.` |
| `CloseHeld`, after the running check, in every scope | `HeldFile` gets a sharing violation on a file setup would write or delete, or the uninstaller would delete | 8: `QCaret setup: another program has <file> open in <folder>. Close that program and run setup again.` |

- Interactively each asks the user to close the program, with Retry and
  Cancel; Cancel exits 1 and changes nothing. The uninstaller's lines start
  with `QCaret uninstall:` and end with `run the uninstaller again.`
- On an upgrade setup also checks every file under `lib\` and `runtime\`,
  whichever version wrote it.
- Without the held-file check a silent run exits 0 and leaves the file: NSIS
  skips a `File` it cannot write (silent default Ignore), and an unelevated
  uninstaller cannot schedule a restart delete.
- An uninstaller started without `_?=<folder>` runs from a copy in `%TEMP%`
  and returns at once, so only `uninstall.exe /S _?=<folder>` returns the
  code.

## Folder refusals

- The directory page refuses a regular install into a folder holding
  `portable.txt` or `qcaret.conf`, which would run portable. It refuses a
  portable copy into a folder holding `uninstall.exe`, under
  `$PROGRAMFILES64`, `$PROGRAMFILES32` or `$WINDIR`, or one it cannot write.
  Silent setup exits 2 instead and writes the reason to standard error.
- `CheckProgramFiles` refuses an all-users install outside `$PROGRAMFILES64`,
  where a standard user could replace `qcaret.exe` or `uninstall.exe` before
  an administrator runs it:
  - `NormalizePath` resolves `.` and `..` and expands 8.3 names first. A folder
    that does not exist yet keeps its short names, so one under
    `C:\PROGRA~1` is refused.
  - The path must start with `$PROGRAMFILES64\`, compared without case, so
    the Program Files root and a sibling such as `C:\Program Files2` are
    refused.
  - Junctions and links are not resolved: only an administrator can create
    one under Program Files.
  - An existing all-users install outside Program Files (installed with `/D=`
    by an earlier setup) is refused too and stays installed.
  - The directory page shows the refusal and stays; the elevated instance
    runs the same check, and the install section runs it again before
    writing anything. Silent setup exits 2 (`OUTSIDE_PROGRAM_FILES_EXIT`)
    and writes the reason to standard error.
- `CheckCodePage` refuses, for every choice, a folder whose path does not
  convert to the system ANSI code page: Java 21 and SWT cannot start from such
  a folder ([qcaret.exe](launchers.md#qcaretexe)). The check runs before
  anything is written: Next on the directory page shows a message suggesting
  all users or another folder, also for the per-user default under a profile
  folder with such a name; silent setup exits 6 and writes the reason to
  standard error.

## Uninstall

- `NsisFiles.java` writes `files.nsh`, the list of bundle files and folders
  that setup installs, the held-file check opens and the uninstaller deletes.
- The uninstaller removes exactly those, `uninstall.exe`, the shortcuts and
  then the registry keys; the settings under `%APPDATA%\QCaret` stay.
- Deleting `uninstall.exe` and the install folder retries for up to 10 s, as
  shortcuts do. The folder retry stops at once when the folder holds an entry
  the install did not write, such as `qcaret.vmoptions`, which stays.
- A file held open after the held-file check, or a held folder, which the
  check does not cover, is deleted at the next restart
  (`PendingFileRenameOperations`, which needs an elevated uninstaller; an
  unelevated one leaves it).
- Run in place (`_?=`), as setup runs the uninstaller of an install it
  replaces, the uninstaller leaves `uninstall.exe` and the folder to its
  caller.

## Resources and bitmaps

- The file properties carry the version, `QCaret` as company and the
  copyright. The installer and uninstaller use `qcaret.ico`.
- Setup is DPI-aware, so MUI stretches its 100% bitmaps with the display scale,
  which blurs them. `SetWelcomeArt` and `SetHeaderArt` (`SCALED_ART`) load the
  bitmap of the nearest scale instead, unstretched. A new page that shows a
  bitmap must call one of them from its show function.
