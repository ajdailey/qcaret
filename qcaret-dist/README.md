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
the natives and notices of all six targets in `qcaret/lib/swt/<target>/`,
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

Each also holds `LICENSE`, `NOTICE` and `THIRD-PARTY.txt`, in `qcaret/` or
`Contents/Resources/`.

A Linux or Windows bundle's `lib/swt/` holds the target's natives and notices
from the fragment the jar carries, so the bootstrap verifies them against the
jar's digests and never writes there. The macOS bundle has no `lib/swt/`:
rcodesign re-signs every Mach-O file in the bundle, which changes the bytes the
digests cover, so the bootstrap extracts the natives from the jar into the user
cache.

`portable.txt` (from `src/dist/`, CRLF in the Windows zip) or `qcaret.conf` in
`qcaret/` selects portable mode on Linux and Windows; on Linux either in
`qcaret/bin/` also does, and `qcaret/` wins when both directories hold one
([Settings directory](../qcaret-app/docs/settings.md#settings-directory)). Only
the archives hold the marker, not the setup's bundle tree or the packages. No
archive holds `qcaret.conf`, which QCaret writes at its first save, so unpacking
a newer archive over a portable folder keeps the settings.

The runtime is linked by the build JDK's `jlink` from the target JDK's jmods:
Temurin 21.0.13.1+2, and 21.0.12.1+1 for windows-aarch64, which has no
21.0.13.1+2 build, downloaded once into `qcaret.cache.dir` (default
`~/.cache/qcaret-build`) and verified by SHA-256. The `modules` property and the
`runtime` and `windows-bundle` macros in `dist.xml` hold the module list, the
files removed from the runtime and the reason for each.

## File associations

| Target | File | Effect |
|---|---|---|
| macOS | `src/macos/Info.plist` `CFBundleDocumentTypes` | QCaret is an Alternate editor for text, source, XML, JSON, YAML and Markdown; files arrive as `SWT.OpenDocument` |
| Linux | `src/linux/install-desktop-entry`, `src/linux/qcaret.desktop` | Per user: writes the entry, with this tree's `bin/qcaret` in `Exec`, and the icon under `XDG_DATA_HOME`; `--uninstall` removes them |
| Windows | `src/windows/register-associations.cmd` | Per user, `HKCU` only: adds `QCaret.File` to each listed extension's `OpenWithProgids` and the `QCaret.Edit` Explorer menu verb; `/u` removes them |

None takes a default away from the user's current program. Each opens the file
through the normal launch, so a running instance receives it through the
handoff. The Windows setup and the Linux packages register the same lists
([Installers and packages](#installers-and-packages)).

## Installers and packages

Each is built from its target's bundle tree after the bundle archive, by the
`windows-installer`, `macos-dmg` and `linux-packages` macros. `InstallerArt.java`
renders the hicolor PNGs and the NSIS bitmaps from `src/icons/qcaret.svg` into
`target/installer/art`; the images hold no text, so host fonts do not change
them.

| Output | Tool | Contents |
|---|---|---|
| `qcaret-<version>-windows-<arch>-setup.exe` | `makensis` 3.09 from Ubuntu 24.04's `nsis` and `nsis-common` packages, unpacked with `dpkg-deb`; `src/windows/qcaret.nsi` | The bundle tree, installed per machine, per user or portable |
| `qcaret-<version>-linux-<arch>.deb`, `.rpm` | `nfpm` 2.49.2; `src/linux/nfpm.yaml` | `/opt/qcaret` (the bundle tree), `/usr/bin/qcaret` linking to `/opt/qcaret/bin/qcaret`, `/usr/share/applications/qcaret.desktop`, `/usr/share/icons/hicolor/*/apps/qcaret.png` and `scalable/apps/qcaret.svg` |

### Windows setup

`qcaret.nsi` builds one setup for both Windows targets, with three choices:
all users (`/MACHINE`, `$PROGRAMFILES64\QCaret`, `HKLM`), the current user
(`/USER`, `$LOCALAPPDATA\Programs\QCaret`, `HKCU`) and portable (`/PORTABLE`,
`portable.txt` only). Elevation, upgrades, refusals and exit codes, the
Explorer verb, uninstall and the bitmaps are in [Windows
setup](docs/windows-setup.md).

### Linux packages

The package version is the project version with `-` replaced by `~`
(`0.2.0-rc1` as `0.2.0~rc1`, release `1`), so a release candidate sorts before
its release. The `.deb` depends on `libgtk-3-0t64 | libgtk-3-0` and `libc6 (>=
2.34)`, the `.rpm` on `gtk3` and `glibc >= 2.34`: the SWT 3.136 natives need
glibc 2.34. The package scripts are empty: the icon cache and desktop database
update through the distributions' file triggers.

The desktop entry is `src/linux/qcaret.desktop` with
`Exec=/opt/qcaret/bin/qcaret %F`:

- `StartupWMClass=QCaret` is the main window's `WM_CLASS` under GTK 3, which the
  GNOME dock needs to show the QCaret icon.
- It must not set `StartupNotify`: a second launch hands its files to the
  running instance and exits without mapping a window, so the desktop would
  show a busy cursor until its timeout.

### macOS disk images

`qcaret-<version>-macos-<arch>.dmg` is a zlib-compressed (UDZO) disk image
holding one HFS+ volume named `QCaret`, with no partition map: the bundle
tree's `QCaret.app`, an `Applications` link to `/Applications`, for drag
install, and `src/icons/QCaret.icns` as the volume icon. Finder opens it with
its default window: the image has no background picture or icon layout.

The writer is plain Java in `src/build/java`
(`io.github.ajdailey.qcaret.dist.dmg.DmgImage`), which `macos-dmg` compiles and
runs with the build JDK. Do not replace it with libdmg-hfsplus, which dates
catalog records with the current time and adds files in `readdir` order, so its
images differ between builds. Names must be printable ASCII without `:`, and
every mode is 755 or 644 from the owner-execute bit, so `macos-bundle` must set
the tree's modes to the zip's before signing.

## Reproducible output

Every archive entry, and every entry of `qcaret.jar`, is dated
`project.build.outputTimestamp` (parent POM; the release commit sets it to the
release date):

- Ant writes zip entry times in the host time zone, so `jar` and `zip` take
  `modificationtime` from `archive.time`, the instant's UTC wall time.
- GNU `tar` writes the `-portable.tar.gz` bundles, sorted by name, with one
  mtime, owner and group 0 and fixed modes; Ant's `tar` has no
  `modificationtime`.
- `qcaret.jar` is byte-identical across build hosts under one JDK.
- `nfpm` and `makensis` store file times, so the `date-tree` macro dates their
  input first.
- `/usr/bin/qcaret` has an explicit mode in `nfpm.yaml`: without it the `.deb`
  depends on whether the build host has QCaret installed.
- `DmgImage` derives the volume UUID and the UDIF segment ID from the volume's
  SHA-256.
- `qcaret.exe` is linked without a time stamp; `PeTimestamp.java` writes the
  build instant and the PE checksum.
- jlink runs under `LC_ALL=C.UTF-8` and `-J-Xshare:off`: under a non-UTF-8
  locale, or with another CDS archive in the build JDK, it writes a different
  `lib/modules`.

`.github/scripts/check-reproducible.sh` builds twice, the second time under
another time zone, umask and locale, and compares the SHA-256 of every file in
`dist/` (archives, disk images, installers and packages), both `qcaret.exe`
builds and every module jar. The version is part of the output: two builds
compare equal only with the same `-Drevision`, so the `release` job passes the
tag's.

## Release artifacts

`package -Psbom org.cyclonedx:cyclonedx-maven-plugin:makeAggregateBom` writes
`dist/qcaret-<version>-sbom.cdx.json`, a CycloneDX aggregate SBOM of the modules
and their compile and runtime dependencies (`qcaret-bench` excluded). The goal
runs once, in the parent, after every module has packaged, and reads the module
jars from the reactor. Do not bind it to `package`: the parent's `package` runs
before the modules build, so the goal requests their jars from Maven Central. The
`sbom` profile here adds the six SWT fragments as dependencies so the SBOM
lists them; `stage-lib` excludes `org.eclipse.platform`, so the archives are
unchanged.

`.github/scripts/sbom-components.sh` runs after the goal in CI's `package`
job, the container build and the local command in
[building](../docs/building.md#sbom):

- It adds the Temurin releases `dist.xml` downloads, the llvm-mingw release
  whose mingw-w64 runtime `qcaret.exe` links, and NSIS, with versions read
  from `dist.xml`.
- It exits 1 when the SBOM lacks one of them or the root component
  (`qcaret-parent`), or a purl holds a build-host path (`/home`, `/tmp`,
  `/Users`, `/runner`).
- `sbom-components.sh check FILE` runs only the check; the `release` and
  `continuous` jobs run it on the downloaded SBOM before publishing.

The archive and SBOM names carry the version `-Drevision` sets. The CI values,
the draft Release, `continuous` and the release steps are in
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
| `bin/qcaret` (POSIX sh) | Java from `<home>/runtime`, else `$JAVA_HOME`, else `PATH`, with `--enable-native-access=ALL-UNNAMED` and `-XX:MaxRAMPercentage=50`, plus `-XstartOnFirstThread` on Darwin, elsewhere the [JVM options file](docs/launchers.md#jvm-options-file). `--gtk4` before `--` sets `SWT_GTK4=1`; after `--` it is a file name. More [below](#binqcaret) |
| `qcaret.exe` (C, GUI subsystem) | Runs Java in its own process through `jvm.dll` ([qcaret.exe](docs/launchers.md#qcaretexe)) |
| `qcaret.cmd` (cmd.exe) | Runs `lib\qcaret.jar` with `javaw.exe` ([qcaret.cmd](docs/launchers.md#qcaretcmd)) |
| `QCaret.app/Contents/MacOS/QCaret` | The `jpackageapplauncher` binary from the target JDK's `jdk.jpackage` module. It reads `Contents/app/QCaret.cfg` and starts `Contents/runtime` with `-XstartOnFirstThread`, `--enable-native-access=ALL-UNNAMED` and `-XX:MaxRAMPercentage=50` |
| `QCaret.app/Contents/Resources/bin/qcaret` (POSIX sh, from `src/macos/qcaret`) | Runs `Contents/MacOS/QCaret` by its path in the bundle, so a process started through a link (the Homebrew cask's `qcaret`) has the bundle's identity and preferences domain; a launcher started through a symlink has neither |

`qcaret.cmd` and `java -jar` do not start from an install path holding `;`,
which splits the class path.

`qcaret.exe`, `qcaret.cmd`, the JVM options file and file names outside the ANSI
code page are in [Launchers](docs/launchers.md).

### bin/qcaret

- Off Darwin, below glibc 2.34, it prints the message, shows it in the first
  dialog tool installed and exits 5, with the same rules as
  `LinuxSystemRequirements` in the bootstrap. Change both together.
- In explicit and portable mode it exports `MESA_SHADER_CACHE_DIR` and
  `__GL_SHADER_DISK_CACHE_PATH` as `<settings>/cache/shaders` unless already
  set, and creates that folder owner-only in an existing settings directory the
  user owns.
- It runs only `uname`, `readlink`, `mkdir`, `getconf` and the dialog tools
  besides Java. `readlink -f` is not used: older macOS lacks it.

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

`rcodesign` ad-hoc signs each `QCaret.app` on Linux with
`src/macos/qcaret.entitlements`, which the JVM needs under the hardened runtime.
rcodesign cannot sign a shell script as the main executable, so the macOS
launcher is the jpackage binary. Keep `Resources/bin/qcaret` outside
`Contents/MacOS`: codesign stores a script there as nested code with its
signature in extended attributes, and on the default case-insensitive volume
`MacOS/qcaret` is `MacOS/QCaret`.

`-Dqcaret.macsign=<command>` runs the command once with every `QCaret.app` as
arguments, after the ad-hoc signature and before the zips and disk images take
them, and once with every disk image, with `RCODESIGN` set to the rcodesign
binary; unset, nothing more is signed. CI passes `.github/scripts/macsign.sh`,
which signs with the Developer ID certificate, the hardened runtime and an
Apple timestamp, then notarizes the files at once and staples, on a push to
`main` or a `v*` tag only
([docs/ci.md](../docs/ci.md#macos-signing)).

## Icons

`src/icons/qcaret.svg` is the OS-facing icon (window, taskbar, Dock, `.exe`,
`.icns`); `qcaret-light.svg` is for in-app use with the light palette.
`tools/icons.sh` renders `qcaret.ico`, `QCaret.icns` and the PNGs in
`qcaret-ui-swt` from them; the build uses the committed outputs. The package
icons and installer bitmaps are rendered at build time
([Installers and packages](#installers-and-packages)).

## Testing

`SmokeTest` runs the built jar and bundle, and the CI `bundle` job runs each
archive, setup, disk image and package on its own runner
([TESTING.md](TESTING.md)).
