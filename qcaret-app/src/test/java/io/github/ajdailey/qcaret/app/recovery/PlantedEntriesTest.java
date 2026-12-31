package io.github.ajdailey.qcaret.app.recovery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.buffer.RopeStorage;
import io.github.ajdailey.qcaret.core.buffer.TextSnapshot;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.document.LoadReservation;
import io.github.ajdailey.qcaret.core.io.Digests;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/**
 * Entries in the recovery and snapshot folders that QCaret did not write, as another account can
 * plant in a settings folder it can write: links, junctions, FIFOs and other files.
 */
class PlantedEntriesTest {
  @TempDir Path temp;

  private Path settings;
  private Path recovery;

  /** A folder of the user's, outside the settings folder. */
  private Path documents;

  @BeforeEach
  void create() throws IOException {
    settings = Files.createDirectory(temp.resolve("settings"));
    recovery = settings.resolve(RecoveryStore.DIRECTORY);
    documents = Files.createDirectory(temp.resolve("Documents"));
    Files.writeString(documents.resolve("notes.txt"), "mock notes");
  }

  private static TextSnapshot text(String value) {
    return RopeStorage.of(value).snapshot();
  }

  private static RecoveryFile.Header header(String path, long size, String digest) {
    return new RecoveryFile.Header(
        "b1", path, "Untitled 1", "", "", 1, "UTF-8", false, "LF", size, "", digest, "", "0,0", "");
  }

  private RecoveryStore store(String instance) throws IOException {
    RecoveryStore store = new RecoveryStore(settings, instance);
    store.open();
    return store;
  }

  /** Leaves an instance's folder with one text, as a crash does. */
  private Path dead(String instance) throws IOException {
    RecoveryStore store = store(instance);
    store.write(header("", -1, ""), text("mock"));
    store.close(true);
    return recovery.resolve(instance);
  }

  private static void link(Path link, Path target) {
    try {
      Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links here");
    }
  }

  private static void fifo(Path path) throws Exception {
    Process process;
    try {
      process = new ProcessBuilder("mkfifo", path.toString()).inheritIO().start();
    } catch (IOException e) {
      assumeTrue(false, "no mkfifo: " + e);
      return;
    }
    assumeTrue(process.waitFor() == 0 && Files.exists(path), "mkfifo failed");
  }

  /** Runs a task that must not wait on a planted entry. */
  private static <T> T soon(Callable<T> task) throws Exception {
    FutureTask<T> running = new FutureTask<T>(task);
    Thread thread = new Thread(running, "planted-entry");
    thread.setDaemon(true);
    thread.start();
    return running.get(60, TimeUnit.SECONDS);
  }

  private List<RecoveryStore.Claim> claimDead(final RecoveryStore store) throws Exception {
    return soon(
        new Callable<List<RecoveryStore.Claim>>() {
          @Override
          public List<RecoveryStore.Claim> call() throws IOException {
            return store.claimDead(0);
          }
        });
  }

