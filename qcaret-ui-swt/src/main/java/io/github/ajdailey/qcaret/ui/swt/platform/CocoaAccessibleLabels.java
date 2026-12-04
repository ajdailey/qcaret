package io.github.ajdailey.qcaret.ui.swt.platform;

import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.util.ArrayList;
import java.util.List;
import org.eclipse.swt.accessibility.ACC;
import org.eclipse.swt.accessibility.AccessibleActionAdapter;
import org.eclipse.swt.accessibility.AccessibleActionEvent;
import org.eclipse.swt.accessibility.AccessibleActionListener;
import org.eclipse.swt.accessibility.AccessibleAdapter;
import org.eclipse.swt.accessibility.AccessibleControlAdapter;
import org.eclipse.swt.accessibility.AccessibleControlEvent;
import org.eclipse.swt.accessibility.AccessibleControlListener;
import org.eclipse.swt.accessibility.AccessibleEvent;
import org.eclipse.swt.accessibility.AccessibleListener;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.widgets.Control;

/**
 * Labels on cocoa: the description listener is added; a control without a role is a group; an
 * {@code AXShowMenu} action opens a control's menu, a tab's opens that tab's; a tab folder lists
 * its visible controls after its tabs, each tab's control as a group named by the tab.
 */
final class CocoaAccessibleLabels implements AccessibleLabels {
  /** Reports {@link ACC#ROLE_GROUP} for the control itself. */
  static final AccessibleControlListener GROUP_ROLE =
      new AccessibleControlAdapter() {
        @Override
        public void getRole(AccessibleControlEvent event) {
          if (event.childID == ACC.CHILDID_SELF) {
            event.detail = ACC.ROLE_GROUP;
          }
        }
      };

  /** The cocoa name of the show-menu action, {@code NSAccessibilityShowMenuAction}. */
  static final String SHOW_MENU = "AXShowMenu";

  /**
   * Added once to a folder's child count. SWT's {@code AXTabs} answer passes the count on to {@code
   * getChildren}, and its {@code AXChildren} answer replaces it with 0 or {@link ACC#VISIBLE}, so
   * the mark keeps the controls and {@link CocoaTabElements} out of {@code AXTabs}.
   */
  static final int TABS_MARK = 1 << 20;

  /** Widget data key set on a tab's control once {@link #childControls} labels it. */
  private static final String GROUP_KEY = "qcaret.tabGroup";

  @Override
  public void describe(Control control, AccessibleListener description) {
    control.getAccessible().addAccessibleListener(description);
    control.getAccessible().addAccessibleControlListener(GROUP_ROLE);
  }

  @Override
  public void describeKeepingRole(Control control, AccessibleListener description) {
    control.getAccessible().addAccessibleListener(description);
  }

  @Override
  public void openMenuOnAction(Control control) {
    control.getAccessible().addAccessibleActionListener(showMenu(control));
  }

  @Override
  public void openTabMenuOnAction(CTabFolder folder) {
    openMenuOnAction(folder);
    folder.getAccessible().addAccessibleControlListener(new CocoaTabElements(folder));
  }

  @Override
  public void listChildControls(CTabFolder folder) {
    folder.getAccessible().addAccessibleControlListener(childControls(folder));
  }

  /**
   * Returns a listener answering {@link #SHOW_MENU} as the control's only action, which opens its
   * menu through {@link KeyboardMenu#open}.
   */
  static AccessibleActionListener showMenu(final Control control) {
    return new AccessibleActionAdapter() {
      @Override
      public void getActionCount(AccessibleActionEvent event) {
        event.count = 1;
      }

      @Override
      public void getName(AccessibleActionEvent event) {
        if (event.index == 0) {
          event.result = SHOW_MENU;
        }
      }

      @Override
      public void getDescription(AccessibleActionEvent event) {
        if (event.index == 0) {
          event.result = UiText.ACCESSIBLE_SHOW_MENU.text();
        }
      }

      @Override
      public void doAction(AccessibleActionEvent event) {
        if (event.index == 0 && !control.isDisposed()) {
          KeyboardMenu.open(control);
          event.result = ACC.OK;
        }
      }
    };
  }

  /**
   * Returns a listener appending a folder's visible child controls to its accessible children,
   * after the tabs, and leaving them out of {@code AXTabs}. A control that is a tab's control gets
   * the group role and {@link #tabName} on its first listing.
   */
  static AccessibleControlListener childControls(final CTabFolder folder) {
    return new AccessibleControlAdapter() {
      @Override
      public void getChildCount(AccessibleControlEvent event) {
        if (event.childID == ACC.CHILDID_SELF && event.detail >= 0 && event.detail < TABS_MARK) {
          event.detail += TABS_MARK;
        }
      }

      @Override
      public void getChildren(AccessibleControlEvent event) {
        if (event.childID != ACC.CHILDID_SELF || event.detail >= TABS_MARK || folder.isDisposed()) {
          return;
        }
        List<Object> children = new ArrayList<Object>();
        if (event.children != null) {
          for (Object child : event.children) {
            children.add(child);
          }
        }
        for (Control child : folder.getChildren()) {
          if (child.getVisible()) {
            if (child.getData(GROUP_KEY) == null && tabOf(folder, child) != null) {
              child.setData(GROUP_KEY, Boolean.TRUE);
              child.getAccessible().addAccessibleListener(tabName(folder, child));
              child.getAccessible().addAccessibleControlListener(GROUP_ROLE);
            }
            children.add(child.getAccessible());
          }
        }
        event.children = children.toArray();
      }
    };
  }

  /**
   * Returns a listener answering a tab's control's accessible name and description with the tab's
   * text through {@link Mnemonics#plain}, or nothing once no tab holds the control.
   */
  static AccessibleListener tabName(final CTabFolder folder, final Control control) {
    return new AccessibleAdapter() {
      @Override
      public void getName(AccessibleEvent event) {
        answer(event);
      }

      @Override
      public void getDescription(AccessibleEvent event) {
        answer(event);
      }

      private void answer(AccessibleEvent event) {
        CTabItem item = event.childID == ACC.CHILDID_SELF ? tabOf(folder, control) : null;
        if (item != null) {
          event.result = Mnemonics.plain(item.getText());
        }
      }
    };
  }

  private static CTabItem tabOf(CTabFolder folder, Control control) {
    if (folder.isDisposed()) {
      return null;
    }
    for (CTabItem item : folder.getItems()) {
      if (item.getControl() == control) {
        return item;
      }
    }
    return null;
  }
}
