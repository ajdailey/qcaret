package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.EncodingChoices;
import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;

/**
 * One of the Encoding menu's cascades, Reopen with Encoding or Save with Encoding: {@link
 * EncodingChoices#commonCharsets()}, then an Other cascade, disabled and empty until {@link #fill}
 * completes. Reopen with Encoding starts with Automatic Detection and its charsets are push items;
 * Save with Encoding's are radio items that run on selection only.
 */
final class EncodingCascade {
  /** Items {@link #fill} adds to Other per UI turn: 23 to 34 ms on GTK 4, measured. */
  static final int SLICE = 5;

  private final MainMenuBar bar;
  private final Shell shell;
  private final ApplicationController controller;
  private final boolean reopens;
  private final SwtUiDispatcher ui;
  private final Map<String, MenuItem> byName = new HashMap<String, MenuItem>();
  private final List<MenuItem> radios = new ArrayList<MenuItem>();
  private MenuItem holder;
  private MenuItem other;
  private boolean filling;
  private String checked = "";

  EncodingCascade(MainMenuBar bar, Shell shell, ApplicationController controller, boolean reopens) {
    this.bar = bar;
    this.shell = shell;
    this.controller = controller;
    this.reopens = reopens;
    this.ui = new SwtUiDispatcher(shell.getDisplay());
  }

  /** Adds the cascade to a menu, with the common charsets and an empty, disabled Other. */
  void build(Menu menu, UiText label) {
    byName.clear();
    radios.clear();
    filling = false;
    holder = new MenuItem(menu, SWT.CASCADE);
    holder.setText(label.text());
    Menu cascade = new Menu(shell, SWT.DROP_DOWN);
    holder.setMenu(cascade);
    if (reopens) {
      MenuItem automatic = new MenuItem(cascade, SWT.PUSH);
      automatic.setText(UiText.MENU_ENCODING_AUTO.text());
      automatic.addListener(
          SWT.Selection,
          new Listener() {
            @Override
            public void handleEvent(Event event) {
              controller.reopenWithDetection();
            }
          });
      new MenuItem(cascade, SWT.SEPARATOR);
    }
    for (Charset charset : EncodingChoices.commonCharsets()) {
      item(cascade, charset);
    }
    new MenuItem(cascade, SWT.SEPARATOR);
    other = new MenuItem(cascade, SWT.CASCADE);
    other.setText(UiText.MENU_ENCODING_OTHER.text());
    other.setEnabled(false);
    other.setMenu(new Menu(shell, SWT.DROP_DOWN));
  }

  /**
   * Fills Other with the charsets not listed above it, in order, {@link #SLICE} items per posted
   * task so no UI turn blocks, then enables it. Runs once per build; a later build or a disposed
   * Other stops the fill.
   */
  void fill(EncodingChoices choices) {
    if (filling || other == null || other.isDisposed()) {
      return;
    }
    filling = true;
    List<Charset> pending = new ArrayList<Charset>();
    for (Charset charset : choices.other()) {
      if (!byName.containsKey(charset.name())) {
        pending.add(charset);
      }
    }
    ui.asyncExec(new Slice(other, pending));
  }

  /** Adds the next {@link #SLICE} charsets to Other and posts itself for the rest. */
  private final class Slice implements Runnable {
    private final MenuItem target;
    private final List<Charset> pending;
    private int next;

    Slice(MenuItem target, List<Charset> pending) {
      this.target = target;
      this.pending = pending;
    }

    @Override
    public void run() {
      if (target != other || target.isDisposed() || target.getMenu().isDisposed()) {
        return;
      }
      Menu menu = target.getMenu();
      int end = Math.min(next + SLICE, pending.size());
      while (next < end) {
        item(menu, pending.get(next));
        next++;
      }
      if (next < pending.size()) {
        ui.asyncExec(this);
      } else {
        target.setEnabled(true);
      }
    }
  }

  private void item(Menu menu, final Charset charset) {
    MenuItem item = new MenuItem(menu, reopens ? SWT.PUSH : SWT.RADIO);
    item.setText(Mnemonics.literal(charset.name()));
    item.addListener(
        SWT.Selection,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (reopens) {
              controller.reopenWithEncoding(charset);
            } else if (((MenuItem) event.widget).getSelection()) {
              controller.saveWithEncoding(charset);
            }
          }
        });
    byName.put(charset.name(), item);
    if (!reopens) {
      radios.add(item);
      item.setSelection(charset.name().equals(checked));
    }
  }

  /** Enables the cascade and, for Save with Encoding, checks the next save's charset. */
  void sync(boolean enabled, String checked) {
    if (holder == null || holder.isDisposed()) {
      return;
    }
    bar.setEnabled(holder, enabled);
    this.checked = checked;
    for (MenuItem item : radios) {
      if (!item.isDisposed()) {
        boolean selected = item == byName.get(checked);
        if (item.getSelection() != selected) {
          item.setSelection(selected);
        }
      }
    }
  }

  /** Returns the cascade's item in the Encoding menu, or null before {@link #build}. */
  MenuItem holder() {
    return holder;
  }

  /** Returns the Other cascade's item, or null before {@link #build}. */
  MenuItem other() {
    return other;
  }
}
