package io.github.ajdailey.qcaret.core.io;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.DirectoryIteratorException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

class FolderEntriesTest {
  @TempDir Path temp;

  @Test
  void onlyMatchingNamesAreListed() throws IOException {
    Path file = Files.createFile(temp.resolve("a.bak"));
    Files.createFile(temp.resolve("a.txt"));
    assertEquals(List.of(file), FolderEntries.list(temp, "*.bak"));
    assertEquals(2, FolderEntries.list(temp, "*").size());
  }

  @Test
  void aReadThatFailsPartwayThrowsItsCause() {
    final IOException cause = new IOException("mock read failure");
    final Iterable<Path> entries =
        new Iterable<Path>() {
          @Override
          public Iterator<Path> iterator() {
            throw new DirectoryIteratorException(cause);
          }
        };
    IOException thrown =
        assertThrows(
            IOException.class,
            new Executable() {
              @Override
              public void execute() throws IOException {
                FolderEntries.all(entries);
              }
            });
    assertSame(cause, thrown);
  }
}