  private static List<String> names(Path folder) throws IOException {
    List<String> names = new ArrayList<String>();
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(folder)) {
      for (Path entry : entries) {
        names.add(String.valueOf(entry.getFileName()));
      }
    }
    names.sort(null);
    return names;
  }

  /** Checks a planted way to another folder: that folder stays, and the dead text is offered. */
  private void leadsNowhere(String planted) throws Exception {
    Path dead = dead("12-345-1");
    RecoveryStore store = store("9-9-9");
    List<RecoveryStore.Claim> claims = claimDead(store);
    assertEquals(1, claims.size());
    assertEquals(dead.resolve("b1.qcr"), claims.get(0).entries().get(0).file());
    claims.get(0).close();
    store.close(false);
    assertEquals(List.of("notes.txt"), names(documents));
    assertTrue(Files.exists(recovery.resolve(planted), LinkOption.NOFOLLOW_LINKS));
  }

  /** Regression: the start deleted every file of the folder a link in recovery/ named. */
  @Test
  void aLinkInTheRecoveryFolderLeadsNowhere() throws Exception {
    Files.createDirectories(recovery);
    link(recovery.resolve("1-1-1"), documents);
    leadsNowhere("1-1-1");
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aJunctionInTheRecoveryFolderLeadsNowhere() throws Exception {
    Files.createDirectories(recovery);
    Path junction = recovery.resolve("1-1-1");
    Process process =
        new ProcessBuilder("cmd", "/c", "mklink", "/J", junction.toString(), documents.toString())
            .inheritIO()
            .start();
    assertEquals(0, process.waitFor());
    try {
      leadsNowhere("1-1-1");
    } finally {
      // Deletes the junction, not the folder.
      Files.deleteIfExists(junction);
    }
  }

  @Test
  void aLinkInPlaceOfTheRecoveryFolderTurnsRecoveryOff() throws Exception {
    Path inside = Files.createDirectory(documents.resolve("1-1-1"));
    link(recovery, documents);
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            store("9-9-9");
          }
        });
    assertEquals(List.of(), new RecoveryStore(settings, "9-9-9").claimDead(0));
    assertTrue(Files.isDirectory(inside));
  }

  @Test
  void aLinkInPlaceOfTheSnapshotFolderIsNeitherReadNorWrittenNorEmptied() throws Exception {
    Path planted = documents.resolve("b1.qcr");
    RecoveryFile.write(planted, header("", -1, ""), text("theirs"));
    link(settings.resolve(RecoveryStore.SNAPSHOT), documents);
    assertEquals(0, RecoveryStore.moveSnapshotsToRecovery(settings, "snapshot-1", Set.of()));
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            RecoveryStore.snapshotFile(settings, "b1");
          }
        });
    final RecoveryStore store = store("9-9-9");
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            store.writeSnapshots(
                List.of(header("", -1, "")),
                List.of(text("mine")),
                new Runnable() {
                  @Override
                  public void run() {
                    // Not counted.
                  }
                });
          }
        });
    store.close(false);
    assertEquals(List.of("b1.qcr", "notes.txt"), names(documents));
  }

  /** The clean-up deletes what QCaret writes, a write a crash cut off included, and no more. */
  @Test
  void aForeignFileStaysAndSoDoesItsFolder() throws Exception {
    Path emptied = dead("12-345-1");
    Files.delete(emptied.resolve("b1.qcr"));
    Files.writeString(emptied.resolve("thesis.txt"), "mock");
    Files.writeString(emptied.resolve(".qcaret-123.tmp"), "cut");
    Path foreign = Files.createDirectory(recovery.resolve("Pictures"));
    Path cut = dead("12-345-2");
    Files.delete(cut.resolve("b1.qcr"));
    Files.writeString(Files.createDirectory(cut.resolve(".qcaret-7")).resolve(".qcaret-8.tmp"), "");
    RecoveryStore store = store("9-9-9");
    assertEquals(List.of(), claimDead(store));
    store.close(false);
    assertEquals(List.of("thesis.txt"), names(emptied));
    assertEquals(List.of(), names(foreign));
    assertFalse(Files.exists(cut));
  }

  @Test
  void aLinkInPlaceOfTheOfferedMarkerIsNotFollowed() throws Exception {
    Path dead = dead("12-345-1");
    Path marker = dead.resolve(RecoveryStore.OFFERED);
    link(marker, documents.resolve("made.txt"));
    RecoveryStore store = store("9-9-9");
    List<RecoveryStore.Claim> claims = claimDead(store);
    claims.get(0).offered(1000);
    claims.get(0).close();
    Files.delete(marker);
    Files.setLastModifiedTime(documents.resolve("notes.txt"), FileTime.fromMillis(1000));
    link(marker, documents.resolve("notes.txt"));
    claims = store.claimDead(2000);
    assertEquals(1, claims.size(), "another file's age says nothing");
    claims.get(0).close();
    store.close(false);
    assertEquals(List.of("notes.txt"), names(documents));
  }

  /** Regression: a FIFO held the recovery queue, so no text was written for the run. */
  @Test
  void aFifoNamedAsARecoveryFileHoldsNothingUp() throws Exception {
    Path dead = dead("12-345-1");
    final Path fifo = dead.resolve("b2.qcr");
    fifo(fifo);
    RecoveryStore store = store("9-9-9");
    List<RecoveryStore.Claim> claims = claimDead(store);
    assertEquals(1, claims.get(0).entries().size());
    claims.get(0).close();
    store.close(false);
    assertThrows(IOException.class, load(fifo));
  }

  /** Returns a read of a file that throws its own failure, not the thread's. */
  private static Executable load(final Path file) {
    return new Executable() {
      @Override
      public void execute() throws Throwable {
        try {
          soon(
              new Callable<RecoveryFile.Loaded>() {
                @Override
                public RecoveryFile.Loaded call() throws IOException {
                  return RecoveryFile.load(file, LoadReservation.UNMETERED);
                }
              });
        } catch (ExecutionException e) {
          throw e.getCause();
        }
      }
    };
  }

  private RecoveryStore.Original original(final String path, final CancellationToken token)
      throws Exception {
    byte[] bytes = "base".getBytes(StandardCharsets.UTF_8);
    final RecoveryFile.Header header = header(path, bytes.length, Digests.of(bytes, bytes.length));
    return soon(
        new Callable<RecoveryStore.Original>() {
          @Override
          public RecoveryStore.Original call() {
            return RecoveryStore.original(header, token);
          }
        });
  }

  /** Nobody has chosen the file a recovery file names: only a plain one here is read. */
  @Test
  void anOriginalThatIsNoPlainFileIsNotRead() throws Exception {
    Path fifo = temp.resolve("fifo");
    fifo(fifo);
    CancellationToken token = new CancellationToken();
    assertEquals(RecoveryStore.Original.NOT_CHECKED, original(fifo.toString(), token));
    assertEquals(RecoveryStore.Original.NOT_CHECKED, original("/dev/zero", token));
    assertEquals(RecoveryStore.Original.NOT_CHECKED, original("/net/server.invalid/a.txt", token));
    Path away = temp.resolve("away.txt");
    link(away, Path.of("/net/server.invalid/a.txt"));
    assertEquals(RecoveryStore.Original.NOT_CHECKED, original(away.toString(), token));
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void onWindowsAnOriginalOnAShareOrADeviceIsNotRead() throws Exception {
    CancellationToken token = new CancellationToken();
    assertEquals(
        RecoveryStore.Original.NOT_CHECKED, original("\\\\server.invalid\\share\\a.txt", token));
    assertEquals(RecoveryStore.Original.NOT_CHECKED, original("C:\\mock\\NUL", token));
    assertEquals(RecoveryStore.Original.NOT_CHECKED, original("\\\\.\\pipe\\mock", token));
  }

  @Test
  void aPlainOriginalIsComparedThroughALinkAndACancelEndsTheRead() throws Exception {
    Path file = Files.writeString(temp.resolve("a.txt"), "base");
    CancellationToken token = new CancellationToken();
    assertEquals(RecoveryStore.Original.UNCHANGED, original(file.toString(), token));
    Path named = temp.resolve("named.txt");
    link(named, file);
    assertEquals(RecoveryStore.Original.UNCHANGED, original(named.toString(), token));
    token.cancel();
    assertEquals(RecoveryStore.Original.UNKNOWN, original(file.toString(), token));
  }

  /** Takes every right from an entry; skips where that stops nobody, as for root. */
  private static void close(Path entry) throws IOException {
    boolean closed = false;
    try {
      Files.setPosixFilePermissions(entry, PosixFilePermissions.fromString("---------"));
      closed = !Files.isReadable(entry);
    } catch (UnsupportedOperationException e) {
      // No POSIX permissions.
    }
    if (!closed) {
      assumeTrue(false, "nothing is unreadable here");
    }
  }

  private static void reopen(Path folder) throws IOException {
    Files.setPosixFilePermissions(folder, PosixFilePermissions.fromString("rwx------"));
  }

  /** Regression: one folder that cannot be listed hid every recovery file, at every start. */
  @Test
  void anUnreadableFolderHidesNoOther() throws Exception {
    dead("12-345-1");
    Path own = dead("12-345-2");
    Path foreign = Files.createDirectory(recovery.resolve("keep"));
    try {
      close(foreign);
      RecoveryStore store = store("9-9-9");
      List<RecoveryStore.Claim> claims = claimDead(store);
      assertEquals(2, claims.size());
      assertEquals(0, store.skipped(), "a folder that is not QCaret's holds no recovery file");
      claims.get(0).close();
      claims.get(1).close();
      close(own);
      claims = claimDead(store);
      assertEquals(1, claims.size());
      assertEquals(1, store.skipped());
      claims.get(0).close();
      store.close(false);
    } finally {
      reopen(foreign);
      reopen(own);
    }
  }

  /** Regression: one snapshot that could not be moved kept the ones after it from the dialog. */
  @Test
  void aSnapshotThatCannotBeMovedKeepsNoOther() throws Exception {
    Path snapshots = Files.createDirectory(settings.resolve(RecoveryStore.SNAPSHOT));
    for (String id : List.of("b1", "b2", "b3")) {
      RecoveryFile.write(snapshots.resolve(id + ".qcr"), header("", -1, ""), text(id));
    }
    // A folder of the same name that holds a file stops the move of b1.
    Path to = Files.createDirectories(recovery.resolve("snapshot-5"));
    Files.writeString(Files.createDirectory(to.resolve("b1.qcr")).resolve("a.txt"), "mock");
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            RecoveryStore.moveSnapshotsToRecovery(settings, "snapshot-5", Set.of());
          }
        });
    assertEquals(List.of("b1.qcr"), names(snapshots));
    assertEquals(List.of("b1.qcr", "b2.qcr", "b3.qcr"), names(to));
  }

  /** The folders 0.2.5 leaves: an instance's, and moved snapshots, which have no lock file. */
  @Test
  void theFoldersOfAnEarlierVersionAreOffered() throws Exception {
    dead("4711-1798741565733-1");
    Path moved = Files.createDirectory(recovery.resolve("snapshot-1798741565999"));
    RecoveryFile.write(moved.resolve("b7.qcr"), header("", -1, ""), text("moved"));
    RecoveryStore store = store("9-9-9");
    List<RecoveryStore.Claim> claims = claimDead(store);
    assertEquals(2, claims.size());
    for (RecoveryStore.Claim claim : claims) {
      assertEquals(1, claim.entries().size());
      RecoveryStore.deleteFile(claim.entries().get(0).file());
      claim.close();
    }
    store.close(false);
    assertEquals(List.of(), names(recovery));
  }
}
