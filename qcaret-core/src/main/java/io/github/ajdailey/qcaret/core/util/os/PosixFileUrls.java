package io.github.ajdailey.qcaret.core.util.os;

import java.nio.charset.Charset;
import java.nio.file.Path;

/** File URLs on Linux and macOS: the path's bytes, escaped as {@code %XX} outside a URL path. */
final class PosixFileUrls implements FileUrls {
  static final PosixFileUrls INSTANCE = new PosixFileUrls();

  private static final String PLAIN = "-_.!~*'():@&=+$,;/";
  private static final String HEX = "0123456789ABCDEF";

  private PosixFileUrls() {}

  @Override
  public String of(Path path, Charset names) {
    return of(path.toString(), names);
  }

  /**
   * Returns the URL of a path's text.
   *
   * @param path the text of an absolute path
   * @param names the charset of file names
   * @return the URL
   */
  String of(String path, Charset names) {
    StringBuilder url = new StringBuilder("file://");
    for (byte b : path.getBytes(names)) {
      char c = (char) (b & 0xff);
      if ((c >= 'a' && c <= 'z')
          || (c >= 'A' && c <= 'Z')
          || (c >= '0' && c <= '9')
          || PLAIN.indexOf(c) >= 0) {
        url.append(c);
      } else {
        url.append('%').append(HEX.charAt(c >> 4)).append(HEX.charAt(c & 0xf));
      }
    }
    return url.toString();
  }
}
