package io.github.ajdailey.qcaret.core.workspace;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link DirectoryListing} over links to other computers, with the system's own device names or
 * with a local folder standing in for the network.
 */
class NetworkLinkListingTest {
  private static final WalkRules RULES = WalkRules.of("");

  /**
   * Names the paths under one folder as on the network, one host, and those under another as
   * devices.
   */
  private static final class MockNames implements DeviceNames {
    private final Path network;
    private final Path devices;

    MockNames(Path network, Path devices) {
      this.network = network;
      this.devices = devices;
    }

    @Override
    public void checkNewName(String name) {}

    @Override
    public boolean opensDevice(String path) {
      return Path.of(path).startsWith(devices);
    }

    @Override
    public void checkShare(String folder, String name) {}

    @Override
    public boolean onNetwork(String folder, String path) {
      return Path.of(path).startsWith(network)
          && (folder == null || !Path.of(folder).startsWith(network));
    }
  }

  @TempDir Path temp;

  private Path root;

  @BeforeEach
  void create() throws IOException {
    root = Files.createDirectory(temp.toRealPath().resolve("root"));
  }

  private Path link(String name, Path target) throws IOException {
    Path link = root.resolve(name);
    try {
      Files.createSymbolicLink(link, target);
    } catch (UnsupportedOperationException | IOException e) {
      assumeTrue(false, "no symbolic links: " + e);
    }
    return link;
  }

  private List<DirectoryListing.Entry> read() throws IOException {
    return DirectoryListing.read(root, RULES, new CancellationToken()).entries();
  }

  /** The row a link lists as with its own size and time. */
  private static DirectoryListing.Entry own(Path link, DirectoryListing.Kind kind)
      throws IOException {
    BasicFileAttributes attrs =
        Files.readAttributes(link, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
    return new DirectoryListing.Entry(
        String.valueOf(link.getFileName()),
        kind,
        attrs.size(),
        attrs.lastModifiedTime().toMillis());
  }

  /** {@code /net} is the automounter's folder: a stat below it connects to the host it names. */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void aLinkIntoTheAutomounterListsAsAFolder() throws IOException {
    Path direct = link("direct", Path.of("/net/mockhost.invalid/x"));
    Path chained = link("chained", Path.of("direct"));
    assertEquals(
        List.of(
            own(chained, DirectoryListing.Kind.DIRECTORY),
            own(direct, DirectoryListing.Kind.DIRECTORY)),
        read());
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aLinkToAShareListsAsAFolder() throws IOException {
    Path direct = link("direct", Path.of("\\\\mockhost.invalid\\share\\x"));
    Path chained = link("chained", Path.of("direct"));
    assertEquals(
        List.of(
            own(chained, DirectoryListing.Kind.DIRECTORY),
            own(direct, DirectoryListing.Kind.DIRECTORY)),
        read());
  }

  @Test
  void aBrokenLinkAndALinkLoopListAsFiles() throws IOException {
    Path broken = link("broken", root.resolve("missing"));
    Path loop = link("loop", Path.of("loop"));
    assertEquals(
        List.of(own(broken, DirectoryListing.Kind.FILE), own(loop, DirectoryListing.Kind.FILE)),
        read());
  }

  @Test
  void aLinkToALocalFolderListsAsAFolderAndOneToAFileWithItsSize() throws IOException {
    Path folder = Files.createDirectory(temp.resolve("folder"));
    Path file = Files.writeString(temp.resolve("file.txt"), "12345");
    link("folder.link", folder);
    link("file.link", file);
    List<String> rows = new ArrayList<String>();
    for (DirectoryListing.Entry entry : read()) {
      rows.add(entry.name() + ":" + entry.kind());
      if (entry.kind() == DirectoryListing.Kind.FILE) {
        assertEquals(5, entry.size());
      }
    }
    assertEquals(List.of("folder.link:DIRECTORY", "file.link:FILE"), rows);
  }

  private List<DirectoryListing.Entry> read(Path directory, DeviceNames names) throws IOException {
    return DirectoryListing.read(
            directory, RULES, ListingOptions.DEFAULTS, names, new CancellationToken())
        .entries();
  }

  /** The local link and the broken one stay; the network target is a readable file. */
  @Test
  void theIndexLeavesOutALinkToAnotherComputer() throws IOException {
    Path network = Files.createDirectory(root.resolveSibling("network"));
    Files.writeString(network.resolve("file.txt"), "12345");
    Files.writeString(root.resolve("a.txt"), "x");
    link("broken", root.resolve("missing"));
    link("local", root.resolve("a.txt"));
    link("share", network.resolve("file.txt"));
    link("chained", Path.of("share"));
    FileIndex index =
        FileIndex.build(
            root,
            RULES,
            FileIndex.MAX_FILES,
            new MemoryBudget(1L << 30, 60),
            new MockNames(network, root.resolveSibling("devices")),
            new CancellationToken());
    List<String> paths = new ArrayList<String>();
    for (int i = 0; i < index.size(); i++) {
      paths.add(index.path(i));
    }
    Collections.sort(paths);
    assertEquals(List.of("a.txt", "broken", "local"), paths);
  }

  /** The targets are readable files with a size of their own, so a read of one would show it. */
  @Test
  void aNetworkOrDeviceTargetIsNotRead() throws IOException {
    Path network = Files.createDirectory(root.resolveSibling("network"));
    Path devices = Files.createDirectory(root.resolveSibling("devices"));
    Files.write(network.resolve("file.txt"), new byte[1_000]);
    Files.write(devices.resolve("port"), new byte[1_000]);
    Path share = link("share", network.resolve("file.txt"));
    Path port = link("port", devices.resolve("port"));
    assertEquals(
        List.of(own(share, DirectoryListing.Kind.DIRECTORY), own(port, DirectoryListing.Kind.FILE)),
        read(root, new MockNames(network, devices)));
  }

  /** Listed through a link, as when the user expands one: its own links are followed. */
  @Test
  void aFolderOnTheNetworkFollowsItsLinks() throws IOException {
    Path network = Files.createDirectory(root.resolveSibling("network"));
    Files.writeString(network.resolve("file.txt"), "12345");
    Path share = link("share", network);
    Files.createSymbolicLink(network.resolve("file.link"), network.resolve("file.txt"));
    Files.createSymbolicLink(network.resolve("up"), network);
    List<String> rows = new ArrayList<String>();
    for (DirectoryListing.Entry entry :
        read(share, new MockNames(network, root.resolveSibling("devices")))) {
      rows.add(entry.name() + ":" + entry.kind());
      if (entry.kind() == DirectoryListing.Kind.FILE) {
        assertEquals(5, entry.size());
      }
    }
    assertEquals(List.of("up:CYCLE", "file.link:FILE", "file.txt:FILE"), rows);
  }
}
