package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.editor.Bookmarks;
import io.github.ajdailey.qcaret.app.editor.DisplayProjection;
import io.github.ajdailey.qcaret.app.editor.LineChanges;
import io.github.ajdailey.qcaret.app.editor.OverviewMarks;
import io.github.ajdailey.qcaret.app.editor.TokenSource;
import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.EditorInput;
import io.github.ajdailey.qcaret.app.view.EditorView;
import io.github.ajdailey.qcaret.app.view.HexMode;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewInput;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewView;
import io.github.ajdailey.qcaret.app.view.MarkdownViewMode;
import io.github.ajdailey.qcaret.app.view.TabInput;
import io.github.ajdailey.qcaret.app.view.TabView;
import io.github.ajdailey.qcaret.app.view.ViewLayout;
import io.github.ajdailey.qcaret.core.document.SelectionListener;
import io.github.ajdailey.qcaret.core.document.SelectionModel;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.markdown.MarkdownPane;
import io.github.ajdailey.qcaret.ui.swt.platform.AccessibleName;
import io.github.ajdailey.qcaret.ui.swt.platform.KeyBehavior;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;

/**
 * One document tab of a {@link TabStrip}: its item, which a move recreates, and one or two editor
 * views in a {@link SashForm}, one above the other or side by side. The item's control is the
 * frame, a horizontal sash holding the editors' sash and, for a Markdown tab, the {@link
 * PreviewSlot}'s pane, and the {@link HexSlot}'s pane once the tab showed its bytes. The view
 * focused last is the tab's focused view. The frame keeps it when it hides, since a tab switch can
 * focus the frame's first view before a tab click's {@link #focusShown} runs (cocoa). Each view's
 * {@code StyledText} takes its {@link ViewNames} name as its {@link AccessibleName}. Created and
 * used on the UI thread.
 */
final class EditorTab implements TabView, SelectionListener {
  final SashForm frame;
  final SashForm sash;
  PreviewSlot preview;
  HexSlot hex;
  final List<EditorPane> panes = new ArrayList<EditorPane>(2);
  final List<View> views = new ArrayList<View>(2);
  final List<SelectionModel> models = new ArrayList<SelectionModel>(2);
  final TabInput input;
  EditorPane pane;
  private EditorPane resume;
  String title = "";
  String toolTip = "";
  CTabItem item;
  private final TabStrip strip;
  private final TabStrip.Host host;
  private Palette pending;

  /** A view as its controller sees it; focusing it makes it the tab's focused view. */
  private final class View implements EditorView {
    final EditorPane editor;
    private boolean held;

    View(EditorPane editor) {
      this.editor = editor;
    }

    @Override
    public void showCaret() {
      editor.showCaret();
    }

    @Override
    public int topRow() {
      return editor.topRow();
    }

    @Override
    public void scrollToRow(int row) {
      editor.scrollToRow(row);
    }

    @Override
    public void focus() {
      pane = editor;
      focusView(editor);
    }

    @Override
    public void showMatches(int[] ranges) {
      editor.showMatches(ranges);
    }

    @Override
    public ViewLayout layout() {
      return editor.layout();
    }

    @Override
    public void setTabWidth(int columns) {
      editor.setTabWidth(columns);
    }

    @Override
    public void setColumnMode(boolean on) {
      editor.setColumnMode(on);
    }

    @Override
    public void setSyntax(TokenSource tokens) {
      editor.setSyntax(tokens);
    }

    @Override
    public void redrawHighlights() {
      editor.redrawHighlights();
    }

    @Override
    public void showBrackets(int[] ranges) {
      editor.showBrackets(ranges);
    }

    @Override
    public void showOccurrences(int[] ranges) {
      editor.showOccurrences(ranges);
    }

    @Override
    public void setBookmarks(Bookmarks bookmarks) {
      editor.setBookmarks(bookmarks);
    }

    @Override
    public void setMarks(boolean whitespace, boolean lineEndings) {
      editor.setMarks(whitespace, lineEndings);
    }

    @Override
    public void setBusy(boolean busy) {
      editor.setBusy(busy);
    }

    @Override
    public void showCompletions(List<String> words, int selected) {
      editor.showCompletions(words, selected);
    }

    @Override
    public void showOverview(OverviewMarks marks) {
      editor.showOverview(marks);
    }

    @Override
    public void setOverviewShown(boolean shown) {
      editor.setOverviewShown(shown);
    }

    @Override
    public void showLineChanges(LineChanges changes) {
      editor.showLineChanges(changes);
    }

    @Override
    public void showErrorMark(int start, int end) {
      editor.showErrorMark(start, end);
    }

