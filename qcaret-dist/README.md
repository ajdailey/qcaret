# qcaret-dist

Builds the universal jar and zip, the six per-target bundles, the Windows
installers, the macOS disk images, the Linux packages and the launchers. Packaging is
`src/build/dist.xml`, run by maven-antrun-plugin at `package` after the
dependency plugin stages the jars. Archives go to the top-level `dist/`, which
no build step deletes.

`qcaret.exe`, the archives, disk images, installers and packages need an
x86-64 Linux build host; the `archive-host` profile (`os.name` Linux, `os.arch` amd64) turns them on. On
any other host, or with `-Dqcaret.archives.skip=true`, the module builds
`target/qcaret.jar` only, and `SmokeTest` runs against it.

## Universal jar

`target/qcaret.jar` holds the bootstrap classes at the root, the application
jars under `META-INF/qcaret/lib/`, the six SWT fragments unmodified under
`META-INF/qcaret/swt/<target>.jar`, a SHA-256 for every native,
`index.properties` (layout in `qcaret-bootstrap/README.md`), and `LICENSE`,
`NOTICE` and `THIRD-PARTY.txt` in `META-INF/`. The maven-shade
plugin cannot merge the fragments, which share class names.

`qcaret-<version>.zip`, for an installed Java 21, holds `qcaret/lib/qcaret.jar`,
`qcaret/bin/qcaret`, `qcaret/qcaret.cmd`, the Linux file-association set below,
`LICENSE`, `NOTICE` and `THIRD-PARTY.txt`. It carries no `qcaret.exe` and no
`register-associations.cmd`: on Windows the setup and the portable zip are the
native installs.

## Bundles

Each bundle carries the same universal jar plus a runtime for its target, so
every target runs the jar that was tested.

| Target | Archive | Layout |
|---|---|---|
| Linux | `-portable.tar.gz` | `qcaret/bin/{qcaret, install-desktop-entry}`, `qcaret/share/{qcaret.desktop, qcaret.svg}`, `qcaret/lib/qcaret.jar`, `qcaret/lib/swt/`, `qcaret/runtime/`, `qcaret/portable.txt` |
| Windows | `-portable.zip` | `qcaret/qcaret.exe`, `qcaret/qcaret.cmd`, `qcaret/register-associations.cmd`, `qcaret/lib/qcaret.jar`, `qcaret/lib/swt/`, `qcaret/runtime/`, `qcaret/portable.txt` |
| macOS | `.zip` | `QCaret.app/Contents/{Info.plist, MacOS/QCaret, app/QCaret.cfg, app/lib/qcaret.jar, runtime/, Resources/QCaret.icns, Resources/bin/qcaret, Resources/swt/}` |

`lib/swt/` holds the target's natives, `about.html` and `about_files/`,
unzipped from the same fragment the jar carries, so the bootstrap verifies
them against the jar's digests and never writes there. The macOS bundle has no
`lib/swt/`: rcodesign re-signs every Mach-O file in the bundle, which changes
the jnilib bytes, so the bootstrap extracts the natives from the jar into the
user cache on first start, with Eclipse's signatures intact. The SWT notices
are in `Resources/swt/`.

