package io.github.ajdailey.qcaret.core.util.os;

import java.nio.charset.Charset;
import java.nio.file.Path;

/**
 * Writes a path as a {@code file:} URL from its text, one implementation per system from {@link
 * OsTraits#fileUrls}: {@link WindowsFileUrls} on Windows, {@link PosixFileUrls} elsewhere. The URL
 * is the one {@link Path#toUri} gives, without the trailing slash it adds to an existing folder. DO
 * NOT call {@code toUri} for a path a document names: it reads the file, and one on a network drive
 * that does not answer blocks the caller.
 */
public interface FileUrls {
  /**
   * Returns a path's URL. Reads no file.
   *
   * @param path an absolute path
   * @param names the charset the JDK reads and writes file names in; Windows needs none
   * @return the URL; {@link Path#of(java.net.URI)} gives {@code path} back
   */
  String of(Path path, Charset names);
}
