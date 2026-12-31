package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Looks at the folder a file dialog starts in before the dialog opens. The system's dialogs read
 * their start folder on the UI thread, which a network share that does not answer blocks for a
 * minute or more. One per {@link WindowSet}: one dialog waits at a time. A folder still being
 * looked at does not get a second look: it counts as silent at once, as every folder does while
 * {@value #MAX_LOOKS} looks hang. Confined to the UI thread.
 */
final class StartFolder {
  /** Reads a folder from the disk. */
  static final class Look implements Consumer<Path> {
    @Override
    @WorkerThread
    public void accept(Path folder) {
      Files.isDirectory(folder);
    }
  }

  /** The wait for the folder before the dialog starts in the home folder. */
  static final int ANSWER_MILLIS = 1000;

  /** Most looks at once; each hung one holds a thread until the system gives up. */
  static final int MAX_LOOKS = 8;

  private final Workers workers;
  private final UiDispatcher ui;
  private final Path home;
  private final Consumer<Path> look;
  private final Set<Path> looking = new HashSet<Path>();
  private Request running;

  /** Runs on the worker before each look; a test seam, null otherwise. */
  private volatile Runnable beforeLook;

  /**
   * Creates the check.
   *
   * @param workers runs the look at a folder
   * @param ui the UI-thread dispatcher
   * @param home where a dialog starts when its folder does not answer
   * @param look reads the folder from the disk and returns once it answered; runs on a worker
   */
  StartFolder(Workers workers, UiDispatcher ui, Path home, Consumer<Path> look) {
    this.workers = workers;
    this.ui = ui;
    this.home = home;
    this.look = look;
  }

  void setBeforeLook(Runnable hook) {
    beforeLook = hook;
  }

  /** One dialog's wait, ended by the folder's answer or the timer, whichever comes first. */
  private final class Request implements Runnable {
    private final Path folder;
    private final Consumer<Path> open;
    private final Consumer<Path> silent;

    Request(Path folder, Consumer<Path> open, Consumer<Path> silent) {
      this.folder = folder;
      this.open = open;
      this.silent = silent;
    }

    /** The timer: no answer in time. */
    @Override
    public void run() {
      if (running == this) {
        running = null;
        silent.accept(folder);
        open.accept(home);
      }
    }

    void answered() {
      if (running == this) {
        ui.cancelTimer(this);
        running = null;
        open.accept(folder);
      }
    }
  }

  /**
   * Opens a dialog in a folder, or in the home folder when the folder does not answer in time.
   *
   * @param folder the folder, or null for none, which opens at once
   * @param open opens the dialog in the folder given
   * @param silent receives the folder first when it did not answer
   * @return false, doing nothing, while another dialog waits or once the workers are closed
   */
  boolean ask(final Path folder, Consumer<Path> open, Consumer<Path> silent) {
    if (running != null) {
      return false;
    }
    if (folder == null) {
      open.accept(null);
      return true;
    }
    if (looking.contains(folder) || looking.size() >= MAX_LOOKS) {
      silent.accept(folder);
      open.accept(home);
      return true;
    }
    final Request request = new Request(folder, open, silent);
    boolean started =
        workers.tryStart(
            Workers.Kind.IO,
            new Runnable() {
              @Override
              public void run() {
                try {
                  Runnable hook = beforeLook;
                  if (hook != null) {
                    hook.run();
                  }
                  look.accept(folder);
                } finally {
                  ui.asyncExec(
                      new Runnable() {
                        @Override
                        public void run() {
                          looking.remove(folder);
                          request.answered();
                        }
                      });
                }
              }
            });
    if (!started) {
      return false;
    }
    looking.add(folder);
    running = request;
    ui.timerExec(ANSWER_MILLIS, request);
    return true;
  }
}
