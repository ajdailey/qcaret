package io.github.ajdailey.qcaret.core.io;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.util.LimitExceededException;
import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/** {@link LinkHops} and {@link LocalFiles}: links followed hop by hop, and bounded reads. */
class LocalFilesTest {
  private static final DeviceNames POSIX = OsTraits.of("Linux").deviceNames();

  @TempDir Path temp;

  private Path link(String name, Path target) throws IOException {
    Path link = temp.resolve(name);
    try {
      Files.createSymbolicLink(link, target);
    } catch (UnsupportedOperationException | IOException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    return link;
  }

  private static void refused(final Path file, final DeviceNames names, String message) {
    IOException e =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                LinkHops.check(file, names);
              }
            });
    assertEquals(file + message, e.getMessage());
  }

  @Test
  void linksToLocalFilesPassThroughEveryHop() throws IOException {
    Path real = Files.write(temp.resolve("real.png"), new byte[] {1, 2, 3});
    Path first = link("first.png", real);
    Path second = link("second.png", temp.relativize(first));
    LinkHops.check(second, POSIX);
    assertArrayEquals(new byte[] {1, 2, 3}, LocalFiles.read(second, 3));
    assertEquals(3, LocalFiles.attributes(second).size());
  }

  /**
   * A link to {@code /net}, written absolute or through {@code ..}, is refused before a stat. The
   * {@code ..} steps count from the real folder: on macOS the temp folder sits under {@code /var},
   * a link to {@code /private/var}, so a count from the written path ends in {@code /private}.
   */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void aLinkIntoTheAutomounterIsRefused() throws IOException {
    Path absolute = link("abs.png", Path.of("/net/host/x.png"));
    refused(absolute, POSIX, " reaches a device or the network");
    Path real = temp.toRealPath();
    StringBuilder back = new StringBuilder();
    for (int i = 0; i < real.getNameCount(); i++) {
      back.append("../");
    }
    Path relative = link("rel.png", Path.of(back + "net/host/x.png"));
    refused(relative, POSIX, " reaches a device or the network");
    Path folder = link("sub", Path.of("/net/host"));
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.NETWORK, Path.of("/net/host/a/b.md")),
        LinkHops.follow(folder.resolve("a").resolve("b.md"), POSIX));
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.LOCAL, real.resolve("missing.md")),
        LinkHops.follow(temp.resolve("missing.md"), POSIX));
  }

  /** A link to a UNC share is refused before it is examined. */
  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aLinkToAShareIsRefusedOnWindows() throws IOException {
    Path share = link("share.png", Path.of("\\\\mockhost\\share\\x.png"));
    refused(share, OsTraits.of("Windows 11").deviceNames(), " reaches a device or the network");
  }

  @Test
  void aLinkLoopEndsAfterTheHopLimit() throws IOException {
    Path a = temp.resolve("a.png");
    link("b.png", a);
    link("a.png", temp.resolve("b.png"));
    refused(a, POSIX, " has more than " + LinkHops.MAX_HOPS + " links");
  }

  @Test
  void aReadStopsAtTheLimitAndADeviceIsRefused() throws IOException {
    final Path big = Files.write(temp.resolve("big.png"), new byte[11]);
    assertThrows(
        LimitExceededException.class,
        new Executable() {
          @Override
          public void execute() throws IOException {
            LocalFiles.read(big, 10);
          }
        });
    assumeTrue(Files.exists(Path.of("/dev/zero")), "no /dev/zero");
    final Path zero = link("zero.png", Path.of("/dev/zero"));
    IOException e =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                LocalFiles.read(zero, 10);
              }
            });
    assertEquals("/dev/zero is not a regular file", e.getMessage());
  }
}
