package io.github.ajdailey.qcaret.launcher;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.methods;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaAccess;
import com.tngtech.archunit.core.domain.JavaCall;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaCodeUnit;
import com.tngtech.archunit.core.domain.JavaConstructorCall;
import com.tngtech.archunit.core.domain.JavaField;
import com.tngtech.archunit.core.domain.JavaMember;
import com.tngtech.archunit.core.domain.JavaMethod;
import com.tngtech.archunit.core.domain.JavaMethodCall;
import com.tngtech.archunit.core.domain.JavaModifier;
import com.tngtech.archunit.core.domain.JavaType;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.core.importer.Location;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.EvaluationResult;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import io.github.ajdailey.qcaret.app.about.AboutInfo;
import io.github.ajdailey.qcaret.app.about.UserGuide;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.log.LogFiles;
import io.github.ajdailey.qcaret.app.recovery.RecoveryFile;
import io.github.ajdailey.qcaret.app.recovery.RecoveryStore;
import io.github.ajdailey.qcaret.app.session.SessionLock;
import io.github.ajdailey.qcaret.app.session.SessionRewrite;
import io.github.ajdailey.qcaret.app.session.SessionStore;
import io.github.ajdailey.qcaret.core.concurrent.CpuSteps;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.document.DocumentFiles;
import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import io.github.ajdailey.qcaret.core.io.FolderEntries;
import io.github.ajdailey.qcaret.core.io.RealFolders;
import io.github.ajdailey.qcaret.core.io.SafePaths;
import io.github.ajdailey.qcaret.core.io.SafeSave;
import io.github.ajdailey.qcaret.core.text.Charsets;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.beans.XMLDecoder;
import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.UncheckedIOException;
import java.lang.reflect.AccessibleObject;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLConnection;
import java.nio.channels.AsynchronousSocketChannel;
import java.nio.channels.DatagramChannel;
import java.nio.channels.FileChannel;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Random;
import java.util.Timer;
import java.util.concurrent.AbstractExecutorService;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ForkJoinTask;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.Lock;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * Module, layering, security and thread-ownership rules over every class except the bootstrap,
 * which has its own test. A rule is never deleted or loosened to pass a build. A needed violation
 * is an {@code ignoreDependency} or a narrowed predicate naming the class, approved by the
 * maintainer.
 *
 * <p>Each rule is shown to fail on a fixture class that breaks it ({@code archfixture} packages in
 * this module's tests), so a rule that matches nothing is caught.
 */
class ArchitectureTest {
  private static final String ROOT = "io.github.ajdailey.qcaret";
  private static final String CORE = ROOT + ".core..";
  private static final String APP = ROOT + ".app..";
  private static final String UI = ROOT + ".ui..";
  private static final String LAUNCHER = ROOT + ".launcher..";
  private static final String WORKERS = ROOT + ".core.concurrent.Workers";
  private static final String[] VIEWS = {ROOT + ".ui.swt..", ROOT + ".app.view.."};

  private static JavaClasses classes;

  @BeforeAll
  static void importClasses() {
    classes =
        new ClassFileImporter()
            .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
            .withImportOption(
                new ImportOption() {
                  @Override
                  public boolean includes(Location location) {
                    return !location.contains("-tests.jar");
                  }
                })
            .importPackages(ROOT);
  }

  @Test
  void swtOnlyInViewsAndLauncher() {
    swtOnlyInViewsAndLauncherRule().check(classes);
  }

  private static ArchRule swtOnlyInViewsAndLauncherRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackages(ROOT + ".ui.swt..", LAUNCHER)
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.eclipse.swt..");
  }

  /**
   * Only SWT's public API is used, so the same code runs on GTK3 and GTK4 and on every platform's
   * SWT build. The internal namespace holds the backend bindings.
   */
  @Test
  void noSwtInternals() {
    noSwtInternalsRule().check(classes);
  }

  private static ArchRule noSwtInternalsRule() {
    return noClasses()
        .should()
        .dependOnClassesThat()
        .resideInAPackage("org.eclipse.swt.internal..");
  }

  /** The view classes excepted to reach SWT internals by reflection, which no import shows. */
  private static final String[] SWT_REFLECTION = {
    ROOT + ".ui.swt.platform.Gtk4ToolItemSizing",
    ROOT + ".ui.swt.platform.Win32Stacking",
    ROOT + ".ui.swt.platform.CocoaStacking",
    ROOT + ".ui.swt.platform.GtkX11Stacking",
    ROOT + ".ui.swt.platform.CocoaPrintJobNaming",
    ROOT + ".ui.swt.platform.Gtk3NativeNames",
    ROOT + ".ui.swt.platform.Win32BrowserBehavior",
    ROOT + ".ui.swt.platform.Win32ListBox",
    ROOT + ".ui.swt.platform.Win32FieldTheme",
    ROOT + ".ui.swt.platform.GtkX11Raise",
    ROOT + ".ui.swt.platform.Win32ElevatedDrop"
  };

  /** The view class excepted to link the Java 21 foreign-function API by reflection. */
  private static final String VIEW_FOREIGN = ROOT + ".ui.swt.platform.Win32MenuThemes";

  /** The core class excepted to link the Java 21 foreign-function API by reflection. */
  private static final String FOREGROUND_FOREIGN = ROOT + ".core.util.os.WindowsForegroundRights";

  /** The core class excepted to link a non-blocking {@code open} through the foreign API. */
  private static final String OPEN_FOREIGN = ROOT + ".core.util.os.PosixRegularOpen";

  /** The core class excepted to link CoreFoundation's preferences through the foreign API. */
  private static final String DIALOGS_FOREIGN = ROOT + ".core.util.os.MacDialogMemory$Calls";

  /**
   * Only the exception view classes, {@code Flock}, {@code Win32MenuThemes}, {@code
   * WindowsForegroundRights}, {@code PosixRegularOpen} and {@code MacDialogMemory}, which link the
   * Java 21 foreign-function API, load classes by name or open members by reflection; {@code
   * Win32ElevatedDrop} does both. The bootstrap has its own test.
   */
  @Test
  void reflectionOnlyInExceptionClasses() {
    reflectionOnlyInExceptionClassesRule().check(classes);
  }

  private static ArchRule reflectionOnlyInExceptionClassesRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".bootstrap..")
        .and()
        .doNotHaveFullyQualifiedName(ROOT + ".core.io.Flock")
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[0])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[1])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[2])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[3])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[4])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[5])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[6])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[7])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[8])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[9])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[10])
        .and()
        .doNotHaveFullyQualifiedName(VIEW_FOREIGN)
        .and()
        .doNotHaveFullyQualifiedName(FOREGROUND_FOREIGN)
        .and()
        .doNotHaveFullyQualifiedName(OPEN_FOREIGN)
        .and()
        .doNotHaveFullyQualifiedName(OPEN_FOREIGN + "$Calls")
        .and()
        .doNotHaveFullyQualifiedName(DIALOGS_FOREIGN)
        .should()
        .callMethodWhere(call(Class.class, "forName|getDeclared.*|getField|getMethod"))
        .orShould()
        .callMethodWhere(call(AccessibleObject.class, "setAccessible|trySetAccessible"))
        .because("SWT internals and the foreign-function API are reached only through these");
  }

  /** Platform checks in the view layer go through {@code PlatformTraits}. */
  @Test
  void platformOnlyInTraits() {
    platformOnlyInTraitsRule().check(classes);
  }

  @Test
  void platformRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        platformOnlyInTraitsRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$ReadsPlatform",
        "SWT.getPlatform",
        "System.getenv",
        "SWT_GTK4");
  }

  private static ArchRule platformOnlyInTraitsRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".ui.swt.platform..")
        .should()
        .callMethodWhere(callNamed("org.eclipse.swt.SWT", "getPlatform"))
        .orShould(holdTheString("SWT_GTK4"))
        .orShould()
        .callMethodWhere(
            new DescribedPredicate<JavaMethodCall>("call System.getenv in ui.swt or launcher") {
              @Override
              public boolean test(JavaMethodCall call) {
                return call.getTarget().getName().equals("getenv")
                    && call.getTarget().getOwner().isEquivalentTo(System.class)
                    && call.getOriginOwner()
                        .getPackageName()
                        .matches(".*\\.(ui\\.swt|launcher)(\\..*)?");
              }
            })
        .because(
            "each view-layer platform difference goes through PlatformTraits: a value or a seam");
  }

  /**
   * Only {@code ui.swt.platform} and the reflection exception classes name an {@code
   * org.eclipse.swt.internal} property or class, which no import shows.
   */
  @Test
  void swtInternalNamesOnlyInPlatformClasses() {
    swtInternalNamesOnlyInPlatformClassesRule().check(classes);
  }

  @Test
  void swtInternalNameRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        swtInternalNamesOnlyInPlatformClassesRule(),
        VIEW_FIXTURES + "ReadsPlatform",
        "ReadsPlatform holds a string starting \"org.eclipse.swt.internal.\"");
  }

  private static ArchRule swtInternalNamesOnlyInPlatformClassesRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".ui.swt.platform..")
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[0])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[1])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[2])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[3])
        .and()
        .doNotHaveFullyQualifiedName(SWT_REFLECTION[4])
        .should(holdAStringStarting("org.eclipse.swt.internal."));
  }

  @Test
  void layering() {
    for (ArchRule rule : layeringRules()) {
      rule.check(classes);
    }
  }

  private static List<ArchRule> layeringRules() {
    return List.of(
        noClasses()
            .that()
            .resideInAPackage(CORE)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(APP, UI, LAUNCHER),
        noClasses()
            .that()
            .resideInAPackage(APP)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(UI, LAUNCHER),
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".app.view..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                ROOT + ".app.controller..",
                ROOT + ".app.search..",
                ROOT + ".app.config..",
                ROOT + ".app.session..",
                ROOT + ".app.recovery..",
                ROOT + ".app.cli..",
                ROOT + ".app.ipc.."),
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".app.editor..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ROOT + ".app.controller..")
            .allowEmptyShould(true),
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".ui.swt..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                ROOT + ".core.concurrent..",
                ROOT + ".core.io..",
                ROOT + ".core.buffer..",
                ROOT + ".core.edit..",
                ROOT + ".core.syntax..",
                ROOT + ".core.search..",
                ROOT + ".core.diff..",
                ROOT + ".core.format..",
                ROOT + ".core.watch..",
                ROOT + ".core.workspace..",
                ROOT + ".app.config..",
                ROOT + ".app.session..",
                ROOT + ".app.recovery..",
                ROOT + ".app.cli..",
                ROOT + ".app.ipc.."));
  }

  /**
   * Core layers, lowest first: util, concurrent, io, text, buffer, document, then edit, syntax,
   * search, diff and format, which do not use each other; watch and workspace sit on io; markdown
   * uses util, concurrent, text and document; hex uses concurrent, io, text and buffer. A layer
   * uses only the layers below it. A layer with no classes yet is allowed.
   */
  @Test
  void coreLayers() {
    coreLayersRule().check(classes);
  }

  private static ArchRule coreLayersRule() {
    return layeredArchitecture()
        .consideringOnlyDependenciesInLayers()
        .withOptionalLayers(true)
        .layer("util")
        .definedBy(ROOT + ".core.util..")
        .layer("concurrent")
        .definedBy(ROOT + ".core.concurrent..")
        .layer("io")
        .definedBy(ROOT + ".core.io..")
        .layer("text")
        .definedBy(ROOT + ".core.text..")
        .layer("buffer")
        .definedBy(ROOT + ".core.buffer..")
        .layer("document")
        .definedBy(ROOT + ".core.document..")
        .layer("edit")
        .definedBy(ROOT + ".core.edit..")
        .layer("syntax")
        .definedBy(ROOT + ".core.syntax..")
        .layer("search")
        .definedBy(ROOT + ".core.search..")
        .layer("diff")
        .definedBy(ROOT + ".core.diff..")
        .layer("format")
        .definedBy(ROOT + ".core.format..")
        .layer("markdown")
        .definedBy(ROOT + ".core.markdown..")
        .layer("watch")
        .definedBy(ROOT + ".core.watch..")
        .layer("workspace")
        .definedBy(ROOT + ".core.workspace..")
        .layer("hex")
        .definedBy(ROOT + ".core.hex..")
        .whereLayer("concurrent")
        .mayOnlyBeAccessedByLayers(
            "io",
            "text",
            "buffer",
            "document",
            "edit",
            "syntax",
            "search",
            "diff",
            "format",
            "watch",
            "workspace",
            "markdown",
            "hex")
        .whereLayer("io")
        .mayOnlyBeAccessedByLayers(
            "text",
            "buffer",
            "document",
            "edit",
            "syntax",
            "search",
            "diff",
            "format",
            "watch",
            "workspace",
            "hex")
        .whereLayer("text")
        .mayOnlyBeAccessedByLayers(
            "buffer", "document", "edit", "syntax", "search", "diff", "format", "markdown", "hex")
        .whereLayer("buffer")
        .mayOnlyBeAccessedByLayers("document", "edit", "syntax", "search", "diff", "format", "hex")
        .whereLayer("document")
        .mayOnlyBeAccessedByLayers("edit", "syntax", "search", "diff", "format", "markdown")
        .whereLayer("edit")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("syntax")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("search")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("diff")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("format")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("markdown")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("watch")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("workspace")
        .mayNotBeAccessedByAnyLayer()
        .whereLayer("hex")
        .mayNotBeAccessedByAnyLayer();
  }

  @Test
  void fileLocksOnlyInProcessLock() {
    fileLocksOnlyInProcessLockRule().check(classes);
  }

  private static ArchRule fileLocksOnlyInProcessLockRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".core.io.ProcessLock")
        .should()
        .callMethod(FileChannel.class, "tryLock")
        .orShould()
        .callMethod(FileChannel.class, "tryLock", long.class, long.class, boolean.class)
        .orShould()
        .callMethod(FileChannel.class, "lock")
        .orShould()
        .callMethod(FileChannel.class, "lock", long.class, long.class, boolean.class);
  }

  @Test
  void utilitiesDependOnNoOtherPackage() {
    utilitiesDependOnNoOtherPackageRule().check(classes);
  }

  private static ArchRule utilitiesDependOnNoOtherPackageRule() {
    return noClasses()
        .that()
        .resideInAPackage(ROOT + ".core.util..")
        .should()
        .dependOnClassesThat(
            JavaClass.Predicates.resideInAPackage(ROOT + "..")
                .and(JavaClass.Predicates.resideOutsideOfPackage(ROOT + ".core.util..")));
  }

  @Test
  void everyUiTextIsUsed() {
    assertEquals(List.of(), unusedConstants(classes, UiText.class));
  }

  /** Lists the enum constants no class but the enum itself reads. */
  private static List<String> unusedConstants(JavaClasses imported, Class<?> type) {
    JavaClass text = imported.get(type);
    List<String> unused = new ArrayList<String>();
    for (JavaField field : text.getFields()) {
      if (!field.getModifiers().contains(JavaModifier.ENUM)) {
        continue;
      }
      boolean used = false;
      for (JavaAccess<?> access : field.getAccessesToSelf()) {
        if (!access.getOriginOwner().equals(text)) {
          used = true;
        }
      }
      if (!used) {
        unused.add(field.getName());
      }
    }
    return unused;
  }

  @Test
  void noPackageCycles() {
    noPackageCyclesRule().check(classes);
  }

  private static ArchRule noPackageCyclesRule() {
    return slices().matching(ROOT + ".(**)").should().beFreeOfCycles();
  }

  /** Only the launcher configures handlers, levels or the {@code LogManager}. */
  @Test
  void julOnlyInLauncher() {
    julOnlyInLauncherRule().check(classes);
  }

  private static ArchRule julOnlyInLauncherRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(LAUNCHER)
        .should()
        .dependOnClassesThat()
        .resideInAnyPackage("java.util.logging..", "org.slf4j.jul..");
  }

  @Test
  void noOutboundNetwork() {
    for (ArchRule rule : noOutboundNetworkRules()) {
      rule.check(classes);
    }
  }

  private static List<ArchRule> noOutboundNetworkRules() {
    return List.of(
        noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAPackage("java.net.http..")
            .orShould()
            .dependOnClassesThat()
            .areAssignableTo(URLConnection.class)
            .orShould()
            .dependOnClassesThat()
            .areAssignableTo(Socket.class)
            .orShould()
            .dependOnClassesThat()
            .areAssignableTo(ServerSocket.class)
            .orShould()
            .dependOnClassesThat()
            .areAssignableTo(DatagramSocket.class)
            .orShould()
            .dependOnClassesThat()
            .areAssignableTo(DatagramChannel.class)
            .orShould()
            .dependOnClassesThat()
            .areAssignableTo(AsynchronousSocketChannel.class)
            .orShould()
            .callMethodWhere(call(URL.class, "openStream|getContent"))
            .orShould()
            .callMethodWhere(call(InetAddress.class, "getByName|getAllByName")),
        noClasses()
            .that()
            .resideOutsideOfPackage(ROOT + ".app.ipc..")
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("java.nio.channels.SocketChannel")
            .orShould()
            .dependOnClassesThat()
            .haveFullyQualifiedName("java.nio.channels.ServerSocketChannel"));
  }

  @Test
  void noProcessesDeserializationOrWeakRandom() {
    noProcessesDeserializationOrWeakRandomRule().check(classes);
  }

  private static ArchRule noProcessesDeserializationOrWeakRandomRule() {
    return noClasses()
        .should()
        .dependOnClassesThat()
        .areAssignableTo(ProcessBuilder.class)
        .orShould()
        .callMethodWhere(call(Runtime.class, "exec"))
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(ObjectInputStream.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(ObjectOutputStream.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(XMLDecoder.class)
        .orShould()
        .dependOnClassesThat(weakRandom());
  }

  @Test
  void onlyMainExits() {
    onlyMainExitsRule().check(classes);
  }

  private static ArchRule onlyMainExitsRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(Main.class.getName())
        .should()
        .callMethod(System.class, "exit", int.class)
        .orShould()
        .callMethodWhere(call(Runtime.class, "exit|halt"));
  }

  @Test
  void noSyncExec() {
    noSyncExecRule().check(classes);
  }

  private static ArchRule noSyncExecRule() {
    return noClasses().should().callMethodWhere(call(Display.class, "syncExec|syncCall"));
  }

  @Test
  void onlyTheDispatcherPostsToTheDisplay() {
    onlyTheDispatcherPostsToTheDisplayRule().check(classes);
  }

  private static ArchRule onlyTheDispatcherPostsToTheDisplayRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".ui.swt.SwtUiDispatcher")
        .should()
        .callMethodWhere(call(Display.class, "asyncExec|timerExec|execute"));
  }

  @Test
  void viewsNeverBlock() {
    viewsNeverBlockRule().check(classes);
  }

  private static ArchRule viewsNeverBlockRule() {
    return noClasses()
        .that()
        .resideInAnyPackage(VIEWS)
        .should()
        .callMethodWhere(call(Future.class, "get"))
        .orShould()
        .callMethodWhere(call(Thread.class, "join|sleep"))
        .orShould()
        .callMethodWhere(call(Object.class, "wait"))
        .orShould()
        .callMethodWhere(call(Lock.class, "lock.*"))
        .orShould()
        .callMethodWhere(call(Condition.class, "await.*"))
        .orShould()
        .callMethodWhere(call(Semaphore.class, "acquire.*"))
        .orShould()
        .callMethodWhere(call(BlockingQueue.class, "put|take"))
        .orShould()
        .callMethodWhere(call(CountDownLatch.class, "await"))
        .orShould()
        .callMethodWhere(call(Charset.class, "availableCharsets"))
        .orShould()
        .callMethodWhere(call(Charsets.class, "available"))
        .orShould()
        .dependOnClassesThat()
        .resideInAPackage("java.nio.channels..");
  }

  @Test
  void controllersNeverWait() {
    controllersNeverWaitRule().check(classes);
  }

  private static ArchRule controllersNeverWaitRule() {
    return noClasses()
        .that()
        .resideInAnyPackage(ROOT + ".app.controller..", ROOT + ".app.command..")
        .should()
        .callMethodWhere(call(Future.class, "get"))
        .orShould()
        .callMethodWhere(call(Thread.class, "join|sleep"))
        .orShould()
        .callMethodWhere(call(CountDownLatch.class, "await"));
  }

  /** Controllers take platform facts from their callers, so tests can supply any platform. */
  @Test
  void controllersReadNoSystemProperties() {
    controllersReadNoSystemPropertiesRule().check(classes);
  }

  private static ArchRule controllersReadNoSystemPropertiesRule() {
    return noClasses()
        .that()
        .resideInAPackage(ROOT + ".app.controller..")
        .should()
        .callMethodWhere(call(System.class, "getProperty|getProperties|getenv"));
  }

  /** Controllers take the system, or values from it, from their caller. */
  @Test
  void controllersDoNotAskTheOs() {
    controllersDoNotAskTheOsRule().check(classes);
  }

  private static ArchRule controllersDoNotAskTheOsRule() {
    return noClasses()
        .that()
        .resideInAPackage(ROOT + ".app.controller..")
        .should()
        .callMethod(OsTraits.class, "current");
  }

  // Blocking calls in controllers.

  /** Owners and method names of the blocking calls a controller makes only on a worker. */
  private static final List<Blocking> BLOCKING =
      List.of(
          new Blocking(DocumentFiles.class, "estimate|load|save"),
          new Blocking(SafeSave.class, ".*"),
          new Blocking(Files.class, ".*"),
          new Blocking(FileChannel.class, ".*"),
          new Blocking(Path.class, "toRealPath"),
          new Blocking(Charset.class, "availableCharsets"),
          new Blocking(Charsets.class, "available"),
          new Blocking(OsTraits.class, "runsInsteadOfOpening"),
          new Blocking(AtomicFiles.class, ".*"),
          new Blocking(RealFolders.class, ".*"),
          new Blocking(FolderEntries.class, ".*"),
          new Blocking(SafePaths.class, ".*"),
          new Blocking(ConfigStore.class, "load|save"),
          new Blocking(SessionStore.class, "load|save"),
          new Blocking(SessionLock.class, ".*"),
          new Blocking(SessionRewrite.class, "withoutSearches"),
          new Blocking(RecoveryStore.class, ".*"),
          new Blocking(RecoveryFile.class, ".*"),
          new Blocking(AboutInfo.class, "collect|licenseText"),
          new Blocking(UserGuide.class, "writeCopy|text|image"),
          new Blocking(LogFiles.class, "attach|detach"),
          new Blocking(Workers.class, "close"),
          new Blocking(CpuSteps.class, ".*"));

  private record Blocking(Class<?> owner, String names) {}

  @Test
  void controllersBlockOnlyOnWorkers() {
    controllersBlockOnlyOnWorkersRule().check(classes);
  }

  @Test
  void workerMethodsRunOnWorkers() {
    workerMethodsRunOnWorkersRule().check(classes);
  }

  private static ArchRule controllersBlockOnlyOnWorkersRule() {
    return classes()
        .that()
        .resideInAPackage(ROOT + ".app.controller..")
        .should(
            new ArchCondition<JavaClass>(
                "make blocking calls only from @WorkerThread methods or tasks submitted to"
                    + " Workers") {
              @Override
              public void check(JavaClass type, ConditionEvents events) {
                for (JavaCall<?> call : type.getCodeUnitCallsFromSelf()) {
                  if (blocking(call) && !onWorker(call.getOrigin())) {
                    events.add(SimpleConditionEvent.violated(call, call.getDescription()));
                  }
                }
              }
            })
        .because("the UI thread never waits");
  }

  /** Annotating a UI-thread method does not pass the blocking rule: its caller fails this one. */
  private static ArchRule workerMethodsRunOnWorkersRule() {
    return methods()
        .that()
        .areAnnotatedWith(WorkerThread.class)
        .should(
            new ArchCondition<JavaMethod>(
                "be called only from @WorkerThread methods or tasks submitted to Workers") {
              @Override
              public void check(JavaMethod method, ConditionEvents events) {
                for (JavaCall<?> call : method.getCallsOfSelf()) {
                  if (!onWorker(call.getOrigin())) {
                    events.add(SimpleConditionEvent.violated(call, call.getDescription()));
                  }
                }
              }
            });
  }

  private static boolean blocking(JavaCall<?> call) {
    for (Blocking entry : BLOCKING) {
      if (call.getTargetOwner().isAssignableTo(entry.owner())
          && call.getTarget().getName().matches(entry.names())) {
        return true;
      }
    }
    return false;
  }

  /**
   * Reports whether code runs on a worker: a method annotated {@code @WorkerThread}, or {@code run}
   * of an anonymous {@code Runnable} whose creating method submits it to {@code Workers}, directly
   * or through a method of its own class that takes a {@code Runnable} and submits it. The creating
   * method must create no other anonymous {@code Runnable} and take no method reference, since
   * bytecode does not show which task it submits.
   */
  private static boolean onWorker(JavaCodeUnit origin) {
    if (origin.isAnnotatedWith(WorkerThread.class)) {
      return true;
    }
    JavaClass task = origin.getOwner();
    if (!origin.getName().equals("run") || !anonymousRunnable(task)) {
      return false;
    }
    Optional<JavaCodeUnit> creator = task.getEnclosingCodeUnit();
    if (creator.isEmpty() || !submits(creator.get(), true)) {
      return false;
    }
    int created = creator.get().getMethodReferencesFromSelf().size();
    for (JavaCall<?> call : creator.get().getCallsFromSelf()) {
      if (call.getTarget().getName().equals("<init>") && anonymousRunnable(call.getTargetOwner())) {
        created++;
      }
    }
    return created == 1;
  }

  /** Reports whether a method submits a task to {@code Workers}, directly or through a helper. */
  private static boolean submits(JavaCodeUnit code, boolean viaHelper) {
    for (JavaCall<?> call : code.getCallsFromSelf()) {
      if (call.getTargetOwner().isEquivalentTo(Workers.class)
          && call.getTarget().getName().matches("tryStart|start|executeCpu")) {
        return true;
      }
      if (viaHelper && call.getTargetOwner().equals(code.getOwner())) {
        Optional<? extends JavaCodeUnit> helper = call.getTarget().resolveMember();
        if (helper.isPresent() && takesRunnable(helper.get()) && submits(helper.get(), false)) {
          return true;
        }
      }
    }
    return false;
  }

  private static boolean takesRunnable(JavaCodeUnit code) {
    for (JavaClass type : code.getRawParameterTypes()) {
      if (type.isEquivalentTo(Runnable.class)) {
        return true;
      }
    }
    return false;
  }

  private static boolean anonymousRunnable(JavaClass type) {
    return type.isAnonymousClass() && type.isAssignableTo(Runnable.class);
  }

  @Test
  void onlyWorkersCreatesThreads() {
    onlyWorkersCreatesThreadsRule().check(classes);
  }

  private static ArchRule onlyWorkersCreatesThreadsRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(WORKERS)
        .should()
        .callConstructorWhere(newInstanceOf(Thread.class))
        .orShould()
        .callMethodWhere(call(Thread.class, "ofVirtual|ofPlatform|startVirtualThread"))
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(Executors.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(ThreadPoolExecutor.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(ScheduledThreadPoolExecutor.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(ForkJoinPool.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(AbstractExecutorService.class)
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(Timer.class)
        // The common ForkJoinPool runs these without a reference to ForkJoinPool.
        .orShould()
        .dependOnClassesThat()
        .areAssignableTo(ForkJoinTask.class)
        .orShould()
        .callMethodWhere(call(java.util.concurrent.CompletableFuture.class, ".*Async"))
        .orShould()
        .callMethodWhere(call(java.util.stream.BaseStream.class, "parallel"))
        .orShould()
        .callMethodWhere(call(Arrays.class, "parallel.*"))
        .orShould()
        .implement(ThreadFactory.class);
  }

  /** Code that blocks under a lock uses {@code ReentrantLock}: a monitor pins a virtual thread. */
  @Test
  void noSynchronizedMethodsWhereVirtualThreadsBlock() {
    noSynchronizedMethodsWhereVirtualThreadsBlockRule().check(classes);
  }

  private static ArchRule noSynchronizedMethodsWhereVirtualThreadsBlockRule() {
    return noMethods()
        .that()
        .areDeclaredInClassesThat()
        .resideInAnyPackage(ROOT + ".core.concurrent..", ROOT + ".core.io..", ROOT + ".app.ipc..")
        .should()
        .haveModifier(JavaModifier.SYNCHRONIZED);
  }

  @Test
  void styledTextContentOnlyInTheEditorView() {
    styledTextContentOnlyInTheEditorViewRule().check(classes);
  }

  private static ArchRule styledTextContentOnlyInTheEditorViewRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".ui.swt.editor..")
        .should()
        .implement("org.eclipse.swt.custom.StyledTextContent");
  }

  /** Every edit goes through a controller. */
  @Test
  void viewsNeverEditADocument() {
    viewsNeverEditADocumentRule().check(classes);
  }

  private static ArchRule viewsNeverEditADocumentRule() {
    return noClasses()
        .that()
        .resideInAPackage(ROOT + ".ui.swt..")
        .should()
        .callMethodWhere(callNamed(ROOT + ".core.document.Document", "apply|undo|redo"));
  }

  /** Every XML parser and schema factory is built in {@code core.xml}. */
  @Test
  void xmlParsersOnlyInCoreXml() {
    xmlParsersOnlyInCoreXmlRule().check(classes);
  }

  private static ArchRule xmlParsersOnlyInCoreXmlRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".core.xml..")
        .should()
        .dependOnClassesThat()
        .haveFullyQualifiedName("javax.xml.parsers.DocumentBuilderFactory")
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName("javax.xml.parsers.SAXParserFactory")
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName("javax.xml.stream.XMLInputFactory")
        .orShould()
        .dependOnClassesThat()
        .haveFullyQualifiedName("javax.xml.validation.SchemaFactory");
  }

  /**
   * The getters only a menu item's check or enabled state reads; {@code CommandStates} maps them.
   */
  @Test
  void viewsTakeCheckStateFromCommandStates() {
    viewsTakeCheckStateFromCommandStatesRule().check(classes);
  }

  private static ArchRule viewsTakeCheckStateFromCommandStatesRule() {
    return noClasses()
        .that()
        .resideInAPackage(ROOT + ".ui.swt..")
        .should()
        .callMethodWhere(callNamed(ROOT + ".app.theme.ThemeController", "mode"))
        .orShould()
        .callMethodWhere(callNamed(ROOT + ".app.controller.DocumentController", "wrap|count"))
        .orShould()
        .callMethodWhere(callNamed(ROOT + ".app.log.LogFiles", "attached"))
        .orShould()
        .callMethodWhere(
            callNamed(
                ROOT + ".core.document.Document",
                "isReadOnly|isDirty|canUndo|canRedo|encoding|lineEndings"))
        .because("CommandStates computes menu and status state");
  }

  /** Icons come from {@code ToolIcons}, which picks the ink for the background they show on. */
  @Test
  void iconsOnlyThroughToolIcons() {
    iconsOnlyThroughToolIconsRule().check(classes);
  }

  @Test
  void iconRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        iconsOnlyThroughToolIconsRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$SetsIcon",
        "ToolItem.setImage",
        "Button.setImage");
  }

  private static ArchRule iconsOnlyThroughToolIconsRule() {
    String widgets = "org.eclipse.swt.widgets.";
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".ui.swt.ToolIcons")
        .should()
        .callMethodWhere(callNamed(widgets + "ToolItem", "setImage"))
        .orShould()
        .callMethodWhere(callNamed(widgets + "MenuItem", "setImage"))
        .orShould()
        .callMethodWhere(callNamed(widgets + "Button", "setImage"))
        .orShould()
        .callMethodWhere(callNamed(widgets + "TableItem", "setImage"))
        .orShould()
        .callMethodWhere(callNamed(widgets + "TreeItem", "setImage"))
        .orShould()
        .callMethodWhere(callNamed(widgets + "Item", "setImage"))
        .orShould()
        .callMethodWhere(callNamed("org.eclipse.swt.custom.CTabItem", "setImage"));
  }

  /**
   * A code unit that creates an owned shell calls {@code Dialogs.inheritIcons}, so every dialog
   * carries the main window's icons. {@code MainWindow} creates the top-level shells and sets their
   * images; the completion popup is borderless and shows no icon.
   */
  @Test
  void ownedShellsInheritIcons() {
    ownedShellsInheritIconsRule().check(classes);
  }

  private static ArchRule ownedShellsInheritIconsRule() {
    return classes()
        .should(
            new ArchCondition<JavaClass>("call Dialogs.inheritIcons where they create a Shell") {
              @Override
              public void check(JavaClass type, ConditionEvents events) {
                if (type.getName().equals(ROOT + ".ui.swt.editor.CompletionPopup")) {
                  return;
                }
                for (JavaCodeUnit unit : type.getCodeUnits()) {
                  for (JavaConstructorCall call : unit.getConstructorCallsFromSelf()) {
                    if (call.getTargetOwner().isAssignableTo(Shell.class)
                        && !topLevelInMainWindow(call)
                        && !callsInheritIcons(unit)) {
                      events.add(
                          SimpleConditionEvent.violated(
                              call,
                              "new Shell without Dialogs.inheritIcons in "
                                  + call.getDescription()));
                    }
                  }
                }
              }
            });
  }

  private static boolean topLevelInMainWindow(JavaConstructorCall call) {
    return call.getOriginOwner().getName().equals(ROOT + ".ui.swt.MainWindow")
        && call.getTarget().getRawParameterTypes().get(0).isAssignableTo(Display.class);
  }

  private static boolean callsInheritIcons(JavaCodeUnit unit) {
    for (JavaMethodCall call : unit.getMethodCallsFromSelf()) {
      if (call.getTarget().getName().equals("inheritIcons")
          && call.getTargetOwner().getName().equals(ROOT + ".ui.swt.Dialogs")) {
        return true;
      }
    }
    return false;
  }

  /**
   * A code unit that creates an owned shell calls {@code DialogColors.apply}, so every dialog takes
   * the platform's dialog colors. The main window and the completion popup keep native colors.
   */
  @Test
  void ownedShellsTakeDialogColors() {
    ownedShellsTakeDialogColorsRule().check(classes);
  }

  private static ArchRule ownedShellsTakeDialogColorsRule() {
    return classes()
        .should(
            new ArchCondition<JavaClass>("call DialogColors.apply where they create a Shell") {
              @Override
              public void check(JavaClass type, ConditionEvents events) {
                if (type.getName().equals(ROOT + ".ui.swt.editor.CompletionPopup")) {
                  return;
                }
                for (JavaCodeUnit unit : type.getCodeUnits()) {
                  for (JavaConstructorCall call : unit.getConstructorCallsFromSelf()) {
                    if (call.getTargetOwner().isAssignableTo(Shell.class)
                        && !topLevelInMainWindow(call)
                        && !callsDialogColors(unit)) {
                      events.add(
                          SimpleConditionEvent.violated(
                              call,
                              "new Shell without DialogColors.apply in " + call.getDescription()));
                    }
                  }
                }
              }
            });
  }

  private static boolean callsDialogColors(JavaCodeUnit unit) {
    for (JavaMethodCall call : unit.getMethodCallsFromSelf()) {
      if (call.getTarget().getName().equals("apply")
          && call.getTargetOwner().getName().equals(ROOT + ".ui.swt.platform.DialogColors")) {
        return true;
      }
    }
    return false;
  }

  /**
   * Only {@code ui.swt.platform} creates a native {@code TabFolder}; a dialog takes its folder from
   * {@code PlatformTraits.dialogTabs}, which gives a dark-start win32 dialog a dark folder.
   */
  @Test
  void tabFoldersOnlyThroughDialogTabs() {
    tabFoldersOnlyThroughDialogTabsRule().check(classes);
  }

  @Test
  void dialogTabsRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        tabFoldersOnlyThroughDialogTabsRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$CreatesTabFolder",
        "CreatesTabFolder.open");
  }

  private static ArchRule tabFoldersOnlyThroughDialogTabsRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".ui.swt.platform..")
        .should()
        .callConstructorWhere(newInstanceOf(org.eclipse.swt.widgets.TabFolder.class))
        .because("a native TabFolder keeps a light tab row under a dark win32 start");
  }

  /** Only {@code Dialogs.list} creates a {@code List}, so a change to every list lands there. */
  @Test
  void listsOnlyThroughDialogs() {
    listsOnlyThroughDialogsRule().check(classes);
  }

  @Test
  void listsRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        listsOnlyThroughDialogsRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$CreatesList",
        "CreatesList.open");
  }

  private static ArchRule listsOnlyThroughDialogsRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".ui.swt.Dialogs")
        .should()
        .callConstructorWhere(newInstanceOf(org.eclipse.swt.widgets.List.class))
        .because(
            "every List takes its style and any per-platform handling there; use Dialogs.list");
  }

  @Test
  void gridLinesOnlyThroughDialogColors() {
    gridLinesOnlyThroughDialogColorsRule().check(classes);
  }

  @Test
  void gridLinesRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        gridLinesOnlyThroughDialogColorsRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$ShowsGridLines",
        "ShowsGridLines.open");
  }

  private static ArchRule gridLinesOnlyThroughDialogColorsRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".ui.swt.platform..")
        .should()
        .callMethodWhere(call(org.eclipse.swt.widgets.Table.class, "setLinesVisible"))
        .because("win32 draws native grid lines light under the dark theme; use Dialogs.gridLines");
  }

  /** The class that holds SWT's win32 header divider color key, a Public SWT API exception. */
  private static final String HEADER_LINE_KEY_CLASS = ROOT + ".ui.swt.platform.Win32HeaderLines";

  @Test
  void headerLineKeyOnlyInWin32HeaderLines() {
    headerLineKeyOnlyInWin32HeaderLinesRule().check(classes);
  }

  @Test
  void headerLineKeyRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        headerLineKeyOnlyInWin32HeaderLinesRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$SetsHeaderLineColor",
        "SetsHeaderLineColor holds a string starting \"org.eclipse.swt.internal.win32.Table\"");
  }

  private static ArchRule headerLineKeyOnlyInWin32HeaderLinesRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(HEADER_LINE_KEY_CLASS)
        .should(holdAStringStarting("org.eclipse.swt.internal.win32.Table"))
        .because(
            "the header divider color key names an SWT internal; only Win32HeaderLines sets it");
  }

  /**
   * Only {@code NativeDialogs} opens an SWT {@code Dialog}, so a window rebuild sees every nested
   * event loop of a file, folder or print dialog.
   */
  @Test
  void nativeChoosersOnlyThroughNativeDialogs() {
    nativeChoosersOnlyThroughNativeDialogsRule().check(classes);
  }

  @Test
  void nativeChooserRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        nativeChoosersOnlyThroughNativeDialogsRule(),
        ROOT + ".ui.swt.archfixture.ViewViolations$OpensFileDialog",
        "OpensFileDialog.choose");
  }

  private static ArchRule nativeChoosersOnlyThroughNativeDialogsRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".ui.swt.NativeDialogs")
        .should()
        .callMethodWhere(call(org.eclipse.swt.widgets.Dialog.class, "open"))
        .because("a window rebuild waits only for a chooser NativeDialogs counts");
  }

  // Each rule reports the fixture class that breaks it.

  private static final String VIEW_FIXTURES = ROOT + ".ui.swt.archfixture.ViewViolations$";
  private static final String CONTROLLER_FIXTURES =
      ROOT + ".app.controller.archfixture.ControllerViolations$";

  @Test
  void moduleRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(
        swtOnlyInViewsAndLauncherRule(),
        CONTROLLER_FIXTURES + "UsesSwt",
        "org.eclipse.swt.graphics.Point");
    assertViolations(
        noSwtInternalsRule(),
        VIEW_FIXTURES + "UsesSwtInternals",
        "org.eclipse.swt.internal.Library");
    assertViolations(
        reflectionOnlyInExceptionClassesRule(),
        VIEW_FIXTURES + "ReflectsIntoSwt",
        "Class.forName",
        "Field.setAccessible");
    assertViolations(
        reflectionOnlyInExceptionClassesRule(),
        ROOT + ".core.archfixture.CoreViolations$Reflects",
        "Class.forName",
        "Class.getDeclaredConstructor");
    List<ArchRule> layering = layeringRules();
    assertViolations(layering.get(0), ROOT + ".core.archfixture.CoreViolations$UsesApp", "UiText");
    assertViolations(layering.get(1), CONTROLLER_FIXTURES + "UsesView", "SwtKeys");
    assertViolations(
        layering.get(2),
        ROOT + ".app.view.archfixture.ViewContractViolations$UsesController",
        "ApplicationController");
    assertViolations(
        layering.get(3),
        ROOT + ".app.editor.archfixture.EditorStateViolations$UsesController",
        "DocumentController");
    assertViolations(
        layering.get(4), VIEW_FIXTURES + "UsesBackEnd", "SafePaths", "!Selection.caret");
    assertViolations(
        coreLayersRule(),
        new String[] {ROOT + ".core.text.archfixture.TextViolations$UsesBuffer"},
        new Class<?>[] {io.github.ajdailey.qcaret.core.buffer.TextSnapshot.class},
        "TextSnapshot");
    assertViolations(
        utilitiesDependOnNoOtherPackageRule(),
        ROOT + ".core.util.archfixture.UtilViolations$UsesText",
        "LineEnding");
    assertViolations(
        noPackageCyclesRule(),
        new String[] {
          ROOT + ".app.search.archfixture.CycleStart", ROOT + ".app.session.archfixture.CycleEnd"
        },
        new Class<?>[0],
        "Cycle detected");
    assertEquals(
        List.of("UNUSED"),
        unusedConstants(
            new ClassFileImporter()
                .importClasses(
                    Class.forName(ROOT + ".launcher.archfixture.FixtureText"),
                    Class.forName(ROOT + ".launcher.archfixture.FixtureText$Reader")),
            Class.forName(ROOT + ".launcher.archfixture.FixtureText")));
  }

  @Test
  void securityRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(julOnlyInLauncherRule(), CONTROLLER_FIXTURES + "UsesJul", "Level");
    List<ArchRule> network = noOutboundNetworkRules();
    assertViolations(
        network.get(0), CONTROLLER_FIXTURES + "Connects", "Socket", "openStream", "java.net.http");
    assertViolations(
        network.get(0),
        CONTROLLER_FIXTURES + "ReachesNetwork",
        "java.net.ServerSocket",
        "java.net.DatagramSocket",
        "java.nio.channels.DatagramChannel",
        "java.nio.channels.AsynchronousSocketChannel",
        "URL.getContent",
        "InetAddress.getByName",
        "InetAddress.getAllByName");
    assertViolations(network.get(1), CONTROLLER_FIXTURES + "Connects", "SocketChannel");
    assertViolations(
        noProcessesDeserializationOrWeakRandomRule(),
        CONTROLLER_FIXTURES + "RunsAndDecodes",
        "ProcessBuilder",
        "Runtime.exec",
        "ObjectInputStream",
        "XMLDecoder",
        "java.util.Random");
    assertViolations(
        noProcessesDeserializationOrWeakRandomRule(),
        CONTROLLER_FIXTURES + "StartsProcesses",
        "Runtime.exec(java.lang.String, [Ljava.lang.String;)",
        "Runtime.exec([Ljava.lang.String;, [Ljava.lang.String;, java.io.File)");
    assertViolations(
        onlyMainExitsRule(),
        CONTROLLER_FIXTURES + "Exits",
        "System.exit",
        "Runtime.halt",
        "Runtime.exit");
    assertViolations(
        xmlParsersOnlyInCoreXmlRule(), CONTROLLER_FIXTURES + "ParsesXml", "DocumentBuilderFactory");
  }

  @Test
  void threadRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(noSyncExecRule(), VIEW_FIXTURES + "PostsToDisplay", "syncExec", "!asyncExec");
    assertViolations(
        onlyTheDispatcherPostsToTheDisplayRule(),
        VIEW_FIXTURES + "PostsToDisplay",
        "asyncExec",
        "timerExec");
    assertViolations(noSyncExecRule(), VIEW_FIXTURES + "WaitsOnDisplay", "Display.syncCall");
    assertViolations(
        onlyTheDispatcherPostsToTheDisplayRule(),
        VIEW_FIXTURES + "WaitsOnDisplay",
        "Display.execute");
    assertViolations(
        viewsNeverBlockRule(),
        VIEW_FIXTURES + "Blocks",
        "Future.get",
        "Thread.sleep",
        "Object.wait",
        "Lock.lock",
        "Condition.await",
        "Semaphore.acquire",
        "BlockingQueue.put",
        "CountDownLatch.await",
        "Charset.availableCharsets",
        "java.nio.channels");
    assertViolations(
        fileLocksOnlyInProcessLockRule(),
        ROOT + ".core.io.archfixture.IoViolations$Locks",
        "FileChannel.tryLock",
        "FileChannel.lock");
    assertViolations(
        controllersNeverWaitRule(),
        CONTROLLER_FIXTURES + "Waits",
        "Future.get",
        "Thread.sleep",
        "CountDownLatch.await");
    assertViolations(
        controllersReadNoSystemPropertiesRule(),
        CONTROLLER_FIXTURES + "ReadsPlatform",
        "System.getProperty",
        "System.getProperties",
        "System.getenv");
    assertViolations(
        controllersBlockOnlyOnWorkersRule(),
        CONTROLLER_FIXTURES + "BlocksOnTheUiThread",
        "Files.readString",
        "OsTraits.runsInsteadOfOpening",
        "UserGuide.writeCopy",
        "Files.isSymbolicLink",
        "Files.isReadable",
        "!Files.size",
        "!Files.isDirectory");
    assertViolations(
        workerMethodsRunOnWorkersRule(),
        CONTROLLER_FIXTURES + "BlocksOnTheUiThread",
        "uiCallsWorker",
        "!workerCallsWorker");
    assertViolations(
        onlyWorkersCreatesThreadsRule(),
        CONTROLLER_FIXTURES + "MakesThreads",
        "java.lang.Thread",
        "java.util.Timer",
        "Executors",
        "ThreadFactory");
    assertViolations(
        onlyWorkersCreatesThreadsRule(),
        CONTROLLER_FIXTURES + "UsesTheCommonPool",
        "java.util.concurrent.RecursiveAction",
        "CompletableFuture.runAsync",
        "CompletableFuture.supplyAsync",
        "CompletableFuture.thenApplyAsync",
        "IntStream.parallel",
        "Arrays.parallelSort");
    assertViolations(
        noSynchronizedMethodsWhereVirtualThreadsBlockRule(),
        ROOT + ".core.io.archfixture.IoViolations$Synchronized",
        "write()");
  }

  @Test
  void viewRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(
        styledTextContentOnlyInTheEditorViewRule(),
        VIEW_FIXTURES + "ImplementsContent",
        "StyledTextContent");
    assertViolations(
        viewsNeverEditADocumentRule(), VIEW_FIXTURES + "EditsDocument", "apply", "undo", "redo");
    assertViolations(
        viewsTakeCheckStateFromCommandStatesRule(),
        VIEW_FIXTURES + "ReadsCheckState",
        "ThemeController.mode",
        "DocumentController.wrap",
        "Document.isReadOnly",
        "!palette");
    assertViolations(
        ownedShellsInheritIconsRule(), VIEW_FIXTURES + "CreatesShell", "new Shell without");
    assertViolations(
        ownedShellsTakeDialogColorsRule(),
        VIEW_FIXTURES + "CreatesShell",
        "new Shell without DialogColors.apply");
  }

  // Operating system checks.

  /**
   * {@code os.name} is read only in {@code core.util.os}, whose {@code OsTraits} answers for it.
   */
  @Test
  void osNameOnlyInTheOsSeam() {
    osNameOnlyInTheOsSeamRule().check(classes);
  }

  private static ArchRule osNameOnlyInTheOsSeamRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".core.util.os..")
        .should(holdTheString("os.name"));
  }

  /** Core, app and the launcher ask no toolkit platform question. */
  @Test
  void noToolkitPlatformChecksOutsideTheViews() {
    noToolkitPlatformChecksOutsideTheViewsRule().check(classes);
  }

  private static ArchRule noToolkitPlatformChecksOutsideTheViewsRule() {
    return noClasses()
        .that()
        .resideInAnyPackage(CORE, APP, LAUNCHER)
        .should()
        .callMethod(SWT.class, "getPlatform")
        .orShould(holdTheString("SWT_GTK4"));
  }

  @Test
  void osRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(osNameOnlyInTheOsSeamRule(), CONTROLLER_FIXTURES + "ReadsPlatform", "os.name");
    assertViolations(
        controllersDoNotAskTheOsRule(), CONTROLLER_FIXTURES + "AsksTheOs", "OsTraits.current()");
    assertViolations(
        noToolkitPlatformChecksOutsideTheViewsRule(),
        ROOT + ".launcher.archfixture.ToolkitChecks",
        "SWT.getPlatform",
        "SWT_GTK4");
  }

  // Platform seams.

  /**
   * The boolean {@code PlatformTraits} and {@code OsTraits} methods that answer a value; every
   * other boolean would switch behavior in a shared class, which belongs in a seam interface.
   */
  private static final List<String> VALUE_TRAITS =
      List.of(
          "macKeys",
          "linuxKeys",
          "fileNamesIgnoreCase",
          "hidden",
          "runsInsteadOfOpening",
          "watchServiceByDefault");

  /**
   * Outside the platform packages no class calls a boolean trait that is not a value: platform
   * behavior goes through a seam the traits choose.
   */
  @Test
  void behaviorOnlyThroughSeams() {
    behaviorOnlyThroughSeamsRule().check(classes);
  }

  private static ArchRule behaviorOnlyThroughSeamsRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackages(ROOT + ".ui.swt.platform..", ROOT + ".core.util.os..")
        .should()
        .callMethodWhere(
            new DescribedPredicate<JavaMethodCall>("call a boolean trait that is not a value") {
              @Override
              public boolean test(JavaMethodCall call) {
                JavaClass owner = call.getTargetOwner();
                return (owner.isAssignableTo(ROOT + ".ui.swt.platform.PlatformTraits")
                        || owner.isAssignableTo(ROOT + ".core.util.os.OsTraits"))
                    && call.getTarget().getRawReturnType().isEquivalentTo(boolean.class)
                    && !VALUE_TRAITS.contains(call.getTarget().getName());
              }
            })
        .because("a platform behavior is a seam interface; a trait answers a value");
  }

  @Test
  void seamRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(
        behaviorOnlyThroughSeamsRule(), VIEW_FIXTURES + "BranchesOnATrait", "drawsSomethingElse");
  }

  /**
   * SWT reads a dialog's start folder on the UI thread: one on a network share that does not answer
   * froze the window. {@code FileChoosers} asks whether the folder answers first.
   */
  @Test
  void dialogFoldersOnlyInFileChoosers() {
    noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".ui.swt.FileChoosers")
        .should()
        .callMethodWhere(callNamed("org.eclipse.swt.widgets.FileDialog", "setFilterPath"))
        .orShould()
        .callMethodWhere(callNamed("org.eclipse.swt.widgets.DirectoryDialog", "setFilterPath"))
        .check(classes);
  }

  /**
   * Toolkit calls whose answer is the platform: the application menu, the tray, the task bar, the
   * system theme setting and the program registry.
   */
  private static final List<String> PLATFORM_QUERIES =
      List.of(
          "org.eclipse.swt.widgets.Display.getSystemMenu",
          "org.eclipse.swt.widgets.Display.getSystemTray",
          "org.eclipse.swt.widgets.Display.getSystemTaskBar",
          "org.eclipse.swt.widgets.Display.isSystemDarkTheme",
          "org.eclipse.swt.program.Program.findProgram");

  /**
   * The classes outside the platform packages that call each boolean or enum value trait, the
   * answers a condition can switch on. Each passes the value on (key names, the default keymap, a
   * file's answer) or computes with it for every value; none chooses platform code with it. A new
   * caller is reviewed and added here; one that would choose platform code calls a seam instead.
   */
  private static final Map<String, List<String>> VALUE_TRAIT_CALLERS =
      Map.of(
          "macKeys",
          List.of(
              ROOT + ".launcher.Gui",
              ROOT + ".ui.swt.PreferencesDialog",
              ROOT + ".ui.swt.WorkspaceDock"),
          "linuxKeys",
          List.of(ROOT + ".launcher.Gui"),
          "fileNamesIgnoreCase",
          List.of(ROOT + ".core.workspace.NameFilter"),
          "hidden",
          List.of(ROOT + ".core.io.HiddenFiles"),
          "runsInsteadOfOpening",
          List.of(ROOT + ".app.controller.WorkspaceController"),
          "caretBlend",
          List.of(ROOT + ".ui.swt.editor.CaretInk"),
          "fileLock",
          List.of(ROOT + ".core.io.ProcessLock"),
          "watchServiceByDefault",
          List.of(ROOT + ".app.controller.ExternalChanges"));

  /** Only {@code ui.swt.platform} calls a {@link #PLATFORM_QUERIES} method. */
  @Test
  void platformQueriesOnlyInThePlatformPackage() {
    platformQueriesOnlyInThePlatformPackageRule().check(classes);
  }

  /**
   * Only {@code SwtSystemPrograms} uses SWT's {@code Program}, so a view built over a stub {@code
   * SystemPrograms} starts no desktop program.
   */
  @Test
  void programOnlyInSystemPrograms() {
    programOnlyInSystemProgramsRule().check(classes);
  }

  private static ArchRule programOnlyInSystemProgramsRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".ui.swt.platform.SwtSystemPrograms")
        .should()
        .dependOnClassesThat()
        .haveFullyQualifiedName("org.eclipse.swt.program.Program")
        .because("every desktop launch goes through the SystemPrograms a window is built with");
  }

  /** A value trait is called only by its {@link #VALUE_TRAIT_CALLERS}. */
  @Test
  void valueTraitsOnlyInReviewedCallers() {
    valueTraitsOnlyInReviewedCallersRule().check(classes);
  }

  @Test
  void auditRulesFailOnTheirFixtures() throws ClassNotFoundException {
    assertViolations(
        platformQueriesOnlyInThePlatformPackageRule(),
        VIEW_FIXTURES + "AsksThePlatform",
        "getSystemMenu",
        "getSystemTray",
        "getSystemTaskBar",
        "isSystemDarkTheme",
        "findProgram");
    assertViolations(
        programOnlyInSystemProgramsRule(), VIEW_FIXTURES + "LaunchesAProgram", "Program.launch");
    assertViolations(
        valueTraitsOnlyInReviewedCallersRule(),
        VIEW_FIXTURES + "BranchesOnAValue",
        "macKeys",
        "runsInsteadOfOpening");
  }

  private static ArchRule platformQueriesOnlyInThePlatformPackageRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackage(ROOT + ".ui.swt.platform..")
        .should()
        .callMethodWhere(
            new DescribedPredicate<JavaMethodCall>("call a toolkit platform query") {
              @Override
              public boolean test(JavaMethodCall call) {
                return PLATFORM_QUERIES.contains(
                    call.getTargetOwner().getName() + "." + call.getTarget().getName());
              }
            })
        .because("a platform's answer reaches shared code through a seam method or a value trait");
  }

  private static ArchRule valueTraitsOnlyInReviewedCallersRule() {
    return noClasses()
        .that()
        .resideOutsideOfPackages(ROOT + ".ui.swt.platform..", ROOT + ".core.util.os..")
        .should()
        .callMethodWhere(
            new DescribedPredicate<JavaMethodCall>("call a value trait outside its callers") {
              @Override
              public boolean test(JavaMethodCall call) {
                JavaClass owner = call.getTargetOwner();
                List<String> callers = VALUE_TRAIT_CALLERS.get(call.getTarget().getName());
                if (callers == null
                    || !(owner.isAssignableTo(ROOT + ".ui.swt.platform.PlatformTraits")
                        || owner.isAssignableTo(ROOT + ".core.util.os.OsTraits"))) {
                  return false;
                }
                String origin = call.getOriginOwner().getName();
                int nested = origin.indexOf('$');
                return !callers.contains(nested < 0 ? origin : origin.substring(0, nested));
              }
            })
        .because("a value trait a condition switches on chooses platform code; a seam does that");
  }

  // Charset lookups.

  /**
   * Only {@code Charsets} looks charsets up, so every name resolves windows-1252 the same way.
   * Exception: {@code Flock}, which sits below {@code core.text} and looks up the platform's path
   * encoding ({@code sun.jnu.encoding}) only on Linux and macOS.
   */
  @Test
  void charsetLookupsOnlyInCharsets() {
    charsetLookupsOnlyInCharsetsRule().check(classes);
  }

  @Test
  void charsetRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        charsetLookupsOnlyInCharsetsRule(),
        ROOT + ".core.archfixture.CoreViolations$LooksUpCharsets",
        "Charset.forName",
        "Charset.availableCharsets");
  }

  private static ArchRule charsetLookupsOnlyInCharsetsRule() {
    return noClasses()
        .that()
        .doNotHaveFullyQualifiedName(ROOT + ".core.text.Charsets")
        .and()
        .doNotHaveFullyQualifiedName(ROOT + ".core.io.Flock")
        .should()
        .callMethodWhere(call(Charset.class, "forName|availableCharsets"))
        .because("Charsets resolves windows-1252 and its aliases to Windows1252");
  }

  // Collection declarations.

  /**
   * Field, parameter and return types, generic arguments included, name a collection interface
   * ({@code List}, {@code Map}, {@code Deque}), never a class that implements {@code Collection} or
   * {@code Map}; the class appears only after {@code new}. An exception names the class and the
   * class-only member it calls. Locals are a review item.
   *
   * <p>Exception: {@code Properties}, for {@code getProperty}, {@code load} and {@code store}.
   */
  @Test
  void collectionsDeclaredByInterface() {
    collectionsDeclaredByInterfaceRule().check(classes);
  }

  @Test
  void collectionRuleFailsOnItsFixture() throws ClassNotFoundException {
    assertViolations(
        collectionsDeclaredByInterfaceRule(),
        ROOT + ".core.archfixture.CoreViolations$DeclaresClasses",
        "items> declares java.util.ArrayList",
        "index(java.util.Map)> declares java.util.TreeSet",
        "pending()> declares java.util.ArrayDeque",
        "!names>");
  }

  private static ArchRule collectionsDeclaredByInterfaceRule() {
    return classes()
        .should(
            new ArchCondition<JavaClass>("declare collection interfaces, not classes") {
              @Override
              public void check(JavaClass type, ConditionEvents events) {
                for (JavaField field : type.getFields()) {
                  reportCollectionClasses(field, field.getType(), events);
                }
                for (JavaCodeUnit unit : type.getCodeUnits()) {
                  reportCollectionClasses(unit, unit.getReturnType(), events);
                  for (JavaType parameter : unit.getParameterTypes()) {
                    reportCollectionClasses(unit, parameter, events);
                  }
                }
              }
            });
  }

  private static void reportCollectionClasses(
      JavaMember member, JavaType declared, ConditionEvents events) {
    for (JavaClass raw : declared.getAllInvolvedRawTypes()) {
      if (!raw.isInterface()
          && !raw.isEquivalentTo(Properties.class)
          && (raw.isAssignableTo(Collection.class) || raw.isAssignableTo(Map.class))) {
        events.add(
            SimpleConditionEvent.violated(
                member, "<" + member.getFullName() + "> declares " + raw.getName()));
      }
    }
  }

  /**
   * Matches a class whose constant pool holds the text as a {@code CONSTANT_Utf8} entry: a string
   * literal, or a constant inlined from another class.
   */
  private static ArchCondition<JavaClass> holdTheString(final String text) {
    byte[] utf8 = text.getBytes(StandardCharsets.UTF_8);
    final byte[] entry = new byte[utf8.length + 3];
    entry[0] = 1;
    entry[1] = (byte) (utf8.length >> 8);
    entry[2] = (byte) utf8.length;
    System.arraycopy(utf8, 0, entry, 3, utf8.length);
    return new ArchCondition<JavaClass>("hold the string \"" + text + "\"") {
      @Override
      public void check(JavaClass type, ConditionEvents events) {
        byte[] bytes = classFile(type);
        boolean holds = false;
        for (int i = 0; !holds && i + entry.length <= bytes.length; i++) {
          holds = Arrays.equals(bytes, i, i + entry.length, entry, 0, entry.length);
        }
        events.add(
            new SimpleConditionEvent(
                type,
                holds,
                type.getName() + (holds ? " holds" : " does not hold") + " \"" + text + "\""));
      }
    };
  }

  /**
   * Matches a class whose constant pool holds a {@code CONSTANT_Utf8} entry starting with the
   * prefix.
   */
  private static ArchCondition<JavaClass> holdAStringStarting(final String prefix) {
    final byte[] utf8 = prefix.getBytes(StandardCharsets.UTF_8);
    return new ArchCondition<JavaClass>("hold a string starting \"" + prefix + "\"") {
      @Override
      public void check(JavaClass type, ConditionEvents events) {
        byte[] bytes = classFile(type);
        boolean holds = false;
        for (int i = 3; !holds && i + utf8.length <= bytes.length; i++) {
          holds =
              bytes[i - 3] == 1
                  && (((bytes[i - 2] & 0xff) << 8) | (bytes[i - 1] & 0xff)) >= utf8.length
                  && Arrays.equals(bytes, i, i + utf8.length, utf8, 0, utf8.length);
        }
        events.add(
            new SimpleConditionEvent(
                type,
                holds,
                type.getName()
                    + (holds ? " holds" : " does not hold")
                    + " a string starting \""
                    + prefix
                    + "\""));
      }
    };
  }

  private static byte[] classFile(JavaClass type) {
    String file = type.getName().replace('.', '/') + ".class";
    try (InputStream in = ArchitectureTest.class.getClassLoader().getResourceAsStream(file)) {
      if (in == null) {
        throw new AssertionError("No class file " + file);
      }
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Checks a rule against one fixture class and the classes nested in it: every fragment appears in
   * the failure report, and no fragment prefixed {@code !} does.
   */
  private static void assertViolations(ArchRule rule, String fixture, String... fragments)
      throws ClassNotFoundException {
    assertViolations(rule, new String[] {fixture}, new Class<?>[0], fragments);
  }

  /**
   * As above, importing several fixture classes, the given classes and the classes nested in each.
   */
  private static void assertViolations(
      ArchRule rule, String[] fixtures, Class<?>[] also, String... fragments)
      throws ClassNotFoundException {
    List<Class<?>> types = new ArrayList<Class<?>>(List.of(also));
    for (String fixture : fixtures) {
      types.add(Class.forName(fixture));
    }
    final List<String> files = new ArrayList<String>();
    List<String> packages = new ArrayList<String>();
    for (Class<?> type : types) {
      files.add("/" + type.getName().replace('.', '/'));
      packages.add(type.getPackageName());
    }
    JavaClasses imported =
        new ClassFileImporter()
            .withImportOption(
                new ImportOption() {
                  @Override
                  public boolean includes(Location location) {
                    for (String file : files) {
                      if (location.contains(file + ".class") || location.contains(file + "$")) {
                        return true;
                      }
                    }
                    return false;
                  }
                })
            .importPackages(packages);
    EvaluationResult result = rule.evaluate(imported);
    String report = String.join("\n", result.getFailureReport().getDetails());
    String name = String.join(", ", fixtures);
    assertTrue(result.hasViolation(), name);
    for (String fragment : fragments) {
      if (fragment.startsWith("!")) {
        assertFalse(report.contains(fragment.substring(1)), name + ": " + report);
      } else {
        assertTrue(report.contains(fragment), name + " lacks " + fragment + ": " + report);
      }
    }
  }

  /** Matches {@code java.util.Random} and its subtypes except {@code SecureRandom}. */
  private static DescribedPredicate<JavaClass> weakRandom() {
    return new DescribedPredicate<JavaClass>("assignable to Random but not SecureRandom") {
      @Override
      public boolean test(JavaClass type) {
        return type.isAssignableTo(Random.class) && !type.isAssignableTo(SecureRandom.class);
      }
    };
  }

  /** Matches a call to a method of {@code owner} or a subtype whose name matches the pattern. */
  private static DescribedPredicate<JavaMethodCall> call(
      final Class<?> owner, final String namePattern) {
    return new DescribedPredicate<JavaMethodCall>(
        "call " + owner.getSimpleName() + "." + namePattern) {
      @Override
      public boolean test(JavaMethodCall call) {
        return call.getTarget().getName().matches(namePattern)
            && call.getTarget().getOwner().isAssignableTo(owner);
      }
    };
  }

  /** Matches a constructor call creating {@code type} or a subtype. */
  private static DescribedPredicate<JavaConstructorCall> newInstanceOf(final Class<?> type) {
    return new DescribedPredicate<JavaConstructorCall>("new " + type.getSimpleName()) {
      @Override
      public boolean test(JavaConstructorCall call) {
        return call.getTarget().getOwner().isAssignableTo(type);
      }
    };
  }

  /** Matches a call to a method of the named class whose name matches the pattern. */
  private static DescribedPredicate<JavaMethodCall> callNamed(
      final String owner, final String namePattern) {
    return new DescribedPredicate<JavaMethodCall>("call " + owner + "." + namePattern) {
      @Override
      public boolean test(JavaMethodCall call) {
        return call.getTarget().getName().matches(namePattern)
            && call.getTarget().getOwner().getName().equals(owner);
      }
    };
  }
}
