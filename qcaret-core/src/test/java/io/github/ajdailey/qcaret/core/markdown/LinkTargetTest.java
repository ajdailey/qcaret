package io.github.ajdailey.qcaret.core.markdown;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

/** {@link LinkTarget}: classification of link and image destinations. */
class LinkTargetTest {
  private final Path folder = Render.folder();

  @Test
  void aRelativePathResolvesAgainstTheFolderWithoutQueryOrFragment() {
    LinkTarget t = LinkTarget.of("docs/My%20Notes.md?plain=1#part", folder);
    assertEquals(LinkTarget.Kind.FILE, t.kind());
    assertEquals(folder.resolve("docs").resolve("My Notes.md"), t.path());
    assertEquals("docs/My%20Notes.md?plain=1#part", t.destination());
  }

  @Test
  void aFileTargetsFragmentIsItsHeading() {
    assertEquals("part", LinkTarget.of("docs/My%20Notes.md?plain=1#part", folder).anchor());
    assertEquals("set up", LinkTarget.of("n.md#set%20up", folder).anchor());
    assertNull(LinkTarget.of("n.md#", folder).anchor());
    assertNull(LinkTarget.of("n.md", folder).anchor());
    Path absolute = folder.resolve("u.md");
    LinkTarget t = LinkTarget.of(absolute.toUri() + "#caf%C3%A9", null);
    assertEquals(absolute, t.path());
    assertEquals("café", t.anchor());
  }

  @Test
  void parentStepsAreNormalized() {
    assertEquals(folder.getParent().resolve("x.png"), LinkTarget.of("../x.png", folder).path());
  }

  @Test
  void anAbsolutePathStandsAlone() {
    Path absolute = folder.resolve("abs.png");
    LinkTarget t = LinkTarget.of(absolute.toString(), null);
    assertEquals(LinkTarget.Kind.FILE, t.kind());
    assertEquals(absolute, t.path());
  }

  @Test
  void aFileUriIsALocalFile() {
    Path absolute = folder.resolve("u.png");
    LinkTarget t = LinkTarget.of(absolute.toUri().toString(), null);
    assertEquals(LinkTarget.Kind.FILE, t.kind());
    assertEquals(absolute, t.path());
    assertNull(LinkTarget.of("file:relative", folder).path());
  }

  @Test
  void anyOtherSchemeIsAUrl() {
    assertEquals(LinkTarget.Kind.URL, LinkTarget.of("http://example.com/a", folder).kind());
    assertEquals(LinkTarget.Kind.URL, LinkTarget.of("HTTPS://example.com", folder).kind());
    assertEquals(LinkTarget.Kind.URL, LinkTarget.of("mailto:mock@example.com", folder).kind());
    assertEquals(LinkTarget.Kind.URL, LinkTarget.of("//example.com/x.png", folder).kind());
    assertNull(LinkTarget.of("http://example.com/a", folder).path());
  }

  @Test
  void aRelativePathInAnUntitledDocumentHasNoPath() {
    LinkTarget t = LinkTarget.of("rel.png", null);
    assertEquals(LinkTarget.Kind.FILE, t.kind());
    assertNull(t.path());
  }

  @Test
  void aHashIsAnAnchor() {
    LinkTarget t = LinkTarget.of("#some-heading%21", folder);
    assertEquals(LinkTarget.Kind.ANCHOR, t.kind());
    assertEquals("some-heading!", t.anchor());
    assertEquals("", LinkTarget.of("", folder).anchor());
  }

  @Test
  void malformedEscapesStayAsWritten() {
    assertEquals("a%zz", LinkTarget.decode("a%zz"));
    assertEquals("a%", LinkTarget.decode("a%"));
    assertEquals("a%\uff14\uff11", LinkTarget.decode("a%\uff14\uff11"));
    assertEquals("a%ff", LinkTarget.decode("a%ff"));
    assertEquals("a+b é😀", LinkTarget.decode("a+b%20%C3%A9😀"));
  }

  /** Regression: a device or network path was a readable file, so a render read or stat'ed it. */
  @Test
  void aDevicePathHasNoPathAndANetworkPathIsMarked() {
    DeviceNames windows = OsTraits.of("Windows 11").deviceNames();
    LinkTarget device = LinkTarget.of("CON.png", folder, windows);
    assertEquals(LinkTarget.Kind.FILE, device.kind());
    assertNull(device.path());
    assertFalse(LinkTarget.of("con.png", folder, OsTraits.of("Linux").deviceNames()).network());
    assertFalse(LinkTarget.of("a.png", folder).network());
  }

  /** The automounter rule reads a Linux or macOS path, so it runs where paths have that form. */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void aPathUnderNetIsNetworkOnLinuxAndMacOs() {
    assertTrue(
        LinkTarget.of("/net/host/a.png", folder, OsTraits.of("Mac OS X").deviceNames()).network());
    assertTrue(
        LinkTarget.of("file:///net/host/a.png", null, OsTraits.of("Linux").deviceNames())
            .network());
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aUncPathOffTheDocumentsShareIsNetwork() {
    assertTrue(LinkTarget.of("\\\\host\\share\\a.png", folder).network());
    assertTrue(LinkTarget.of("file://host/share/b.png", folder).network());
    Path share = Path.of("\\\\srv\\docs\\");
    assertFalse(LinkTarget.of("img/a.png", share).network());
    assertTrue(LinkTarget.of("\\\\srv\\other\\a.png", share).network());
  }
}
