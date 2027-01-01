package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.StartFolders;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.DirectoryDialog;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Shell;

/**
 * The native file and folder dialogs of one main window. Each asks {@link StartFolders} before it
 * opens: SWT reads the start folder on the UI thread, and a network share that does not answer
 * would freeze the window. Every {@code setFilterPath} is here. Confined to the UI thread.
 */
final class FileChoosers {
  private final Shell shell;
  private final StartFolders folders;
  private final Consumer<String> notice;
  private final BiConsumer<StartFolders.Kind, Path> chose;

  /** The dialog's line that names a silent folder; the window's notice ends by itself. */
  private Consumer<String> shown;

  /**
   * Creates the dialogs of a window.
   *
   * @param shell the window
   * @param folders asked before each dialog
   * @param notice shows a line in the window
   * @param chose receives each dialog's kind and the folder it ended in, not after a cancel
   */
  FileChoosers(
      Shell shell,
      StartFolders folders,
      Consumer<String> notice,
      BiConsumer<StartFolders.Kind, Path> chose) {
    this.shell = shell;
    this.folders = folders;
    this.notice = notice;
    this.chose = chose;
  }

  /** Reports later whether a dialog opened from now on shows. */
  private BooleanSupplier covered() {
    final Display display = shell.getDisplay();
    final List<Shell> before = ModalShells.modals(display);
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return !display.isDisposed() && ModalShells.opened(display, before);
      }
    };
  }

  /**
   * Asks for files to open; a cancel gives none.
   *
   * @param directory the start folder, or null
   * @param chosen receives the files
   */
  void files(Path directory, final Consumer<List<Path>> chosen) {
    folders.ask(
        directory,
        StartFolders.Kind.OPEN,
        covered(),
        notice,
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
    chose.accept(StartFolders.Kind.OPEN, Path.of(dialog.getFilterPath()));
    chosen.accept(paths);
  }

  /**
   * Asks for a file to write.
   *
   * @param directory the start folder, or null
   * @param name the proposed name
   * @param chosen receives the file, or null for a cancel and when no dialog opened
   */
  void saveTarget(Path directory, String name, Consumer<Path> chosen) {
    target(directory, name, false, chosen);
  }

  /**
   * Asks for a PDF file to print to.
   *
   * @param name the proposed name
   * @param chosen receives the file, or null for a cancel and when no dialog opened
   */
  void pdfTarget(String name, Consumer<Path> chosen) {
    target(null, name, true, chosen);
  }

  private void target(
      Path directory, final String name, final boolean pdf, final Consumer<Path> chosen) {
    folders.ask(
        directory,
        StartFolders.Kind.SAVE,
        covered(),
        notice,
        new Consumer<Path>() {
          @Override
          public void accept(Path start) {
            chosen.accept(shell.isDisposed() ? null : openSave(start, name, pdf));
          }
        },
        new Runnable() {
          @Override
          public void run() {
            chosen.accept(null);
          }
        });
  }

  private Path openSave(Path start, String name, boolean pdf) {
    FileDialog dialog = new FileDialog(shell, SWT.SAVE);
    if (pdf) {
      dialog.setText(UiText.PRINT_TO_PDF.text());
      dialog.setFilterExtensions(new String[] {"*.pdf"});
    }
    dialog.setOverwrite(true);
    dialog.setFileName(name);
    if (start != null) {
      dialog.setFilterPath(start.toString());
    }
    String chosen = NativeDialogs.open(dialog);
    if (chosen == null) {
      return null;
    }
    Path target = Path.of(chosen);
    chose.accept(StartFolders.Kind.SAVE, target.getParent());
    return target;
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
        notice,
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
   * @param line shows a line in the dialog
   * @param chosen receives the folder
   */
  void folder(Shell parent, String start, Consumer<String> line, Consumer<String> chosen) {
    Path from;
    try {
      from = start.isBlank() ? null : Path.of(start);
    } catch (InvalidPathException e) {
      from = null;
    }
    folder(parent, from, line, chosen);
  }

  private void folder(
      final Shell parent, Path start, final Consumer<String> line, final Consumer<String> chosen) {
    clear(line);
    folders.ask(
        start,
        StartFolders.Kind.FOLDER,
        covered(),
        new Consumer<String>() {
          @Override
          public void accept(String text) {
            if (!parent.isDisposed()) {
              line.accept(text);
              shown = line.equals(notice) ? null : line;
            }
          }
        },
        new Consumer<Path>() {
          @Override
          public void accept(Path from) {
            if (!parent.isDisposed()) {
              openFolder(
                  parent,
                  from,
                  new Consumer<String>() {
                    @Override
                    public void accept(String folder) {
                      clear(line);
                      chosen.accept(folder);
                    }
                  });
            }
          }
        },
        nothing());
  }

  /** Empties a dialog's line that still names a silent folder. */
  private void clear(Consumer<String> line) {
    if (line.equals(shown)) {
      shown = null;
      line.accept("");
    }
  }

  private void openFolder(Shell parent, Path start, Consumer<String> chosen) {
    DirectoryDialog dialog = new DirectoryDialog(parent);
    if (start != null) {
      dialog.setFilterPath(start.toString());
    }
    String folder = NativeDialogs.open(dialog);
    if (folder == null) {
      return;
    }
    chose.accept(StartFolders.Kind.FOLDER, Path.of(folder));
    if (!parent.isDisposed()) {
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
