# Architecture rules

The ArchUnit rules of [qcaret-launcher](../README.md).

`ArchitectureTest` checks every class of `qcaret-core`, `qcaret-app`,
`qcaret-ui-swt` and `qcaret-launcher`; test classes and test jars are not
imported. `BootstrapArchitectureTest` keeps the bootstrap on the JDK. A rule is
never deleted to pass a build. A needed violation is an `ignoreDependency` or a
narrowed predicate naming the class, approved first and named in its row below.

A rule with a fixture test is shown to fail: a fixture class in an
`archfixture` package of the test sources breaks it, and the test asserts that
the rule's report names the violation.

| Rule | Why |
|---|---|
| SWT only in `ui.swt` and `launcher` | Model and controllers test without a display |
| No dependency on `org.eclipse.swt.internal` | Public SWT API only, so GTK3 and GTK4 behave the same |
| `Class.forName`, `getDeclared*`, `getField`, `getMethod`, `setAccessible` and `trySetAccessible` only in `Gtk4ToolItemSizing`, `Win32Stacking`, `CocoaStacking`, `GtkX11Stacking`, `CocoaPrintJobNaming`, `Gtk3NativeNames`, `Win32BrowserBehavior`, `Win32ListBox`, `Win32FieldTheme`, `GtkX11Raise`, `Win32ElevatedDrop`, `Win32MenuThemes` (all `ui.swt.platform`), `core.io.Flock`, `core.util.os.WindowsForegroundRights`, `core.util.os.PosixRegularOpen` with its nested `Calls` and `core.util.os.MacDialogMemory$Calls` | SWT internals differ per platform, and `Flock`, `Win32MenuThemes`, `Win32ElevatedDrop`, `WindowsForegroundRights`, `PosixRegularOpen` and `MacDialogMemory` link the Java 21 foreign-function API; only these classes reach them by reflection |
| `SWT.getPlatform()` and the string `SWT_GTK4` only in `ui.swt.platform`; no `System.getenv` elsewhere in `ui.swt` or in `launcher` (`platformOnlyInTraits`) | View-layer platform code stays in `ui.swt.platform`, behind a seam `PlatformTraits` chooses |
| Strings starting `org.eclipse.swt.internal.` (system properties, class names) only in `ui.swt.platform` (`swtInternalNamesOnlyInPlatformClasses`, read from each class file's constant pool) | SWT internal properties and class names go through `PlatformTraits` |
| Outside `ui.swt.platform` and `core.util.os`, no call of a boolean `PlatformTraits` or `OsTraits` method other than the value traits (`behaviorOnlyThroughSeams`) | Platform behavior goes through a seam interface the traits choose; a trait answers a value |
| No call of `FileDialog.setFilterPath` or `DirectoryDialog.setFilterPath` outside `FileChoosers` (`dialogFoldersOnlyInFileChoosers`) | SWT reads the folder on the UI thread; `FileChoosers` first asks whether it answers |
| No call of `Display.getSystemMenu`, `getSystemTray`, `getSystemTaskBar`, `isSystemDarkTheme` or `Program.findProgram` outside `ui.swt.platform` (`platformQueriesOnlyInThePlatformPackage`) | Their answer is the platform; shared code takes it from a seam or a value trait |
| `Program` only in `SwtSystemPrograms` (`programOnlyInSystemPrograms`) | Every desktop launch goes through the `SystemPrograms` a window is built with, so a test's stub starts no program |
| A value trait (`macKeys`, `linuxKeys`, `fileNamesIgnoreCase`, `hidden`, `runsInsteadOfOpening`, `caretBlend`, `fileLock`, `watchServiceByDefault`) is called only by the classes `VALUE_TRAIT_CALLERS` names (`valueTraitsOnlyInReviewedCallers`) | ArchUnit does not see a condition, so each new caller is reviewed: it passes the value on, or calls a seam instead |
| No `SWT.getPlatform()` or string `SWT_GTK4` in `core`, `app` or `launcher` | Toolkit platform questions stay in the view layer |
| A code unit that creates a `Shell` other than `MainWindow`'s top-level shells (the main window's, and `iconShell`'s for the exit message box) and `CompletionPopup` calls `DialogColors.apply` (`ownedShellsTakeDialogColors`) | A dialog built without `Dialogs.shell` still takes the dark win32 dialog colors |
| A code unit that creates a `Shell` other than `MainWindow`'s top-level shells and `CompletionPopup` calls `Dialogs.inheritIcons` (`ownedShellsInheritIcons`) | Every dialog and tool window carries the main window's icons |
| `setImage` on `ToolItem`, `MenuItem`, `Button`, `TableItem`, `TreeItem`, `Item` and `CTabItem` only in `ToolIcons` | `ToolIcons` picks the icon's ink for the background it shows on |
| `Dialog.open` (file, folder, print and message dialogs) is called only in `ui.swt.NativeDialogs` (`nativeChoosersOnlyThroughNativeDialogs`) | A window rebuild for a theme switch waits only for a dialog `NativeDialogs` counts |
| A native `TabFolder` is created only in `ui.swt.platform` (`tabFoldersOnlyThroughDialogTabs`) | A dialog takes its folder from `PlatformTraits.dialogTabs`: `Win32DialogTabs` while win32's native theme is dark, `NativeDialogTabs` or `CocoaDialogTabs` otherwise |
| A `List` is created only in `Dialogs` (`listsOnlyThroughDialogs`) | Every list takes its style and any per-platform handling from `Dialogs.list` |
| `Table.setLinesVisible` is called only in `ui.swt.platform` (`gridLinesOnlyThroughDialogColors`) | A table shows its lines through `Dialogs.gridLines`, drawn dark in a dark win32 dialog |
| A string starting `org.eclipse.swt.internal.win32.Table` only in `Win32HeaderLines` (`headerLineKeyOnlyInWin32HeaderLines`) | The header divider color key is a Public SWT API exception confined to one class |
| `core` does not depend on `app`, `ui` or `launcher`; `app` not on `ui` or `launcher` | Layering |
| `app.view` not on `app.{controller, search, config, session, recovery, cli, ipc}`; `app.editor` not on `app.controller`; `ui.swt` not on `core.{concurrent, io, buffer, edit, syntax, search, diff, format, watch, workspace}` or `app.{config, session, recovery, cli, ipc}` | Layering |
| Core layers, lowest first: `util`, `concurrent`, `io`, `text`, `buffer`, `document`, then `edit`, `syntax`, `search`, `diff`, `format`, `markdown`, `hex`, which do not use each other; `markdown` does not use `io` or `buffer`, `hex` not `document`; `watch` and `workspace` use `io` and below | Layering; an empty layer passes |
| No package cycles | Layering |
| `core.util` depends on no other QCaret package | Utilities stay leaf classes |
| `ui.swt` does not call `Document.apply`, `undo` or `redo` | Every edit goes through a controller |
| `ui.swt` does not call `ThemeController.mode`, `DocumentController.wrap` or `count`, `LogFiles.attached`, or the `Document` state getters (`isReadOnly`, `isDirty`, `canUndo`, `canRedo`, `encoding`, `lineEndings`) | `CommandStates` computes menu and status state |
| `StyledTextContent` implemented only in `ui.swt.editor` | One content adapter |
| No `System.getProperty`, `getProperties` or `getenv`, and no `OsTraits.current()`, in `app.controller` | Platform facts come from the caller |
| Every `UiText` constant is read outside `UiText` | No unused bundle entry |
| `java.util.logging` and `org.slf4j.jul` only in `launcher` | Everything else logs through slf4j; only the launcher sets handlers, levels or the `LogManager` |
| No `Charset.forName` or `Charset.availableCharsets` outside `core.text.Charsets`, `core.io.Flock` excepted (`charsetLookupsOnlyInCharsets`) | Every charset name, alias included, resolves `windows-1252` to `Windows1252`; `Flock` sits below `core.text` and looks up only the path encoding `sun.jnu.encoding` |
| Field, parameter and return types, generic arguments included, name a collection interface, never a class that implements `Collection` or `Map`; exception `Properties` (`collectionsDeclaredByInterface`) | The class appears only after `new`; locals are a review item |
| No `java.net.http`, `URLConnection`, `Socket`, `ServerSocket`, `DatagramSocket`, `DatagramChannel`, `AsynchronousSocketChannel`, `URL.openStream` or `getContent`, or `InetAddress.getByName` or `getAllByName`; `SocketChannel` and `ServerSocketChannel` only in `app.ipc` | No network calls from QCaret's own code |
| No `ProcessBuilder`, any `Runtime.exec` overload, object streams, `XMLDecoder`, or `java.util.Random` and its subtypes other than `SecureRandom` | Security |
| `System.exit`, `Runtime.exit` and `Runtime.halt` only in `launcher.Main` | One exit point: `Main` exits with the nonzero status `Launcher.run` returns |
| No `Display.syncExec` or `syncCall`; `Display.asyncExec`, `timerExec` and `execute` only in `SwtUiDispatcher` | A worker never waits on the UI thread; submissions after disposal are dropped |
| No `Future.get`, `Thread.join` or `sleep`, `Object.wait`, `Lock.lock*`, `Condition.await*`, `Semaphore.acquire*`, `BlockingQueue.put` or `take`, `CountDownLatch.await`, `Charset.availableCharsets`, `Charsets.available` or `java.nio.channels` in `ui.swt` and `app.view` | The UI thread never blocks |
| No `Future.get`, `Thread.join`, `Thread.sleep` or `CountDownLatch.await` in `app.controller` and `app.command` | Controllers run on the UI thread |
| In `app.controller`, the calls `BLOCKING` in `ArchitectureTest` lists (file, store, lock and recovery I/O, charset enumeration, `Workers.close`, `CpuSteps`) are made only from a `@WorkerThread` method or from `run` of an anonymous `Runnable` its creating method submits to `Workers`, directly or through a helper of its class that takes a `Runnable`, and that makes no other anonymous `Runnable` or method reference. `@WorkerThread` methods are called only from such code | The UI thread never waits; annotating a UI-thread method fails at its caller |
| No `new Thread`, `Thread.ofVirtual`, `ofPlatform`, `startVirtualThread`, `Executors`, pool or `AbstractExecutorService` types, `java.util.Timer`, `ForkJoinTask` types, `CompletableFuture` `*Async` calls, `BaseStream.parallel`, `Arrays.parallel*` or `ThreadFactory` implementations outside `Workers` | One owner for every thread |
| `FileChannel.lock` and `tryLock` only in `core.io.ProcessLock` | A POSIX record lock drops when any channel on the file closes |
| No `synchronized` methods in `core.concurrent`, `core.io` and `app.ipc` | A monitor pins a virtual thread; blocking code uses `ReentrantLock`. Synchronized blocks are not visible to ArchUnit |
| `DocumentBuilderFactory`, `SAXParserFactory`, `XMLInputFactory` and `SchemaFactory` only in `core.xml` | `SecureXml` sets up every parser with external DTD, schema and entity access off ([XML parsers](../../qcaret-core/docs/grammars.md#xml-parsers)) |
| The string `os.name` only in `core.util.os` (`osNameOnlyInTheOsSeam`, read from each class file's constant pool) | Operating system checks go through `OsTraits`; tests choose the system |
