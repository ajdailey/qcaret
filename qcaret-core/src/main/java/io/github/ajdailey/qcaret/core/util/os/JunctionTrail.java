package io.github.ajdailey.qcaret.core.util.os;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Keeps one folder walk out of circles. {@code Files.walkFileTree} enters a Windows junction, as it
 * reports a folder; one that leads back to a folder the walk is inside would repeat that folder
 * without end. Links are no matter here: a walk that does not follow them never enters one. Used by
 * one walk on its thread; blocks.
 */
public final class JunctionTrail {
  /** A junction the walk is inside: its path in the walk, and the real folder that holds it. */
  private record Entered(Path junction, Path holder) {}

  private final Deque<Entered> inside = new ArrayDeque<Entered>();

  /**
   * Reports whether the walk may enter a folder; ask for each one, in the walk's order.
   *
   * @param folder the folder's path in the walk
   * @param attributes its attributes, read without following a link
   * @return false for a junction to a folder that holds it, or that holds a junction the walk came
   *     through, and for one that cannot be followed
   */
  public boolean enters(Path folder, BasicFileAttributes attributes) {
    if (!attributes.isOther() || !ReparsePoints.leadsAway(folder)) {
      return true;
    }
    while (!inside.isEmpty() && !folder.startsWith(inside.peek().junction())) {
      inside.pop();
    }
    try {
      Path parent = folder.toAbsolutePath().getParent();
      if (parent == null) {
        return false;
      }
      Path target = folder.toRealPath();
      Path holder = parent.toRealPath();
      if (holds(target, holder)) {
        return false;
      }
      for (Entered entered : inside) {
        if (holds(target, entered.holder())) {
          return false;
        }
      }
      inside.push(new Entered(folder, holder));
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  /** Reports whether a folder is another or lies above it. */
  private static boolean holds(Path folder, Path other) throws IOException {
    for (Path at = other; at != null; at = at.getParent()) {
      if (ReparsePoints.sameFolder(folder, at)) {
        return true;
      }
    }
    return false;
  }
}
