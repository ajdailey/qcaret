package io.github.ajdailey.qcaret.ui.swt.platform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.editor.MarkdownSpans;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewContent;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewInput;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewView;
import io.github.ajdailey.qcaret.core.concurrent.CancellationToken;
import io.github.ajdailey.qcaret.core.markdown.MarkdownRenderer;
import io.github.ajdailey.qcaret.core.markdown.RenderedMarkdown;
import io.github.ajdailey.qcaret.ui.swt.EventLoop;
import io.github.ajdailey.qcaret.ui.swt.SwtUiDispatcher;
import io.github.ajdailey.qcaret.ui.swt.markdown.MarkdownPane;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Basic preview's {@code AXShowMenu} and where a keyboard menu shows, on the macOS runners
 * only, over a real {@link MarkdownPane} in a tab frame beside an editor-like {@code StyledText}
 * whose {@code MenuDetect} listener shows its own menu, as {@code EditorTab} wires it. The menu's
 * place is read from its window in {@code NSApp.windows} while it tracks. Each case records to
 * {@code target/diagnostics/cocoa-accessible/}: SWT alone (the preview's action listeners removed)
 * for repeated calls, with {@code Display.lastHandledMenuForEventId}, and every window frame. The
 * editor-like listener requests {@link MenuBehavior#popupLocation} as {@code EditorPane} does, and
 * a canvas menu opened at a point shows AppKit's rise above it uncompensated. Pins against a
 * preview menu that opens nothing and against editor and preview keyboard menus whose top sits
 * above the caret line's bottom (macOS 27, G2).
 */
@Tag("swt")
class CocoaPaneMenuTest {
  private static final Duration BOUND = EventLoop.BOUND;

  /** A call made with the preview's action listeners removed can show nothing; no event says so. */
  private static final Duration NO_MENU = Duration.ofSeconds(2);

  private static final int CALLS = 5;
  private static final int SLACK = 8;
  private static final int TOP_SLACK = 2;

  private Display display;
  private Shell shell;
  private StyledText editor;
  private Menu editorMenu;
  private MarkdownPane pane;
  private final StringBuilder report = new StringBuilder();

  @TempDir Path temp;

  @BeforeEach
  void open() {
    assumeTrue(RunningPlatform.COCOA, "AXShowMenu and NSApp.windows are cocoa");
    display = new Display();
    shell = new Shell(display);
    shell.setLayout(null);
    shell.setBounds(100, 100, 720, 480);
    CTabFolder folder = new CTabFolder(shell, SWT.TOP | SWT.FLAT);
    folder.setBounds(0, 0, 700, 440);
    CTabItem item = new CTabItem(folder, SWT.NONE);
    item.setText("note.md");
    SashForm frame = new SashForm(folder, SWT.HORIZONTAL);
    item.setControl(frame);
    folder.setSelection(item);
    editor = new StyledText(frame, SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL);
    editor.setText("# Mock\n\none two three\nfour five six\nseven\n");
    editor.setSelection(18, 24);
    editorMenu = new Menu(shell);
    new MenuItem(editorMenu, SWT.PUSH).setText("Cut");
    new MenuItem(editorMenu, SWT.PUSH).setText("Copy");
    editor.addListener(
        SWT.MenuDetect,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            event.doit = false;
            Point at = MenuBehavior.PLATFORM.popupLocation(below(editor));
            editorMenu.setLocation(at.x, at.y);
            editorMenu.setVisible(true);
          }
        });
    pane = new MarkdownPane(frame, input(), Palette.LIGHT, new SwtUiDispatcher(display), "Menlo");
    RenderedMarkdown rendered =
        new MarkdownRenderer()
            .render("Preview one\n\nPreview two\n\nPreview three\n", temp, new CancellationToken());
    List<int[]> tokens = new ArrayList<int[]>();
    pane.showRendered(
        new MarkdownPreviewContent(
            rendered,
            tokens,
            MarkdownSpans.of(rendered, tokens),
            new ArrayList<MarkdownImageRequest>()));
    StyledText text = pane.text();
    int line = text.getOffsetAtLine(Math.min(2, text.getLineCount() - 1));
    text.setSelection(line, Math.min(line + 7, text.getCharCount()));
    new CocoaAccessibleLabels().listChildControls(folder);
    shell.open();
    assertTrue(EventLoop.awaitPaint(display, shell, BOUND), "the shell paints");
  }

  @AfterEach
  void close() {
    if (display != null) {
      display.dispose();
    }
  }

  @Test
  void eachShowMenuActionOpensThePreviewsMenuOnce() {
    long preview = CocoaObjc.view(pane.text());
    long editorView = CocoaObjc.view(editor);
    Menu menu = pane.text().getMenu();
    report.append("with the action: actions ").append(CocoaObjc.actionNames(preview)).append('\n');
    CocoaObjc.clearActions(pane.text().getAccessible());
    report.append("SWT alone: actions ").append(CocoaObjc.actionNames(preview)).append('\n');
    for (int i = 0; i < CALLS; i++) {
      call("SWT alone: editor", editorView, editorMenu);
    }
    for (int i = 0; i < CALLS; i++) {
      call("SWT alone: preview", preview, menu);
    }
    call("SWT alone: editor", editorView, editorMenu);
    call("SWT alone: preview", preview, menu);
    new CocoaAccessibleLabels().openMenuOnAction(pane.text());
    int opened = 0;
    for (int i = 0; i < CALLS; i++) {
      opened += call("with the action: preview", preview, menu);
    }
    CocoaObjc.save("preview-show-menu", report);
    assertEquals(CALLS, opened, report.toString());
  }

  @Test
  void aKeyboardMenuShowsBelowTheCaretLine() {
    final Canvas canvas = new Canvas(shell, SWT.NONE);
    canvas.setBounds(0, 440, 200, 30);
    final Menu canvasMenu = new Menu(canvas);
    new MenuItem(canvasMenu, SWT.PUSH).setText("Copy");
    final Point point = canvas.toDisplay(20, 10);
    boolean placed =
        placed(
            "canvas at a point",
            canvasMenu,
            point,
            SLACK,
            new Runnable() {
              @Override
              public void run() {
                canvasMenu.setLocation(point.x, point.y);
                canvasMenu.setVisible(true);
              }
            });
    placed &=
        placed(
            "editor, AXShowMenu",
            editorMenu,
            below(editor),
            TOP_SLACK,
            perform(CocoaObjc.view(editor)));
    placed &=
        placed(
            "preview, AXShowMenu",
            pane.text().getMenu(),
            below(pane.text()),
            TOP_SLACK,
            perform(CocoaObjc.view(pane.text())));
    CocoaObjc.save("keyboard-menu-place", report);
    assertTrue(placed, report.toString());
  }

  /** Performs {@code AXShowMenu} once and reports whether the menu showed. */
  private int call(String label, long view, final Menu menu) {
    final int[] shown = {0};
    Listener show = closeOnShow(menu, shown);
    long before = CocoaObjc.lastMenuEvent(display);
    CocoaObjc.perform(view, CocoaAccessibleLabels.SHOW_MENU);
    EventLoop.runUntil(display, closed(shown), NO_MENU);
    menu.removeListener(SWT.Show, show);
    report
        .append(label)
        .append(": shown ")
        .append(shown[0] > 0 ? 1 : 0)
        .append(", last event ")
        .append(Long.toHexString(before))
        .append(" -> ")
        .append(Long.toHexString(CocoaObjc.lastMenuEvent(display)))
        .append('\n');
    awaitMenuGone();
    return shown[0] > 0 ? 1 : 0;
  }

  /**
   * Opens a menu, reads its window's frame while it tracks, and checks its top left against a
   * point: the left within {@link #SLACK}, the top within {@code topSlack}.
   */
  private boolean placed(
      String label, final Menu menu, Point expected, int topSlack, Runnable open) {
    final Rectangle[] frame = {null};
    final int[] shown = {0};
    Listener show =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            whenMenuWindowShows(
                new Runnable() {
                  @Override
                  public void run() {
                    frame[0] = menuWindow();
                    shown[0] = 2;
                    if (!menu.isDisposed()) {
                      menu.setVisible(false);
                    }
                  }
                });
          }
        };
    menu.addListener(SWT.Show, show);
    open.run();
    EventLoop.runUntil(display, closed(shown), BOUND);
    menu.removeListener(SWT.Show, show);
    awaitMenuGone();
    boolean near =
        frame[0] != null
            && Math.abs(frame[0].x - expected.x) <= SLACK
            && Math.abs(frame[0].y - expected.y) <= topSlack;
    report
        .append(label)
        .append(": expected ")
        .append(expected)
        .append(", menu window ")
        .append(frame[0])
        .append(frame[0] == null ? "" : ", top - expected " + (frame[0].y - expected.y))
        .append(near ? "" : " FAR")
        .append('\n');
    return near;
  }

  /** Returns the frame of the visible window that is not the shell's, a menu's by class first. */
  private Rectangle menuWindow() {
    long own = CocoaObjc.window(CocoaObjc.view(shell));
    Rectangle found = null;
    boolean menuClass = false;
    for (Long window : CocoaObjc.windows()) {
      long id = window.longValue();
      boolean visible = CocoaObjc.visible(id);
      String name = CocoaObjc.className(id);
      Rectangle frame = CocoaObjc.frame(id);
      report.append("  window ").append(name).append(' ').append(frame);
      report.append(visible ? " visible" : "").append(id == own ? " shell" : "").append('\n');
      if (visible && id != own && (!menuClass || name.contains("Menu"))) {
        menuClass = name.contains("Menu");
        found = frame;
      }
    }
    return found;
  }

  /** Returns the point below a text's caret line, as {@code StyledText} places a keyboard menu. */
  private static Point below(StyledText text) {
    int caret = text.getCaretOffset();
    Point at = text.getLocationAtOffset(caret);
    return text.toDisplay(at.x, at.y + text.getLineHeight(caret));
  }

  private static Runnable perform(final long view) {
    return new Runnable() {
      @Override
      public void run() {
        CocoaObjc.perform(view, CocoaAccessibleLabels.SHOW_MENU);
      }
    };
  }

  private Listener closeOnShow(final Menu menu, final int[] shown) {
    Listener show =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            shown[0] = 1;
            whenMenuWindowShows(
                new Runnable() {
                  @Override
                  public void run() {
                    shown[0] = 2;
                    if (!menu.isDisposed()) {
                      menu.setVisible(false);
                    }
                  }
                });
          }
        };
    menu.addListener(SWT.Show, show);
    return show;
  }

  private static BooleanSupplier closed(final int[] shown) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return shown[0] == 2;
      }
    };
  }

  /**
   * Runs a task once a visible menu-class window is listed, or at the bound. Polls on a timer,
   * which the menu's tracking loop runs.
   */
  private void whenMenuWindowShows(final Runnable task) {
    final long deadline = System.nanoTime() + BOUND.toNanos();
    display.timerExec(
        20,
        new Runnable() {
          @Override
          public void run() {
            if (!menuShown() && System.nanoTime() < deadline) {
              display.timerExec(20, this);
              return;
            }
            task.run();
          }
        });
  }

  private void awaitMenuGone() {
    assertTrue(
        EventLoop.runUntil(
            display,
            new BooleanSupplier() {
              @Override
              public boolean getAsBoolean() {
                return !menuShown();
              }
            },
            BOUND),
        "the menu window closes");
  }

  /** Returns whether a visible window other than the shell's has a menu class name. */
  private boolean menuShown() {
    long own = CocoaObjc.window(CocoaObjc.view(shell));
    for (Long window : CocoaObjc.windows()) {
      long id = window.longValue();
      if (id != own && CocoaObjc.visible(id) && CocoaObjc.className(id).contains("Menu")) {
        return true;
      }
    }
    return false;
  }

  private static MarkdownPreviewInput input() {
    return new MarkdownPreviewInput() {
      @Override
      public void attach(MarkdownPreviewView view) {
        // Not attached.
      }

      @Override
      public void renderRequested() {
        // No notice.
      }

      @Override
      public void previewScrolled(int line) {
        // Not followed.
      }

      @Override
      public void clicked(int offset) {
        // Not followed.
      }

      @Override
      public void linkFollowed(String location) {
        // No links.
      }

      @Override
      public void browserFailed() {
        // Basic only.
      }

      @Override
      public void paneWidened() {
        // Images are not decoded again.
      }
    };
  }
}
