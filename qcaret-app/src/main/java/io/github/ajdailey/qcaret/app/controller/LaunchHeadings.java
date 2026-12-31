package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.HeadingFiles;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.view.ActivityIndicator;
import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Consumer;

/**
 * Splits {@code file.md#heading} in one launch's files ({@link HeadingFiles}). The check reads the
 * user's drive, so the launcher leaves the names whole and the window splits them through {@link
 * FileAnswers}. A file that does not answer keeps its whole name. Confined to the UI thread.
 */
final class LaunchHeadings {
  private final StartupRequest request;
  private final AtomicReferenceArray<FileRequest> files;
  private final ActivityIndicator activity;
  private final Consumer<StartupRequest> then;
  private int open;

  private LaunchHeadings(
      StartupRequest request, ActivityIndicator activity, Consumer<StartupRequest> then) {
    this.request = request;
    this.files = new AtomicReferenceArray<FileRequest>(request.files().toArray(new FileRequest[0]));
    this.activity = activity;
    this.then = then;
  }

  /**
   * Passes on a launch with its headings split off: at once when no name can hold one, else once
   * every such name was checked or given up.
   *
   * @param answers runs the checks
   * @param patience the patience the open of the files shares, so a file waits the long one once
   * @param activity shows them as the busy cursor
   * @param request the launch
   * @param then receives the launch on the UI thread
   */
  static void split(
      FileAnswers answers,
      OpenTurns.Patience patience,
      ActivityIndicator activity,
      StartupRequest request,
      Consumer<StartupRequest> then) {
    List<Integer> named = new ArrayList<Integer>();
    for (int i = 0; i < request.files().size(); i++) {
      if (HeadingFiles.mayName(request.files().get(i))) {
        named.add(i);
      }
    }
    if (named.isEmpty()) {
      then.accept(request);
      return;
    }
    new LaunchHeadings(request, activity, then).check(answers, patience, named);
  }

  private void check(FileAnswers answers, OpenTurns.Patience patience, List<Integer> named) {
    activity.setActive();
    open = named.size();
    for (int index : named) {
      final int at = index;
      answers.ask(
          patience,
          new Runnable() {
            @Override
            @WorkerThread
            public void run() {
              files.set(at, HeadingFiles.resolve(request.files().get(at)));
            }
          },
          new FileAnswers.Answer() {
            @Override
            public void answered(boolean late) {
              if (!late) {
                ended();
              }
            }

            @Override
            public void unanswered(boolean tried) {
              ended();
            }
          });
    }
  }

  private void ended() {
    open--;
    if (open > 0) {
      return;
    }
    activity.setIdle();
    List<FileRequest> split = new ArrayList<FileRequest>();
    for (int i = 0; i < files.length(); i++) {
      split.add(files.get(i));
    }
    then.accept(request.withFiles(split));
  }
}
