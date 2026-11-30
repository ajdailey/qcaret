package io.github.ajdailey.qcaret.ui.swt.platform;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.MenuTable;
import java.util.List;
import java.util.Set;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Tree;
import org.eclipse.swt.widgets.TreeItem;

/**
 * Menus on win32: icons in the ink of the side pop-up menus show ({@link
 * Win32MenuThemes#shownDark}); a reserved image column; reasons in tool tips.
 */
final class Win32MenuBehavior implements MenuBehavior {
  @Override
  public void decorate(Menu menu, ItemImages images) {
    MenuImageWalk.decorate(menu, images, false);
  }

  @Override
  public <T> T ink(Display display, Ink<T> ink) {
    return ink.fixed(Win32MenuThemes.shownDark(display));
  }

  @Override
  public Image disabledOnDark(Image plain, FadedImage faded) {
    return plain;
  }

  @Override
  public void toolWindowMenus(Shell tool, ToolMenus menus) {}

  @Override
  public void hookAppMenu(Display display, AppMenuActions actions) {}

  @Override
  public Set<CommandId> systemCommands(Display display) {
    return MenuTable.TITLE_BAR_COMMANDS;
  }

  @Override
  public List<MenuItem> applicationMenuItems(Display display) {
    return List.of();
  }

  @Override
  public String label(String label, String reason) {
    return label;
  }

  @Override
  public void showReason(MenuItem item, String label, String reason) {
    item.setToolTipText(reason);
  }

  @Override
  public Point popupLocation(Point top) {
    return top;
  }

  @Override
  public void showMenuRow(Table table) {
    table.showSelection();
  }

  @Override
  public void showMenuRow(Tree tree, TreeItem item) {
    tree.showItem(item);
  }
}
