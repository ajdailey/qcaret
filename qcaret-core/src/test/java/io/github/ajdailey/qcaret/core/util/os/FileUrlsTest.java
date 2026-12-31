package io.github.ajdailey.qcaret.core.util.os;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.net.URI;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/** {@link FileUrls} against {@link Path#toUri}, which reads the file. */
class FileUrlsTest {
  private static final Charset NAMES = Charset.forName(System.getProperty("sun.jnu.encoding"));

  @TempDir Path temp;

  private static void assertSame(Path path) {
    String url = OsTraits.current().fileUrls().of(path, NAMES);
    assertEquals(path.toUri().toString(), url);
    assertEquals(path, Path.of(URI.create(url)));
  }

  /** Every printable ASCII char, spaces, and names of one to four UTF-8 bytes a char. */
  @Test
  @DisabledOnOs(OS.WINDOWS)
  void aPosixUrlEqualsToUri() {
    for (char c = 1; c < 0x7f; c++) {
      if (c != '/') {
        assertSame(temp.resolve("a" + c + "b"));
      }
    }
    assertSame(temp.resolve("mock \u00e9 \u6f22 \ud83d\ude00").resolve("50% #1?.md"));
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void aWindowsUrlEqualsToUri() {
    for (char c = 0x20; c < 0x7f; c++) {
      if ("\\/:*?\"<>| .".indexOf(c) < 0) {
        assertSame(temp.resolve("a" + c + "b"));
      }
    }
    assertSame(temp.resolve("mock \u00e9 \u6f22 \ud83d\ude00").resolve("50% #1.md"));
    assertSame(Path.of("C:\\"));
  }

  /** The slash {@code toUri} adds to a folder is lost in the path, so both name the folder. */
  @Test
  void anExistingFolderHasNoTrailingSlashAndMapsBack() {
    String url = OsTraits.current().fileUrls().of(temp, NAMES);
    assertNotEquals(temp.toUri().toString(), url);
    assertEquals(temp.toUri().toString(), url + "/");
    assertEquals(Path.of(temp.toUri()), Path.of(URI.create(url)));
  }

  @Test
  void windowsDriveAndNetworkForms() {
    WindowsFileUrls urls = WindowsFileUrls.INSTANCE;
    List<String> found = new ArrayList<String>();
    for (String path :
        new String[] {
          "C:\\",
          "C:\\mock dir\\50% #1\\\u00e9.md",
          "\\\\mockhost\\share\\a b.md",
          "\\\\mock_host\\share\\a.md",
          "\\\\2001-db8--1.ipv6-literal.net\\share\\a.md"
        }) {
      found.add(urls.of(path));
    }
    assertEquals(
        List.of(
            "file:///C:/",
            "file:///C:/mock%20dir/50%25%20%231/\u00e9.md",
            "file://mockhost/share/a%20b.md",
            "file:////mock_host/share/a.md",
            "file://[2001:db8::1]/share/a.md"),
        found);
  }

  @Test
  void aPosixUrlEscapesTheBytesOfTheFileNameCharset() {
    assertEquals(
        "file:///mock/%E9", PosixFileUrls.INSTANCE.of("/mock/\u00e9", StandardCharsets.ISO_8859_1));
    assertEquals(
        "file:///mock/%C3%A9", PosixFileUrls.INSTANCE.of("/mock/\u00e9", StandardCharsets.UTF_8));
  }
}
