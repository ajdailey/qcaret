package io.github.ajdailey.qcaret.core.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.testkit.SubstDrive;
import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link LinkHops} with local folders standing in: {@code net} for the automounter's {@code /net}
 * and {@code dev} for devices.
 */
class LinkHopsTest {
  @TempDir Path temp;

  private DeviceNames names() throws IOException {
    return names("Linux");
  }

  /** A system's {@code onNetwork}, with the temporary folder taken as the root folder. */
  private DeviceNames names(String os) throws IOException {
    final Path root = temp.toRealPath();
    final DeviceNames system = OsTraits.of(os).deviceNames();
    return new DeviceNames() {
      @Override
      public void checkNewName(String name) {}

      @Override
      public void checkShare(String folder, String name) {}

      @Override
      public boolean opensDevice(String path) {
        return Path.of(path).startsWith(root.resolve("dev"));
      }

      @Override
      public boolean onNetwork(String folder, String path) {
        return system.onNetwork(inRoot(folder), inRoot(path));
      }

      private String inRoot(String text) {
        Path path = Path.of(text);
        return path.startsWith(root)
            ? "/" + root.relativize(path).toString().replace(File.separatorChar, '/')
            : text;
      }
    };
  }

  private static LinkHops.Kind kind(Path entry, DeviceNames names) throws IOException {
    return reach(entry, names).kind();
  }

  /** Follows an entry from its folder's real path. */
  private static LinkHops.Reach reach(Path entry, DeviceNames names) throws IOException {
    return LinkHops.follow(entry.getParent().toRealPath().resolve(entry.getFileName()), names);
  }

