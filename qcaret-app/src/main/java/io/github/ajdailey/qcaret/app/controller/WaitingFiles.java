package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.core.text.LogText;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The late files of one window and the notice that names them. The notice ends once a file answers,
 * so it never names a file whose tab is open. Confined to the UI thread.
 */
final class WaitingFiles {
  private static final Logger LOG = LoggerFactory.getLogger(WaitingFiles.class);

  private final MainView view;
  private final List<Path> files = new ArrayList<Path>();
  private String notice;

  WaitingFiles(MainView view) {
    this.view = view;
  }

  /** Adds a late file and shows the notice. */
  void add(Path path) {
    if (LOG.isWarnEnabled()) {
      LOG.warn("Still waiting for {}", LogText.oneLine(String.valueOf(path)));
    }
    files.add(path);
    endNotice();
    notice = text(UiText.OPEN_WAITING, UiText.OPEN_WAITING_MORE);
    view.showNotice(notice);
  }

  /** Names the files and how many more there are. */
  private String text(UiText one, UiText more) {
    Path name = files.get(0).getFileName();
    String first = String.valueOf(name == null ? files.get(0) : name);
    return files.size() == 1 ? one.format(first) : more.format(first, files.size() - 1);
  }

  /** Reports whether no file is late. */
  boolean isEmpty() {
    return files.isEmpty();
  }

  /** Drops the files, which the user gave up, and names them. */
  void stop() {
    endNotice();
    view.showNotice(text(UiText.OPEN_WAITING_STOPPED, UiText.OPEN_WAITING_STOPPED_MORE));
    files.clear();
  }

  /** Takes a file out: it answered, or its open was canceled. */
  void remove(Path path) {
    if (files.remove(path)) {
      endNotice();
    }
  }

  private void endNotice() {
    if (notice != null) {
      view.endNotice(notice);
      notice = null;
    }
  }
}
