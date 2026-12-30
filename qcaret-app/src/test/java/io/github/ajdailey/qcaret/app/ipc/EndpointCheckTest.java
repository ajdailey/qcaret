package io.github.ajdailey.qcaret.app.ipc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.core.io.AtomicFiles;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.nio.file.attribute.UserPrincipal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/** {@link EndpointCheck}: which {@code instance.endpoint} files the handoff reads. */
class EndpointCheckTest {
  private static final String USER = System.getProperty("user.name");
  private static final String TEXT =
      "version=1\nport=1\ntoken=" + "00".repeat(Protocol.SECRET_BYTES) + "\n";

  @TempDir Path temp;

  private Path endpoint() {
    return temp.resolve(Endpoint.FILE);
  }

  private Path writeOwnerOnly() throws IOException {
    AtomicFiles.writeOwnerOnly(endpoint(), TEXT.getBytes(StandardCharsets.US_ASCII));
    return endpoint();
  }

  private boolean posix() {
    return temp.getFileSystem().supportedFileAttributeViews().contains("posix");
  }

  /** Asserts the reason, and that the read throws {@link EndpointCheck.Refused} with it. */
  private void assertRefused(String reason) throws IOException {
    assertEquals(reason, EndpointCheck.refusal(endpoint(), USER));
    EndpointCheck.Refused refused =
        assertThrows(
            EndpointCheck.Refused.class,
            new Executable() {
              @Override
              public void execute() throws Throwable {
                Endpoint.read(temp);
              }
            });
    assertEquals(reason, refused.getReason());
    assertNull(InstanceClient.endpointId(temp));
  }

  @Test
  void anOwnerOnlyEndpointIsRead() throws Exception {
    writeOwnerOnly();
    assertNull(EndpointCheck.refusal(endpoint(), USER));
    assertEquals(1, Endpoint.read(temp).port());
  }

  @Test
  void eachGroupOrOtherPermissionIsRefused() throws Exception {
    assumeTrue(posix(), "no POSIX permissions");
    Path file = writeOwnerOnly();
    for (PosixFilePermission extra :
        EnumSet.complementOf(
            EnumSet.of(
                PosixFilePermission.OWNER_READ,
                PosixFilePermission.OWNER_WRITE,
                PosixFilePermission.OWNER_EXECUTE))) {
      Set<PosixFilePermission> permissions = PosixFilePermissions.fromString("rw-------");
      permissions.add(extra);
      Files.setPosixFilePermissions(file, permissions);
      assertRefused("instance.endpoint has group or other permissions");
    }
  }

  @Test
  void anEndpointOfAnotherAccountIsRefused() throws Exception {
    assumeTrue(posix(), "no POSIX permissions");
    writeOwnerOnly();
    assertEquals(
        "instance.endpoint belongs to another account",
        EndpointCheck.refusal(endpoint(), "root".equals(USER) ? "daemon" : "root"));
    assertNotNull(EndpointCheck.refusal(endpoint(), "qcaret-mock-nobody"));
  }

