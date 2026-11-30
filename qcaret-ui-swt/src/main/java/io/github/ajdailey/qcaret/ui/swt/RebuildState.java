package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.view.Comparison;
import io.github.ajdailey.qcaret.app.view.HexInput;
import io.github.ajdailey.qcaret.app.view.ReportInput;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.ui.swt.platform.WindowPlacement;
import io.github.ajdailey.qcaret.ui.swt.search.ReportWindow;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.swt.widgets.Shell;

/**
 * The state of a main window that only its widgets hold, read before a theme rebuild's swap and
 * applied to the window that replaces it: placement, minimized, full screen, the active shell, and
 * the open tool windows, oldest first, with their bounds: Keyboard Shortcuts and its filter, Show
 * Log and the other text windows with their text, the user guide at its location, comparison
 * windows, replace reports and the Hex Viewers, which {@link
 * io.github.ajdailey.qcaret.app.controller.DocumentController#rebindViews} reopens. Bounds go back
 * through {@link WindowPlacement#restore}, to the pixel, and the tool windows' stacking through
 * {@link WindowPlacement#restack}, in the {@link ActivationOrder} read before the swap. The
 * controllers hold everything else. Confined to the UI thread.
 */
final class RebuildState {
  /** An open tool window's shell. */
  private record Tool(Shell shell) {
    static Tool of(Shell shell) {
      return shell == null || shell.isDisposed() ? null : new Tool(shell);
    }
  }

  /** An open tool window and what it shows. */
  private record Kept<K>(K input, Tool tool) {}

  /** An open text window and its text. */
  private record TextTool(Tool tool, String title, String content) {}

  private final Shell shell;
  private final boolean minimized;
  private final boolean maximized;
  private final boolean fullScreen;
  private final WindowGeometry.Request normal;
  private final Shell active;
  private final Tool shortcuts;
  private final Keymap shortcutsKeymap;
  private final String shortcutsFilter;
  private final Tool log;
  private final String logText;
  private final List<TextTool> texts = new ArrayList<TextTool>();
  private final Tool guide;
  private final Path guideFile;
  private final String guideAt;
  private final List<Kept<Comparison>> comparisons = new ArrayList<Kept<Comparison>>();
  private final List<Kept<ReportInput>> reports = new ArrayList<Kept<ReportInput>>();
  private final List<Kept<HexInput>> hexViewers = new ArrayList<Kept<HexInput>>();
  private final ActivationOrder order;
  private final List<Shell> stack;
  private final Map<Shell, Shell> reopened = new HashMap<Shell, Shell>();
  private Shell reactivate;

  /**
   * Reads a window's state.
   *
   * @param window the window a rebuild replaces
   * @param order the Display's activation order
   */
  RebuildState(MainWindow window, ActivationOrder order) {
    this.order = order;
    shell = window.shell();
    minimized = shell.getMinimized();
    maximized = window.windowMaximized();
    fullScreen = window.fullScreen();
    normal = window.windowBounds();
    active = shell.getDisplay().getActiveShell();
    ShortcutsWindow keys = window.shortcutsWindow();
    shortcuts = keys == null ? null : Tool.of(keys.shell());
    shortcutsKeymap = shortcuts == null ? null : keys.keymap();
    shortcutsFilter = shortcuts == null ? null : keys.filter().getText();
    TextWindow logWindow = window.logWindow();
    log = logWindow == null ? null : Tool.of(logWindow.shell());
    logText = log == null ? null : logWindow.content();
    for (TextWindow text : window.textWindows()) {
      Tool tool = Tool.of(text.shell());
      if (text != logWindow && tool != null) {
        texts.add(new TextTool(tool, text.shell().getText(), text.content()));
      }
    }
    GuideWindow guideWindow = window.guideWindow();
    guide = guideWindow == null ? null : Tool.of(guideWindow.shell());
    guideFile = guide == null ? null : guideWindow.file();
    String at = guide == null ? null : guideWindow.location();
    guideAt = at != null && at.startsWith("file:") ? at : null;
    for (DiffWindow diff : window.diffWindows()) {
      add(comparisons, diff.comparison(), diff.shell());
    }
    for (ReportWindow report : window.reportWindows()) {
      add(reports, report.input(), report.shell());
    }
    for (HexWindow hex : window.hexViews().windows()) {
      add(hexViewers, hex.input(), hex.shell());
    }
    List<Shell> tools = new ArrayList<Shell>();
    for (Shell owned : shell.getShells()) {
      if (!owned.isDisposed() && owned.isVisible()) {
        tools.add(owned);
      }
    }
    stack = order.topFirst(tools);
  }

