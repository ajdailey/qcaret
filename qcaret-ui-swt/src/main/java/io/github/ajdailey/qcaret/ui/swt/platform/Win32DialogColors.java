package io.github.ajdailey.qcaret.ui.swt.platform;

import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Link;
import org.eclipse.swt.widgets.List;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.ProgressBar;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Slider;
import org.eclipse.swt.widgets.Spinner;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.Tree;

/**
 * win32: under the dark native setting SWT draws a dialog's title bar, push buttons and read-only
 * combos dark and every other surface light. {@link #apply} gives the dialog body the title bar's
 * color, forced onto its children so push button corners match, and sets each control's colors:
 * fields, lists, tables and trees the field colors, read-only combos the push button face, since a
 * forced background otherwise draws their native text dark on dark. Push buttons keep their native
 * faces, a disabled one's label drawn gray ({@link Win32DisabledButton}), a {@link ProgressBar} its
 * bar color, and a control with {@link ChromeColors#PALETTE_COLORED} the palette. A {@link Slider}
 * takes no colors, and its parent takes {@link SWT#INHERIT_DEFAULT}: SWT fills a slider's track
 * with any background it has or inherits, the dialog body {@code #202020} under the forced mode,
 * where the native dark track draws {@code #171717}. Controls created after the shell shows take
 * their colors from {@link SWT#Skin}. Under the light native setting nothing changes.
 *
 * <p>Native grid lines and header dividers draw {@code #f0f0f0}, so {@link #gridLines} hides the
 * lines and {@link Win32GridLines} draws {@link #GRID} rules, and {@link #headerLines} sets the
 * dividers, those of the main windows included, to {@link #GRID} through {@link Win32HeaderLines}.
 *
 * <p>At a live switch {@link #switched} brings each open dialog to the new side: a dialog
 * registered through {@link #replaceOnSwitch} is replaced, any other recolored in place. Grid
 * lines, the unfocused selection and the empty-field hint read whether the dialog is colored at
 * each paint.
 *
 * <p>A single-line {@link Text}'s hint draws {@code #6d6d6d} when read-only (SWT draws it in {@code
 * COLOR_GRAYTEXT}) and {@code #575757} when editable, 2.74:1 and 1.96:1 on {@link #FIELD} (measured
 * on {@code windows-2025}); {@link Win32EmptyField} draws it in {@link #HINT} over that. Confined
 * to the UI thread.
 */
final class Win32DialogColors implements DialogColors {
  static final Win32DialogColors INSTANCE = new Win32DialogColors();

  /** Dialog body: the dark title bar's color, measured on {@code windows-2025}. */
  static final Color WINDOW = new Color(0x20, 0x20, 0x20);

  /** Read-only combos: the dark push button face, measured. */
  static final Color FACE = new Color(0x33, 0x33, 0x33);

  /** Text fields, lists, tables, trees and table headers. */
  static final Color FIELD = new Color(0x2b, 0x2b, 0x2b);

  /** Text on every surface. */
  static final Color TEXT = new Color(0xff, 0xff, 0xff);

  /**
   * Table grid lines and header dividers: 1.37:1 on {@link #FIELD}; native lines on a light table
   * are 1.14:1.
   */
  static final Color GRID = new Color(0x40, 0x40, 0x40);

  /** Hint text of an empty single-line field: 5.0 contrast on {@link #FIELD}. */
  static final Color HINT = new Color(0x9a, 0x9a, 0x9a);

  private static final Win32EmptyField.Ink DIALOG_INK =
      new Win32EmptyField.Ink() {
        @Override
        public Color hint(Text text) {
          return INSTANCE.colored(text) ? HINT : null;
        }
      };

  /** Table data key: set on a table {@link #gridLines} showed lines on. */
  private static final String GRID_LINES = Win32DialogColors.class.getName() + ".gridLines";

  /** Table data key: set once {@link Win32GridLines} draws the table's rules. */
  private static final String RULES = Win32DialogColors.class.getName() + ".rules";

  /** Shell data key on a colored dialog. */
  private static final String COLORED = Win32DialogColors.class.getName() + ".colored";

  /** Shell data key on every shell {@link #apply} ran on, colored or not. */
  private static final String DIALOG = Win32DialogColors.class.getName() + ".dialog";

  /** Shell data key: the replacement {@link #replaceOnSwitch} registered. */
  private static final String REPLACE = Win32DialogColors.class.getName() + ".replace";

