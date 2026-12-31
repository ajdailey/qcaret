package io.github.ajdailey.qcaret.core.util.os;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.Charset;
import java.nio.file.Path;

/**
 * File URLs on Windows: {@code file:///C:/a} for a drive, {@code file://server/share/a} for a
 * network path, and {@code file:////server/share/a} where the server's name cannot be a URL's host.
 */
final class WindowsFileUrls implements FileUrls {
  static final WindowsFileUrls INSTANCE = new WindowsFileUrls();

  /** The host name Windows gives an IPv6 address: {@code -} for a colon, {@code s} for a zone. */
  private static final String IPV6 = ".ipv6-literal.net";

  private WindowsFileUrls() {}

  @Override
  public String of(Path path, Charset names) {
    return of(path.toString());
  }

  /**
   * Returns the URL of a path's text.
   *
   * @param path the text of an absolute path
   * @return the URL
   */
  String of(String path) {
    String slashes = path.replace('\\', '/');
    try {
      if (!slashes.startsWith("//")) {
        return new URI("file", "", "/" + slashes, null).toString();
      }
      int share = slashes.indexOf('/', 2);
      String host = share < 0 ? slashes.substring(2) : slashes.substring(2, share);
      String rest = share < 0 ? "/" : slashes.substring(share);
      if (host.endsWith(IPV6)) {
        host = host.substring(0, host.length() - IPV6.length()).replace('-', ':').replace('s', '%');
      }
      try {
        return new URI("file", host, rest, null).toString();
      } catch (URISyntaxException e) {
        return new URI("file", null, "//" + slashes, null).toString();
      }
    } catch (URISyntaxException e) {
      throw new IllegalArgumentException("Not an absolute path", e);
    }
  }
}