  private static <K> void add(List<Kept<K>> tools, K input, Shell shell) {
    Tool tool = Tool.of(shell);
    if (tool != null) {
      tools.add(new Kept<K>(input, tool));
    }
  }

  /**
   * Places a new window where the old one was and sets the bounds its reopened Hex Viewers open at;
   * call before the tabs and Hex Viewers rebind.
   *
   * @param next the new window, not yet open
   */
  void place(MainWindow next) {
    if (maximized || fullScreen) {
      next.place(normal, null);
      next.shell().setMaximized(maximized);
    } else {
      WindowPlacement.PLATFORM.restore(next.shell(), shell);
    }
    Map<HexInput, Shell> hexShells = new HashMap<HexInput, Shell>();
    for (Kept<HexInput> hex : hexViewers) {
      hexShells.put(hex.input(), hex.tool().shell());
    }
    next.hexViews().reopenAt(hexShells);
  }

  /**
   * Opens the new window with its full screen and tool windows, minimized when the old one was,
   * hides the old window and the windows it owns, stacks the reopened tool windows as the old ones
   * were, and activates the shell that was active: the main window or a tool window. A minimized
   * window activates nothing.
   *
   * @param next the new window, its tabs and Hex Viewers rebound
   */
  void open(MainWindow next) {
    next.hexViews().reopenAt(Map.of());
    next.open();
    if (fullScreen) {
      next.setFullScreen(true);
    }
    reopen(next);
    if (minimized) {
      next.shell().setMinimized(true);
    }
    for (Shell owned : shell.getShells()) {
      owned.setVisible(false);
    }
    shell.setVisible(false);
    restack();
    if (minimized) {
      return;
    }
    if (active == shell) {
      next.shell().setActive();
    } else if (reactivate != null) {
      reactivate.setActive();
    }
  }

  /**
   * Redraws the frames of the new window and the windows it owns; call once the old window is
   * disposed.
   *
   * @param next the new window
   */
  void redrawFrames(MainWindow next) {
    Shell shell = next.shell();
    if (shell.isDisposed()) {
      return;
    }
    WindowPlacement.PLATFORM.redrawFrame(shell);
    for (Shell owned : shell.getShells()) {
      WindowPlacement.PLATFORM.redrawFrame(owned);
    }
  }

  /** Stacks the reopened tool windows in the order of the windows they replace. */
  private void restack() {
    List<Shell> topFirst = new ArrayList<Shell>();
    for (Shell old : stack) {
      Shell next = reopened.get(old);
      if (next != null && !next.isDisposed()) {
        topFirst.add(next);
      }
    }
    WindowPlacement.PLATFORM.restack(topFirst);
    order.raised(topFirst);
  }

  /** Reopens the tool windows at their bounds and keeps the one that was active. */
  private void reopen(MainWindow next) {
    for (HexWindow hex : next.hexViews().windows()) {
      for (Kept<HexInput> kept : hexViewers) {
        if (kept.input() == hex.input()) {
          reopened.put(kept.tool().shell(), hex.shell());
          if (kept.tool().shell() == active) {
            reactivate = hex.shell();
          }
        }
      }
    }
    if (shortcuts != null) {
      next.showKeyboardShortcuts(shortcutsKeymap);
      next.shortcutsWindow().filter().setText(shortcutsFilter);
      restore(shortcuts, next.shortcutsWindow().shell());
    }
    if (log != null) {
      next.showLog(logText);
      restore(log, next.logWindow().shell());
    }
    for (TextTool text : texts) {
      next.showText(text.title(), text.content());
      List<TextWindow> open = next.textWindows();
      if (!open.isEmpty()) {
        restore(text.tool(), open.get(open.size() - 1).shell());
      }
    }
    if (guide != null && next.showGuideAt(guideFile, guideAt)) {
      restore(guide, next.guideWindow().shell());
    }
    for (Kept<Comparison> diff : comparisons) {
      next.showComparison(diff.input());
      List<DiffWindow> open = next.diffWindows();
      if (!open.isEmpty()) {
        restore(diff.tool(), open.get(open.size() - 1).shell());
      }
    }
    for (Kept<ReportInput> report : reports) {
      next.showReplaceReport(report.input());
      List<ReportWindow> open = next.reportWindows();
      if (!open.isEmpty()) {
        restore(report.tool(), open.get(open.size() - 1).shell());
      }
    }
  }

  private void restore(Tool tool, Shell next) {
    if (!next.isDisposed()) {
      WindowPlacement.PLATFORM.restore(next, tool.shell());
      reopened.put(tool.shell(), next);
      if (tool.shell() == active) {
        reactivate = next;
      }
    }
  }
}
