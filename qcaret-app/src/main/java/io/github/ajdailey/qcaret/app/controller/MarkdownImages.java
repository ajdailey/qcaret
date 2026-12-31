package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.DecodedImage;
import io.github.ajdailey.qcaret.app.view.MarkdownImageDecoder;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewView;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.markdown.MarkdownImage;
import io.github.ajdailey.qcaret.core.markdown.RenderedMarkdown;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.BooleanSupplier;

/**
 * The local images of one window's Markdown previews: the size each shows at, read and decoded on a
 * {@code qcaret-io-} worker through the tab's {@link MarkdownImageFiles}, one image after another,
 * each drawn as it arrives, past one whose drive does not answer ({@link ImageReads}): that one
 * shows as a placeholder until the drive does. A newer render, a switch to Source or a closed tab
 * cancels the running decode, and its remaining results are dropped. An SVG, a file over {@value
 * #MAX_FILE_BYTES} bytes, a file that cannot be read, a picture the {@link MemoryBudget} cannot
 * hold while it unpacks and every image past a quarter of that budget in one pane show as
 * placeholders. Decoded images stay cached, keyed by path, size, modification time, requested size
 * and pane width, up to {@value #CACHE_BYTES} bytes, least recently used first out, so a live
 * render after typing decodes nothing again. Confined to the UI thread but for the worker's cache
 * use.
 */
final class MarkdownImages {
  /** The largest image file decoded. */
  static final long MAX_FILE_BYTES = 16L * 1024 * 1024;

  /** The decoded pixels kept for later renders. */
  static final long CACHE_BYTES = 64L * 1024 * 1024;

  /** A pane's images take at most this part of the documents' heap share. */
  private static final int SHARE = 4;

  private ImageReads reads;
  private final MemoryBudget budget;
  private final Map<String, DecodedImage> cache =
      new LinkedHashMap<String, DecodedImage>(16, 0.75f, true);
  private long cached;

  /**
   * Creates the images of one window.
   *
   * @param reads runs the reads and decodes
   * @param budget holds the heap a decode takes
   */
  MarkdownImages(ImageReads reads, MemoryBudget budget) {
    this.reads = reads;
    this.budget = budget;
  }

  /** Shares the reads with the other windows; before the first preview. */
  void setReads(ImageReads value) {
    reads = value;
  }

  /** Returns what reads image files past a drive that does not answer. */
  ImageReads reads() {
    return reads;
  }

  /**
   * Lists a render's drawable images with the size each shows at.
   *
   * @param rendered the render
   * @return one request per {@link MarkdownImage#drawable} image, in rendered order
   */
  static List<MarkdownImageRequest> requests(RenderedMarkdown rendered) {
    List<MarkdownImageRequest> out = new ArrayList<MarkdownImageRequest>();
    for (MarkdownImage image : rendered.images()) {
      if (image.drawable()) {
        String width = image.width();
        int percent = percent(width);
        out.add(
            new MarkdownImageRequest(
                image.start(),
                image.target().path(),
                image.alt(),
                percent > 0 ? 0 : pixels(width),
                pixels(image.height()),
                percent));
      }
    }
    return out;
  }

  /** Parses {@code 120} or {@code 120px}; 0 for anything else. */
  static int pixels(String value) {
    if (value == null) {
      return 0;
    }
    String v = value.strip().toLowerCase(Locale.ROOT);
    if (v.endsWith("px")) {
      v = v.substring(0, v.length() - 2).strip();
    }
    return number(v, 1 << 14);
  }

  /** Parses {@code 50%}; 0 for anything else. */
  static int percent(String value) {
    if (value == null) {
      return 0;
    }
    String v = value.strip();
    return v.endsWith("%") ? number(v.substring(0, v.length() - 1).strip(), 100) : 0;
  }

