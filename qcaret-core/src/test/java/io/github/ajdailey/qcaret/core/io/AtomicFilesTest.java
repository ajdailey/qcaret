package io.github.ajdailey.qcaret.core.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.sun.nio.file.ExtendedOpenOption;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AccessDeniedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class AtomicFilesTest {
  @TempDir Path temp;

  private List<String> names() throws IOException {
    return names(temp);
  }

  private static List<String> names(Path dir) throws IOException {
    List<String> names = new ArrayList<String>();
    try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
      for (Path entry : entries) {
        names.add(entry.getFileName().toString());
      }
    }
    return names;
  }

  /** A move refused by the file system until {@code refusals} calls have failed. */
  private static AtomicFiles.Move refused(final int refusals, final AtomicInteger calls) {
    return new AtomicFiles.Move() {
      @Override
      public void run() throws IOException {
        if (calls.incrementAndGet() <= refusals) {
          throw new AccessDeniedException("target");
        }
      }
    };
  }

  @Test
  void aRefusedMoveIsTriedAgain() throws IOException {
    AtomicInteger calls = new AtomicInteger();
    AtomicFiles.tryMove(refused(2, calls), 3);
    assertEquals(3, calls.get());
  }

  @Test
  void aMoveRefusedEveryTimeThrowsTheRefusalAfterTheLastAttempt() {
    final AtomicInteger calls = new AtomicInteger();
    assertThrows(
        AccessDeniedException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            AtomicFiles.tryMove(refused(5, calls), 3);
          }
        });
    assertEquals(3, calls.get());
  }

  @Test
  void aMoveFailingForAnotherReasonIsNotTriedAgain() {
    final AtomicInteger calls = new AtomicInteger();
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            AtomicFiles.tryMove(
                new AtomicFiles.Move() {
                  @Override
                  public void run() throws IOException {
                    calls.incrementAndGet();
                    throw new IOException("disk");
                  }
                },
                3);
          }
        });
    assertEquals(1, calls.get());
  }

  @Test
  void deleteIfExistsReportsWhetherItDeletedTheFile() throws IOException {
    Path file = Files.writeString(temp.resolve("instance.endpoint"), "mock");
    assertTrue(AtomicFiles.deleteIfExists(file));
    assertFalse(Files.exists(file));
    assertFalse(AtomicFiles.deleteIfExists(file));
  }

  /**
   * A reader holding the file open without delete sharing refuses the delete; the delete succeeds
   * on the try after the handle closes.
   */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aDeleteRefusedByAnOpenHandleSucceedsOnceTheHandleCloses() throws IOException {
    Path file = Files.writeString(temp.resolve("instance.endpoint"), "mock");
    final AtomicInteger refusals = new AtomicInteger();
    try (final SeekableByteChannel held =
        Files.newByteChannel(file, StandardOpenOption.READ, ExtendedOpenOption.NOSHARE_DELETE)) {
      assertTrue(
          AtomicFiles.deleteIfExists(
              file,
              new Runnable() {
                @Override
                public void run() {
                  refusals.incrementAndGet();
                  try {
                    held.close();
                  } catch (IOException e) {
                    throw new UncheckedIOException(e);
                  }
                }
              }));
    }
    assertEquals(1, refusals.get());
    assertFalse(Files.exists(file));
  }

  /**
   * The Windows CI account is elevated, so a new file there is owned by {@code Administrators}; the
   * secret is owned by the user, as the handoff's endpoint check requires.
   */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aSecretHasOneAclEntryAndTheOwnerForTheCurrentUser() throws IOException {
    Path file = temp.resolve("instance.endpoint");
    AtomicFiles.writeOwnerOnly(file, "token".getBytes(StandardCharsets.US_ASCII));
    AclFileAttributeView view = Files.getFileAttributeView(file, AclFileAttributeView.class);
    List<AclEntry> acl = view.getAcl();
    assertEquals(1, acl.size());
    assertEquals(AclEntryType.ALLOW, acl.get(0).type());
    assertEquals(EnumSet.allOf(AclEntryPermission.class), acl.get(0).permissions());
    assertEquals(qualifiedUser(), acl.get(0).principal().getName().toLowerCase(Locale.ROOT));
    assertEquals(qualifiedUser(), view.getOwner().getName().toLowerCase(Locale.ROOT));
    assertEquals("token", Files.readString(file, StandardCharsets.US_ASCII));
    assertEquals(List.of("instance.endpoint"), names());
  }

  private static String qualifiedUser() {
    String user = System.getenv("USERDOMAIN") + "\\" + System.getProperty("user.name");
    return user.toLowerCase(Locale.ROOT);
  }

  /**
   * A secret's temporary file is created in this directory, so it has the user's entry from
   * creation: a file created with its parent's inherited entries could be opened by another account
   * before its ACL was replaced, and the handle read the content written afterwards.
   */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aFileCreatedInThePrivateDirectoryHasOnlyTheUsersEntry() throws IOException {
    Path staging = AtomicFiles.privateDirectory(temp);
    Path file = Files.createFile(staging.resolve("born.tmp"));
    try {
      List<AclEntry> acl = Files.getFileAttributeView(file, AclFileAttributeView.class).getAcl();
      assertEquals(1, acl.size(), acl.toString());
      assertEquals(AclEntryType.ALLOW, acl.get(0).type());
      assertEquals(qualifiedUser(), acl.get(0).principal().getName().toLowerCase(Locale.ROOT));
    } finally {
      Files.delete(file);
      Files.delete(staging);
    }
  }

  /**
   * The streamed variant writes through the same private directory, sets the same owner and leaves
   * no directory behind.
   */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aStreamedSecretHasOneAclEntryAndTheOwnerAndLeavesNoDirectory() throws IOException {
    Path file = temp.resolve("recovery.txt");
    AtomicFiles.writeOwnerOnly(
        file,
        new ContentWriter() {
          @Override
          public void write(OutputStream out) throws IOException {
            out.write("body".getBytes(StandardCharsets.US_ASCII));
          }
        });
    AclFileAttributeView view = Files.getFileAttributeView(file, AclFileAttributeView.class);
    List<AclEntry> acl = view.getAcl();
    assertEquals(1, acl.size(), acl.toString());
    assertEquals(qualifiedUser(), acl.get(0).principal().getName().toLowerCase(Locale.ROOT));
    assertEquals(qualifiedUser(), view.getOwner().getName().toLowerCase(Locale.ROOT));
    assertEquals("body", Files.readString(file, StandardCharsets.US_ASCII));
    assertEquals(List.of("recovery.txt"), names());
  }

  /** Content past the size at which it is forced to disk meanwhile arrives whole. */
  @Test
  void aStreamedSecretLargerThanTheForcedPartsArrivesWhole() throws IOException {
    Path file = temp.resolve("recovery.txt");
    final byte[] block = new byte[1 << 20];
    final int blocks = 2 * AtomicFiles.FORCE_BYTES / block.length + 1;
    AtomicFiles.writeOwnerOnly(
        file,
        new ContentWriter() {
          @Override
          public void write(OutputStream out) throws IOException {
            for (int i = 0; i < blocks; i++) {
              Arrays.fill(block, (byte) i);
              out.write(block);
            }
            out.write('e');
          }
        });
    byte[] read = Files.readAllBytes(file);
    assertEquals(blocks * block.length + 1, read.length);
    for (int i = 0; i < blocks; i++) {
      assertEquals((byte) i, read[i * block.length]);
      assertEquals((byte) i, read[(i + 1) * block.length - 1]);
    }
    assertEquals('e', read[read.length - 1]);
  }

  @Test
  void writesAndReplacesLeavingNoTemporaryFile() throws IOException {
    Path file = temp.resolve("qcaret.conf");
    AtomicFiles.write(file, "first".getBytes(StandardCharsets.US_ASCII));
    AtomicFiles.write(file, "second".getBytes(StandardCharsets.US_ASCII));
    assertArrayEquals("second".getBytes(StandardCharsets.US_ASCII), Files.readAllBytes(file));
    assertEquals(List.of("qcaret.conf"), names());
    if (temp.getFileSystem().supportedFileAttributeViews().contains("posix")) {
      assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(file)));
    }
  }

  @Test
  void aFailedMoveKeepsTheTargetAndRemovesTheTemporaryFile() throws IOException {
    final Path dir = Files.createDirectory(temp.resolve("target-is-a-directory"));
    Files.writeString(dir.resolve("child"), "x");
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            AtomicFiles.write(dir, new byte[] {1});
          }
        });
    assertEquals(List.of("target-is-a-directory"), names());
  }

  @Test
  void writesAStreamAndAFailedReadKeepsTheTarget() throws IOException {
    final Path file = temp.resolve("guide.html");
    AtomicFiles.write(file, new ByteArrayInputStream("page".getBytes(StandardCharsets.US_ASCII)));
    assertEquals("page", Files.readString(file, StandardCharsets.US_ASCII));
    assertThrows(
        IOException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            AtomicFiles.write(
                file,
                new InputStream() {
                  @Override
                  public int read() throws IOException {
                    throw new IOException("mock read failure");
                  }
                });
          }
        });
    assertEquals("page", Files.readString(file, StandardCharsets.US_ASCII));
    assertEquals(List.of("guide.html"), names());
  }

  private Path link(String name, Path to) throws IOException {
    Path link = temp.resolve(name);
    try {
      Files.createSymbolicLink(link, to);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    return link;
  }

  /**
   * The temporary file goes beside the file the link names, so the link's directory stays clean.
   */
  @Test
  void aWriteThroughALinkReplacesTheFileItNamesAndKeepsTheLink() throws IOException {
    Path dir = Files.createDirectory(temp.resolve("dotfiles"));
    Path target = dir.resolve("qcaret.conf");
    Files.writeString(target, "old", StandardCharsets.US_ASCII);
    Path link = link("qcaret.conf", Path.of("dotfiles", "qcaret.conf"));
    AtomicFiles.write(link, "new".getBytes(StandardCharsets.US_ASCII));
    assertTrue(Files.isSymbolicLink(link));
    assertEquals("new", Files.readString(target, StandardCharsets.US_ASCII));
    assertEquals(List.of("dotfiles", "qcaret.conf"), sorted(names()));
    assertEquals(List.of("qcaret.conf"), names(dir));
  }

  @Test
  void aWriteThroughADanglingLinkCreatesTheFileItNames() throws IOException {
    Path dir = Files.createDirectory(temp.resolve("dotfiles"));
    Path link = link("qcaret.conf", dir.resolve("qcaret.conf"));
    AtomicFiles.write(link, "new".getBytes(StandardCharsets.US_ASCII));
    assertTrue(Files.isSymbolicLink(link));
    assertEquals("new", Files.readString(dir.resolve("qcaret.conf"), StandardCharsets.US_ASCII));
  }

  @Test
  void aSecretReplacesTheLinkAndLeavesTheFileItNamed() throws IOException {
    Path target = temp.resolve("elsewhere");
    Files.writeString(target, "old", StandardCharsets.US_ASCII);
    Path link = link("instance.endpoint", target);
    AtomicFiles.writeOwnerOnly(link, "secret".getBytes(StandardCharsets.US_ASCII));
    assertFalse(Files.isSymbolicLink(link));
    assertEquals("secret", Files.readString(link, StandardCharsets.US_ASCII));
    assertEquals("old", Files.readString(target, StandardCharsets.US_ASCII));
  }

  private static List<String> sorted(List<String> names) {
    names.sort(null);
    return names;
  }

  /** {@link AtomicFiles#writeReplacingLink} replaces a link and leaves the file it named. */
  @Test
  void writeReplacingLinkReplacesTheLink() throws IOException {
    Path target = temp.resolve("victim.txt");
    Files.writeString(target, "mock-private\n", StandardCharsets.US_ASCII);
    Path link = temp.resolve("guide.html");
    try {
      Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    AtomicFiles.writeReplacingLink(link, "page".getBytes(StandardCharsets.US_ASCII));
    assertFalse(Files.isSymbolicLink(link));
    assertEquals("page", Files.readString(link, StandardCharsets.US_ASCII));
    assertEquals("mock-private\n", Files.readString(target, StandardCharsets.US_ASCII));
    Files.delete(link);
    Files.createSymbolicLink(link, target);
    AtomicFiles.writeReplacingLink(
        link, new ByteArrayInputStream("stream".getBytes(StandardCharsets.US_ASCII)));
    assertFalse(Files.isSymbolicLink(link));
    assertEquals("stream", Files.readString(link, StandardCharsets.US_ASCII));
    assertEquals("mock-private\n", Files.readString(target, StandardCharsets.US_ASCII));
  }
}
