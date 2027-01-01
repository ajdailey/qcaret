package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Reads the images of Markdown previews one after another through {@link FileAnswers}, past one
 * whose drive does not answer. A folder has one read at a time, whichever preview asks, so a live
 * render on each typing pause adds no thread; while a read of a folder is late the folder's images
 * are skipped, and with {@value #MAX_LATE} folders late every image is. One per {@link WindowSet}.
 * Confined to the UI thread apart from {@link Walk#read}.
 */
final class ImageReads {
  /** Most folders with a late read. */
  static final int MAX_LATE = 4;

  /** The images of one preview. Every method but {@link #read} runs on the UI thread. */
  interface Walk {
    /**
     * Reads an image.
     *
     * @param index the image's position in the list
     */
    @WorkerThread
    void read(int index);

    /** An image was read, or failed. */
    void landed(int index);

    /** An image's folder does not answer, or the image was not tried. */
    void skipped(int index);

    /** Every image landed or was skipped, or the walk was canceled; runs once. */
    void ended();

    /** A skipped image can be read now; does not run after a cancel. */
    void answered();
  }

  private static final Logger LOG = LoggerFactory.getLogger(ImageReads.class);

  private final FileAnswers answers;

  /** The steps waiting for the running read of a folder. */
  private final Map<Path, List<Runnable>> reading = new HashMap<Path, List<Runnable>>();

  private final Set<Path> late = new HashSet<Path>();

  /** The walks that skipped an image and were not canceled. */
  private final List<Running> skipping = new ArrayList<Running>();

  ImageReads(FileAnswers answers) {
    this.answers = answers;
  }

  /**
   * Starts reading.
   *
   * @param files the images, absolute paths
   * @param token stops the walk before its next image
   * @param walk reads and receives them
   */
  void start(List<Path> files, CancellationToken token, Walk walk) {
    new Running(files, token, walk).step(0);
  }

  /** One walk over its images. */
  private final class Running {
    private final List<Path> files;
    private final CancellationToken token;
    private final Walk walk;
    private final OpenTurns.Patience patience = answers.patience();
    private final Set<Path> skipped = new HashSet<Path>();

    /** An image was not tried, since too many files do not answer. */
    private boolean refused;

    Running(List<Path> files, CancellationToken token, Walk walk) {
      this.files = files;
      this.token = token;
      this.walk = walk;
    }

    void step(int from) {
      for (int i = from; i < files.size() && !token.isCanceled(); i++) {
        final int index = i;
        Path folder = folder(files.get(i));
        if (late.contains(folder) || late.size() >= MAX_LATE) {
          skip(index);
          continue;
        }
        List<Runnable> waiting = reading.get(folder);
        if (waiting != null) {
          waiting.add(
              new Runnable() {
                @Override
                public void run() {
                  step(index);
                }
              });
          return;
        }
        read(index, folder);
        return;
      }
      tell(walk::ended);
      if (skipped.isEmpty() || token.isCanceled()) {
        return;
      }
      if (refused) {
        skipping.add(this);
        answers.whenRoom(ImageReads.this::retry);
        return;
      }
      if (late.size() < MAX_LATE && !late.containsAll(skipped)) {
        // A folder answered while the walk went on.
        tell(walk::answered);
        return;
      }
      skipping.removeIf(Running::canceled);
      skipping.add(this);
    }

    private boolean canceled() {
      return token.isCanceled();
    }

    private void skip(final int index) {
      skipped.add(folder(files.get(index)));
      tell(
          new Runnable() {
            @Override
            public void run() {
              walk.skipped(index);
            }
          });
    }

    private void read(final int index, final Path folder) {
      reading.put(folder, new ArrayList<Runnable>());
      answers.ask(
          Workers.Kind.COMPUTE,
          patience,
          new Runnable() {
            @Override
            @WorkerThread
            public void run() {
              walk.read(index);
            }
          },
          new FileAnswers.Answer() {
            @Override
            public void answered(boolean wasLate) {
              if (wasLate) {
                late.remove(folder);
                retry();
                return;
              }
              if (!token.isCanceled()) {
                tell(
                    new Runnable() {
                      @Override
                      public void run() {
                        walk.landed(index);
                      }
                    });
              }
              next(folder, index);
            }

            @Override
            public void unanswered(boolean tried) {
              if (tried) {
                late.add(folder);
              } else {
                refused = true;
              }
              if (!token.isCanceled()) {
                skip(index);
              }
              next(folder, index);
            }
          });
    }

    private void next(Path folder, int index) {
      List<Runnable> waiting = reading.remove(folder);
      step(index + 1);
      for (Runnable parked : waiting) {
        parked.run();
      }
    }
  }

  /**
   * Tells a walk. An exception is logged and ends here, and an error goes to the event loop on a
   * later turn: the folder, which other walks wait for, is freed in every case.
   */
  private void tell(Runnable event) {
    try {
      event.run();
    } catch (Exception e) {
      LOG.error("An image's outcome was not taken", e);
    } catch (final Error e) {
      answers.later(
          new Runnable() {
            @Override
            public void run() {
              throw e;
            }
          });
    }
  }

  /** Tells the walks that skipped an image that a folder answers or that reads are tried again. */
  private void retry() {
    List<Running> walks = new ArrayList<Running>(skipping);
    skipping.clear();
    for (Running running : walks) {
      if (!running.canceled()) {
        tell(running.walk::answered);
      }
    }
  }

  private static Path folder(Path file) {
    Path parent = file.getParent();
    return parent == null ? file : parent;
  }
}