`portable.txt` (from `src/dist/`, CRLF in the Windows zip) or `qcaret.conf` in
`qcaret/` selects portable mode on Linux and Windows; on Linux either in
`qcaret/bin/`, beside the script, also does, and `qcaret/` wins when both
directories hold one. Modes are in the user guide's
[Settings directory](../docs/user-guide.md#settings-directory). Only the archives hold the marker: `posix-bundle` adds it to the
tree for `tar` and deletes it before the packages are built, and the Windows
zip adds it from outside the tree, which the setup lists whole. No archive
holds `qcaret.conf`, which QCaret writes at its first save, so unpacking a
newer archive over a portable folder keeps the settings.

The runtime is linked by the build JDK's `jlink` from the target JDK's jmods
(Temurin 21.0.13.1+2, and 21.0.12.1+1 for windows-aarch64, which has no
21.0.13.1+2 build; downloaded once into `qcaret.cache.dir`, default
`~/.cache/qcaret-build`, and verified by SHA-256) with
`java.base,java.logging,java.management,java.naming,java.xml,jdk.charsets,jdk.localedata,jdk.unsupported,jdk.zipfs`,
`--strip-java-debug-attributes`, `--no-header-files` and `--no-man-pages`.
jlink on a POSIX host writes the `legal/<module>/` notices as links into
`legal/java.base/`; the `runtime` macro replaces them with copies for every
target before signing, because Ant's `zip` stores a link as a regular file and
the macOS seal must match what unzips. The copies also keep the notices for an
extractor that drops links.
`jdk.charsets` carries the legacy encodings (Big5, EUC-JP, EUC-KR, GBK,
Shift_JIS, windows-31j and others) that `java.base` lacks on Windows and
macOS. `jdk.localedata` carries the date and number formats of every locale
but English, used by the Workspace Browser's Size and Modified texts and Insert
Date and Time; it adds 28.9 MB to the linux-x86_64 runtime (70.4 to 99.3 MB,
measured on Temurin 21.0.13.1+2). `java.management` carries the heap pool figures the memory
indicator reads. `jdeps` reports `java.desktop` too, used only by `SWT_AWT`, so
it is left out. `--strip-debug` is not used: it runs the host `objcopy` on target
binaries and fails across targets.

The `runtime` macro deletes `bin/keytool` (`keytool.exe` on Windows), which
`java.base` adds and QCaret never runs, on every target and before the macOS
bundle is signed.

The `windows-bundle` macro deletes `ucrtbase.dll` and every `api-ms-win-*.dll`
from `runtime/bin/` on both Windows targets: Windows 10 and later load the
system Universal C Runtime even when an app-local copy exists. The bundle keeps
`msvcp140.dll`, `vcruntime140.dll` and, on windows-x86_64, `vcruntime140_1.dll`.

## File associations

| Target | File | Effect |
|---|---|---|
| macOS | `src/macos/Info.plist` `CFBundleDocumentTypes` | QCaret is an Alternate editor for text, source, XML, JSON, YAML and Markdown; files arrive as `SWT.OpenDocument` |
| Linux | `src/linux/install-desktop-entry`, `src/linux/qcaret.desktop` | Per user: writes the entry, with this tree's `bin/qcaret` in `Exec`, and the icon under `XDG_DATA_HOME`; `--uninstall` removes them |
| Windows | `src/windows/register-associations.cmd` | Per user, `HKCU` only: adds `QCaret.File` to each listed extension's `OpenWithProgids` and the `QCaret.Edit` Explorer menu verb; `/u` removes them, then `*\shell` and `*` when `reg query` lists nothing under them (`reg` has no `/ifempty`) |

None takes a default away from the user's current program. Each opens the file
through the normal launch, so a running instance receives it through the
handoff. The Windows setup and the Linux packages register the same lists
([Installers and packages](#installers-and-packages)).

## Installers and packages

Each is built from its target's bundle tree after the bundle archive, by the
`windows-installer`, `macos-dmg` and `linux-packages` macros. `InstallerArt.java`, run with
jsvg at build time, renders the hicolor PNGs (16 to 512 px) and the NSIS
bitmaps from `src/icons/qcaret.svg` into `target/installer/art`; the images
hold no text, so host fonts do not change them. The NSIS bitmaps are
`welcome-<scale>.bmp` (164 x 314 at 100%) and `header-<scale>.bmp` (150 x 57
at 100%) at 100, 125, 150, 175, 200, 250 and 300%, each dimension `(size *
scale + 50) / 100`, plus `art.nsh`, which defines the scale list, the 100%
widths and the background colors for `qcaret.nsi`.

| Output | Tool | Contents |
|---|---|---|
| `qcaret-<version>-windows-<arch>-setup.exe` | `makensis` 3.09 from Ubuntu 24.04's `nsis` and `nsis-common` packages, unpacked with `dpkg-deb`; `src/windows/qcaret.nsi` | The bundle tree, installed per machine, per user or portable |
| `qcaret-<version>-linux-<arch>.deb`, `.rpm` | `nfpm` 2.48.0; `src/linux/nfpm.yaml` | `/opt/qcaret` (the bundle tree), `/usr/bin/qcaret` linking to `/opt/qcaret/bin/qcaret`, `/usr/share/applications/qcaret.desktop`, `/usr/share/icons/hicolor/*/apps/qcaret.png` and `scalable/apps/qcaret.svg` |

### Windows setup

`qcaret.nsi` builds an `amd64-unicode` installer for both Windows targets; on
arm64 it runs under x64 emulation and installs the arm64 runtime.

Setup and its uninstaller run unelevated (`RequestExecutionLevel user`,
manifest `asInvoker`); per-user and portable installs never raise UAC. When
setup is not elevated, Next on the type page with All users selected starts
setup again through `ExecShell` with the `runas` verb, which raises UAC, and
exits. The new instance gets `/MACHINE /ELEVATED`, plus `/DESKTOP`,
`/NOEXPLORERMENU` and `/D=<folder>` when given or chosen, and `/ELEVATED`
skips the welcome, license and type pages: it opens on the components page
with Back disabled. A declined prompt keeps the type page and says so.
`ExecShell` is stock NSIS, so setup needs no UAC plugin. An all-users
uninstaller started unelevated starts `uninstall.exe` again the same way.
A silent all-users install (`/MACHINE`) or uninstall from an unelevated
caller exits 5 and writes the reason to standard error (the inherited
handle, else the calling console). Without elevation the default choice is an existing
per-user install, then an existing all-users one (not for `/S`), then the
current user; elevated, an existing all-users install, then a per-user one,
then all users (the current user for `/S`).

| Choice | Folder | Writes |
|---|---|---|
| All users (`/MACHINE`) | `$PROGRAMFILES64\QCaret` | `uninstall.exe`; `HKLM` Installed apps entry `...\Uninstall\QCaret`, DisplayName "QCaret" (`DisplayIcon` `qcaret.exe`, publisher, version, size), Start menu `QCaret.lnk` for all users, `QCaret.File` ProgID listed in the `OpenWithProgids` of each extension `register-associations.cmd` lists, `Applications\qcaret.exe`, and the Explorer menu verb |
| Current user (`/USER`) | `$LOCALAPPDATA\Programs\QCaret` | The same under `HKCU` and the user's Start menu, except the Installed apps entry: `...\Uninstall\QCaret.User`, DisplayName "QCaret (current user)" (the `UserEntryName` string) |
| Portable (`/PORTABLE`) | `$DOCUMENTS\QCaret` by default | `portable.txt`, the archives' marker, unless one exists; nothing else |

- The license page shows `LICENSE` (Apache-2.0) with a Next button and asks
  for no acceptance; the line above the text reads "Press Page Down to see the
  rest of the license."
- The finish page has Run QCaret, checked, and Create a desktop shortcut,
  unchecked and hidden for portable; `/DESKTOP` selects the shortcut in a
  silent install. The shortcut goes on the common desktop for all users and on
  the user's desktop for the current user. Setup never removes one; the
  uninstaller does, retrying each shortcut for up to 10 s while another
  process holds it open. Run QCaret executes `explorer.exe <folder>\qcaret.exe`:
  Explorer hands the file to the running shell, which starts it with the
  signed-in user's unelevated token, so an all-users install started as
  administrator does not run QCaret elevated. A silent install starts nothing.
- An existing install sets the default folder and the default choice. A
  regular install in another folder of the same scope is uninstalled first.
  Each scope reads only its own key (`UNINSTKEY`, `USER_UNINSTKEY`), and so
  does the uninstaller, which takes its scope from whether `HKLM` `QCaret`
  names its folder. Windows merges two Installed apps entries with the same
  key name, DisplayName and version into one, which then runs only the
  all-users uninstaller. A per-user install also reads the `HKCU` `QCaret` key
  that earlier versions wrote, and deletes it.
- A per-user install needs `$LOCALAPPDATA`, which NSIS reads from the shell
  and which is empty when the profile variables name another user's profile
  (measured on QLogg's CI standard-user run). The type page refuses For me only
  with a message; silent setup exits 3 and writes the reason to standard
  error. `/D` does not lift the refusal.
- When `lib\qcaret.jar` exists, setup deletes `lib\` and `runtime\` before
  copying, so an upgrade leaves no file of the older version. Settings,
  `logs\`, `portable.txt` and `qcaret.conf` in a portable folder stay.
- Before changing anything, setup checks the install folder and the folder of
  an install it replaces, and the uninstaller its own folder, for a running
  QCaret (`IsRunning`): opening `qcaret.exe` or `runtime\bin\server\jvm.dll` for
  write fails with `ERROR_SHARING_VIOLATION` while a process has it loaded,
  whatever the sharing mode, so either launcher counts and a scanner's handle
  does not. `CloseRunning` then asks the user to close QCaret, with Retry and
  Cancel; Cancel exits 1 and changes nothing. A silent run exits 7 instead and
  writes `QCaret setup: QCaret is running from <folder>. Close QCaret and run
  setup again.`, or the `QCaret uninstall:` line, to standard error. An
  uninstaller started without `_?=<folder>` runs from a copy in `%TEMP%` and
  returns at once, so only `uninstall.exe /S _?=<folder>` returns the code.
  The WinGet manifests map setup's exit 7 to `packageInUse`
  ([docs/ci.md](../docs/ci.md)); a winget uninstall gets no code.
- The directory page refuses a regular install into a folder holding
  `portable.txt` or `qcaret.conf`, which would run portable, and a portable
  copy into a folder holding `uninstall.exe`, under `$PROGRAMFILES64`,
  `$PROGRAMFILES32` or `$WINDIR`, or one it cannot write. Silent setup exits 2
  instead.
- `CheckCodePage` refuses, for every choice, a folder whose path does not
  convert to the system ANSI code page: `WideCharToMultiByte(CP_ACP,
  WC_NO_BEST_FIT_CHARS)` through the `System` plugin fails or sets the
  used-default flag. Java 21 and SWT cannot start from such a folder (the
  `qcaret.exe` row under [Launchers](#launchers)). Under ANSI code page 65001
  every path passes. The check runs before anything is written: Next on the
  directory page shows a message suggesting all users or another folder, also
  for the per-user default under a profile folder with such a name; silent
  setup exits 6 and writes the reason to standard error.
- `qcaret.nsi` repeats the extension list of `register-associations.cmd`;
  `check-installer.ps1` reads the `.cmd` list and fails on an extension setup
  did not register. Neither list holds `.bat` or `.cmd`: with `QCaret.File` in
  their `OpenWithProgids`, ShellExecute fails to run a batch file (measured on
  both Windows CI runners).
- The components page holds one choice, "Add to Explorer right-click menu"
  (the `ExplorerMenu` string), checked; portable skips the page, and
  `/NOEXPLORERMENU` clears it in a silent install. It writes the static verb
  `Software\Classes\*\shell\QCaret.Edit` (`MUIVerb` "Edit in QCaret", `Icon`
  `"<folder>\qcaret.exe",0`, `command` `"<folder>\qcaret.exe" "%1"`). Every
  regular install deletes the key before the section runs, so clearing the
  choice on an upgrade removes it, and the uninstaller always deletes it.
  Either then deletes `*\shell` and `*` when they hold no value or subkey
  (`DeleteRegKey /ifempty`). A verb under `*` is no type's default verb, so
  double-click and ShellExecute's `open` keep each type's handler. Explorer
  starts `qcaret.exe` once per selected file, and each launch hands its file to
  the running instance.
- `NsisFiles.java` writes `files.nsh`: a `File` per bundle file and a
  `Delete /REBOOTOK` and `RMDir /REBOOTOK` per file and folder for the
  uninstaller, sorted by name. The uninstaller removes exactly those,
  `uninstall.exe`, the shortcuts and then the registry keys; the settings under
  `%APPDATA%\QCaret` stay. Deleting `uninstall.exe` and the install folder
  retries for up to 10 s, as shortcuts do; the folder retry stops at once when
  the folder holds an entry the install did not write, such as
  `qcaret.vmoptions`, which stays. A file or folder still held after that is
  deleted at the next restart (`PendingFileRenameOperations`, which needs an
  elevated uninstaller; unverified for an unelevated per-user one). Run in
  place (`_?=`), as setup runs the uninstaller of an install it replaces, the
  uninstaller leaves `uninstall.exe` and the folder to its caller.
- The file properties carry the version, `QCaret` as company and the
  copyright. The installer and uninstaller use `qcaret.ico`.
- Bitmaps: setup is DPI-aware (`ManifestDPIAware`), so the welcome and finish
  image control (109 x 193 dialog units) and the header image control (1046)
  grow with the display scale, and MUI stretches its bitmap to fit
  (`LoadImage` at the control size), which blurs a 100% bitmap.
  `SetWelcomeArt` and `SetHeaderArt` (`SCALED_ART`), called from the welcome
  and finish show functions and from `HeaderArtGuiInit` (the GUI init of setup
  and the uninstaller), replace it with the scale whose bitmap width is nearest
  the control's client width, a tie taking the larger, loaded at its own size.
  They set `SS_CENTERIMAGE`, so the control keeps its size and centers the
  bitmap, clipping a larger one, and set the control's background to the
  bitmap's, so a smaller one leaves a margin of the same color. Each extracts
  only the chosen bitmap to `$PLUGINSDIR`. The scales add 110 to 120 KB to
  setup.
- Signing: with `-Dqcaret.sign=<cmd>`, dist.xml passes the command as
  `-DSIGN_UNINSTALLER` and `-DSIGN_INSTALLER`, which turn on
  `!uninstfinalize` and `!finalize`: makensis runs it on the uninstaller
  before storing it in the setup, then on the finished setup. Without the
  property neither is defined and the setup is unsigned.

### Linux packages

The package version is the project version with `-` replaced by `~`
(`0.2.0-rc1` as `0.2.0~rc1`, release `1`), so a release candidate sorts before
its release. The `.deb` depends on `libgtk-3-0t64 | libgtk-3-0`, the `.rpm`
on `gtk3`. The packaged desktop entry is `src/linux/qcaret.desktop` with
`Exec=/opt/qcaret/bin/qcaret %F`. Its `StartupWMClass=QCaret` is the main
window's `WM_CLASS` under GTK 3 (measured with `xprop`, and checked by CI), so
the GNOME dock shows the QCaret icon; its `MimeType` list gives Open With. The
package scripts are empty: the icon cache and desktop database update through
the distributions' file triggers.

### macOS disk images

`qcaret-<version>-macos-<arch>.dmg` is a zlib-compressed (UDZO) disk image
holding one HFS+ volume named `QCaret`, with no partition map: the bundle
tree's `QCaret.app`, an `Applications` link to `/Applications`, for drag
install, and `src/icons/QCaret.icns` as `.VolumeIcon.icns`, Finder-invisible,
with the root folder's custom-icon flag set. The writer is plain Java in
`src/build/java` (package `io.github.ajdailey.qcaret.dist.dmg`): `DmgImage`
(entry point and tree walk), `HfsPlusVolume` (layout, volume header, catalog
records), `BTree` (catalog and extents B-tree nodes) and `Udif` (chunks, the
`blkx` table, the property list and the `koly` trailer). `macos-dmg` compiles
it once per build with the build JDK's `javac` and runs it. It uses no
`hdiutil`, `mkfs.hfsplus` or libdmg-hfsplus: libdmg-hfsplus dates every catalog
record with the current time and adds files in `readdir` order, so its images
differ between builds. The volume has no journal and no extended attributes;
names must be printable ASCII without `:`. Every owner is 99, which macOS maps
to the user viewing the volume, and every mode is 755 or 644 from the tree's
owner-execute bit, so `macos-bundle` sets the tree's modes to the zip's before
signing. The image has no background picture or icon layout (`.DS_Store`), so
Finder opens it with its default window.

The unit tests are in `src/test/java/io/github/ajdailey/qcaret/dist/dmg/`;
`build-helper` adds `src/build/java` to the test sources, and the module's
`verify` runs them on every host, untagged, so the headless gate half takes
them. `HfsPlusVolumeTest` checks the volume header fields, the allocation
bitmap, the catalog's key order, thread records, node and index record layout,
file and link records and the volume icon flags; `UdifTest` the `koly` fields
and checksums and the chunk table, with a zlib and a raw chunk inflated or
compared against the device; `DmgImageTest` that the same tree, listed in any
order, gives the same bytes. `HfsReader` is their parser. On macOS CI,
`check-dmg.sh` checks the mounted image ([CI bundle check](#ci-bundle-check)).

## Reproducible output

Every archive entry, and every entry of `qcaret.jar`, is dated
`project.build.outputTimestamp` (parent POM; set it to the release date when
the version changes):

- `jar` and `zip` take `modificationtime` from `archive.time`, the instant's
  UTC wall time. Ant writes DOS entry times in the host time zone, so every
  host then writes the same fields.
- The `-portable.tar.gz` bundles are written by GNU `tar` with entries sorted
  by name, one mtime, owner and group 0, and modes set by `chmod` beforehand,
  then compressed by Ant's `gzip`. Ant's `tar` has no `modificationtime`.
- `qcaret.jar` is byte-identical across build hosts under one JDK: `dist.xml`
  rewrites the native digests to LF and sorts the `index.properties` lists by
  name, case-sensitive.
- The installers and packages store file times. Before `nfpm` and `makensis`
  run, the `date-tree` macro dates the bundle tree, the packaged desktop entry
  and the installer bitmaps `project.build.outputTimestamp`; `nfpm.yaml` sets
  that time and umask 022 for the files outside the tree. `NsisFiles` sorts the
  installer's file list, and `nfpm` sorts its own. `nfpm.yaml` gives the
  `/usr/bin/qcaret` symlink mode `0777`: without it the `.deb` entry takes the
  mode of `/opt/qcaret/bin/qcaret` on the build host, so a host with QCaret
  installed writes a different `.deb`.
- `DmgImage` sorts the volume's entries by name, dates every record and the
  volume `project.build.outputTimestamp`, and derives the HFS+ volume UUID and
  the UDIF segment ID from the SHA-256 of the volume.
- `qcaret.exe` is linked with `--no-insert-timestamp`, which leaves the COFF
  time stamp zero. `PeTimestamp.java` then writes the build instant and the
  PE checksum. The objects carry no source path, so the build directory does
  not change the bytes.

The jlink runtimes and the ad-hoc rcodesign signature hold no build time.
jlink runs under `LC_ALL=C.UTF-8` and `-J-Xshare:off`: under a non-UTF-8
locale, or with another CDS archive in the build JDK, it writes a different
`lib/modules`. The CDS archive decides whether the classes jlink generates
carry a `SourceFile` attribute, and the Temurin container image's `classes.jsa`
differs from the release archive's. `.github/scripts/check-reproducible.sh`
builds twice, the second time under another time zone, umask and locale, and
compares the SHA-256 of every file in `dist/` (archives, disk images,
installers and packages), both `qcaret.exe` builds and every module jar. The [container build](../docs/building.md#container-build) writes the bytes of
CI's unsigned build for the same `-Drevision`.

## Release artifacts

`package -Psbom org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom` writes
`dist/qcaret-<version>-sbom.cdx.json`, a CycloneDX aggregate SBOM of the modules
and their compile and runtime dependencies (`qcaret-bench` excluded). The goal
runs once, in the parent, after every module has packaged, and reads the module
jars from the reactor. Do not bind it to `package`: the parent's `package` runs
before the modules build, so the goal requests their jars from Maven Central. The
`sbom` profile here adds the six SWT fragments as dependencies so the SBOM
lists them; `stage-lib` excludes `org.eclipse.platform`, so the archives are
unchanged. In CI, `.github/scripts/sbom-components.sh` adds the Temurin
releases `dist.xml` downloads, the llvm-mingw release whose mingw-w64 runtime
`qcaret.exe` links, and NSIS.

The draft Release, `continuous` and the release steps are in
[docs/ci.md](../docs/ci.md#releases).

## Coverage report

With `-Pcoverage` this module's `verify` runs JaCoCo's `report-aggregate`
over the shipped modules' `target/jacoco.exec` files and writes
`target/site/jacoco-aggregate/` (HTML and `jacoco.xml`). The goal reads only
direct dependencies, so the `coverage` profile here declares `qcaret-core`,
`qcaret-app` and `qcaret-ui-swt`, which `qcaret-launcher` already brings in; the
resolved set and the archives are unchanged. A module missing from that list
drops out of the report without an error. Running the profile is in
[Coverage](../docs/building.md#coverage).

## Launchers

| Launcher | Behavior |
|---|---|
| `bin/qcaret` (POSIX sh) | Java from `<home>/runtime`, else `$JAVA_HOME`, else `PATH`; `--enable-native-access=ALL-UNNAMED`, `-XX:MaxRAMPercentage=50`, plus `-XstartOnFirstThread` on Darwin; elsewhere then the options of `<home>/qcaret.vmoptions` and the per-user `qcaret.vmoptions` ([JVM options file](#jvm-options-file)). Follows `$0` symlinks with plain `readlink`. `--gtk4` before `--` exports `SWT_GTK4=1` and is dropped from the arguments; after `--` it passes through as a file name. Runs only `uname` and `readlink` besides Java |
| `qcaret.exe` (C, `src/windows/launcher/qcaret.c`, GUI subsystem) | One build per Windows target, compiled by the pinned llvm-mingw (`dist.xml` target `exe`), shipped in that target's portable zip and setup. Loads `jvm.dll` from the first Java 21 or later of its own architecture in `runtime`, `%JAVA_HOME%`, then each `%PATH%` folder holding `javaw.exe`, and runs `lib\qcaret.jar` in its own process, so Task Manager shows `qcaret.exe` with QCaret's icon and description. A `jvm.dll` of another architecture fails to load, and `JNI_GetDefaultJavaVMInitArgs` rejects `JNI_VERSION_21` below Java 21. JVM options `--enable-native-access=ALL-UNNAMED`, `-XX:MaxRAMPercentage=50` and `-Djava.class.path=<system directory>\qcaret-none.jar`, a missing file, so the application class loader never searches the current directory; then the options of `qcaret.vmoptions` beside the exe ([JVM options file](#jvm-options-file)). The bootstrap's `Main` loads through a `URLClassLoader` over `lib\qcaret.jar`, whose path reaches Java as UTF-16, with no 8.3 form; the platform class loader is its parent and it is the thread's context class loader. Before it reads `qcaret.vmoptions` or looks for Java, `qcaret.exe` refuses a folder whose path does not convert to the system ANSI code page (`WideCharToMultiByte(CP_ACP, WC_NO_BEST_FIT_CHARS)` sets the used-default flag; ANSI code page 65001 passes): a dialog `<folder> holds characters that Windows cannot represent in the system code page, and QCaret cannot start from such a folder. Move QCaret to a folder without those characters.`, the same line in UTF-8 on a redirected standard error, exit 1. The text matches the setup's `CheckCodePage`. Java 21 converts its paths to that code page: with `runtime` in the folder HotSpot exits with `Failed setting boot class path.`, and with Java elsewhere SWT's `System.load` receives the path with `?` and fails. A short name does not help: `javaw.exe -jar` with the runtime and jar named by their 8.3 paths stops with `A JNI error has occurred` (measured in QLogg on CI; CI's bundle check repeats it). The arguments are the C runtime's split of `GetCommandLineW`, passed to `main` as Java strings with no ANSI step and no wildcard expansion. `main` runs on the first thread; the exit status is Java's, or 1 when `main` throws. With no Java found, a dialog: `QCaret needs an <x64\|ARM64> Java 21 or later. None was found in the runtime folder beside qcaret.exe, in JAVA_HOME or on PATH.` With Java found, a missing `lib\qcaret.jar` shows `QCaret cannot find <jar>.` and a jar the bootstrap's `main` does not load from shows `QCaret could not load <jar>.`, each naming the full path and exiting 1. A batch file that runs `qcaret.exe` waits until QCaret exits, unless the launch hands its files to a running instance; `start ""` returns at once. `qcaret.rc` adds the icon, the version resource and `qcaret.manifest` (`asInvoker`, the DPI awareness of Temurin's `javaw.exe`); `jni.h` comes from the build JDK and `jni_md.h` from the launcher source |
| `qcaret.cmd` (cmd.exe) | Runs `lib\qcaret.jar` with `runtime\bin\javaw.exe`, else `%JAVA_HOME%\bin\javaw.exe`, else `javaw.exe` on `PATH`, with no version or 64-bit check; `--enable-native-access=ALL-UNNAMED`, `-XX:MaxRAMPercentage=50`; then the arguments. Started as `cmd.exe /c ""<qcaret.cmd>" ..."` (Explorer, a shortcut, PowerShell, another program), it takes the arguments from `%cmdcmdline%` as the caller wrote them, before that cmd.exe's parse, and ends that cmd.exe with `exit`, so a command after an unquoted `&` never runs. From a command prompt or a batch file it reads `%*` back from an echoed `rem` line through a file in `%TEMP%`; where that fails, as under `cmd /q`, it runs nothing and prints `qcaret.cmd could not read its arguments through "<file>".` with exit 1. A name outside the ANSI code page arrives intact this way under console code page 65001 (measured on CI). Either way the script sets `QCARET_CMDLINE` to the argument text through delayed expansion, which follows parsing, and starts Java with `-Dqcaret.launcher=cmd` and no arguments; the bootstrap splits the variable by the C runtime rules (`qcaret-bootstrap`). Java reads the environment in UTF-16, so a name outside the ANSI code page arrives intact and the Java launcher expands no wildcard. The calling cmd.exe acts on an unquoted `\|`, `<` or `>` before the script runs; no file name holds one. Every line starts with `@`: a calling batch keeps its echo state, and the prompt path restores echo on after its read-back. `start "" /b` returns at once and gives Java the console's output: `-v`, `-h` and errors print when it is redirected or piped, and not in an interactive console, as with `qcaret.exe` (measured on Windows 11 26H2). Once its window opens QCaret closes both handles (`CmdStreams`), so a caller reading a pipe reaches its end while QCaret runs. A double-clicked `qcaret.cmd` leaves no console open (same host). Without Java it prints a message, pauses and exits 1. Neither launcher starts from an install path holding `;`, which splits the class path |
| `QCaret.app/Contents/MacOS/QCaret` | The `jpackageapplauncher` binary from the target JDK's `jdk.jpackage` module. It reads `Contents/app/QCaret.cfg` and starts `Contents/runtime` with `-XstartOnFirstThread`, `--enable-native-access=ALL-UNNAMED` and `-XX:MaxRAMPercentage=50`; the layout copies jpackage's |
| `QCaret.app/Contents/Resources/bin/qcaret` (POSIX sh, from `src/macos/qcaret`) | Follows `$0` symlinks with plain `readlink`, then `exec`s `Contents/MacOS/QCaret` by its path in the bundle with the arguments unchanged, so a process started through a link (the Homebrew cask's `qcaret`) has the bundle's identity and preferences domain. Same bytes in both macOS bundles. The CI `bundle` job starts the app through a link to it on both macOS runners |

### JVM options file

`qcaret.exe` and, outside Darwin, `bin/qcaret` append the options of
`qcaret.vmoptions` to their own. File locations, format and bounds are in the
user guide's [JVM options file](../docs/user-guide.md#jvm-options-file).

| | `qcaret.exe` | `bin/qcaret` |
|---|---|---|
| Files | `<exe folder>\qcaret.vmoptions` | `<home>/qcaret.vmoptions`, then `${XDG_CONFIG_HOME:-$HOME/.config}/qcaret/qcaret.vmoptions` (an `XDG_CONFIG_HOME` that is not absolute takes the default), skipped when `portable.txt` or `qcaret.conf` is in `<home>` or `<home>/bin`, as `SettingsLocation` marks portable mode |
| Parser | `vmoptions_parse` and `vmoptions_check` in `src/windows/launcher/vmoptions.c`, plain C11 with no Windows header; `read_vmoptions` in `qcaret.c` reads the file with `CreateFileW` and converts each option to the ANSI code page, in which HotSpot reads an option string (`WC_NO_BEST_FIT_CHARS`; a character outside it refuses the line) | Shell functions `read_vmoptions` and `vmoptions_memory`, builtins only; lengths are bytes under `LC_ALL=C`, which the script restores before Java starts; UTF-8 is not validated and an option passes as its bytes |
| Physical memory | `GlobalMemoryStatusEx` `ullTotalPhys` | `MemTotal` in `/proc/meminfo` |
| Fault | Dialog `QCaret cannot read <file>[, line <n>]: <reason>.`, exit 1, Java not loaded | The same text on stderr, exit 1, Java not started |
| Option Java rejects | `JNI_CreateJavaVM` fails: dialog `QCaret could not start Java with the options in <file>.`, exit 1 | Java's message and exit status |

The options are passed to `JNI_CreateJavaVM` or `exec` only after the whole of
each file is read and checked, so a fault passes none of them. HotSpot ends the
process itself, with its message on stderr and exit 1 and no dialog, for an
option it refuses after parsing (`vm_exit_during_initialization`; measured on
Linux with JDK 21.0.13 for `-Xmx1k`, which the 128m bound refuses first);
`JNI_CreateJavaVM` returns an error for an unknown option, a malformed size and
an out-of-range flag (measured the same way). The jpackage launcher of
`QCaret.app` ignores `JDK_JAVA_OPTIONS`, so the macOS app reads no options file
(measured on a Linux app image from the same JDK's `jdk.jpackage`;
`JAVA_TOOL_OPTIONS` took effect there).

### Names outside the ANSI code page

`qcaret.exe` passes a name outside the ANSI code page to QCaret unchanged, and
so does `qcaret.cmd` unless the name is typed at a prompt under a console code
page other than 65001. The Java launcher (`java -jar`, `javaw -jar`) reads its arguments in
the ANSI code page. Measured in QLogg on `windows-2025` and `windows-11-arm`,
ANSI code page 1252, with a CJK name and a fullwidth `a` (U+FF41) beside the
decoys `zz.txt` and `a.txt`; CI's bundle check repeats the `qcaret.exe` and
`qcaret.cmd` cases. Explorer's drop and ShellExecute pass the long name,
unquoted unless it holds a space; "Open with" quotes it.

| Launch | `qcaret.exe`, `qcaret.cmd` | `javaw -jar qcaret.jar` |
|---|---|---|
| Drop or ShellExecute, CJK | Opens the name | Java receives `??.txt` and expands it to every matching file; QCaret opens no file named at that launch and shows a message naming the pattern |
| Open with or quoted, CJK | Opens the name | Not opened; the message names `??.txt` |
| Any form, U+FF41 | Opens the name | Java receives `?.txt`, as in the CJK rows |
| Typed at a prompt under console code page 437, CJK | `qcaret.exe` opens the name; `qcaret.cmd` reads `%*` back in that code page, so QCaret receives `??.txt` and opens nothing (65001 opens it) | Not measured |

### Signing

`-Dqcaret.sign=<command>` signs the Windows executables: the `exe` target runs
the command on each `qcaret.exe` after `PeTimestamp` and before any archive or setup
takes it, and makensis runs it on each uninstaller and setup. The command
takes the file as its only argument and signs it in place. CI passes
`.github/scripts/sign.sh`, which signs with Authenticode through Azure
Artifact Signing with an RFC 3161 timestamp, on a push to `main` or a `v*` tag
only ([docs/ci.md](../docs/ci.md#signing)). Without the property nothing is
signed, so local and container builds match the CI build's unsigned hashes.
`qcaret.cmd` cannot carry a signature. The runtime keeps Temurin's signatures
([docs/ci.md](../docs/ci.md#signing)).

`rcodesign` 0.29.0 ad-hoc signs each `QCaret.app` on Linux with
`src/macos/qcaret.entitlements` (`allow-jit`,
`allow-unsigned-executable-memory`, `disable-library-validation`), which the
JVM needs under the hardened runtime. rcodesign cannot sign a shell script as
the main executable, which is why the macOS launcher is the jpackage binary.
`Resources/bin/qcaret` sits outside `Contents/MacOS`, so the seal records it as
a resource hash: codesign stores a script under `Contents/MacOS` as nested code
with its signature in extended attributes, and on the default case-insensitive
volume `MacOS/qcaret` is `MacOS/QCaret`.
The `bundle` CI job runs `codesign --verify
--deep --strict` on the unzipped `QCaret.app`.
`-Dqcaret.macsign=<command>` runs the command on each `QCaret.app` after the
ad-hoc signature, before the zip and disk image take it, and on each disk
image, with `RCODESIGN` set to the rcodesign binary; unset, nothing more is
signed. CI passes `.github/scripts/macsign.sh`, which signs with the Developer
ID certificate, the hardened runtime and an Apple timestamp, then notarizes
and staples, on a push to `main` or a `v*` tag only
([docs/ci.md](../docs/ci.md#macos-signing)).

## Icons

`src/icons/qcaret.svg` is the OS-facing icon (window, taskbar, Dock, `.exe`,
`.icns`); `qcaret-light.svg` is for in-app use with the light palette.
`tools/icons.sh` renders `qcaret.ico`, `QCaret.icns` and the PNGs in
`qcaret-ui-swt` from them; the build uses the committed outputs. The package
icons and installer bitmaps are rendered at build time
([Installers and packages](#installers-and-packages)).

## Testing

`SmokeTest` (tag `swt`) runs at `integration-test` against the built jar and,
on linux-x86_64, the extracted bundle:

| Case | Checks |
|---|---|
| `java -jar qcaret.jar -v` | Prints the manifest version as its first line |
| `-v` through `ExeLoaderProbe` | Started as `qcaret.exe` starts it, through a `URLClassLoader` over a copy of the jar in a folder with a CJK name, prints the same line; skipped where file names cannot hold CJK |
| Jar content | Digests hold no CR and each `natives.` list is in name order |
| Jar notices | `META-INF/` holds `LICENSE`, `NOTICE` and `THIRD-PARTY.txt` |
| `java -jar qcaret.jar` | Opens a 900 x 600 window at 50,40 (within one point at a fractional zoom, the location clamped into the work area as placement clamps it, and not checked under GTK 4, which cannot move a window) and writes no `logs` folder |
| Linux bundle with `-l`, `PATH` holding only `uname` and `readlink` | Reports its own `runtime/` as `java.home`, opens the same window, logs `First paint of file text` (the line `qcaret-bench` times), and after SIGTERM leaves one `qcaret-<pid>.log` holding the shutdown hook's line and no other file in `logs` |
| Linux bundle runtime | `runtime/release` lists `jdk.charsets`, `jdk.localedata` and `java.management`; `runtime/bin` holds no `keytool`; every encoding in `SmokeTest.ENCODINGS` is supported (`CharsetProbe`) |
| Linux bundle `bin/qcaret`, stub `runtime/bin/java` | `qcaret -m --gtk4 -- --gtk4` passes `SWT_GTK4=1`, the JVM options, `-jar <home>/lib/qcaret.jar`, `-m`, `--`, `--gtk4` |

The module's other test classes and probes:

| Class | Covers |
|---|---|
| `DesktopEntryTest` (POSIX) | `install-desktop-entry` run from install folders whose names hold a space, `%`, `\`, `"`, `$`, a backtick, `&`, `\|`, `;`, `'` and `(` writes an `Exec` that decodes, by the Desktop Entry rules, to the folder's `bin/qcaret` and `%F`, and that `desktop-file-validate` accepts where installed; `--uninstall` removes the entry |
| `MacCommandLineScriptTest` (POSIX) | `src/macos/qcaret` run against a stub `Contents/MacOS/QCaret` through an absolute link inside a linked folder, a relative link chain and directly runs the stub by its real path in the bundle with the arguments unchanged |
| `VmOptionsTest` (Linux, macOS) | Compiles `vmoptions.c` with `src/test/c/vmoptions_probe.c` by the host `cc` under AddressSanitizer and UndefinedBehaviorSanitizer, and runs it on generated files: order, comments, blank lines, trimming, BOM, CRLF, UTF-8 to UTF-16, the three limits at and over each, invalid UTF-8 in an option and a comment, and each memory bound with 16 GiB and with unknown physical memory, with the exact reason text |
| `LauncherScriptVmOptionsTest` (Linux) | `src/bin/qcaret` under `/bin/sh`, `dash` and `bash`, each where installed, against a stub `runtime/bin/java` printing `LC_ALL` and its arguments: both files and their order, `XDG_CONFIG_HOME` unset or relative, the portable markers, quotes, `$`, backquotes and backslashes passed as written, byte lengths under a UTF-8 `LC_ALL`, which reaches Java unchanged, the limits, an unreadable file, and the memory bounds against the host's `MemTotal`; a fault prints one line and Java does not run |
| `NsisFilesTest` | Runs `src/build/NsisFiles.java` with the source launcher on a mock bundle tree and checks the `QCARET_OWNED_NAME` macro: one test per top-level entry, sorted by name, `$` written `$$`; and `QCARET_UNINSTALL_FILES`: a `Delete /REBOOTOK` per file, then an `RMDir /REBOOTOK` per folder, deepest first |
| `CharsetProbe` | Run by the bundle's `java`; fails unless every encoding in `SmokeTest.ENCODINGS` is supported |
| `LauncherProbe` | Run as `lib\qcaret.jar` under `qcaret.cmd` by `check-bundle.ps1`; writes `java.home`, the class path, the JVM options and the arguments, as the bundle's `CmdArguments` reads them, to the file `QCARET_PROBE_OUT` names |

### CI bundle check

The CI `bundle` job runs each archive on its own runner through
`.github/scripts/check-bundle.sh` (Linux, macOS) or `check-bundle.ps1`
(Windows). A Linux or Windows archive must hold `portable.txt` and no
`qcaret.conf`. For the target's bundle and then the universal zip, which runs
on setup-java's JDK (on Windows through `qcaret.cmd`, whose `javaw.exe` child
must be that JDK's):

| Check | Linux, macOS | Windows |
|---|---|---|
| Runtime | `os.arch`, `jdk.charsets`, `jdk.localedata`, `java.xml`, `java.management`, no `bin/keytool`; on a macOS bundle `codesign --verify --deep --strict`, and `Resources/bin/qcaret` executable and equal to `src/macos/qcaret`, both launches starting through a link to it | The same, with no `keytool.exe`. `qcaret.exe`: its PE machine, `java.home` in its log (the bundle's `runtime`), a main window owned by the `qcaret.exe` process and no child process. `qcaret.cmd`: the `javaw.exe` child's image (the bundle's `runtime\bin\javaw.exe`, or the JDK's) and PE machine |
| Log read | `-d 1` on stderr | `-l`, `logs\qcaret.log`: neither launcher's output is captured |
| Started | `Main window open`, `Grammars read: 0 skipped`, no `Unhandled failure` or `UI task failed` | The same |
| Handoff | A second `bin/qcaret`, or on macOS the link to `Resources/bin/qcaret`, exits 0; the primary logs `Handoff of 1 files taken` | The same; for `qcaret.cmd` the second launch goes through `javaw.exe`, because `qcaret.cmd` returns before Java ends |
| Native access | No `WARNING: A restricted` in either launch's output | The second `qcaret.exe` prints no `restricted method` on stderr; the `qcaret.cmd` child's command line holds `--enable-native-access=ALL-UNNAMED`; two more handoffs through `java.exe` with standard error captured: with the flag no `restricted method`, without it the warning, which shows the foreground grant linked |
| `qcaret.cmd` | None | Started and Handoff through `qcaret.cmd`. In the bundle, over `LauncherProbe`: from folders named `with space` and `amp & pct 100%`, the folder's `runtime`, its `lib\qcaret.jar`, `--enable-native-access=ALL-UNNAMED`, `-XX:MaxRAMPercentage=50`, `-Dqcaret.launcher=cmd` and 11 quoted arguments holding a space, `&`, `^`, `%`, `!`, `(`, `)`, `'` or nothing; through ShellExecute, as Explorer drops them, unquoted `<folder>\a&mark`, `c^d.txt`, `e!f.txt`, `g%h%.txt` with `h` defined, `(p).txt`, `café.txt` and a quoted `"x y&mark.txt"`; at a command prompt, `a^&mark`, `c^^d.txt`, `e!f.txt`, `g%q9z%.txt`, `i^\|mark`, `k^>l.txt`, `"x&y.txt"`, `(p).txt` and the 11 quoted arguments. Each name arrives unchanged and `mark.cmd` never runs; without `runtime`, `JAVA_HOME` before `PATH`, and exit 1 without either; `-v` prints the version |
| Names outside the ANSI code page | None | A CJK name beside a decoy `zz.txt` and a U+FF41 name beside `a.txt`, through `qcaret.exe` and `qcaret.cmd`, unquoted and quoted, by ShellExecute and from a console batch file under code page 65001, with `-l -d 2`: the log shows `Command-line file: <the name>` and names no decoy. With an instance running, an unquoted `qcaret.exe` launch of the CJK name exits 0, the instance takes the handoff and its title names the file. The CJK name typed after each launcher in a new console under its OEM code page (`cmd /k` running the line given in UTF-16) is recorded, not checked |
| Non-ANSI folder | None | The bundle in `C:\gate\<CJK>\qcaret`, with the short names on that path removed (`fsutil file setshortname`; the volume setting is unchanged): `qcaret.exe` with the runtime in the folder, then with it moved aside and `JAVA_HOME` naming the bundle's runtime, shows the dialog naming the folder and exits 1 once it closes; the second start's redirected standard error holds the same line in UTF-8. Recorded, not checked: a window start through the short paths before the removal and the runtime's `java.exe -version` |
| JVM options file | None | `qcaret.vmoptions` beside the bundle's `qcaret.exe`, UTF-8 with a BOM and CRLF, holding a comment, a blank line, an indented `-Xmx1280m` and `-XX:+PrintFlagsFinal`: `qcaret.exe -v` prints `MaxHeapSize` 1342177280 and then the version. A line over 4096 bytes, `-Xmx64m` and an unknown `-XX` option each show the dialog naming the file, and closing it exits 1. A `qcaret.vmoptions` in the current directory is not read |
| No Java | None | The bundle's `qcaret.exe` alone in a folder, with no `JAVA_HOME` and only `System32` on `PATH`: the dialog names its architecture and the places searched |
| No jar | None | The bundle's `qcaret.exe` alone in a folder, with `JAVA_HOME` naming the bundle's runtime: `QCaret cannot find <jar>.`; with a `lib\qcaret.jar` holding text, `QCaret could not load <jar>.`; closing either exits 1 |
| `call qcaret.cmd` | None | Batch files with echo on and with echo off call `qcaret.cmd` with output captured through a pipe: echo keeps its state after the call, and the pipe ends while QCaret runs |

A failed handoff opens its own window and does not exit, so each script bounds
the second launch at 60 s.

The same job then checks the installers, disk images and packages on that
runner:

| Script | Checks |
|---|---|
| `check-dmg.sh` | `hdiutil verify`, then `hdiutil attach -readonly -nobrowse`: the volume is named `QCaret`, is `hfs` and passes `fsck_hfs -n`, and holds only `QCaret.app`, `Applications`, a link to `/Applications`, and `.VolumeIcon.icns`, identical to `QCaret.app`'s `QCaret.icns`; Finder flags (`xattr -px com.apple.FinderInfo`) `0x4000` (invisible) on `.VolumeIcon.icns` and `0x0400` (custom icon) on the root folder. Every entry of `QCaret.app` has the zip's type, mode and link target (`stat`) and every file its SHA-256. Runs `check-bundle.sh` with `QCARET_HOME` set to the mounted `QCaret.app`, then detaches |
| `check-linux-packages.sh` | Installs the `.deb` with `apt`: version, `/usr/bin/qcaret` link, no `qcaret.conf` or `portable.txt`, `desktop-file-validate`, `StartupWMClass=QCaret`, every icon. Runs `check-bundle.sh` with `QCARET_HOME=/opt/qcaret` through `/usr/bin/qcaret`, which also requires a main window with `WM_CLASS` `"QCaret", "QCaret"`. Removes the package and checks the files are gone. Then, in `fedora:44` pinned by digest: `dnf install` of the `.rpm`, `rpm -V`, `qcaret -v`, no `qcaret.conf` or `portable.txt`, `dnf remove` |
| `check-notarized.sh` | On a push to `main` or a `v*` tag, the zip's `QCaret.app`: `codesign --verify --deep --strict`, a Developer ID Application authority for team `66629G7K4U`, `spctl -a -vv -t exec` with source `Notarized Developer ID`, `xcrun stapler validate`; the disk image: `codesign --verify --strict`, `spctl -a -vv -t open --context context:primary-signature` with the same source, `xcrun stapler validate`. Other runs print the skip reason |
| `check-signatures.ps1` | The setup and the portable zip's `qcaret.exe`: on a push to `main` or a `v*` tag Valid, signed by the certificate profile's subject ([Signing setup](../docs/ci.md#signing-setup)), timestamped; otherwise `NotSigned`. Lists the signatures of the runtime's `bin` files without failing |
| `installer-screenshots.ps1` | Walks the setup's pages by window message (all-users install with the desktop shortcut ticked, its uninstaller, a portable install) and saves each with `PrintWindow` to `installer-screenshots\`, uploaded as `installer-screenshots-<target>`. After each install an `explorer.exe` must have started `qcaret.exe`, and QCaret must have the shell's token elevation (0 for an unelevated shell; the hosted runners' shell is elevated); the all-users walk must write the common desktop shortcut and the `HKLM` `QCaret.Edit` verb and its uninstaller remove both, and the portable walk writes no shortcut. A fourth walk starts `/MACHINE /ELEVATED /NOEXPLORERMENU`, which must open on the components page with Back disabled and write no verb. Every page must show a bitmap control, each with `SS_CENTERIMAGE`; the log gives each control's client size and the window DPI |
| `check-installer.ps1` | 7-Zip extracts `welcome-<scale>.bmp` and `header-<scale>.bmp` from the setup: one of each per scale, with the sizes `InstallerArt` renders. The setup and each installed `uninstall.exe` request `asInvoker`, and each installed `uninstall.exe` is Valid and timestamped on a signed run, else `NotSigned`. For `/MACHINE` and then `/USER`: the Installed apps entry, the shortcut target, no desktop shortcut, `QCaret.File` in the `OpenWithProgids` of every extension `register-associations.cmd` lists with each default handler unchanged, a `.cmd` that ShellExecute still runs, no `qcaret.conf` or `portable.txt`, no QCaret process from the folder 5 s after setup exits; `check-bundle.ps1` with `QCARET_HOME` set to the installed folder; an install over it with `/DESKTOP` removes a stale runtime file, adds no `qcaret.conf`, and writes the shortcut to that scope's desktop only; with `qcaret.exe` started from the folder, `setup /S` with the scope's switch and `uninstall.exe /S _?=<folder>` each exit 7 with its message on standard error and leave the folder's files, the entry, `QCaret.File` and both shortcuts unchanged; once QCaret is stopped and its images released, a silent uninstall removes the folder, shortcuts and keys and keeps `%APPDATA%\QCaret`. An all-users uninstall with `LICENSE` held open without delete sharing removes the entry and Start menu shortcut and leaves every remaining file and the folder in `PendingFileRenameOperations`, which the check then restores. Each entry has its scope's key and DisplayName and no other scope's key. Then both scopes side by side, the per-user install over a seeded `HKCU` `QCaret` key: that key is deleted, `HKLM` `QCaret` and `HKCU` `QCaret.User` hold their names and folders, and each uninstaller removes only its own folder and key. A standard local user then runs `/S /USER` with the caller's profile variables, which must exit 3 with its message and write no entry or `\Programs\QCaret`; `/S /USER` with its own, which must run at medium integrity unelevated and install, `/S /MACHINE`, which must exit 5 with its message on standard error and write nothing to Program Files, and the uninstaller, then again around a `qcaret.vmoptions` of its own, which must stay with no 10 s wait for the folder. Then `/PORTABLE /DESKTOP`: a one-line `portable.txt` and no `qcaret.conf`, no registry entry, no Start menu or desktop shortcut, no QCaret started, QCaret writes its `-l` log in the folder, and an install over it keeps `portable.txt`, `qcaret.conf` and `logs\`. Exit 2 for `/USER` into the portable folder, into a folder holding only `qcaret.conf`, and for `/PORTABLE` under Program Files. Exit 6 with the message on standard error for `C:\gate\<CJK>\qcaret` with no choice, `/USER`, `/MACHINE` and `/PORTABLE`, with no folder or Installed apps entry written; `/USER` into `C:\gate\ascii\qcaret` installs. Each regular install and uninstall checks the `QCaret.Edit` key, its `Icon` and `command`, and that each listed extension's default verb (`AssocQueryString` `ASSOCSTR_COMMAND`) is the one read before any install. While installed it may also be `OpenWith.exe`, and QCaret's command where the type had no command or `OpenWith.exe` before: with no user choice, a type whose `OpenWithProgids` gains `QCaret.File` resolves to the Windows app picker when it has a program of its own and to `QCaret.File` when it has none (measured on both Windows runners). `/NOEXPLORERMENU` over a per-user install removes the key, keeps Open With, and leaves the default verbs as they read with the key. Then `register-associations.cmd` from the portable zip, unpacked into `Q & Caret (zip)`: its keys under `HKCU` only, default verbs unchanged, a `.cmd` still runs, Edit in QCaret in the context menu of a `.log`, the verb on a two-file selection (`FolderItems.InvokeVerbEx`) hands both files to the running QCaret, and `/u` removes every key. No uninstall, `/NOEXPLORERMENU` install or `/u` leaves a `Software\Classes\*` or `*\shell` key absent before the first install |
