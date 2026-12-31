package io.github.ajdailey.qcaret.ui.swt;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.DirectoryDialog;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Shell;

/**
 * The native file and folder dialogs of one main window. Each asks {@link StartFolders} before it
 * opens: SWT reads the start folder on the UI thread, and a network share that does not answer
 * would freeze the window. Every {@code setFilterPath} is here. Confined to the UI thread.
 */
final class FileChoosers {
  /** Gives a dialog the folder it starts in. */
  interface StartFolders {
    /**
     * Asks whether a folder answers.
     *
     * @param parent the window or dialog the chooser opens over
     * @param folder the folder, or null for none
     * @param forTab true when the dialog acts on the selected tab
     * @param open opens the dialog in the folder given, null for none
     * @param dropped runs instead when no dialog may open
     */
    void ask(Shell parent, Path folder, boolean forTab, Consumer<Path> open, Runnable dropped);
  }

  private final Shell shell;
  private final StartFolders folders;

  FileChoosers(Shell shell, StartFolders folders) {
    this.shell = shell;
    this.folders = folders;
  }

  /**
   * Asks for files to open; a cancel gives none.
   *
   * @param directory the start folder, or null
   * @param chosen receives the files
   */
  void files(Path directory, final Consumer<List<Path>> chosen) {
    folders.ask(
        shell,
        directory,
        false,
        new Consumer<Path>() {
          @Override
          public void accept(Path start) {
            if (!shell.isDisposed()) {
              openFiles(start, chosen);
            }
          }
        },
        nothing());
  }

  private void openFiles(Path start, Consumer<List<Path>> chosen) {
    FileDialog dialog = new FileDialog(shell, SWT.OPEN | SWT.MULTI);
    if (start != null) {
      dialog.setFilterPath(start.toString());
    }
    if (NativeDialogs.open(dialog) == null) {
      return;
    }
    List<Path> paths = new ArrayList<Path>();
    for (String name : dialog.getFileNames()) {
      paths.add(Path.of(dialog.getFilterPath(), name));
    }
    chosen.accept(paths);
  }

  /**
   * Asks for a file to write.
   *
   * @param directory the start folder, or null
   * @param name the proposed name
   * @param chosen receives the file, or null for a cancel and when no dialog opened
   */
  void saveTarget(Path directory, final String name, final Consumer<Path> chosen) {
    folders.ask(
        shell,
        directory,
        true,
        new Consumer<Path>() {
          @Override
          public void accept(Path start) {
            chosen.accept(shell.isDisposed() ? null : openSave(start, name));
          }
        },
        new Runnable() {
          @Override
          public void run() {
            chosen.accept(null);
          }
        });
  }

  private Path openSave(Path start, String name) {
    FileDialog dialog = new FileDialog(shell, SWT.SAVE);
    dialog.setOverwrite(true);
    dialog.setFileName(name);
    if (start != null) {
      dialog.setFilterPath(start.toString());
    }
    String chosen = NativeDialogs.open(dialog);
    return chosen == null ? null : Path.of(chosen);
  }

  /**
   * Asks for a folder over the main window; a cancel gives none.
   *
   * @param start the start folder, or null
   * @param chosen receives the folder
   */
  void folder(Path start, final Consumer<Path> chosen) {
    folder(
        shell,
        start,
        new Consumer<String>() {
          @Override
          public void accept(String folder) {
            chosen.accept(Path.of(folder));
          }
        });
  }

  /**
   * Asks for a folder over a dialog; a cancel gives none.
   *
   * @param parent the dialog; no chooser opens once it is closed
   * @param start the text of the start folder; empty or not a path for none
   * @param chosen receives the folder
   */
  void folder(Shell parent, String start, Consumer<String> chosen) {
    Path from;
    try {
      from = start.isBlank() ? null : Path.of(start);
    } catch (InvalidPathException e) {
      from = null;
    }
    folder(parent, from, chosen);
  }

  private void folder(final Shell parent, Path start, final Consumer<String> chosen) {
    folders.ask(
        parent,
        start,
        false,
        new Consumer<Path>() {
          @Override
          public void accept(Path from) {
            if (!parent.isDisposed()) {
              openFolder(parent, from, chosen);
            }
          }
        },
        nothing());
  }

  private static void openFolder(Shell parent, Path start, Consumer<String> chosen) {
    DirectoryDialog dialog = new DirectoryDialog(parent);
    if (start != null) {
      dialog.setFilterPath(start.toString());
    }
    String folder = NativeDialogs.open(dialog);
    if (folder != null && !parent.isDisposed()) {
      chosen.accept(folder);
    }
  }

  private static Runnable nothing() {
    return new Runnable() {
      @Override
      public void run() {
        // The user asked for a dialog that may not open; nothing waits for it.
      }
    };
  }
}
