package io.github.ajdailey.qcaret.core.io;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Lists a folder whole before the caller works on its entries. A {@link DirectoryStream} throws an
 * unchecked exception when the folder stops answering partway, which passes a handler of {@link
 * IOException}; this throws the cause. Blocks: call it on a worker, or before the Display exists.
 */
public final class FolderEntries {
  private FolderEntries() {}

  /**
   * Lists the entries whose names match a pattern.
   *
   * @param folder the folder
   * @param glob the pattern, as {@link Files#newDirectoryStream(Path, String)} takes it
   * @return the entries, in no order
   * @throws IOException when the folder cannot be read to its end
   */
  public static List<Path> list(Path folder, String glob) throws IOException {
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(folder, glob)) {
      return all(stream);
    }
  }

  static List<Path> all(Iterable<Path> stream) throws IOException {
    List<Path> entries = new ArrayList<Path>();
    try {
      for (Path entry : stream) {
        entries.add(entry);
      }
    } catch (DirectoryIteratorException e) {
      throw e.getCause();
    }
    return entries;
  }
}
