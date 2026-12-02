package io.github.ajdailey.qcaret.ui.swt.platform;

import org.eclipse.swt.accessibility.AccessibleListener;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.widgets.Control;

/**
 * Labels and structure a screen reader reads, one implementation per platform from {@link
 * PlatformTraits#accessibleLabels}. On cocoa ({@link CocoaAccessibleLabels}) the description
 * listener answers the accessible description, and a control without a role of its own reports the
 * group role: VoiceOver reads a {@code Canvas} without a role as {@code SWTComposite} with a blank
 * description and does not read the accessible name. Elsewhere ({@link NativeAccessibleLabels})
 * nothing is added. Call on the UI thread.
 */
public interface AccessibleLabels {
  /** The running platform's labels. */
  AccessibleLabels PLATFORM = PlatformTraits.PLATFORM.accessibleLabels();

  /**
   * Describes a control that has no role of its own, such as a {@code Canvas}.
   *
   * @param control the control
   * @param description answers the accessible description
   */
  void describe(Control control, AccessibleListener description);

  /**
   * Describes a control that reports its own role and must keep it: each view's {@code StyledText}
   * (text), the Markdown preview's text, the find fields and their history arrows, the Outline
   * tree, and the tab strip's New, tab list and Close buttons (push button).
   *
   * @param control the control
   * @param description answers the accessible description
   */
  void describeKeepingRole(Control control, AccessibleListener description);

  /**
   * Makes a screen reader's show-menu action open a control's context menu as a keyboard request
   * through {@link KeyboardMenu#open}. On cocoa an accessible action answers {@code AXShowMenu}
   * (VoiceOver's VO+Shift+M). SWT lists its own {@code AXShowMenu} for the control too, which opens
   * nothing for the Basic preview's {@code setMenu}-only text and opens the Search Results table's
   * menu on some calls only. Elsewhere nothing is added.
   *
   * @param control the control
   */
  void openMenuOnAction(Control control);

  /**
   * Makes a screen reader's show-menu action on a tab select that tab, keeping the keyboard focus
   * on the folder, and open its menu below it, and the action on the folder open the selected tab's
   * menu, both through {@link KeyboardMenu#open}. On cocoa SWT's action event carries no child id,
   * so each tab gets an element of its own ({@link CocoaTabElements}) in the folder's {@code
   * AXChildren} and hit test; the folder takes {@link #openMenuOnAction}. Elsewhere nothing is
   * added.
   *
   * @param folder the folder
   */
  void openTabMenuOnAction(CTabFolder folder);

  /**
   * Lists a tab folder's visible child controls among its accessible children, after the tabs. On
   * cocoa the content's elements report the folder as their parent, but SWT's {@code CTabFolder}
   * lists only its tabs, so a top-down walk or VoiceOver navigation reaches no pane. A tab's
   * control takes the group role and the tab's text as its name and description, as VoiceOver reads
   * a listed composite without a role as {@code SWTComposite}. Elsewhere nothing is added.
   *
   * @param folder the folder
   */
  void listChildControls(CTabFolder folder);
}
