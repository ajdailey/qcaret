package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.text.LogText;
import io.github.ajdailey.qcaret.core.util.os.DialogMemory;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Looks at the folders a file dialog reads before the dialog opens: the one it starts in, and the
 * one the system remembers ({@link DialogMemory}). The system's dialogs read them on the UI thread,
 * which a network share that does not answer blocks for a minute or more. One per {@link
 * WindowSet}: one dialog waits at a time. A start folder still being looked at does not get a
 * second look: it counts as silent at once, as every folder does while {@value #MAX_LOOKS} looks
 * hang. Confined to the UI thread.
 */
final class StartFolder {
  private static final Logger LOG = LoggerFactory.getLogger(StartFolder.class);

  /**
   * Gets an answer from the disk or share that holds a folder. It asks for a name nobody has asked
   * for: the system answers for the folder itself, and for known names, from memory for a while
   * after a share died. Listing the folder would ask too, but can make macOS prompt for access to
   * it. A missing name and a refusal are answers.
   */
  static final class Look implements Consumer<Path> {
    @Override
    @WorkerThread
    public void accept(Path folder) {
      Files.exists(folder.resolve(".qcaret-" + Long.toHexString(System.nanoTime())));
    }
  }

  /** The wait for both folders, and then for the system to forget a silent one. */
  static final int ANSWER_MILLIS = 1000;

  /** Most looks at once; each hung one holds a thread until the system gives up. */
  static final int MAX_LOOKS = 8;

  private final Workers workers;
  private final UiDispatcher ui;
  private final Path home;
  private final Consumer<Path> look;
  private final Set<Path> looking = new HashSet<Path>();
  private int memoryLooks;
  private boolean forgetting;
  private Request running;

  /** Runs on the worker before each look at a start folder; a test seam, null otherwise. */
  private volatile Runnable beforeLook;

  /**
   * Creates the check.
   *
   * @param workers runs the looks
   * @param ui the UI-thread dispatcher
   * @param home where a dialog starts when its folder does not answer
   * @param look reads a folder from the disk and returns once it answered; runs on a worker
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

  /** One dialog's wait, ended by both answers or the timer, whichever comes first. */
  private final class Request implements Runnable {
    private final Path folder;
    private final DialogMemory memory;
    private final Consumer<Path> open;
    private final Consumer<Path> silent;

    /** Whether the start folder is waited for. */
    private boolean folderAwaited;

    private boolean folderAnswered;
    private boolean memoryAnswered;

    Request(Path folder, DialogMemory memory, Consumer<Path> open, Consumer<Path> silent) {
      this.folder = folder;
      this.memory = memory;
      this.open = open;
      this.silent = silent;
      this.folderAnswered = folder == null;
    }

    /** The timer: a folder did not answer in time. A silent memory goes before the dialog. */
    @Override
    public void run() {
      if (running != this) {
        return;
      }
      if (memoryAnswered || !forget(this)) {
        openNow();
        return;
      }
      // The system's own call can block too.
      ui.timerExec(
          ANSWER_MILLIS,
          new Runnable() {
            @Override
            public void run() {
              openNow();
            }
          });
    }

    void folderAnswered() {
      folderAnswered = true;
      folderAwaited = false;
      openWhenAnswered();
    }

    void memoryAnswered() {
      memoryAnswered = true;
      openWhenAnswered();
    }

    private void openWhenAnswered() {
      if (running == this && memoryAnswered && !folderAwaited) {
        ui.cancelTimer(this);
        openNow();
      }
    }

    void openNow() {
      if (running != this) {
        return;
      }
      running = null;
      if (folderAnswered) {
        open.accept(folder);
      } else {
        silent.accept(folder);
        open.accept(home);
      }
    }
  }

  /**
   * Opens a dialog in a folder, or in the home folder when the folder does not answer in time. A
   * remembered folder that does not answer is forgotten first.
   *
   * @param folder the folder, or null to leave the start to the system
   * @param memory the folder the system remembers
   * @param open opens the dialog in the folder given, or null
   * @param silent receives the folder first when it did not answer
   * @return false, doing nothing, while another dialog waits or once the workers are closed
   */
  boolean ask(Path folder, DialogMemory memory, Consumer<Path> open, Consumer<Path> silent) {
    if (running != null) {
      return false;
    }
    Request request = new Request(folder, memory, open, silent);
    if (folder != null && !looking.contains(folder) && !full()) {
      if (!lookAtFolder(request)) {
        return false;
      }
      looking.add(folder);
      request.folderAwaited = true;
    }
    if (!full()) {
      if (!lookAtMemory(request)) {
        return false;
      }
      memoryLooks++;
    }
    running = request;
    ui.timerExec(ANSWER_MILLIS, request);
    return true;
  }

  private boolean full() {
    return looking.size() + memoryLooks >= MAX_LOOKS;
  }

  private boolean lookAtFolder(final Request request) {
    return workers.tryStart(
        Workers.Kind.IO,
        new Runnable() {
          @Override
          public void run() {
            try {
              Runnable hook = beforeLook;
              if (hook != null) {
                hook.run();
              }
              look.accept(request.folder);
            } finally {
              ui.asyncExec(
                  new Runnable() {
                    @Override
                    public void run() {
                      looking.remove(request.folder);
                      request.folderAnswered();
                    }
                  });
            }
          }
        });
  }

  private boolean lookAtMemory(final Request request) {
    return workers.tryStart(
        Workers.Kind.IO,
        new Runnable() {
          @Override
          public void run() {
            try {
              Path remembered = request.memory.remembered();
              if (remembered != null) {
                look.accept(remembered);
              }
            } catch (IOException e) {
              LOG.warn("Last dialog folder not read: {}", LogText.oneLine(e.getMessage()));
            } finally {
              ui.asyncExec(
                  new Runnable() {
                    @Override
                    public void run() {
                      memoryLooks--;
                      request.memoryAnswered();
                    }
                  });
            }
          }
        });
  }

  /**
   * Forgets the remembered folder on a worker, then opens; false while an earlier call still hangs
   * or once the workers are closed.
   */
  private boolean forget(final Request request) {
    if (forgetting) {
      return false;
    }
    forgetting =
        workers.tryStart(
            Workers.Kind.IO,
            new Runnable() {
              @Override
              public void run() {
                try {
                  request.memory.forget();
                } catch (IOException e) {
                  LOG.warn("Last dialog folder not forgotten: {}", LogText.oneLine(e.getMessage()));
                } finally {
                  ui.asyncExec(
                      new Runnable() {
                        @Override
                        public void run() {
                          forgetting = false;
                          request.openNow();
                        }
                      });
                }
              }
            });
    return forgetting;
  }
}
