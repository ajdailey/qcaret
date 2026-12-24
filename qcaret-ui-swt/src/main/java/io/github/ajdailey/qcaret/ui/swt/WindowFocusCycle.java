package io.github.ajdailey.qcaret.ui.swt;

import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Tree;

/**
 * The {@link FocusCycle} of one shell. A move counts from the newest {@link PendingFocus} area when
 * that area is one of the cycle's regions, and from the focus control otherwise. The first region
 * whose area holds the focus is the current one, so a region inside another, such as an editor
 * inside the file tab row, comes first. A tab row takes focus through {@code forceFocus}, because
 * {@code CTabFolder.setFocus} passes it to a child such as the chevron's tool bar.
 */
final class WindowFocusCycle implements FocusCycle {
  private record Region(Control area, Control target, boolean tabRow) {}

  private final Shell shell;
  private final PendingFocus pending;
  private final List<Region> regions = new ArrayList<Region>();

  /**
   * Creates an empty cycle.
   *
   * @param shell the window whose regions it holds
   * @param pending the shell's pending moves, kept across cycles
   */
  WindowFocusCycle(Shell shell, PendingFocus pending) {
    this.shell = shell;
    this.pending = pending;
  }

  @Override
  public void addRegion(Control area, Control target) {
    regions.add(new Region(area, target, false));
  }

  @Override
  public void addTabRow(CTabFolder tabs) {
    regions.add(new Region(tabs, tabs, true));
  }

  @Override
  public boolean move(boolean forward) {
    Control focus = shell.getDisplay().getFocusControl();
    if (focus != null && focus.getShell() != shell) {
      return false;
    }
    int count = regions.size();
    int current = indexOf(pending.newest());
    for (int i = 0; current < 0 && i < count; i++) {
      if (holds(regions.get(i).area(), focus)) {
        current = i;
      }
    }
    int start = current >= 0 ? current : forward ? -1 : count;
    for (int step = 1; step <= count; step++) {
      int index = Math.floorMod(start + (forward ? step : -step), count);
      if (index == current) {
        return false;
      }
      Region region = regions.get(index);
      if (shown(region)) {
        pending.add(region.area());
        if (focus(region)) {
          return true;
        }
        pending.drop(region.area());
      }
    }
    return false;
  }

  private int indexOf(Control area) {
    for (int i = 0; area != null && i < regions.size(); i++) {
      if (regions.get(i).area() == area) {
        return i;
      }
    }
    return -1;
  }

  /**
   * Returns whether a control is an area or inside it.
   *
   * @param area a region's area, or null
   * @param focus the control, or null
   * @return true when {@code focus} or one of its parents in the same shell is {@code area}
   */
  static boolean holds(Control area, Control focus) {
    if (area == null || area.isDisposed()) {
      return false;
    }
    for (Control control = focus; control != null; control = control.getParent()) {
      if (control == area) {
        return true;
      }
      if (control instanceof Shell) {
        return false;
      }
    }
    return false;
  }

  private static boolean shown(Region region) {
    Control target = region.target();
    if (target == null || target.isDisposed() || !target.isVisible() || !target.isEnabled()) {
      return false;
    }
    // A SashForm hides a pane behind a maximized one by giving it zero size, not by hiding it.
    for (Control control = target; !(control instanceof Shell); control = control.getParent()) {
      Point size = control.getSize();
      if (size.x <= 0 || size.y <= 0) {
        return false;
      }
    }
    return !region.tabRow() || ((CTabFolder) target).getItemCount() > 0;
  }

  private static boolean focus(Region region) {
    if (region.tabRow()) {
      return region.target().forceFocus();
    }
    if (!region.target().setFocus()) {
      return false;
    }
    selectFirstRow(region.target());
    return true;
  }

  /** Selects a table's or tree's first row when it has rows and none is selected. */
  private static void selectFirstRow(Control target) {
    if (target instanceof Table table
        && table.getItemCount() > 0
        && table.getSelectionCount() == 0) {
      table.setSelection(0);
    } else if (target instanceof Tree tree
        && tree.getItemCount() > 0
        && tree.getSelectionCount() == 0) {
      tree.setSelection(tree.getItem(0));
    }
  }
}
