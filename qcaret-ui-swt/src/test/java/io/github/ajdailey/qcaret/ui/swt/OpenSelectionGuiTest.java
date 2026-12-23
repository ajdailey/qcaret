package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.CommandStates;
import io.github.ajdailey.qcaret.app.controller.DocumentController;
import io.github.ajdailey.qcaret.app.controller.WindowSet;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.widgets.Display;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A multi-file open that replaces a pristine Untitled, checked through the real tab strip on every
 * UI turn: the strip's selected tab is the controller's active tab and the shell's title is the
 * window title, so no frame paints a tab or title the controller did not choose.
 */
@Tag("swt")
class OpenSelectionGuiTest {
  private static final Duration BOUND = Duration.ofSeconds(20);
  private static final int FILES = 6;

  @TempDir Path temp;

  private final List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
  private Display display;
  private Workers workers;
  private WindowSet set;
  private MainWindow window;
  private ApplicationController controller;

  @BeforeEach
  void open() {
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
    window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    controller = new ApplicationController(set, window);
    window.attach(controller);
    window.place(new WindowGeometry.Request(0, 0, 620, 420), null);
    window.open();
  }

  @AfterEach
  void close() {
    try {
      set.quit();
      runUntil(
          new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
              return window.shell().isDisposed();
            }
          });
    } finally {
      display.dispose();
    }
    assertTrue(failures.isEmpty(), failures.toString());
  }

  private boolean runUntil(BooleanSupplier condition) {
    return EventLoop.runUntil(display, condition, BOUND);
  }

  /**
   * Checks the strip and the shell against the controller on every UI turn until stopped, and
   * records each tab the strip shows.
   */
  private final class Probe implements Runnable {
    final List<String> shown = new ArrayList<String>();
    final List<String> mismatches = new ArrayList<String>();
    private final CommandStates states = new CommandStates(controller);
    boolean stopped;

    @Override
    public void run() {
      if (stopped || display.isDisposed()) {
        return;
      }
      CTabItem item = window.tabs().getSelection();
      String tab = item != null && item.getData() instanceof EditorTab each ? each.title : null;
      DocumentController documents = controller.documents();
      Path active = documents.activePath();
      String expected =
          active == null ? documents.count() == 0 ? null : "Untitled" : active.getFileName() + "";
      boolean match = tab == null ? expected == null : expected != null && tab.startsWith(expected);
      if (!match) {
        mismatches.add("strip " + tab + ", controller " + expected);
      }
      String title = window.shell().getText();
      if (!title.equals(states.windowTitle())) {
        mismatches.add("title " + title + ", strip " + tab);
      }
      if (tab != null && (shown.isEmpty() || !shown.get(shown.size() - 1).equals(tab))) {
        shown.add(tab);
      }
      display.asyncExec(this);
    }
  }

  @Test
  void aRequestReplacingAPristineUntitledShowsOnlyTabsTheControllerSelects() throws Exception {
    final List<Path> request = new ArrayList<Path>();
    for (int i = 0; i < FILES; i++) {
      request.add(
          Files.writeString(
              temp.resolve("a" + i + ".txt"), "line " + i + "\n", StandardCharsets.US_ASCII));
    }
    final String last = request.get(FILES - 1).getFileName().toString();
    for (int round = 0; round < 3; round++) {
      controller.documents().closeAll(null);
      controller.documents().newDocument();
      Probe probe = new Probe();
      display.asyncExec(probe);
      controller.documents().open(request);
      assertTrue(
          runUntil(
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return window.tabs().getItemCount() == FILES
                      && controller.documents().loading() == 0
                      && last.equals(window.tabs().getSelection().getText());
                }
              }),
          "round " + round + ": " + window.tabs().getItemCount() + " tabs");
      assertTrue(
          runUntil(
              new BooleanSupplier() {
                @Override
                public boolean getAsBoolean() {
                  return last.equals(probe.shown.get(probe.shown.size() - 1));
                }
              }),
          probe.shown.toString());
      probe.stopped = true;
      assertEquals(List.of(), probe.mismatches, "round " + round);
      List<String> shown = probe.shown.subList(1, probe.shown.size());
      assertEquals(last, shown.get(shown.size() - 1), probe.shown.toString());
      assertTrue(
          shown.size() == 1 || shown.size() == 2 && !shown.get(0).equals(last),
          probe.shown.toString());
    }
  }
}
