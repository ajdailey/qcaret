# Files and encodings

Paths, locks, atomic and safe writes and checksums (`core.io`), encodings, line
endings and bounded text reads (`core.text`), and utilities (`core.util`), of
[qcaret-core](../README.md).

## Paths

Every path from outside the process goes through `SafePaths`.

| Method | Rule |
|---|---|
| `userFile` | Refuses empty, NUL and, on Windows, device forms (`\\.\`, `\\?\`, `CON`, `COM1`...) with a `PathFormException` naming the `reason()`. An existing path resolves to its real path and must be a regular file; a missing one needs an existing parent directory |
| `settingsDirectory` | Absolute, normalized, created with POSIX `rwx------` where supported, resolved to its real path, must be a directory that `FolderTrust.refusal` accepts under parents that `FolderTrust.ancestorRefusal` accepts (`ParentFolderException` otherwise), or one named to `acceptUntrusted` or under it ([Settings folder trust](#settings-folder-trust)) |
| `parentRefusal` | The parent check alone, for a settings folder that need not exist yet |
| `child` | A fixed name matching `[A-Za-z0-9._-]+`, resolved inside the directory |
| `holdLock`, `releaseLock` | Name and forget a lock file the process holds, compared by real path and file key; `userFile` and `SafeSave.save` refuse it under any name, hard links included. Windows has no file key, so a hard link is not recognized there |

A regular file is required because a FIFO blocks the reader and a device never
ends. `DocumentFiles.estimate` and `load` open through `OsTraits.regularOpen`,
so a FIFO swapped in after the check is refused without blocking. A held lock
file is refused because a save replaces the file: the lock stays on the old one,
and the next process to try the lock takes the new one.

An editor opens whatever file its user names, so a user file path is
canonicalized and type-checked, not contained.

### Settings folder trust

Another account that can write the settings folder can plant a symbolic link
there, and a save through it overwrites any file the user can write. An
account that can rename an entry in a folder above it can swap the whole
settings folder for its own. The checks go through `OsTraits.folderTrust()`:

- `SafePaths.settingsDirectory` refuses a folder another account owns or can
  write, with an `IOException` naming the owner or the writer. Every settings
  folder and subfolder QCaret writes goes through it: the launch (an existing
  per-user folder exits 1; a portable or `--settings` folder logs a WARN and
  is named to `SafePaths.acceptUntrusted`, which skips the checks for that
  folder and every folder under it, since on Windows a subfolder inherits the
  folder's ACL), `macros`, `recovery` and each instance folder, `logs`,
  `cache`, `replace-backups`.
- A folder that passes then has its parents walked by
  `FolderTrust.ancestorRefusal`, on the path as given and on its real path: one
  name at a time from the root, following each link (40 at most), each folder
  checked as the parent of the next entry and each link by its owner. A refusal
  throws `ParentFolderException`. At launch, `SettingsFolderCheck` logs one
  WARN and accepts the folder through `acceptUntrusted` for every folder kind,
  per-user included, since a parent's permissions are often outside the user's
  control; a missing per-user folder is then created. A path whose parents
  passed is not walked again in the process. Link targets in
  `SettingsLinks.resolve` get no parent walk.
- `SettingsLinks.resolve` runs before each read or write of a settings file:
  `qcaret.conf`, the session, macros, the error marker, themes and grammars. It
  follows a link only when `linkRefusal` accepts the link and `refusal`
  accepts the folder of each hop and of the final target; folders further up
  are not checked. A refused link throws, so the caller's read or save fails
  with a WARN. Read through `SettingsLinks.open`, which opens the result
  with `RegularOpen.openNoFollow`, and write the result with
  `AtomicFiles.writeReplacingLink`. A link swapped in at the result after
  the check is then refused on read and replaced on write, and a FIFO or
  device there is refused without blocking.

No clean-up QCaret does by itself follows a link below the settings folder:
whoever can write a portable or `--settings` folder could name any folder of the
user. The settings folder itself may be a link.

- `SafePaths.passesLink` finds a symbolic link or a junction between a folder
  and a path. `FileLog.prune`, `CrashLog` and `SessionCopy` still write to a
  linked `logs` folder and delete nothing there. `PlatformSetup` and
  `WindowsFileConfinement` refuse the WebView2 folder behind one.
- `RealFolders.isFolder` and `isFile` tell a real entry from a link, junction or
  FIFO. The recovery folders and `ReplaceBackups.prune` ask it for each entry.
- On Windows the JDK reports `isOther` for every reparse point but a symbolic
  link: a junction, and also a folder of a cloud client or a file on a
  deduplicated volume. `ReparsePoints.leadsAway` tells them apart by where the
  entry leads. Do not refuse an entry for `isOther` alone.
- `Files.isRegularFile` with `NOFOLLOW_LINKS` is false for a deduplicated file.
  To ask whether an entry is a regular file itself, call
  `RegularOpen.isRegular`, in a folder walk with the walk's attributes. A check
  that follows links needs none of this.
- List a folder with `FolderEntries.list`: a `DirectoryStream` that fails partway
  throws the unchecked `DirectoryIteratorException`, which passes a handler of
  `IOException`.
- A clean-up deletes only names QCaret writes, and a folder only when it is then
  empty, since an entry can be replaced between the check and the delete. DO NOT
  delete a tree there with `Files.walkFileTree`: it enters a junction it starts
  at.

When the user name, or on Windows the `USERPROFILE` accounts, do not resolve,
`FolderTrust.userLookupFailure` returns the reason, the launch logs it as one
WARN, and the checks skip the owner part: POSIX still refuses group and other
write, Windows trusts the owner with the accounts that resolved.

The guide copy goes through `AtomicFiles.writeReplacingLink`, and the log file
replaces a link at its name, so neither ever follows one. `SafeSave` follows
links: a document save writes the file the user opened.

| System | Folder accepted | Parent folder accepted | Link accepted |
|---|---|---|---|
| Linux, macOS (`PosixFolderTrust`) | Owner is `user.name`; no `OTHERS_WRITE`; no `GROUP_WRITE` unless the group is named `user.name` | Owner is `user.name` or uid 0; group write when the group is named `user.name`; otherwise group or other write only with the sticky bit and the next entry missing or owned by `user.name` or uid 0 (`unix:mode`) | Owner is `user.name`; above the settings folder, also uid 0 |
| Windows (`WindowsFolderTrust`) | Owner and each allow entry holding a right in `AclTrust.WRITE` that is not inherit-only name the user or a `AclTrust.profileAccounts` account (the owner and writers of `USERPROFILE`: `SYSTEM`, `Administrators`); a file store without ACLs is accepted | Owner and each applicable allow entry holding `DELETE_CHILD`, `WRITE_ACL` or `WRITE_OWNER` (`WindowsFolderTrust.RENAME`), and each holding `DELETE` on the next entry, name those accounts or `NT SERVICE\TrustedInstaller`. `AclTrust.WRITE` would refuse every drive root, where Authenticated Users may create folders. | Owner as for a folder; above the settings folder, also `TrustedInstaller` |

A group named like the user is the per-user private group that Ubuntu and other
Linux systems create, under a default umask of 002. `PosixFolderTrust` trusts
it by name and does not check its members; when `user.name` does not resolve,
no group is trusted. A parent refusal names the outermost refused folder, so
fixing it can surface the next.

## Process lock

`ProcessLock.tryAcquire` takes an exclusive lock on a file, which the OS
releases at process death. It returns null when the lock is held, by another
process or this JVM. Reading the file or closing another channel on it leaves
the lock held.

| System | Call | Detail |
|---|---|---|
| Linux, macOS | `flock(2)` through `Flock` | `open` with `O_RDWR`, `O_CREAT`, `O_CLOEXEC`, `O_NOFOLLOW`, mode 0600. `java.lang.foreign` by reflection, linked once per process; the API is a preview in Java 21 |
| Windows | `FileChannel.tryLock` | Opened with `NOFOLLOW_LINKS`, which the JDK refuses for a link. A lock belongs to its handle; no `java.lang.foreign` class loads |

A symbolic link at the lock path throws `IOException` on every system, so a
planted link never makes the lock create or lock the file it names. On Linux
and macOS a path whose bytes are not valid in the path encoding also throws:
`flock` gets the path's text, which names another file.

The launchers pass `--enable-native-access=ALL-UNNAMED`. Plain `java -jar` on
Linux and macOS prints the JDK's three `WARNING:` lines on stderr; an
`Enable-Native-Access` manifest entry does not remove them on Java 21.

A JDK that lacks a name, has a different signature or denies native access
fails the link, and `tryAcquire` throws `IOException`. Do not fall back to
`FileChannel.tryLock` on Linux or macOS: it takes a POSIX record lock, which
any closing channel drops and which does not conflict with `flock` on local
Linux, so two launches could both hold the file.

## Atomic writes

`AtomicFiles.write` puts the content in a temporary file in the target's
directory (POSIX `rw-------`), then moves it over the target with
`ATOMIC_MOVE`; on failure the target is unchanged and the temporary file
deleted. Nothing goes to `java.io.tmpdir`.

- `write` resolves a target that is a symbolic link first, dangling or not,
  as a save does: the temporary file goes in the directory of the file the
  link names, that file is replaced and the link stays a link.
  `writeOwnerOnly` and `writeReplacingLink` replace the link itself, so the
  content is never written where a link points.
- `write(Path, InputStream)` streams the content through a 64 KiB buffer.
- `writeOwnerOnly`, for a secret, where there are ACLs but no POSIX permissions
  (Windows), creates the temporary file in a new `.qcaret-` directory beside
  the target whose ACL is first set to one inheritable entry for the current
  user (`privateDirectory`). The file has that entry from creation, so no other
  account opens it before the content is written. Its ACL is then set to the
  entry explicitly; the move keeps it. The file's owner is then set to the
  user, since an elevated process's new file is owned by
  `BUILTIN\Administrators`.
- `writeOwnerOnly(Path, ContentWriter)` takes content too large for one array
  and forces it to disk before the move, and every 8 MiB meanwhile
  (`FORCE_BYTES`), so a caller that counts blocks sees the disk's progress.
- On Windows a refused move is tried for up to 250 ms: a target open elsewhere
  without delete sharing refuses it for that moment. `AtomicFiles.deleteIfExists`
  retries a refused delete the same way.

## Safe save

`SafeSave.save(target, baseline, content, token)` saves a user file. It runs on
a worker. Each write counts a step on the token (`CancellationToken.steps`), so
a waiter can tell a slow save from one that hangs.

1. A target that exists with a `FileStamp` (size, modified time, file key)
   other than `baseline` fails with `ExternalModificationException`; nothing is
   written. A missing target is written. `FileStamp.ABSENT` is the baseline of
   a file that did not exist. With a null `baseline` (Save As to another path, a
   copy, an export) an existing target is replaced without this check.
2. A symbolic link is resolved, so the link stays a link.
3. A target that exists and fails `Files.isWritable` fails with
   `AccessDeniedException`; nothing is written. On Windows that is the DOS
   read-only attribute or an ACL.
4. The content goes to `.<name>.<random>.qcaret-tmp` in the target's directory
   and is forced to disk, then the file moves over the target with
   `ATOMIC_MOVE`. Replacing a file, the temporary file is created owner-only,
   takes the target's group before the write, and takes the target's POSIX
   permissions or DOS hidden and system flags before the move. A new file takes
   the default mode. With a baseline and no target, a hard link (POSIX) or a
   move without replace (Windows) takes the name, and a file created there
   during the write fails the save as in step 1. For an existing target the stamp
   is read again just before the move, with the same result. POSIX ACLs and extended attributes are not copied. Where
   there are ACLs but no POSIX permissions (Windows), a target whose ACL
   differs from the one the temporary file took from the directory is written
   through a temporary file in a `privateDirectory` instead, given the target's
   ACL before the content, so no account the directory grants opens it first.
   Inherited entries of such a target become explicit. `SafeSave` checks the
   token on each write to the temporary file, so a `ContentWriter` need not; a
   cancel before the move leaves the target unchanged and deletes the temporary
   file.
5. The target is written in place (truncate, write, force) when it has more
   than one hard link (Linux and macOS: `unix:nlink`; Windows has no link
   count, so a save there replaces a hard-linked file and splits the link),
   its owner differs from the temporary file's, the user
   cannot give the temporary file its group, its directory is not writable, the
   target's ACL cannot be read or given to the temporary file, or
   the move fails five times 100 ms apart (Windows sharing violations). The
   token is checked before the truncate and never after it: an in-place write
   runs to its end, so Esc does not stop one on a large file. A failure partway
   leaves the target partly written.

## Binary detection

`BinaryDetector` calls a file binary when its first 64 KiB hold a NUL byte or
more than 10% C0 controls other than tab, LF, FF and CR. A UTF-16 or UTF-32
file is never binary.

## Checksums

`ChecksumAlgorithm` names MD5, SHA-1, SHA-256 and SHA-512 with their hex
lengths. `Checksums.ofFile` digests a file 64 KiB at a time, checking the
cancel token before each read; `Checksums.TextDigester` encodes text pieces
into a digest and fails on a char the charset cannot encode. `ChecksumList`
parses and writes `sha256sum` lines, and `ChecksumCheck` checks one line
against its file. The Tools menu built on them is in
[qcaret-app Tools](../../qcaret-app/docs/tools.md).

## Encodings

`TextEncoding` is a charset plus whether the file has its byte order mark; the
BOM is not text, and a save writes it back. BOM-sensing `UTF-16` and `UTF-32`
are taken as their big-endian forms. `TextEncoding.forName` returns null for a
name this Java lacks. `TextEncoding.MENU` lists the Encoding menu's charsets;
the bundle checks that the runtime has them are in [qcaret-dist
testing](../../qcaret-dist/TESTING.md).

`TextEncoding` replaces any charset named `windows-1252` with `Windows1252`, as
`Charsets.forName` and `Charsets.available`, the only charset lookups (an
ArchUnit rule; `Flock` excepted), do for that name and each alias.
`Windows1252` decodes the five bytes the JDK leaves undefined as the C1 code
point of the same value and encodes them back, so every byte round-trips.

`Encoders.writable` reports whether a charset has an encoder; a decode-only
charset such as `x-JISAutoDetect` has none, and `Charset.newEncoder` throws for
it, so every encoder user must check it first. `Encoders.reporting` returns an
encoder that reports a malformed or unmappable char instead of replacing it.

`EncodingDetector.detect` examines the whole file, in this order; `candidates`
lists the same choices from the file's first 64 KiB alone, for a caller that
tries each over the file (`DocumentFiles.load`):

1. BOM: UTF-8, UTF-32 LE/BE, UTF-16 LE/BE.
2. UTF-16 without BOM, by its zero bytes in the first 64 KiB.
3. Declared: an XML declaration, an HTML `meta charset` or a coding line
   (`coding:` or `coding=` in the first two lines, within the first 1 KiB),
   else a modeline's charset when the caller passes the file's tail (see
   [Modelines](#modelines)); used only when the whole file decodes strictly
   with it. A declared UTF-16 or UTF-32 is ignored.
4. Configured: the caller's EditorConfig charset (`LoadOptions.configured`),
   under the same strict-decode condition.
5. The whole file is valid UTF-8 (an empty file is).
6. The fallback (`LoadOptions.fallback`, windows-1252 in
   `LoadOptions.DEFAULTS`), or ISO-8859-1 when the fallback does not decode the
   file strictly.

A BOM or the UTF-16 pattern leaves no other candidate, so a BOM wins over a
declared or configured charset.

`forced` applies a user's charset, keeping a matching BOM as the file's BOM.

## Per-file settings

`FileSettings.of` combines a file's EditorConfig properties and its modelines,
a modeline's value replacing EditorConfig's: width, spaces or tabs, line ending,
charset, `trim_trailing_whitespace` and `insert_final_newline` (the last two
from EditorConfig only), plus the contributing `.editorconfig` paths and the
modeline kind. The app applies them ([Per-file
settings](../../qcaret-app/docs/documents.md#per-file-settings)).

| Property | Width and spaces |
|---|---|
| `indent_style = space` | Spaces; width `indent_size`, else `tab_width` |
| `indent_style = tab` | Tabs; width `tab_width`, else `indent_size` |
| No `indent_style` | Width `tab_width`, else `indent_size` |

A width outside 1 to 16 is ignored. `charset` is `latin1`, `utf-8`,
`utf-8-bom`, `utf-16be` or `utf-16le`; `declaredCharset` leaves out UTF-16,
which detection finds by its BOM or zero bytes, so a UTF-16 value sets only a
new file's encoding (with a BOM).

### EditorConfig

`EditorConfig.resolve` (`@WorkerThread`) reads `.editorconfig` in the file's
directory and each parent, up to one with `root = true` or the file system root,
and applies the matching sections farthest file first, in file order; `unset`
removes a property. Then the EditorConfig core libraries' defaults apply
(`indent_size = tab` for tab style, `tab_width` from a numeric `indent_size`).

| Case | Result |
|---|---|
| Path | The caller passes the real path; the walk uses its parents as named, and skips `/net/.editorconfig` for a file under `/net/<host>`, since it names a host |
| `.editorconfig` a symbolic link | Followed, unless it leads to another computer than its folder's or `LinkHops.follow` fails: then it contributes nothing, unread, and is named in `Result.problems` |
| `.editorconfig` a directory, FIFO or device | Skipped unread |
| Over 256 KiB or 10,000 lines, not UTF-8, unreadable, a line that is not blank, a comment, a section or `key = value` | Contributes nothing, its `root` included; named in `Result.problems` |
| A section whose expression does not compile, or whose match reads the path more than `BoundedChars.lineLimit` times | Matches nothing; the other sections apply; counted in `Result.problems` |
| Section matches of one `resolve` past 4,194,304 path reads (`MAX_MATCH_READS`) in all | Every remaining section matches nothing; counted in `Result.problems` |

`EditorConfigGlob` compiles a section name to a regular expression over the
path below the file's directory (glob table in its Javadoc): a name without `/`
matches at any depth, one with `/` is anchored.

### Modelines

`Modelines.parse` reads vim modelines in the first and last 5 lines and Emacs
file variables (the `-*- -*-` line, on line 2 after a `#!` line, and a
`Local Variables:` block ending in `End:` in the last 3,000 chars); its
Javadoc lists the options. vim's values replace Emacs's, and only a recognized
option makes a modeline count. `Modelines.codingLine` is the coding line rule
of [detection](#encodings); `TextModelines.read` (`core.document`) parses a
document's text from its two ends, at most 64 Ki chars of the first lines.

## Line endings

`LineEndingStats` counts LF, CR LF and CR breaks and reports the dominant and
mixed state; `LineEndingStats.Counter` counts a text read in pieces.
`LineEnding` names the three kinds.

## Bounded reads

`BoundedChars` is a `CharSequence` over a line that throws `LimitReached` once
`charAt` passes a read count, and checks a `CancellationToken` every 4,096
reads, so a backtracking regex over it ends. `lineLimit` is `8 * length +
65,536`.

## Log text

`LogText.oneLine` reduces a value that did not originate in QCaret's code (a
path, a pattern, an exception message) to one line before it reaches a logger:
C0 controls, DEL, NEL, U+2028 and U+2029 become `_`, and the result is cut at
1,024 chars. `LogText.reason` gives an I/O failure without its paths: the
exception's simple class name, plus `FileSystemException.getReason()` when
there is one or the message of a `LimitExceededException`. Use it where a log
line must not carry a path; the message of a `FileSystemException` and of many
plain `IOException`s holds the paths. `LogText.message` gives a failure's
message on one line, or its simple class name when the message is null or
blank; use it in a failure notice. `config/findsecbugs-taint.txt` registers all
three with find-sec-bugs as removing CR and LF.

