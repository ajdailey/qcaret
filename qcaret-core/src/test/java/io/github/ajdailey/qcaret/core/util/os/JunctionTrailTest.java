package io.github.ajdailey.qcaret.core.util.os;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The circles, with symbolic links and a junction's attributes in place of junctions. */
class JunctionTrailTest {
  private static final ReparseAttributes JUNCTION = new ReparseAttributes(true);

  @TempDir Path temp;

  private final JunctionTrail trail = new JunctionTrail();
  private Path a;
  private Path b;

  @BeforeEach
  void create() throws IOException {
    a = Files.createDirectories(temp.resolve("top").resolve("a"));
    b = Files.createDirectory(temp.resolve("b"));
  }

  private static Path link(Path link, Path target) {
    try {
      return Files.createSymbolicLink(link, target);
    } catch (IOException | UnsupportedOperationException e) {
      assumeTrue(false, "no symbolic links here");
      return link;
    }
  }

  @Test
  void aWayUpIsNotEntered() {
    assertFalse(trail.enters(link(a.resolve("self"), a), JUNCTION));
    assertFalse(trail.enters(link(a.resolve("up"), a.getParent()), JUNCTION));
    assertFalse(trail.enters(link(a.resolve("above"), temp), JUNCTION));
    assertFalse(trail.enters(link(a.resolve("gone"), temp.resolve("missing")), JUNCTION));
  }

  @Test
  void twoThatLeadToEachOtherAreEnteredOnce() {
    link(a.resolve("to-b"), b);
    link(b.resolve("to-a"), a);
    Path first = a.resolve("to-b");
    assertTrue(trail.enters(first, JUNCTION));
    assertFalse(trail.enters(first.resolve("to-a"), JUNCTION));
  }

  @Test
  void anotherFolderIsEnteredEachTime() throws IOException {
    Path one = link(a.resolve("one"), b);
    Path two = link(a.resolve("two"), b);
    Files.createDirectory(b.resolve("sub"));
    assertTrue(trail.enters(one, JUNCTION));
    assertTrue(trail.enters(one.resolve("sub"), JUNCTION), "a cloud folder below a junction");
    assertTrue(trail.enters(two, JUNCTION));
    // Walked from b: the way to a is a circle only from inside a.
    assertTrue(trail.enters(link(b.resolve("to-a"), a), JUNCTION));
  }
}
