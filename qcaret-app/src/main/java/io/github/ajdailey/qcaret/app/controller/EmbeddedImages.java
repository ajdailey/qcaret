package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The image files a Browser page embeds, read on workers before {@link MarkdownHtmlWriter} writes
 * the page on the CPU pool. Keeps at most {@link MarkdownHtmlWriter#EMBED_BYTES}. {@link #read}
 * gives an image read before and fails for any other, which the page shows as its alt text.
 */
final class EmbeddedImages implements MarkdownImageFiles {
  private static final Logger LOG = LoggerFactory.getLogger(EmbeddedImages.class);

  private final Map<Path, byte[]> images = new ConcurrentHashMap<Path, byte[]>();
  private final AtomicLong total = new AtomicLong();

  /** Reads one image through {@link MarkdownImageFiles#DISK}. */
  @WorkerThread
  void load(Path path) {
    if (total.get() >= MarkdownHtmlWriter.EMBED_BYTES) {
      return;
    }
    try {
      byte[] bytes = DISK.read(path);
      if (total.addAndGet(bytes.length) <= MarkdownHtmlWriter.EMBED_BYTES) {
        images.put(path, bytes);
      } else {
        total.addAndGet(-bytes.length);
      }
    } catch (IOException | SecurityException e) {
      LOG.debug("A preview image was not read", e);
    }
  }

  /**
   * Reads a page's images, past those that do not answer.
   *
   * @param job the render that names them
   * @param reads reads them
   * @param ended runs on the UI thread once the page can be written, also after a cancel
   * @param answered runs on the UI thread when an image left out can be read
   * @return the images
   */
  static EmbeddedImages load(
      MarkdownRenderJob job, ImageReads reads, final Runnable ended, final Runnable answered) {
    final EmbeddedImages loaded = new EmbeddedImages();
    final List<Path> files = job.embeds();
    reads.start(
        files,
        job.cancel,
        new ImageReads.Walk() {
          @Override
          @WorkerThread
          public void read(int index) {
            loaded.load(files.get(index));
          }

          @Override
          public void landed(int index) {}

          @Override
          public void skipped(int index) {}

          @Override
          public void ended() {
            ended.run();
          }

          @Override
          public void answered() {
            answered.run();
          }
        });
    return loaded;
  }

  private byte[] loaded(Path path) throws IOException {
    byte[] bytes = images.get(path);
    if (bytes == null) {
      throw new IOException("The image was not read");
    }
    return bytes;
  }

  @Override
  public long size(Path path) throws IOException {
    return loaded(path).length;
  }

  @Override
  public long modified(Path path) {
    return 0;
  }

  @Override
  public byte[] read(Path path) throws IOException {
    return loaded(path);
  }
}