  private Path link(Path link, Path target) throws IOException {
    try {
      return Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "symbolic links need a privilege on this system: " + e);
      return link;
    }
  }

  @Test
  void aLinkLeadsWhereItsLastHopDoes() throws IOException {
    Path folder = Files.createDirectory(temp.resolve("logs"));
    Path real = folder.toRealPath();
    Path net = Files.createDirectory(temp.toRealPath().resolve("net"));
    Path file = Files.writeString(folder.resolve("a.md"), "x");
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.LOCAL, real.resolve("a.md")), reach(file, names()));
    Path local = link(folder.resolve("local.md"), Path.of("a.md"));
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.LOCAL, real.resolve("a.md")), reach(local, names()));
    Path direct = link(folder.resolve("direct.md"), net.resolve("hosta").resolve("x.md"));
    assertEquals(LinkHops.Kind.NETWORK, kind(direct, names()));
    Path chained = link(folder.resolve("chained.md"), Path.of("direct.md"));
    assertEquals(LinkHops.Kind.NETWORK, kind(chained, names()));
    Path upward = link(folder.resolve("up.md"), Path.of("..", "net", "hosta", "x.md"));
    assertEquals(LinkHops.Kind.NETWORK, kind(upward, names()));
    Path device = link(folder.resolve("dev.md"), temp.toRealPath().resolve("dev").resolve("x"));
    assertEquals(LinkHops.Kind.DEVICE, kind(device, names()));
  }

  /** The user chose to list the folder, here through a link to it. */
  @Test
  void aLinkInANetworkFolderIsLocalOnItsOwnHostOnly() throws IOException {
    Path net = Files.createDirectory(temp.toRealPath().resolve("net"));
    Path hosta = Files.createDirectory(net.resolve("hosta"));
    Path hostb = Files.createDirectory(net.resolve("hostb"));
    Path file = Files.writeString(hosta.resolve("a.md"), "x");
    Files.writeString(hostb.resolve("b.md"), "x");
    link(hosta.resolve("near.md"), Path.of("a.md"));
    link(hosta.resolve("same.md"), file);
    link(hosta.resolve("up.md"), Path.of("..", "hostb", "b.md"));
    link(hosta.resolve("other.md"), hostb.resolve("b.md"));
    link(hosta.resolve("all.md"), net);
    Path chosen = link(temp.resolve("chosen"), hosta);
    LinkHops.Reach own = new LinkHops.Reach(LinkHops.Kind.LOCAL, file);
    assertEquals(own, reach(chosen.resolve("near.md"), names()));
    assertEquals(own, reach(chosen.resolve("same.md"), names()));
    assertEquals(LinkHops.Kind.NETWORK, kind(chosen.resolve("up.md"), names()));
    assertEquals(LinkHops.Kind.NETWORK, kind(chosen.resolve("other.md"), names()));
    assertEquals(LinkHops.Kind.NETWORK, kind(chosen.resolve("all.md"), names()));
  }

  /**
   * A file on the network is walked past its own {@code /net/<host>}, though {@code /net} is not.
   */
  @Test
  void aNetworkFileIsWalkedPastItsOwnHost() throws IOException {
    Path hosta =
        Files.createDirectories(temp.toRealPath().resolve("net").resolve("hosta").resolve("logs"));
    Path file = Files.writeString(hosta.resolve("a.md"), "x");
    assertEquals(new LinkHops.Reach(LinkHops.Kind.LOCAL, file), LinkHops.follow(file, names()));
  }

  /** As macOS links {@code /home}, and as {@code /net} can be where it is set up. */
  @Test
  void aNetThatIsALinkIsFollowedToTheFoldersOwnHostOnly() throws IOException {
    Path root = temp.toRealPath();
    Path data = root.resolve("System").resolve("Volumes").resolve("Data").resolve("net");
    Path hosta = Files.createDirectories(data.resolve("hosta"));
    Files.createDirectories(data.resolve("hostb"));
    Path net = link(root.resolve("net"), data);
    Path file = Files.writeString(hosta.resolve("a.md"), "x");
    link(hosta.resolve("same.md"), net.resolve("hosta").resolve("a.md"));
    link(hosta.resolve("other.md"), net.resolve("hostb").resolve("b.md"));
    DeviceNames mac = names("Mac OS X");
    Path folder = net.resolve("hosta");
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.LOCAL, file), reach(folder.resolve("same.md"), mac));
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.NETWORK, net.resolve("hostb").resolve("b.md")),
        reach(folder.resolve("other.md"), mac),
        "the link at net is not followed");
    Path logs = Files.createDirectory(root.resolve("logs"));
    Path away = link(logs.resolve("away.md"), net.resolve("hosta").resolve("a.md"));
    assertEquals(
        new LinkHops.Reach(LinkHops.Kind.NETWORK, net.resolve("hosta").resolve("a.md")),
        reach(away, mac));
    Path prefixed = link(logs.resolve("prefixed.md"), file);
    assertEquals(new LinkHops.Reach(LinkHops.Kind.NETWORK, file), reach(prefixed, mac));
  }

  /** A target such as {@code \hop\x} names no drive; Windows takes the link's. */
  @Test
  void aRootedTargetIsWalkedOnTheLinksDrive() throws Exception {
    try (SubstDrive drive = SubstDrive.of(temp)) {
      Path logs = Files.createDirectory(drive.root().resolve("logs"));
      link(drive.root().resolve("hop"), Path.of("\\\\mockhost.invalid\\share"));
      Path rooted = link(logs.resolve("a.md"), Path.of("\\hop\\x"));
      assertEquals(
          LinkHops.Kind.NETWORK,
          LinkHops.follow(rooted, OsTraits.of("Windows 11").deviceNames()).kind());
    }
  }

  @Test
  void eachSystemNamesItsNetworkPaths() {
    DeviceNames posix = OsTraits.of("Linux").deviceNames();
    assertTrue(posix.onNetwork(null, "/net/mockhost/x"));
    assertTrue(posix.onNetwork(null, "/net"));
    assertFalse(posix.onNetwork(null, "/network/x"));
    assertFalse(posix.onNetwork("/net/mockhost/logs", "/net/mockhost/x"));
    assertTrue(posix.onNetwork("/net/mockhost/logs", "/net/otherhost/x"));
    assertTrue(posix.onNetwork("/net/mockhost/logs", "/net/mockhost2"));
    assertTrue(posix.onNetwork("/net/mockhost/logs", "/net"));
    assertTrue(posix.onNetwork("/var/log", "/net/mockhost/x"));
    assertFalse(posix.onNetwork(null, "/Net/mockhost/x"));
    assertFalse(posix.onNetwork(null, "/System/Volumes/Data/net/mockhost/x"));
    DeviceNames windows = OsTraits.of("Windows 11").deviceNames();
    assertTrue(windows.onNetwork("C:\\logs", "\\\\mockhost\\share\\x"));
    assertTrue(windows.onNetwork("\\\\mockhost\\other", "//mockhost/share/x"));
    assertFalse(windows.onNetwork("\\\\MOCKHOST\\Share\\logs", "\\\\mockhost\\share\\x"));
    assertFalse(windows.onNetwork("C:\\logs", "D:\\x"));
  }

  @Test
  void macosIgnoresCaseAndTheDataVolumePrefix() {
    DeviceNames mac = OsTraits.of("Mac OS X").deviceNames();
    for (String net :
        List.of("/net", "/Net", "/System/Volumes/Data/net", "/system/volumes/DATA/NET")) {
      assertTrue(mac.onNetwork(null, net), net);
      assertTrue(mac.onNetwork(null, net + "/mockhost"), net);
      assertTrue(mac.onNetwork("/var/log", net + "/mockhost/x"), net);
      assertTrue(mac.onNetwork("/net/mockhost/logs", net), net);
      assertTrue(mac.onNetwork("/net/mockhost/logs", net + "/otherhost/x"), net);
      assertFalse(mac.onNetwork("/net/mockhost/logs", net + "/MockHost/x"), net);
      assertFalse(mac.onNetwork(net + "/mockhost/logs", "/net/mockhost/x"), net);
    }
    for (String local :
        List.of("/network/x", "/System/Volumes/Data", "/System/Volumes/Database/net/x", "/x/net")) {
      assertFalse(mac.onNetwork(null, local), local);
    }
    assertTrue(mac.onNetwork("/net/k", "/net/\u212A"), "the Kelvin sign is no ASCII k");
  }
}
