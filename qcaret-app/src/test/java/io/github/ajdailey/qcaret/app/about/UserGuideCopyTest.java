package io.github.ajdailey.qcaret.app.about;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.LinkFixtures;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The guide copy replaces a symbolic link at its name and never writes where the link points. */
class UserGuideCopyTest {
  @TempDir Path temp;

  @Test
  void theCopyReplacesALinkAtItsName() throws Exception {
    Path target = LinkFixtures.ownFolder(temp.resolve("own")).resolve("victim.txt");
    Files.writeString(target, "mock-private\n", StandardCharsets.US_ASCII);
    Path settings = LinkFixtures.ownFolder(temp.resolve("settings"));
    Path folder = LinkFixtures.ownFolder(settings.resolve(UserGuide.FOLDER));
    LinkFixtures.link(folder.resolve(UserGuide.FILE), target);
    Path copy = UserGuide.writeCopy(settings);
    assertEquals(folder.toRealPath().resolve(UserGuide.FILE), copy);
    assertFalse(Files.isSymbolicLink(copy));
    assertTrue(Files.size(copy) > 0);
    assertEquals("mock-private\n", Files.readString(target, StandardCharsets.US_ASCII));
  }
}
