package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.SearchForm;
import io.github.ajdailey.qcaret.app.view.SearchScope;
import io.github.ajdailey.qcaret.app.view.StartFolders;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.workspace.HomeFolder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Dialog;
import org.eclipse.swt.widgets.DirectoryDialog;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.FileDialog;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Every file and folder dialog waits for its start folder. Regression: the dialog got the folder
 * without a look at it. SWT then reads it on the UI thread, which froze the window on a share that
 * did not answer, on every platform.
 */
@Tag("swt")
class StartFolderSurfaceTest {
  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final List<String> opened = new ArrayList<String>();
  private final List<Path> chose = new ArrayList<Path>();
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  @BeforeEach
  void create() throws Exception {
    Path settings = Files.createDirectories(temp.resolve("settings"));
    display = new Display();
    NativeDialogs.setChooser(
        display,
        new NativeDialogs.Chooser() {
          @Override
          public String choose(Dialog dialog) {
            opened.add(
                dialog instanceof FileDialog files
                    ? files.getFilterPath()
                    : ((DirectoryDialog) dialog).getFilterPath());
            return null;
          }
        });
    workers =
        new Workers(
            2,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failure.set(error);
              }
            });
    window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    controller =
        new ApplicationController(
            workers,
            new SwtUiDispatcher(display),
            window,
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, settings)),
            Preferences.DEFAULTS,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(1L << 30, 60),
            Keymap.defaults(false),
            false);
    window.attach(controller);
    window.open();
  }

  @AfterEach
  void close() {
    try {
      controller.quit();
      until(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return window.shell().isDisposed();
            }
          });
      workers.close();
    } finally {
      display.dispose();
      assertNull(failure.get());
    }
  }

  private void until(BooleanSupplier condition) {
    assertTrue(EventLoop.runUntil(display, condition, EventLoop.BOUND));
  }

  private void awaitOpened(final String folder) {
    assertEquals(List.of(), opened, "the dialog opened before its folder answered");
    until(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !opened.isEmpty();
          }
        });
    assertEquals(List.of(folder), opened);
    opened.clear();
  }

  @Test
  void theWindowsDialogsWaitForTheirFolder() {
    window.chooseFilesToOpen(
        temp,
        new Consumer<List<Path>>() {
          @Override
          public void accept(List<Path> files) {}
        });
    awaitOpened(temp.toString());
    Consumer<Path> ignore =
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {}
        };
    window.chooseSaveTarget(temp, "a.txt", ignore);
    awaitOpened(temp.toString());
    window.chooseFolder(temp, ignore);
    awaitOpened(temp.toString());
  }

  private SearchForm form() {
    return new SearchForm(
        "",
        false,
        false,
        false,
        SearchScope.TREE,
        temp.toString(),
        "",
        "",
        false,
        "",
        List.of(),
        List.of(),
        List.of());
  }

  @Test
  void theDialogsOverHyperSearchAndPreferencesWaitForTheirFolder() {
    window.showSearchDialog(
        form(),
        new Consumer<SearchForm>() {
          @Override
          public void accept(SearchForm run) {}
        });
    window.searchDialog().browseButton().notifyListeners(SWT.Selection, new Event());
    awaitOpened(temp.toString());
    window.searchDialog().shell().dispose();
    controller.execute(CommandId.PREFERENCES);
    until(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.preferencesDialog() != null;
          }
        });
    WorkspaceDefaultRow row = window.preferencesDialog().workspaceDefault();
    row.show(temp.toString());
    row.chooseButton().notifyListeners(SWT.Selection, new Event());
    awaitOpened(temp.toString());
  }

  /** A quit's Save As waits for the answer: a dialog that does not open is a Cancel. */
  @Test
  void aSaveTargetAskedWhileAnotherDialogWaitsIsACancel() {
    final List<Path> targets = new ArrayList<Path>();
    Consumer<Path> target =
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {
            targets.add(file);
          }
        };
    window.chooseFolder(temp, target);
    window.chooseSaveTarget(temp, "a.txt", target);
    assertEquals(1, targets.size());
    assertNull(targets.get(0));
    awaitOpened(temp.toString());
  }

  private Shell modal() {
    Shell modal = new Shell(window.shell(), SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
    modal.setBounds(20, 20, 160, 80);
    modal.open();
    return modal;
  }

  /**
   * The user went on when another dialog shows by the time the folder answers. Regression: the file
   * dialog waited and opened once that dialog closed, and a second request waited beside it.
   */
  @Test
  void aDialogOpenedWhileTheFolderIsAskedDropsTheFileDialog() {
    final List<Path> targets = new ArrayList<Path>();
    window.chooseSaveTarget(
        temp,
        "a.txt",
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {
            targets.add(file);
          }
        });
    Shell other = modal();
    until(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !targets.isEmpty();
          }
        });
    assertNull(targets.get(0), "a save target without a dialog is a Cancel");
    other.dispose();
    Consumer<Path> ignore =
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {}
        };
    window.chooseFolder(temp, ignore);
    awaitOpened(temp.toString());
  }

  /** A request made while a dialog shows is not dropped because of it. */
  @Test
  void aFileDialogAskedForWhileADialogShowsOpens() {
    Shell other = modal();
    window.chooseFolder(
        temp,
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {}
        });
    awaitOpened(temp.toString());
    other.dispose();
  }

  /** A folder that never answers: the notice comes, then the dialog in the home folder. */
  private FileChoosers silentFolder() {
    return new FileChoosers(
        window.shell(),
        new StartFolders() {
          @Override
          public void ask(
              Path folder,
              Kind kind,
              BooleanSupplier covered,
              Consumer<String> notice,
              Consumer<Path> open,
              Runnable dropped) {
            notice.accept("mock & folder does not answer " + "x".repeat(200));
            open.accept(temp);
          }
        },
        new Consumer<String>() {
          @Override
          public void accept(String notice) {
            throw new AssertionError("the main window does not show it: " + notice);
          }
        },
        new BiConsumer<StartFolders.Kind, Path>() {
          @Override
          public void accept(StartFolders.Kind kind, Path folder) {
            assertEquals(StartFolders.Kind.FOLDER, kind);
            chose.add(folder);
          }
        });
  }

  /** Checks the line while the native dialog is open, after a Cancel and after a choice. */
  private void assertLine(final Label message, Button choose) {
    final String[] answer = new String[1];
    final int[] looked = new int[1];
    NativeDialogs.setChooser(
        display,
        new NativeDialogs.Chooser() {
          @Override
          public String choose(Dialog dialog) {
            looked[0]++;
            assertWhole(message);
            return answer[0];
          }
        });
    choose.notifyListeners(SWT.Selection, new Event());
    assertWhole(message);
    chose.clear();
    answer[0] = temp.toString();
    choose.notifyListeners(SWT.Selection, new Event());
    assertEquals(2, looked[0]);
    assertEquals("", message.getText());
    assertEquals(List.of(temp), chose);
  }

  private static void assertWhole(Label message) {
    assertTrue(message.getText().startsWith("mock && folder"), message.getText());
    int width = message.getSize().x;
    assertTrue(message.getSize().y >= message.computeSize(width, SWT.DEFAULT).y, "not cut");
  }

  /** The user looks at the dialog the chooser belongs to, not at the main window under it. */
  @Test
  void theNoticeShowsInTheDialogThatAsks() {
    SearchDialog search =
        new SearchDialog(
            window.shell(),
            form(),
            silentFolder(),
            new Consumer<SearchForm>() {
              @Override
              public void accept(SearchForm run) {}
            });
    search.open();
    assertLine(search.message(), search.browseButton());
    search.shell().dispose();
    controller.execute(CommandId.PREFERENCES);
    until(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.preferencesDialog() != null;
          }
        });
    PreferencesDialog preferences =
        new PreferencesDialog(window.shell(), window.preferencesDialog().input(), silentFolder());
    preferences.open();
    assertLine(preferences.message(), preferences.workspaceDefault().chooseButton());
    preferences.shell().dispose();
  }

  private void choose(final String answer) {
    NativeDialogs.setChooser(
        display,
        new NativeDialogs.Chooser() {
          @Override
          public String choose(Dialog dialog) {
            opened.add(((FileDialog) dialog).getFilterPath());
            return answer;
          }
        });
  }

  private void saveUntitled(Path folder) {
    window.chooseSaveTarget(
        folder,
        "a.txt",
        new Consumer<Path>() {
          @Override
          public void accept(Path file) {}
        });
  }

  private void openFiles() {
    window.chooseFilesToOpen(
        null,
        new Consumer<List<Path>>() {
          @Override
          public void accept(List<Path> files) {}
        });
  }

  /**
   * Windows goes to the folder it remembers when a dialog names none. Regression: the first dialog
   * of a run from an untitled tab named none, so that folder was never looked at.
   */
  @Test
  void theFirstDialogWithoutAFolderStartsInTheHomeFolder() {
    choose(null);
    saveUntitled(null);
    awaitOpened(HomeFolder.find().toString());
    openFiles();
    awaitOpened(HomeFolder.find().toString());
  }

  @Test
  void aFolderThatIsGoneGivesTheHomeFolder() {
    choose(null);
    saveUntitled(temp.resolve("gone"));
    awaitOpened(HomeFolder.find().toString());
  }

  /** An open dialog uses the last save's folder only while no open dialog has had one. */
  @Test
  void aSaveStartsInTheLastSavesFolderAndSoDoesTheFirstOpen() {
    choose(temp.resolve("a.txt").toString());
    saveUntitled(null);
    until(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !opened.isEmpty();
          }
        });
    opened.clear();
    choose(null);
    saveUntitled(null);
    awaitOpened(temp.toString());
    openFiles();
    awaitOpened(temp.toString());
  }
}
