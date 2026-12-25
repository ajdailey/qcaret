package io.github.ajdailey.qcaret.core.io;

import io.github.ajdailey.qcaret.core.concurrent.WorkerThread;
import io.github.ajdailey.qcaret.core.util.os.DeviceNames;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Checks that reading a file stays on this computer through every symbolic link on its path. The
 * path is walked one name at a time; each name is checked with {@link DeviceNames#opensDevice} and
 * {@link DeviceNames#onNetwork} before it is examined, so a link to a share or to {@code /net} is
 * refused before anything under it is touched.
 */
public final class LinkHops {
  /** The most links followed, as Linux allows. */
  static final int MAX_HOPS = 40;

  private LinkHops() {}

  /**
   * Refuses a file whose path, links followed, names a device or reaches the network. A UNC path on
   * the file's own share passes. Reads only link entries; blocking.
   *
   * @param file an absolute, normalized path
   * @param names the system's device names
   * @throws IOException {@code <file> reaches a device or the network}, or after {@value #MAX_HOPS}
   *     links, or when a link cannot be read
   */
  @WorkerThread
  public static void check(Path file, DeviceNames names) throws IOException {
    Path built = file.getRoot();
    if (built == null) {
      throw new IOException(file + " is not absolute");
    }
    String origin = file.toString();
    Deque<String> rest = new ArrayDeque<String>(parts(file));
    int hops = 0;
    while (!rest.isEmpty()) {
      String name = rest.removeFirst();
      if (name.equals(".")) {
        continue;
      }
      if (name.equals("..")) {
        Path parent = built.getParent();
        built = parent == null ? built : parent;
        continue;
      }
      Path next = built.resolve(name);
      String text = next.toString();
      if (names.opensDevice(text) || names.onNetwork(origin, text)) {
        throw new IOException(file + " reaches a device or the network");
      }
      if (!Files.isSymbolicLink(next)) {
        built = next;
        continue;
      }
      if (++hops > MAX_HOPS) {
        throw new IOException(file + " has more than " + MAX_HOPS + " links");
      }
      Path target = Files.readSymbolicLink(next);
      List<String> hop = parts(target);
      for (int i = hop.size() - 1; i >= 0; i--) {
        rest.addFirst(hop.get(i));
      }
      Path root = target.getRoot();
      if (root != null) {
        built = root;
        if (names.onNetwork(origin, built.toString())) {
          throw new IOException(file + " reaches a device or the network");
        }
      }
    }
  }

  private static List<String> parts(Path path) {
    List<String> out = new ArrayList<String>();
    for (Path name : path) {
      out.add(name.toString());
    }
    return out;
  }
}
