package io.github.ajdailey.qcaret.core.io;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.util.Streams;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import java.io.IOException;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;

/**
 * Reads a file named by content, such as a Markdown image, only when it stays on this computer:
 * {@link LinkHops#check} first, then a regular file opened through {@link
 * io.github.ajdailey.qcaret.core.util.os.RegularOpen} and read up to a limit. A device, a FIFO, a
 * folder or a path reaching the network is refused without blocking.
 */
public final class LocalFiles {
  private LocalFiles() {}

  /**
   * Returns a file's attributes, links followed.
   *
   * @param file an absolute, normalized path
   * @return the attributes
   * @throws IOException when {@link LinkHops#check} refuses the path or the attributes cannot be
   *     read
   */
  @WorkerThread
  public static BasicFileAttributes attributes(Path file) throws IOException {
    Path checked = LinkHops.check(file, OsTraits.current().deviceNames());
    return Files.readAttributes(checked, BasicFileAttributes.class);
  }

  /**
   * Reads a regular file whole.
   *
   * @param file an absolute, normalized path
   * @param limit the most bytes read
   * @return the bytes
   * @throws io.github.ajdailey.qcaret.core.util.LimitExceededException when the file holds more
   *     than {@code limit} bytes, whatever its size reported
   * @throws IOException when {@link LinkHops#check} refuses the path, it is not a regular file, or
   *     a read fails
   */
  @WorkerThread
  public static byte[] read(Path file, int limit) throws IOException {
    Path checked = LinkHops.check(file, OsTraits.current().deviceNames());
    try (FileChannel channel = OsTraits.current().regularOpen().open(checked)) {
      return Streams.readLimited(Channels.newInputStream(channel), limit);
    }
  }
}