  @Test
  void aLinkIsRefusedEvenToAnOwnerOnlyFile() throws Exception {
    Path target = temp.resolve("target");
    AtomicFiles.writeOwnerOnly(target, TEXT.getBytes(StandardCharsets.US_ASCII));
    try {
      Files.createSymbolicLink(endpoint(), target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    assertRefused("instance.endpoint is a symbolic link");
  }

  /**
   * Renaming the endpoint away and back while it is open restores its path, file key, size and
   * modification time. POSIX refuses it by {@code ctime}; Windows refuses the rename, since the
   * file is open without delete sharing.
   */
  @Test
  void anEndpointRenamedAwayAndBackWhileOpenIsRefused() throws Exception {
    final Path file = writeOwnerOnly();
    final Path aside = temp.resolve("aside");
    final boolean[] renamed = {false};
    EndpointCheck.Step swap =
        new EndpointCheck.Step() {
          @Override
          public void run() throws IOException {
            Files.move(file, aside);
            renamed[0] = true;
            Files.move(aside, file);
          }
        };
    // A rename sets ctime from a clock that can be coarser than the write's time stamp.
    Thread.sleep(50);
    Executable read =
        new Executable() {
          @Override
          public void execute() throws Throwable {
            EndpointCheck.read(file, USER, 4096, null, swap);
          }
        };
    if (posix()) {
      EndpointCheck.Refused refused = assertThrows(EndpointCheck.Refused.class, read);
      assertEquals("instance.endpoint changed while it was read", refused.getReason());
    } else {
      assertThrows(IOException.class, read);
      assertFalse(renamed[0]);
    }
  }

  /** The open does not wait for a writer when a FIFO replaces the file after the first check. */
  @Test
  void aFifoSwappedInBeforeTheOpenIsRefusedWithoutBlocking() throws Exception {
    assumeTrue(posix(), "no POSIX");
    final Path file = writeOwnerOnly();
    final Path fifo = temp.resolve("pipe");
    try {
      assumeTrue(
          new ProcessBuilder("mkfifo", "-m", "600", fifo.toString()).inheritIO().start().waitFor()
              == 0,
          "mkfifo failed");
    } catch (IOException e) {
      assumeTrue(false, "no mkfifo");
    }
    final EndpointCheck.Step swap =
        new EndpointCheck.Step() {
          @Override
          public void run() throws IOException {
            Files.move(fifo, file, StandardCopyOption.REPLACE_EXISTING);
          }
        };
    final FutureTask<byte[]> read =
        new FutureTask<byte[]>(
            new Callable<byte[]>() {
              @Override
              public byte[] call() throws IOException {
                return EndpointCheck.read(file, USER, 4096, swap, null);
              }
            });
    Thread reader = new Thread(read, "mock-endpoint-reader");
    reader.start();
    try {
      ExecutionException failed =
          assertThrows(
              ExecutionException.class,
              new Executable() {
                @Override
                public void execute() throws Throwable {
                  read.get(30, TimeUnit.SECONDS);
                }
              });
      EndpointCheck.Refused refused =
          assertInstanceOf(EndpointCheck.Refused.class, failed.getCause());
      assertEquals(
          "instance.endpoint cannot be opened: java.io.IOException: "
              + file
              + " is not a regular file",
          refused.getReason());
    } finally {
      if (!read.isDone()) {
        // Releases a reader blocked in the open, so the failure does not leave the thread.
        Files.newOutputStream(file).close();
      }
      reader.join();
    }
  }

  @Test
  void aDirectoryIsRefused() throws Exception {
    Files.createDirectory(endpoint());
    assertRefused("instance.endpoint is not a regular file");
  }

  /** A launch against a live primary whose endpoint is refused names the reason in its failure. */
  @Test
  void aRefusedEndpointFailsTheHandoffWithTheReason() throws Exception {
    assumeTrue(posix(), "no POSIX permissions");
    try (InstanceServer held = InstanceServer.claim(temp)) {
      assertNotNull(held);
      Files.setPosixFilePermissions(endpoint(), PosixFilePermissions.fromString("rw-r-----"));
      final StartupRequest request =
          new StartupRequest(
              List.of(new FileRequest(temp.resolve("a.log").toAbsolutePath())),
              null,
              null,
              null,
              null,
              null,
              false);
      IOException failure =
          assertThrows(
              IOException.class,
              new Executable() {
                @Override
                public void execute() throws Throwable {
                  InstanceClient.handOff(temp, request);
                }
              });
      assertEquals(
          "No trusted endpoint file: instance.endpoint has group or other permissions",
          failure.getMessage());
    }
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aWindowsEntryForAnotherAccountIsRefused() throws Exception {
    addEntry(writeOwnerOnly(), AclEntryType.ALLOW, "Authenticated Users");
    assertRefused("instance.endpoint has an allow entry for another account");
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aWindowsDenyEntryForAnotherAccountIsRead() throws Exception {
    addEntry(writeOwnerOnly(), AclEntryType.DENY, "Guests");
    assertNull(EndpointCheck.refusal(endpoint(), USER));
    assertEquals(1, Endpoint.read(temp).port());
  }

  /**
   * Adds an entry with read data for a group. A deny test names {@code Guests}, which the test's
   * account is not in; a deny for a group the account is in also denies the owner.
   */
  private void addEntry(Path file, AclEntryType type, String groupName) throws IOException {
    UserPrincipal users = group(groupName);
    AclFileAttributeView view = Files.getFileAttributeView(file, AclFileAttributeView.class);
    List<AclEntry> acl = new ArrayList<AclEntry>(view.getAcl());
    AclEntry entry =
        AclEntry.newBuilder()
            .setType(type)
            .setPrincipal(users)
            .setPermissions(AclEntryPermission.READ_DATA)
            .build();
    // Windows orders deny entries before allow entries.
    if (type == AclEntryType.DENY) {
      acl.add(0, entry);
    } else {
      acl.add(entry);
    }
    view.setAcl(acl);
  }

  /**
   * An elevated process can make {@code Administrators} the owner, as Windows does for a file it
   * creates; the check takes only the user. Skipped where the process cannot set that owner.
   */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aWindowsEndpointOwnedByAdministratorsIsRefused() throws Exception {
    Path file = writeOwnerOnly();
    UserPrincipal administrators = group("Administrators");
    AclFileAttributeView view = Files.getFileAttributeView(file, AclFileAttributeView.class);
    try {
      view.setOwner(administrators);
    } catch (IOException e) {
      assumeTrue(false, "cannot make Administrators the owner: " + e);
    }
    assertTrue(view.getOwner().equals(administrators));
    assertRefused("instance.endpoint belongs to another account");
  }

  private UserPrincipal group(String name) {
    try {
      return temp.getFileSystem().getUserPrincipalLookupService().lookupPrincipalByGroupName(name);
    } catch (IOException e) {
      assumeTrue(false, "no group named " + name + ": " + e);
      return null;
    }
  }
}
