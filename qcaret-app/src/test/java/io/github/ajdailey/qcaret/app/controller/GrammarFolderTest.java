package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.view.ManualUiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The user grammars folder: read when only the user can write to it. */
class GrammarFolderTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  @TempDir Path temp;

  private final ManualUiDispatcher ui = new ManualUiDispatcher();
  private final List<String> notices = new ArrayList<String>();

  @Test
  void aFolderOthersCanWriteIsSkippedWithANoticeAndTheBuiltInsStay() throws Exception {
    assumeTrue(temp.getFileSystem().supportedFileAttributeViews().contains("posix"), "no POSIX");
    Path folder = Files.createDirectory(temp.resolve("grammars"));
    Files.writeString(folder.resolve("mock-invalid.xml"), "mock");
    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwxrwxrwx"));
    int builtIns = load(folder);
    assertTrue(builtIns > 0);
    assertEquals(1, notices.size());
    assertTrue(notices.get(0).contains("grammars: "), notices.get(0));

    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
    assertEquals(builtIns, load(folder));
    assertEquals(2, notices.size());
    assertTrue(notices.get(1).contains("mock-invalid.xml"), notices.get(1));
  }

  private int load(Path folder) throws InterruptedException {
    try (Workers workers =
        new Workers(
            1,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                throw new AssertionError("worker failed", error);
              }
            })) {
      final GrammarLibrary library = new GrammarLibrary(workers, ui, notices::add, folder);
      library.load();
      assertTrue(
          ui.runUntil(
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return library.set() != null;
                }
              },
              BOUND));
      return library.set().byName().size();
    }
  }
}
