package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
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
 * The image files a page embeds or a print job draws, read on workers before {@link
 * MarkdownHtmlWriter} writes the page or {@link MarkdownPrintJob} lays it out. {@link #read} gives
 * an image read before and fails for any other, which shows as its alt text or a placeholder.
 */
final class EmbeddedImages implements MarkdownImageFiles {
  private static final Logger LOG = LoggerFactory.getLogger(EmbeddedImages.class);

  private final Map<Path, byte[]> images = new ConcurrentHashMap<Path, byte[]>();
  private final AtomicLong total = new AtomicLong();
  private final long limit;
  private int unanswered;

  /** Creates the images of a page, at most {@link MarkdownHtmlWriter#EMBED_BYTES} of them. */
  EmbeddedImages() {
    this(MarkdownHtmlWriter.EMBED_BYTES);
  }

  /**
   * Creates an empty set.
   *
   * @param limit the most bytes kept; an image that would pass it is left out
   */
  EmbeddedImages(long limit) {
    this.limit = limit;
  }

  /** Reports whether an image was left out because its drive did not answer. UI thread. */
  boolean incomplete() {
    return unanswered > 0;
  }

  /** Reads one image through {@link MarkdownImageFiles#DISK}. */
  @WorkerThread
  void load(Path path) {
    if (total.get() >= limit) {
      return;
    }
    try {
      byte[] bytes = DISK.read(path);
      if (total.addAndGet(bytes.length) <= limit) {
        images.put(path, bytes);
      } else {
        total.addAndGet(-bytes.length);
      }
    } catch (IOException | SecurityException e) {
      LOG.debug("An image was not read", e);
    }
  }

  /**
   * Reads image files on workers, past those that do not answer. Call once, on the UI thread.
   *
   * @param files the images
   * @param reads reads them
   * @param token stops before the next image
   * @param ended runs on the UI thread once the images can be used, also after a cancel, and
   *     possibly before this method returns
   * @param answered runs on the UI thread when an image left out can be read, unless {@code token}
   *     is canceled
   */
  void load(
      final List<Path> files,
      ImageReads reads,
      CancellationToken token,
      final Runnable ended,
      final Runnable answered) {
    reads.start(
        files,
        token,
        new ImageReads.Walk() {
          @Override
          @WorkerThread
          public void read(int index) {
            load(files.get(index));
          }

          @Override
          public void landed(int index) {}

          @Override
          public void skipped(int index) {
            unanswered++;
          }

          @Override
          public void ended() {
            ended.run();
          }

          @Override
          public void answered() {
            answered.run();
          }
        });
  }

  /**
   * Reads image files for one use, such as an export: a late answer changes nothing.
   *
   * @param files the images
   * @param reads reads them
   * @param ended runs on the UI thread once the images can be used
   */
  void loadOnce(List<Path> files, ImageReads reads, final Runnable ended) {
    final CancellationToken walk = new CancellationToken();
    load(
        files,
        reads,
        walk,
        new Runnable() {
          @Override
          public void run() {
            // The walk is over: it does not wait for the folders that are late.
            walk.cancel();
            ended.run();
          }
        },
        new Runnable() {
          @Override
          public void run() {
            LOG.debug("A late image answered after its page was written");
          }
        });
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