  private static int number(String digits, int max) {
    if (digits.isEmpty() || digits.length() > 6) {
      return 0;
    }
    for (int i = 0; i < digits.length(); i++) {
      if (digits.charAt(i) < '0' || digits.charAt(i) > '9') {
        return 0;
      }
    }
    return Math.min(max, Integer.parseInt(digits));
  }

  /**
   * Starts decoding the images a pane shows.
   *
   * @param requests the shown content's images
   * @param view the pane
   * @param files reads the images
   * @return the running decode's token, to cancel it; null when nothing runs
   */
  CancellationToken show(
      final List<MarkdownImageRequest> requests,
      final MarkdownPreviewView view,
      final MarkdownImageFiles files) {
    if (requests.isEmpty()) {
      return null;
    }
    CancellationToken token = new CancellationToken();
    walk(requests, view, files, token);
    return token;
  }

  private void walk(
      final List<MarkdownImageRequest> requests,
      final MarkdownPreviewView view,
      final MarkdownImageFiles files,
      final CancellationToken token) {
    final MarkdownImageDecoder decoder = view.imageDecoder();
    final AtomicReferenceArray<DecodedImage> images =
        new AtomicReferenceArray<DecodedImage>(requests.size());
    final AtomicLong total = new AtomicLong();
    final BooleanSupplier canceled =
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return token.isCanceled();
          }
        };
    List<Path> paths = new ArrayList<Path>();
    for (MarkdownImageRequest request : requests) {
      paths.add(request.path());
    }
    reads.start(
        paths,
        token,
        new ImageReads.Walk() {
          @Override
          @WorkerThread
          public void read(int index) {
            DecodedImage image = decode(requests.get(index), decoder, files, canceled);
            if (image != null && total.addAndGet(image.bytes()) <= budget.limit() / SHARE) {
              images.set(index, image);
            }
          }

          @Override
          public void landed(int index) {
            view.showImage(requests.get(index), images.getAndSet(index, null));
          }

          @Override
          public void skipped(int index) {
            view.showImage(requests.get(index), null);
          }

          @Override
          public void ended() {}

          @Override
          public void answered() {
            walk(requests, view, files, token);
          }
        });
  }

  @WorkerThread
  private DecodedImage decode(
      MarkdownImageRequest request,
      MarkdownImageDecoder decoder,
      MarkdownImageFiles files,
      BooleanSupplier canceled) {
    Path path = request.path();
    Path file = path.getFileName();
    String name = file == null ? "" : file.toString();
    if (name.toLowerCase(Locale.ROOT).endsWith(".svg")) {
      return null;
    }
    try {
      long size = files.size(path);
      if (size > MAX_FILE_BYTES) {
        return null;
      }
      String key =
          path
              + "\n"
              + size
              + "\n"
              + files.modified(path)
              + "\n"
              + request.width()
              + "x"
              + request.height()
              + "/"
              + request.percent()
              + "/"
              + decoder.maxWidth();
      DecodedImage hit = cached(key);
      if (hit != null) {
        return hit;
      }
      DecodedImage image =
          decoder.decode(files.read(path), request, new PictureBudget(budget), canceled);
      if (image != null) {
        keep(key, image);
      }
      return image;
    } catch (IOException e) {
      return null;
    }
  }

  private synchronized DecodedImage cached(String key) {
    return cache.get(key);
  }

  private synchronized void keep(String key, DecodedImage image) {
    if (image.bytes() > CACHE_BYTES) {
      return;
    }
    DecodedImage old = cache.put(key, image);
    cached += image.bytes() - (old == null ? 0 : old.bytes());
    Iterator<DecodedImage> eldest = cache.values().iterator();
    while (cached > CACHE_BYTES && eldest.hasNext()) {
      cached -= eldest.next().bytes();
      eldest.remove();
    }
  }

  /**
   * Returns the bytes the cache holds, for tests.
   *
   * @return the decoded images' estimated heap
   */
  synchronized long cachedBytes() {
    return cached;
  }
}
