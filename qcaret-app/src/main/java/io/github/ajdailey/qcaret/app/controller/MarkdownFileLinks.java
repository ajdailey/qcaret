package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.io.LinkHops;
import io.github.ajdailey.qcaret.core.markdown.LinkTarget;
import java.io.IOException;
import java.nio.file.Path;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Opens the local files one preview's links name. A {@link LinkTarget#network} path asks at once.
 * Any other path is followed through its symbolic links ({@link LinkHops#follow}) on a {@code
 * qcaret-io-} worker first:
 *
 * <ul>
 *   <li>A path that stays on this computer opens.
 *   <li>A path that leads to another computer asks, with the path there; Open opens that path.
 *   <li>A path whose links cannot be followed asks with the path as linked.
 *   <li>A path that leads to a device is dropped.
 * </ul>
 *
 * <p>A result overtaken by {@link #cancel} is dropped. Confined to the UI thread.
 */
final class MarkdownFileLinks {
  private static final Logger LOG = LoggerFactory.getLogger(MarkdownFileLinks.class);

  private final Workers workers;
  private final UiDispatcher ui;
  private final MarkdownPreview.Tab tab;
  private long generation;

  /**
   * Creates the opener of one preview.
   *
   * @param workers runs the check
   * @param ui receives its result
   * @param tab opens files and asks
   */
  MarkdownFileLinks(Workers workers, UiDispatcher ui, MarkdownPreview.Tab tab) {
    this.workers = workers;
    this.ui = ui;
    this.tab = tab;
  }

  /** Drops the result of the running check. */
  void cancel() {
    generation++;
  }

  /**
   * Opens a file link's target, or asks first; a target without a path does nothing.
   *
   * @param target a {@link LinkTarget.Kind#FILE} target
   */
  void open(final LinkTarget target) {
    cancel();
    final Path path = target.path();
    if (path == null) {
      return;
    }
    if (target.network()) {
      tab.openNetworkFile(path, target.anchor());
      return;
    }
    final long started = generation;
    workers.tryStart(
        Workers.Kind.IO,
        new Runnable() {
          @Override
          public void run() {
            final LinkHops.Reach reach = follow(path);
            ui.asyncExec(
                new Runnable() {
                  @Override
                  public void run() {
                    if (started == generation) {
                      followed(path, reach, target.anchor());
                    }
                  }
                });
          }
        });
  }

  @WorkerThread
  private static LinkHops.Reach follow(Path path) {
    try {
      return LinkHops.follow(path);
    } catch (IOException | SecurityException e) {
      LOG.debug("A preview link's path could not be followed; asking before it opens", e);
      return new LinkHops.Reach(LinkHops.Kind.NETWORK, path);
    }
  }

  private void followed(Path path, LinkHops.Reach reach, String heading) {
    switch (reach.kind()) {
      case LOCAL -> tab.openFile(path, heading);
      case NETWORK -> tab.openNetworkFile(reach.path(), heading);
      case DEVICE -> LOG.debug("A preview link leads to a device; not opened");
    }
  }
}