    @Override
    public void afterPaint(int timeoutMillis, Runnable task) {
      editor.afterPaint(timeoutMillis, task);
    }

    @Override
    public void holdRedraw(boolean held) {
      editor.holdRedraw(held);
      if (held != this.held) {
        this.held = held;
        host.holdStatus(held);
      }
    }
  }

  /**
   * Creates the tab's item at an index.
   *
   * @param strip the strip holding the tab
   * @param host the window around the strip
   * @param frame the tab's control
   * @param sash the editors' sash, the frame's first child
   * @param input the tab's controller
   * @param index the index
   */
  EditorTab(
      TabStrip strip,
      TabStrip.Host host,
      SashForm frame,
      SashForm sash,
      TabInput input,
      int index) {
    this.strip = strip;
    this.host = host;
    this.frame = frame;
    this.sash = sash;
    frame.setMaximizedControl(sash);
    this.input = input;
    this.item = strip.newItem(this, index);
    frame.addListener(
        SWT.Show,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (pending != null) {
              Palette next = pending;
              pending = null;
              for (EditorPane each : panes) {
                each.setPalette(next);
              }
            }
          }
        });
    frame.addListener(
        SWT.Hide,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            resume = pane;
          }
        });
  }

  /**
   * Gives the tab's editors a palette: at once while the tab is the selected one, else when it is
   * next selected ({@code SWT.Show} on the frame, before it paints) or {@link #applyPending} runs.
   * {@code StyledText} resets its line cache on each color change, O(lines) per color, so a hidden
   * tab's recolor would only lengthen the turn. While {@link WindowViews#replacing} reports the
   * window, the selected tab waits too, so a window a rebuild replaces recolors no tab.
   *
   * @param next the palette
   */
  void setPalette(Palette next) {
    if (frame.getVisible() && !WindowViews.replacing(frame.getShell())) {
      pending = null;
      for (EditorPane each : panes) {
        each.setPalette(next);
      }
    } else {
      pending = next;
    }
  }

  /** Gives the selected tab's editors the palette {@link #setPalette} kept back. */
  void applyPending() {
    if (pending != null && frame.getVisible()) {
      setPalette(pending);
    }
  }

  /** Adds a view; its focus selects it as the tab's focused view. */
  EditorPane add(
      DisplayProjection projection, SelectionModel selections, final EditorInput editor) {
    final EditorPane added = host.newPane(sash, projection, selections, editor);
    AccessibleName.attachKeepingRole(added.text(), title);
    added
        .text()
        .addListener(
            SWT.MenuDetect,
            new Listener() {
              @Override
              public void handleEvent(Event event) {
                event.doit = false;
                pane = added;
                host.showEditorMenu(added, editor, event);
              }
            });
    KeyBehavior.PLATFORM.hookMenuKey(added.text());
    added
        .text()
        .addListener(
            SWT.FocusIn,
            new Listener() {
              @Override
              public void handleEvent(Event event) {
                if (pane != added && panes.contains(added)) {
                  pane = added;
                  input.viewFocused(editor);
                }
              }
            });
    panes.add(added);
    ViewNames.apply(panes, title, sideBySide());
    views.add(new View(added));
    models.add(selections);
    selections.addListener(this);
    if (pane == null) {
      pane = added;
    }
    return added;
  }

  @Override
  public void selectionsChanged(SelectionModel model) {
    if (!item.isDisposed() && strip.folder().getSelection() == item) {
      host.scheduleStatus();
    }
  }

  @Override
  public void setTitle(String value, String tip) {
    title = value;
    toolTip = tip;
    ViewNames.apply(panes, value, sideBySide());
    if (!item.isDisposed()) {
      item.setText(Mnemonics.literal(value));
      item.setToolTipText(Mnemonics.literal(tip));
    }
  }

  @Override
  public void select() {
    if (!item.isDisposed()) {
      // Showing the tab can move the toolkit's focus to its first view, which a split tab built
      // hidden never focused.
      EditorPane focused = pane;
      strip.folder().setSelection(item);
      focusView(focused);
      input.activated();
    }
  }

  @Override
  public void showCaret() {
    pane.showCaret();
  }

  @Override
  public void close() {
    for (SelectionModel model : models) {
      model.removeListener(this);
    }
    if (!item.isDisposed()) {
      strip.removeItem(item);
    }
    for (EditorPane p : panes) {
      p.release();
    }
    strip.disposeLater(frame);
    CTabItem next = strip.folder().getSelection();
    if (next != null && next.getData() instanceof EditorTab shown) {
      host.viewFocus().focus(shown.pane.text());
    }
  }

  @Override
  public MarkdownPreviewView markdownView(final MarkdownPreviewInput markdown) {
    preview =
        new PreviewSlot(
            frame,
            sash,
            markdown,
            new Function<MarkdownPreviewInput, MarkdownPane>() {
              @Override
              public MarkdownPane apply(MarkdownPreviewInput input) {
                return host.newPreview(frame, input);
              }
            },
            new Runnable() {
              @Override
              public void run() {
                host.viewFocus().cancel();
                pane.focus();
              }
            },
            new Function<Runnable, BrowserPane>() {
              @Override
              public BrowserPane apply(Runnable failure) {
                return host.newBrowserPreview(frame, markdown, failure);
              }
            });
    return preview;
  }

  /** Returns an action that focuses the tab's focused editor. */
  Runnable focusEditor() {
    return new Runnable() {
      @Override
      public void run() {
        host.viewFocus().cancel();
        pane.focus();
      }
    };
  }

  /**
   * Focuses the preview in Preview, the hex pane in Hex, else the editor focused when the frame
   * last hid. Call after a click shows the tab.
   */
  void focusShown() {
    if (preview != null && preview.mode() == MarkdownViewMode.PREVIEW) {
      preview.focus();
    } else if (hex != null && hex.mode() == HexMode.HEX) {
      hex.pane().focus();
    } else if (resume != null && panes.contains(resume)) {
      resume.focus();
    } else {
      pane.focus();
    }
  }

  /**
   * Adds the tab's views to a focus cycle in frame order: each editor, then the preview and the hex
   * pane. The cycle skips a view the tab's mode hides.
   *
   * @param cycle the cycle
   */
  void addRegions(FocusCycle cycle) {
    for (EditorPane each : panes) {
      cycle.addRegion(each.control(), each.text());
    }
    if (preview != null) {
      BrowserPane browser = preview.browserPane();
      MarkdownPane basic = preview.created();
      if (browser != null) {
        cycle.addRegion(browser.control(), browser.browser());
      } else if (basic != null) {
        cycle.addRegion(basic.control(), basic.text());
      }
    }
    if (hex != null) {
      cycle.addRegion(hex.pane().control(), hex.pane().canvas());
    }
  }

  @Override
  public EditorView firstView() {
    return views.get(0);
  }

  @Override
  public EditorView split(
      DisplayProjection projection,
      SelectionModel selections,
      EditorInput editor,
      boolean sideBySide) {
    sash.setOrientation(sideBySide ? SWT.HORIZONTAL : SWT.VERTICAL);
    add(projection, selections, editor);
    sash.setWeights(new int[] {1, 1});
    sash.layout(true);
    View added = views.get(views.size() - 1);
    added.focus();
    return added;
  }

  @Override
  public void setSideBySide(boolean sideBySide) {
    sash.setOrientation(sideBySide ? SWT.HORIZONTAL : SWT.VERTICAL);
    ViewNames.apply(panes, title, sideBySide);
  }

  private boolean sideBySide() {
    return sash.getOrientation() == SWT.HORIZONTAL;
  }

  @Override
  public int[] splitWeights() {
    return sash.getWeights();
  }

  @Override
  public void setSplitWeights(int[] weights) {
    sash.setWeights(weights);
    sash.layout(true);
  }

  @Override
  public void unsplit(EditorView kept) {
    for (int i = panes.size() - 1; i >= 0; i--) {
      if (views.get(i) != kept) {
        models.remove(i).removeListener(this);
        views.remove(i);
        panes.remove(i).dispose();
      }
    }
    pane = panes.get(0);
    ViewNames.apply(panes, title, sideBySide());
    sash.layout(true);
    host.viewFocus().focus(pane.text());
  }

  /**
   * Focuses the preview in Preview, the hex pane in Hex, else an editor, through the window's
   * {@link ViewFocus}. In Preview the frame sizes the editors to nothing, and a focused editor
   * takes keys unseen.
   */
  private void focusView(EditorPane editor) {
    Control target = editor.text();
    if (preview != null && preview.mode() == MarkdownViewMode.PREVIEW) {
      BrowserPane browser = preview.browserPane();
      MarkdownPane basic = preview.created();
      if (browser != null) {
        target = browser.browser();
      } else if (basic != null) {
        target = basic.text();
      } else {
        target = null;
      }
    } else if (hex != null && hex.mode() == HexMode.HEX) {
      target = hex.pane().canvas();
    }
    if (target != null) {
      host.viewFocus().focus(target);
    }
  }
}
