package io.github.ajdailey.qcaret.app.controller;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Tells which files of one request lie where nothing answers, such as on a share that hangs. It
 * compares paths only and never asks the disk. Confined to the UI thread.
 */
final class SilentFolders {
  /** Each folder above a recorded file, and whether a file at or below it answered. */
  private final Map<Path, Boolean> answered = new HashMap<Path, Boolean>();

  /** Records a file that did not answer in time. */
  void late(Path file) {
    for (Path folder = above(file); folder != null; folder = above(folder)) {
      answered.putIfAbsent(folder, false);
    }
  }

  /** Records a file that answered, late or not. */
  void answered(Path file) {
    for (Path folder = above(file); folder != null; folder = above(folder)) {
      answered.put(folder, true);
    }
  }

  /**
   * Reports whether no file answered in the nearest folder above a file that has a recorded one.
   *
   * @param file the file
   * @return false also when no folder above it has a recorded file
   */
  boolean silent(Path file) {
    for (Path folder = above(file); folder != null; folder = above(folder)) {
      Boolean known = answered.get(folder);
      if (known != null) {
        return !known;
      }
    }
    return false;
  }

  /**
   * Returns the parent folder; null for the root {@code /}, which every mount lies below. On
   * Windows a drive or a share is a root and counts: it is one place.
   */
  private static Path above(Path path) {
    Path folder = path.getParent();
    return folder == null || folder.toString().equals("/") ? null : folder;
  }
}
