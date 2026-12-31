package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.ActivityIndicator;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.util.concurrent.RejectedExecutionException;

/**
 * The second step of a Browser render that names image files: reads them on workers ({@link
 * EmbeddedImages}), then writes the page on the CPU pool ({@link MarkdownRenderJob#page}). Confined
 * to the UI thread apart from both.
 */
final class MarkdownPageStep {
  /** The preview the render belongs to. */
  interface Owner {
    /** Reports whether the render is still the newest. */
    boolean current();

    /** The render ended, with a result unless it was overtaken; runs once. */
    void ended();

    /** An image the page left out can be read. */
    void again();
  }

  private final MarkdownRenderJob job;
  private final Workers workers;
  private final UiDispatcher ui;
  private final Owner owner;
  private EmbeddedImages files;

  private MarkdownPageStep(MarkdownRenderJob job, Workers workers, UiDispatcher ui, Owner owner) {
    this.job = job;
    this.workers = workers;
    this.ui = ui;
    this.owner = owner;
  }

  /**
   * Starts the step.
   *
   * @param job the render, past {@link MarkdownRenderJob#run}
   * @param workers writes the page
   * @param ui receives it
   * @param reads reads the images
   * @param busy shows the reads as the busy cursor, or null
   * @param owner the preview
   */
  static void start(
      MarkdownRenderJob job,
      Workers workers,
      UiDispatcher ui,
      ImageReads reads,
      final ActivityIndicator busy,
      final Owner owner) {
    final MarkdownPageStep step = new MarkdownPageStep(job, workers, ui, owner);
    if (busy != null) {
      busy.setActive();
    }
    step.files =
        EmbeddedImages.load(
            job,
            reads,
            new Runnable() {
              @Override
              public void run() {
                if (busy != null) {
                  busy.setIdle();
                }
                step.writeLater();
              }
            },
            new Runnable() {
              @Override
              public void run() {
                if (owner.current()) {
                  owner.again();
                }
              }
            });
  }

  /** Posts the write: the reads can end before {@link EmbeddedImages#load} returns. */
  private void writeLater() {
    ui.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            write();
          }
        });
  }

  private void write() {
    if (!owner.current()) {
      owner.ended();
      return;
    }
    try {
      workers.executeCpu(
          new Runnable() {
            @Override
            public void run() {
              try {
                job.page(files);
              } finally {
                ui.asyncExec(owner::ended);
              }
            }
          });
    } catch (RejectedExecutionException e) {
      owner.ended();
    }
  }
}