## Utilities

| Class | Contract |
|---|---|
| `Checks` | `atLeast` and `notNegative` throw `IllegalArgumentException` naming the argument |
| `Streams` | `readLimited` reads a stream to its end and throws `IOException` once it passes the limit, so an oversized file is refused rather than truncated |

### Operating system

`OsTraits` answers each question whose answer differs by operating system, one
class per system. A value is a method; behavior that differs is the
`DeviceNames`, `FileConfinement`, `FileUrls`, `ForegroundRights`,
`DialogMemory`, `RegularOpen` and `FolderTrust` seams that `deviceNames`,
`fileConfinement`, `fileUrls`, `foregroundRights`, `dialogMemory`, `regularOpen`
and `folderTrust` return. `OsTraits.current()` is chosen once
from `os.name`: a name starting `Windows` or `Mac`, ignoring case, picks that
system, and any other name picks Linux. Only `core.util.os` reads `os.name` in
core, app and the launcher (`ArchitectureTest.osNameOnlyInTheOsSeam`); tests
take another system's answers from `OsTraits.of(name)`.

| Method | Caller | Windows | macOS | Linux |
|---|---|---|---|---|
| `fileNamesIgnoreCase` | `NameFilter.PLATFORM_IGNORES_CASE` | true | true | false |
| `fileLock` | `ProcessLock`, `Flock.Constants` | `CHANNEL` | `FLOCK_MACOS` | `FLOCK_LINUX`; `FLOCK_LINUX_ARM64` where `os.arch` is `aarch64` or `arm64` |
| `deviceNames` | `SafePaths`, `ChecksumCheck.file`, `LinkTarget`, `LinkHops`, `LocalFiles`, `EditorConfig`, `DirectoryListing`, `FileIndex` | `WindowsDeviceNames`: refuses device paths, a new name ending in a dot or space, a UNC entry off the list's share; `onNetwork` for a UNC path off the folder's share | `MacDeviceNames`: refuses nothing; `onNetwork` as on Linux, ignoring case and a leading `/System/Volumes/Data` | `FileNames`: refuses nothing; `onNetwork` for `/net` itself and `/net/<host>` of another host than the folder's |
| `userSettings` | `SettingsLocation` per-user mode | `%APPDATA%\QCaret` | `~/Library/Application Support/QCaret` | `$XDG_CONFIG_HOME/qcaret`, else `~/.config/qcaret` |
| `launcherDirectory` | `SettingsLocation` portable marker beside `bin/qcaret` | null | null | `<qcaret.home>/bin` |
| `fileConfinement` | `PlatformSetup` | `WindowsFileConfinement`: WebView2's data in `<settings>\cache\webview2`, granted to the user ([below](#browser-data-folder)) | `MacFileConfinement`: nothing moves | `LinuxFileConfinement`: in explicit and portable mode, `user.home` in the settings directory |
| `foregroundRights` | `Launcher.handOff` | `WindowsForegroundRights`: user32 `AllowSetForegroundWindow(ASFW_ANY)` | `NoForegroundRights` | `NoForegroundRights` |
| `dialogMemory` | `StartFolder`, before a file dialog | `NoDialogMemory`: nothing | `MacDialogMemory` | `NoDialogMemory` |
| `fileUrls` | `LinkTarget.fileUrl` | `WindowsFileUrls`: drive and `file://server/share` forms | `PosixFileUrls`: the path's bytes, escaped | `PosixFileUrls` |
| `folderTrust` | `SafePaths.settingsDirectory`, `SettingsLinks` | `WindowsFolderTrust` ([rules](#settings-folder-trust)) | `PosixFolderTrust` | `PosixFolderTrust` |
| `fontDirectories` | `FontFiles.installedFamilies` | `%WINDIR%\Fonts`, `%LOCALAPPDATA%\Microsoft\Windows\Fonts` | `/System/Library/Fonts`, `/Library/Fonts`, `~/Library/Fonts` | `~/.fonts`, the XDG data `fonts` folders |
| `hidden` | `HiddenFiles` | the entry's own DOS hidden attribute, not a junction's or link's target's | `Files.isHidden` | `Files.isHidden` |
| `runsInsteadOfOpening` | `WorkspaceController` Open in Default Application | `RunnableTypes.windows` with `PATHEXT` | `RunnableTypes.mac`, or the execute bit | the execute bit |
| `watchServiceByDefault` | `ExternalChanges`, for the `FileMonitor` it creates | true | false: the JDK 21 `WatchService` scans each directory every 2 s | true |
| `regularOpen` | `DocumentFiles`, `LocalFiles`; `openNoFollow` for `SettingsLinks.open` and `EditorConfig`; `openNoFollowHeld` for `EndpointCheck`; `openAppend` for `LogFileHandler`; `isRegular` for `RealFolders`, `SafePaths.userFile`, `EditorConfig`, `EndpointCheck`, the log clean-up and the walks of `FileIndex` and `FileSearch` | `WindowsRegularOpen`: a plain open, then the type (no FIFO in the file namespace); `openNoFollow` refuses a link, then opens with `NOFOLLOW_LINKS`, which the JDK refuses for a link swapped in, or without it for a reparse point in its own place, then the type again; `openNoFollowHeld` adds `NOSHARE_DELETE`; `openAppend` creates the file and refuses a link | `PosixRegularOpen`: `open` with `O_NONBLOCK`, the type read through `/dev/fd/<n>`; `openNoFollow` adds `O_NOFOLLOW`, and `openNoFollowHeld` is the same open; `openAppend` creates a missing file `rw-------`, then opens with `O_WRONLY`, `O_APPEND` and `O_NOFOLLOW` | as macOS, through `/proc/self/fd/<n>` |

`PosixRegularOpen` links libc `open` and `close` through `java.lang.foreign` by
reflection, once per process. The open returns at once for a FIFO; a regular
file is then opened through its descriptor entry, so the channel or stream uses
the file the type check saw. `openAppend` returns a stream and not a
`FileChannel`, which an interrupt of the writing thread closes. The type is instead checked before
and after a plain open, which a FIFO swapped in between can block:

- when linking fails or the descriptor folder is missing;
- for a path that cannot be passed to `open` as UTF-8 text.

`MacDialogMemory` reads and removes the preference `NSOSPLastRootDirectory`,
which Apple does not document, through CoreFoundation and `java.lang.foreign`.
It takes the path from the bookmark data and must not resolve the bookmark:
that reaches for the folder and hangs with it. A call that fails logs a WARN,
and the dialog opens as before.

`LinkHops.follow` walks a path one name at a time through its symbolic links
(40 at most) and returns where it leads: `LOCAL`, or `NETWORK` or `DEVICE` with
the path at the first such name, which it does not examine. A file on the
network is walked past its own share or `/net/<host>`. A Windows target such as
`\dir` is taken from the link's drive. `LinkHops.check` refuses the last two.
`LocalFiles` reads a file named by content, such as a Markdown image: `read`
opens the path `check` returns through `regularOpen` and stops at its limit
whatever the size said (`LimitExceededException`).

#### Browser data folder

`FileConfinement.placeBrowserData` throws nothing: on a failure it calls
`BrowserData.failed`, where `PlatformSetup` logs one WARN, and returns false;
the Browser preview renderer is then unavailable
([launcher](../../qcaret-launcher/README.md#before-the-display)). A delete of
the folder's contents calls `BrowserData.cleared`, where `PlatformSetup` logs
one INFO line. Linux and macOS return true without touching `BrowserData`.
`WindowsFileConfinement`:

- Sets `org.eclipse.swt.browser.EdgeDataDir` to the folder `BrowserData.folder`
  creates. WebView2 writes the folder as the unelevated user, even under an
  elevated QCaret.
- Adds one inheritable full-access ALLOW entry for the user (`Accounts.user`,
  never the folder's owner) after the leading DENY entries, unless one already
  lets the user write.
- When it adds the entry, or a directory directly inside lacks a user write
  entry, first deletes the folder's contents without following links: Windows
  does not pass a new inheritable entry to existing children.
- Fails for a folder that is a link or a junction, before it reads the ACL.
- Fails on a DENY write entry naming the user, before any delete. A DENY entry
  for a group (Everyone, Users) is not checked: Java cannot test the token's
  group membership.

`RunnableTypes` lists the extensions a system runs, or follows to another
target, when asked to open the file with its default application.
`windows(name, pathext)` matches `RunnableTypes.WINDOWS` and each `PATHEXT`
entry starting with `.`, ignoring case, after dropping trailing dots and spaces
as Windows does. `mac(name)` matches `RunnableTypes.MAC`: Terminal runs
`.terminal`, `.command` and `.tool`, Jar Launcher runs `.jar`, and `.fileloc`,
`.webloc` and `.inetloc` open their target, none needing the execute bit.

`OsTraits.description()` is the About dialog's OS line. `EnvPaths.absolute`
accepts a variable's value only as a non-empty absolute path. `WindowsTraits`
reads each variable through `EnvPaths.windows`, which matches the name ignoring
case: Windows sets `windir` in lower case, and the `System.getenv()` map
compares names exactly.
