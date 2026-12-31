package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.print.MarkdownPrintSource;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.util.concurrent.CancellationException;
import java.util.concurrent.RejectedExecutionException;

/**
 * The steps of a rendered Markdown print before its job starts: the render on the CPU pool, then
 * the images through {@link ImageReads}, past those that do not answer. The job's own thread must
 * not read them: one on a drive that does not answer would hold it, and Cancel with it. Confined to
 * the UI thread apart from the render.
 */
final class MarkdownPrintPreparation {
  /** Receives the end on the UI thread. */
  interface Ready {
    /**
     * The job can start.
     *
     * @param rendering the rendered document
     * @param files its images
     */
    void ready(MarkdownPrintJob.Rendering rendering, EmbeddedImages files);

    /** The render failed or the workers are closed; does not run after a cancel. */
    void failed();
  }

  private final Workers workers;
  private final UiDispatcher ui;
  private final CancellationToken cancel;
  private final Ready ready;
  private volatile MarkdownPrintJob.Rendering rendering;

  private MarkdownPrintPreparation(
      Workers workers, UiDispatcher ui, CancellationToken cancel, Ready ready) {
    this.workers = workers;
    this.ui = ui;
    this.cancel = cancel;
    this.ready = ready;
  }

  /**
   * Starts the steps.
   *
   * @param source the document
   * @param workers runs the render
   * @param ui receives it
   * @param reads reads the images
   * @param cancel ends the steps; {@code ready} is not called afterwards
   * @param ready receives the result
   */
  static void start(
      final MarkdownPrintSource source,
      Workers workers,
      UiDispatcher ui,
      ImageReads reads,
      CancellationToken cancel,
      Ready ready) {
    new MarkdownPrintPreparation(workers, ui, cancel, ready).render(source, reads);
  }

  private void render(final MarkdownPrintSource source, final ImageReads reads) {
    try {
      workers.executeCpu(
          new Runnable() {
            @Override
            @WorkerThread
            public void run() {
              try {
                rendering = MarkdownPrintJob.render(source, cancel);
              } catch (CancellationException e) {
                rendering = null;
              } finally {
                ui.asyncExec(
                    new Runnable() {
                      @Override
                      public void run() {
                        rendered(reads);
                      }
                    });
              }
            }
          });
    } catch (RejectedExecutionException e) {
      ready.failed();
    }
  }

  private void rendered(ImageReads reads) {
    if (cancel.isCanceled()) {
      return;
    }
    if (rendering == null) {
      ready.failed();
      return;
    }
    // No limit in all: the job's images are held decoded, which takes more than their files.
    final EmbeddedImages files = new EmbeddedImages(Long.MAX_VALUE);
    files.loadOnce(
        rendering.files(),
        reads,
        new Runnable() {
          @Override
          public void run() {
            if (!cancel.isCanceled()) {
              ready.ready(rendering, files);
            }
          }
        });
  }
}