  /** Display data key once the {@link SWT#Skin} listener is installed. */
  private static final String SKIN = Win32DialogColors.class.getName() + ".skin";

  private Win32DialogColors() {}

  @Override
  public void apply(Shell shell) {
    Display display = shell.getDisplay();
    shell.setData(DIALOG, Boolean.TRUE);
    headerLines(display);
    skin(display);
    shell.addListener(
        SWT.Show,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (event.widget == shell && INSTANCE.colored(shell)) {
              walk(shell);
            }
          }
        });
    if (DialogColors.nativeDark(display)) {
      color(shell, true);
    }
  }

  /** Sets or clears a dialog shell's own colors and its {@link #COLORED} mark. */
  private static void color(Shell shell, boolean dark) {
    shell.setData(COLORED, dark ? Boolean.TRUE : null);
    shell.setBackgroundMode(dark ? SWT.INHERIT_FORCE : SWT.INHERIT_NONE);
    shell.setBackground(dark ? WINDOW : null);
    shell.setForeground(dark ? TEXT : null);
  }

  /** Installs the {@link SWT#Skin} listener that colors a colored dialog's new controls, once. */
  private static void skin(Display display) {
    if (display.getData(SKIN) == null) {
      display.setData(SKIN, Boolean.TRUE);
      display.addListener(
          SWT.Skin,
          new Listener() {
            @Override
            public void handleEvent(Event event) {
              if (event.widget instanceof Control control
                  && !(control instanceof Shell)
                  && !control.isDisposed()
                  && INSTANCE.colored(control)) {
                style(control);
              }
            }
          });
    }
  }

  /**
   * Sets the header divider color: {@link #GRID} under the dark native setting, and under the light
   * one while a colored dialog or a main window {@link Win32ChromeColors} colors dark is open,
   * since their tables have header colors, which make SWT draw the dividers; else the native color.
   *
   * @param display the Display
   */
  static void headerLines(Display display) {
    if (DialogColors.nativeDark(display)) {
      Win32HeaderLines.set(display, GRID);
      return;
    }
    for (Shell open : display.getShells()) {
      if (!open.isDisposed()
          && (open.getData(COLORED) != null || open.getData(Win32ChromeColors.DARK) != null)) {
        Win32HeaderLines.set(display, GRID);
        return;
      }
    }
    Win32HeaderLines.set(display, null);
  }

  @Override
  public boolean colored(Control control) {
    return control.getShell().getData(COLORED) != null;
  }

  /**
   * Reports whether a control sits in a dialog or tool window shell: one {@link #apply} ran on.
   *
   * @param control the control
   * @return false for a control of a main window
   */
  boolean dialog(Control control) {
    return control.getShell().getData(DIALOG) != null;
  }

  @Override
  public void gridLines(Table table) {
    table.setData(GRID_LINES, Boolean.TRUE);
    if (colored(table)) {
      drawRules(table);
    } else {
      table.setLinesVisible(true);
    }
  }

  /**
   * Hides a table's native grid lines and draws {@link #GRID} rules while its dialog is colored.
   */
  private static void drawRules(final Table table) {
    table.setLinesVisible(false);
    if (table.getData(RULES) == null) {
      table.setData(RULES, Boolean.TRUE);
      Win32GridLines.draw(table, GRID, coloredNow(table));
    }
  }

  /** Returns a supplier that reads whether a control's dialog is colored now. */
  private static BooleanSupplier coloredNow(final Control control) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return !control.isDisposed() && INSTANCE.colored(control);
      }
    };
  }

  @Override
  public void replaceOnSwitch(Shell dialog, Runnable replace) {
    dialog.setData(REPLACE, replace);
  }

  /**
   * Brings each open dialog colored for the other side than the native setting to the new side:
   * runs its replacement where one is registered, else recolors it in place ({@link #restyle}).
   * Call after the setting changes at a live switch.
   *
   * @param display the Display
   */
  void switched(Display display) {
    boolean dark = DialogColors.nativeDark(display);
    for (Shell shell : display.getShells()) {
      if (shell.isDisposed() || !dialog(shell) || (shell.getData(COLORED) != null) == dark) {
        continue;
      }
      if (shell.getData(REPLACE) instanceof Runnable replace) {
        replace.run();
      } else {
        restyle(shell, dark);
      }
    }
    headerLines(display);
  }

  /**
   * Recolors an open dialog for a side as {@link #apply} and {@link #style} color one created
   * there: the shell's colors, each control's colors ({@link #style} or {@link #unstyle}) and
   * native theme ({@link Win32FieldTheme#follow}). What the dialog holds stays.
   */
  private static void restyle(Shell shell, boolean dark) {
    color(shell, dark);
    restyleChildren(shell, dark);
  }

  private static void restyleChildren(Control control, boolean dark) {
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        if (!(child instanceof Shell)) {
          Win32FieldTheme.follow(child, dark);
          if (dark) {
            style(child);
          } else {
            unstyle(child);
          }
          restyleChildren(child, dark);
        }
      }
    }
  }

  @Override
  public Color background(Shell owner) {
    return DialogColors.nativeDark(owner.getDisplay()) ? WINDOW : owner.getBackground();
  }

  private static void walk(Control control) {
    if (control instanceof Composite composite) {
      for (Control child : composite.getChildren()) {
        if (!(child instanceof Shell)) {
          style(child);
          walk(child);
        }
      }
    }
  }

  /**
   * Gives one control its dialog colors.
   *
   * @param control a control of a colored dialog
   */
  static void style(Control control) {
    if (control.getData(ChromeColors.PALETTE_COLORED) != null) {
      return;
    }
    if (control instanceof Slider) {
      control.getParent().setBackgroundMode(SWT.INHERIT_DEFAULT);
      return;
    }
    if (control instanceof Button button && (button.getStyle() & SWT.PUSH) != 0) {
      Win32DisabledButton.draw(button, coloredNow(button));
      return;
    }
    if (control instanceof Combo combo && (combo.getStyle() & SWT.READ_ONLY) != 0) {
      control.setBackground(FACE);
    } else if (control instanceof Text
        || control instanceof Combo
        || control instanceof List
        || control instanceof Table
        || control instanceof Tree
        || control instanceof Spinner
        || control instanceof StyledText) {
      control.setBackground(FIELD);
    } else {
      control.setBackground(WINDOW);
    }
    if (!(control instanceof ProgressBar)) {
      control.setForeground(TEXT);
    }
    if (control instanceof Text text) {
      Win32EmptyField.draw(text, DIALOG_INK);
    }
    if (control instanceof Table || control instanceof Tree) {
      Win32FieldTheme.created(control, true);
      Win32UnfocusedSelection.draw((Composite) control, coloredNow(control));
    }
    if (control instanceof Table table) {
      table.setHeaderBackground(FIELD);
      table.setHeaderForeground(TEXT);
      Win32HeaderText.follow(table, true);
      if (table.getData(GRID_LINES) != null) {
        drawRules(table);
      }
    }
    if (control instanceof Link link) {
      RGB theme = link.getDisplay().getSystemColor(SWT.COLOR_LINK_FOREGROUND).getRGB();
      link.setLinkForeground(new Color(Contrast.readable(theme, WINDOW.getRGB())));
    }
  }

  /**
   * Gives one control of a dialog recolored for light the colors of one created there: native
   * colors, native grid lines, and system colors in the header of a tree created dark, whose header
   * window keeps the dark theme.
   *
   * @param control a control of a dialog not colored
   */
  static void unstyle(Control control) {
    if (control.getData(ChromeColors.PALETTE_COLORED) != null || control instanceof Slider) {
      return;
    }
    if (control instanceof Button button && (button.getStyle() & SWT.PUSH) != 0) {
      return;
    }
    control.setBackground(null);
    if (!(control instanceof ProgressBar)) {
      control.setForeground(null);
    }
    if (control instanceof Table table) {
      table.setHeaderBackground(null);
      table.setHeaderForeground(null);
      Win32HeaderText.follow(table, false);
      if (table.getData(GRID_LINES) != null) {
        table.setLinesVisible(true);
      }
    }
    if (control instanceof Tree tree && Win32FieldTheme.createdDark(tree, false)) {
      Display display = tree.getDisplay();
      tree.setHeaderBackground(display.getSystemColor(SWT.COLOR_WIDGET_BACKGROUND));
      tree.setHeaderForeground(display.getSystemColor(SWT.COLOR_WIDGET_FOREGROUND));
    }
    if (control instanceof Link link) {
      link.setLinkForeground(null);
    }
  }
}
