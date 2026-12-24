package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.WindowSet;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@link ViewFocus} over two main windows: a file shown in the window that is not active leaves the
 * activation with the other window and focuses its editor at its next activation; a file handed to
 * that window focuses its editor through the raise, with no activation event.
 */
@Tag("swt")
class ViewFocusGuiTest {
  private static final Duration BOUND = Duration.ofSeconds(30);

  @TempDir Path temp;

  private final List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
  private final List<MainWindow> windows = new ArrayList<MainWindow>();
  private Display display;
  private Workers workers;
  private WindowSet set;
  private ApplicationController first;
  private MainWindow firstWindow;
  private Shell secondShell;
  // Shells in the order their activation events arrive.
  private final List<Shell> activated = new ArrayList<Shell>();

  @AfterEach
  void close() {
    try {
      if (set != null) {
        set.quit();
        runUntil(
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                for (MainWindow window : windows) {
                  if (!window.shell().isDisposed()) {
                    return false;
                  }
                }
                return true;
              }
            });
      }
      if (workers != null) {
        workers.close();
      }
    } finally {
      if (display != null && !display.isDisposed()) {
        display.dispose();
      }
    }
    assertTrue(failures.isEmpty(), failures.toString());
  }

  @Test
  void aFileShownInTheInactiveWindowLeavesTheActivationAndFocusesAtActivation() throws IOException {
    openTwoWindowsWithTheSecondActive();
    activated.clear();
    Path file = Files.writeString(temp.resolve("a.txt"), "one\n");
    first.documents().open(List.of(file));
    assertTrue(runUntil(shows(file)), "the first window shows its file");
    assertSame(secondShell, display.getActiveShell(), "showing the file activated its window");
    assertFalse(editorFocused().getAsBoolean());
    // A shell opened after the file showed: its activation arrives after any the file caused.
    Shell marker = new Shell(display);
    marker.setBounds(0, 450, 100, 50);
    marker.open();
    assertTrue(runUntil(lastActivated(marker)), "marker activation " + activated);
    assertEquals(List.of(marker), activated, "activations after the file showed");
    marker.dispose();

    firstWindow.shell().forceActive();
    assertTrue(
        runUntil(editorFocused()),
        "the first window's editor takes the focus at activation " + activated);
  }

  @Test
  void aFileHandedToTheInactiveWindowFocusesItsEditorThroughTheRaise() throws IOException {
    openTwoWindowsWithTheSecondActive();
    final Shell firstShell = firstWindow.shell();
    // The first window's listeners get no activation, as under a window manager that activates
    // late or never; the recording filter, added earlier, still sees it.
    display.addFilter(
        SWT.Activate,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (event.widget == firstShell) {
              event.type = SWT.None;
            }
          }
        });
    activated.clear();
    // The first window is the handoff target, as after the user last activated it.
    first.windowActivated();
    Path file = Files.writeString(temp.resolve("b.txt"), "two\n");
    set.openHandoff(
        StartupRequest.handoff(
            List.of(new FileRequest(file)), false, null, null, null, null, null, null));
    assertTrue(runUntil(shows(file)), "the first window shows the handed file");
    assertTrue(
        runUntil(editorFocused()), "the handed window's editor takes the focus " + activated);
    assertTrue(activated.contains(firstShell), "the raise reached the window system " + activated);
  }

  /** Opens two windows and waits until the second has the activation, or skips. */
  private void openTwoWindowsWithTheSecondActive() {
    display = new Display();
    workers =
        new Workers(
            2,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failures.add(error);
              }
            });
    set =
        new WindowSet(
            workers,
            new SwtUiDispatcher(display),
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf"))),
            Preferences.DEFAULTS,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(Runtime.getRuntime().maxMemory(), 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    first = window(0);
    window(520);
    firstWindow = windows.get(0);
    secondShell = windows.get(1).shell();
    display.addFilter(
        SWT.Activate,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (event.widget instanceof Shell shell) {
              activated.add(shell);
            }
          }
        });
    secondShell.forceActive();
    assumeTrue(
        runUntil(lastActivated(secondShell)), "the window cannot take focus on this desktop");
  }

  private ApplicationController window(int x) {
    MainWindow window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    windows.add(window);
    ApplicationController created = new ApplicationController(set, window);
    window.attach(created);
    window.place(new WindowGeometry.Request(x, 0, 500, 400), null);
    window.open();
    return created;
  }

  private boolean runUntil(BooleanSupplier condition) {
    return EventLoop.runUntil(display, condition, BOUND);
  }

  /** The file is the first window's active document, set after its tab took the focus request. */
  private BooleanSupplier shows(final Path file) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return file.equals(first.documents().activePath());
      }
    };
  }

  private BooleanSupplier editorFocused() {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        EditorPane editor = firstWindow.activeEditor();
        return editor != null && editor.text().isFocusControl();
      }
    };
  }

  private BooleanSupplier lastActivated(final Shell shell) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return !activated.isEmpty() && activated.get(activated.size() - 1) == shell;
      }
    };
  }
}
