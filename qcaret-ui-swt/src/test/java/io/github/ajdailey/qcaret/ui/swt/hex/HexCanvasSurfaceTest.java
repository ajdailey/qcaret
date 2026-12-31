package io.github.ajdailey.qcaret.ui.swt.hex;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.Rgb;
import io.github.ajdailey.qcaret.app.theme.TokenRole;
import io.github.ajdailey.qcaret.app.view.HexCopy;
import io.github.ajdailey.qcaret.app.view.HexInput;
import io.github.ajdailey.qcaret.app.view.HexKey;
import io.github.ajdailey.qcaret.app.view.HexScroll;
import io.github.ajdailey.qcaret.app.view.HexSelection;
import io.github.ajdailey.qcaret.app.view.HexView;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.hex.HexRow;
import io.github.ajdailey.qcaret.core.hex.HexRows;
import io.github.ajdailey.qcaret.ui.swt.editor.ControlBoxes;
import io.github.ajdailey.qcaret.ui.swt.platform.MenuBehavior;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.widgets.Canvas;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Slider;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * A {@link HexPane}'s rows with a recording controller: clicks and drags in both columns and below
 * the last byte, the caret keys, Tab, the editor keys and the window keys a Hex Viewer runs itself,
 * a keyboard menu below the caret; the painted colors (background, offset gutter, selection, caret
 * twin, the {@code .} of a byte that does not print in the {@link ControlBoxes#ink}, a replaced
 * byte in the invalid color); and cells placed from the measured advance, which the pom also runs
 * at {@code -Dswt.autoScale=150}.
 */
@Tag("swt")
class HexCanvasSurfaceTest {
  private static final int SIZE = 40;

  private Display display;
  private Shell shell;
  private Font font;
  private final Recorder input = new Recorder();

  @BeforeEach
  void open() {
    display = new Display();
    shell = new Shell(display);
    shell.setLayout(null);
    font =
        new Font(
            display,
            PlatformTraits.PLATFORM.monospaceFamily(),
            PlatformTraits.PLATFORM.monospaceSize(),
            SWT.NORMAL);
  }

  @AfterEach
  void close() {
    try {
      shell.dispose();
      font.dispose();
    } finally {
      display.dispose();
    }
  }

  private HexPane pane(boolean window) {
    HexPane pane =
        new HexPane(
            shell,
            input,
            Palette.LIGHT,
            font,
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            new Timers(),
            new HexPane.Host() {
              @Override
              public void askGoToOffset(
                  Shell parent, Predicate<String> valid, Consumer<String> answer) {
                input.calls.add("goTo");
              }

              @Override
              public void close() {
                input.calls.add("close");
              }
            },
            window);
    pane.control().setBounds(0, 0, 900, 300);
    pane.control().layout(true, true);
    pane.showLayout(new HexRows(SIZE, 16));
    pane.showScroll(new HexScroll(0, 3, 3, 0));
    shell.open();
    input.calls.clear();
    return pane;
  }

  private static void mouse(Canvas canvas, int type, int x, int y, int state) {
    Event event = new Event();
    event.button = 1;
    event.x = x;
    event.y = y;
    event.stateMask = state;
    canvas.notifyListeners(type, event);
  }

  private static void key(Canvas canvas, int keyCode, char character, int state) {
    Event event = new Event();
    event.keyCode = keyCode;
    event.character = character;
    event.stateMask = state;
    canvas.notifyListeners(SWT.KeyDown, event);
  }

  @Test
  void clicksAndDragsReportTheByteAndColumnUnderThePointer() {
    HexPane pane = pane(false);
    Canvas canvas = pane.canvas();
    HexRows rows = pane.rows();
    int line = pane.lineHeight();
    int y = line + line / 2;
    mouse(canvas, SWT.MouseDown, pane.columnX(rows.hexColumn(5)) + 1, y, 0);
    mouse(canvas, SWT.MouseUp, 0, 0, 0);
    mouse(canvas, SWT.MouseDown, pane.columnX(rows.textColumn(1)) + 1, y + line, SWT.SHIFT);
    mouse(canvas, SWT.MouseUp, 0, 0, 0);
    mouse(canvas, SWT.MouseDown, pane.columnX(rows.hexColumn(15)) + 1, 10 * line, 0);
    mouse(canvas, SWT.MouseDown, pane.columnX(rows.hexColumn(2)) + 1, y, 0);
    mouse(canvas, SWT.MouseMove, pane.columnX(rows.hexColumn(9)) + 1, y + line, SWT.BUTTON1);
    mouse(canvas, SWT.MouseUp, 0, 0, 0);
    assertEquals(
        List.of(
            "clicked 5 false false",
            "clicked 17 true true",
            "clicked 40 false false",
            "clicked 2 false false",
            "dragged 25"),
        input.calls);
  }

  @Test
  void aClickHitsTheRowPaintedWhileTheScrollBarIsAhead() {
    HexPane pane = pane(false);
    pane.showScroll(new HexScroll(1, 3, 1, 2));
    int line = pane.lineHeight();
    int x = pane.columnX(pane.rows().hexColumn(5)) + 1;
    mouse(pane.canvas(), SWT.MouseDown, x, line + line / 2, 0);
    assertEquals(List.of("clicked 21 false false"), input.calls);
  }

  /** Regression: a pane narrower than a row showed columns 00-06 and no way to reach the rest. */
  @Test
  void aNarrowPaneScrollsAcrossAndKeepsTheCaretInView() {
    HexPane pane = pane(false);
    Slider across = pane.horizontalBar();
    assertFalse(across.getVisible());
    int full = pane.preferredWidth();
    pane.control().setBounds(0, 0, full / 2, 300);
    pane.control().layout(true, true);
    assertTrue(across.getVisible());
    Canvas canvas = pane.canvas();
    int width = canvas.getClientArea().width;
    HexRows rows = pane.rows();
    pane.showSelection(new HexSelection(15, 15, false));
    int x = pane.columnX(rows.hexColumn(15));
    assertTrue(across.getSelection() > 0);
    assertTrue(x >= 0 && pane.columnX(rows.hexColumn(15) + 2) <= width, x + " in " + width);
    int line = pane.lineHeight();
    mouse(canvas, SWT.MouseDown, x + 1, line + line / 2, 0);
    mouse(canvas, SWT.MouseUp, 0, 0, 0);
    assertEquals(List.of("clicked 15 false false"), input.calls);
    pane.showSelection(new HexSelection(16, 16, true));
    assertTrue(pane.columnX(rows.textColumn(0) + 1) <= width);
    pane.showSelection(new HexSelection(0, 0, false));
    assertTrue(pane.columnX(rows.hexColumn(0)) >= 0);
    pane.control().setBounds(0, 0, full + 20, 300);
    pane.control().layout(true, true);
    assertFalse(across.getVisible());
    assertEquals(HexGrid.PAD, pane.columnX(0));
  }

  /** Regression: Left back to offset 0 left the offset column scrolled out. */
  @Test
  void aCaretBackAtTheRowStartScrollsTheOffsetColumnIn() {
    HexPane pane = pane(false);
    Slider across = pane.horizontalBar();
    pane.control().setBounds(0, 0, pane.preferredWidth() / 4, 300);
    pane.control().layout(true, true);
    assertTrue(across.getVisible());
    HexRows rows = pane.rows();
    pane.showSelection(new HexSelection(15, 15, false));
    assertTrue(pane.columnX(rows.hexColumn(0)) < 0);
    pane.showSelection(new HexSelection(0, 0, false));
    assertEquals(0, across.getSelection());
    assertEquals(HexGrid.PAD, pane.columnX(0));
    pane.showSelection(new HexSelection(15, 15, false));
    pane.showSelection(new HexSelection(8, 8, false));
    int width = pane.canvas().getClientArea().width;
    int x = pane.columnX(rows.hexColumn(8));
    assertTrue(across.getSelection() > 0, "a cell that does not fit from the left edge");
    assertTrue(x >= 0 && pane.columnX(rows.hexColumn(8) + 2) <= width, x + " in " + width);
  }

  @Test
  void keysMoveTheCaretAndRunTheViewCommands() {
    HexPane pane = pane(false);
    Canvas canvas = pane.canvas();
    int primary = SWT.MOD1;
    key(canvas, SWT.ARROW_RIGHT, '\0', 0);
    key(canvas, SWT.END, '\0', SWT.SHIFT);
    key(canvas, SWT.HOME, '\0', primary);
    key(canvas, SWT.PAGE_DOWN, '\0', 0);
    key(canvas, SWT.TAB, '\t', 0);
    key(canvas, 'c', 'c', primary);
    key(canvas, 'a', 'a', primary);
    key(canvas, SWT.ESC, (char) 27, 0);
    key(canvas, 'f', 'f', primary);
    assertEquals(
        List.of(
            "key RIGHT false",
            "key ROW_END true",
            "key SOURCE_START false",
            "key PAGE_DOWN false",
            "switchColumn",
            "copy FOCUSED",
            "selectAll",
            "cancel"),
        input.calls);
  }

  @Test
  void aHexViewerWindowRunsTheWindowKeysItself() {
    HexPane pane = pane(true);
    Canvas canvas = pane.canvas();
    int primary = SWT.MOD1;
    key(canvas, 'f', 'f', primary);
    key(canvas, 'w', 'w', primary);
    assertEquals(List.of("openFind", "close"), input.calls);
    input.calls.clear();
    pane.showFind("4D 5A", true);
    key(canvas, SWT.F3, '\0', 0);
    assertEquals(List.of("find 4D 5A true true"), input.calls);
    assertTrue(pane.findBar().getVisible());
  }

  @Test
  void aHexViewerFindFieldRunsTheWindowKeysAndLeavesFindToTheField() {
    Keymap keymap = Keymap.defaults(PlatformTraits.PLATFORM.macKeys());
    char goTo = (char) keymap.accelerator(CommandId.GO_TO_LINE).key();
    HexPane viewer = pane(true);
    viewer.showFind("4D 5A", true);
    Text field = field(viewer);
    assertFalse(fieldKey(field, SWT.F3, '\0', 0));
    assertFalse(fieldKey(field, SWT.F3, '\0', SWT.SHIFT));
    assertFalse(fieldKey(field, goTo, goTo, SWT.MOD1));
    assertTrue(fieldKey(field, 'f', 'f', SWT.MOD1));
    assertFalse(fieldKey(field, 'w', 'w', SWT.MOD1));
    assertEquals(
        List.of("find 4D 5A true true", "find 4D 5A true false", "goToOffset", "close"),
        input.calls);
    viewer.control().dispose();

    HexPane tab = pane(false);
    tab.showFind("4D 5A", true);
    input.calls.clear();
    assertTrue(fieldKey(field(tab), SWT.F3, '\0', 0));
    assertTrue(fieldKey(field(tab), goTo, goTo, SWT.MOD1));
    assertEquals(List.of(), input.calls);
  }

  @Test
  void aLongFindMessageWrapsInsideTheBar() {
    HexPane pane = pane(true);
    pane.showFind("4D 5A", true);
    int controls = pane.findBar().computeSize(SWT.DEFAULT, SWT.DEFAULT).x;
    pane.control().setBounds(0, 0, controls + 10, 300);
    pane.control().layout(true, true);
    Label message = pane.findMessage();
    assertFalse(message.getVisible());
    String sentence = "A hex digit without its pair; use pairs such as 4D 5A, or ?? for any byte.";
    String text = sentence;
    message.setText(text);
    while (message.computeSize(SWT.DEFAULT, SWT.DEFAULT).x < 2 * controls) {
      text = text + " " + sentence;
      message.setText(text);
    }
    pane.showMessage(text);
    Point size = message.getSize();
    int lines = message.computeSize(size.x, SWT.DEFAULT).y;
    assertTrue(message.getVisible());
    assertTrue(message.getBounds().x + size.x <= pane.findBar().getClientArea().width, "" + size);
    assertTrue(size.y >= lines, "every line shows: " + size);
    assertTrue(size.y > message.computeSize(SWT.DEFAULT, SWT.DEFAULT).y, "wrapped: " + size);
    pane.showMessage("");
    assertFalse(message.getVisible());
  }

  private static Text field(HexPane pane) {
    for (Control child : pane.findBar().getChildren()) {
      if (child instanceof Text text) {
        return text;
      }
    }
    throw new AssertionError("no find field");
  }

  /** Sends a key to the find field and returns its {@code doit}. */
  private static boolean fieldKey(Text field, int keyCode, char character, int state) {
    Event event = new Event();
    event.keyCode = keyCode;
    event.character = character;
    event.stateMask = state;
    event.doit = true;
    field.notifyListeners(SWT.KeyDown, event);
    return event.doit;
  }

  @Test
  void cellsTakeTheirColors() {
    int zoom = readbackZoom();
    assumeTrue(zoom > 0, "cocoa reads no Image back at device zoom " + deviceZoom());
    HexRows rows = new HexRows(SIZE, 16);
    Image image = new Image(display, 900, 120);
    GC gc = new GC(image);
    try {
      gc.setFont(font);
      gc.setTextAntialias(SWT.OFF);
      double advance = gc.textExtent("0".repeat(1000)).x / 1000.0;
      int line = gc.getFontMetrics().getHeight();
      HexGrid grid = new HexGrid(rows, advance, line);
      HexPainter painter = new HexPainter(Palette.LIGHT);
      painter.paint(
          gc,
          900,
          120,
          new HexPainter.View(grid, 0, 3, new HexSelection(2, 4, false), true, false),
          input);
      Pixels pixels = new Pixels(image.getImageData(zoom), zoom);
      Palette p = Palette.LIGHT;
      assertEquals(rgb(p.background()), pixels.at(890, 110));
      assertEquals(rgb(p.gutter()), pixels.at(1, line + 1));
      assertEquals(rgb(p.selection()), pixels.at(grid.x(rows.hexColumn(2)), line + 1));
      assertEquals(rgb(p.selection()), pixels.at(grid.x(rows.textColumn(3)), line + 1));
      // Byte 0x00 at 0 prints as '.' in the box ink; byte 0x41 at 1 as 'A' in the text color.
      assertTrue(has(pixels, grid, rows.textColumn(0), 0, ink(p)), "dot ink");
      assertTrue(has(pixels, grid, rows.textColumn(1), 0, rgb(p.text())), "text");
      assertTrue(
          has(pixels, grid, rows.hexColumn(16 + 5), 1, rgb(p.style(TokenRole.INVALID).foreground()))
              || has(
                  pixels, grid, rows.hexColumn(5), 1, rgb(p.style(TokenRole.INVALID).foreground())),
          "replaced");
      painter.paint(
          gc,
          900,
          120,
          new HexPainter.View(grid, 0, 3, new HexSelection(6, 6, false), true, false),
          input);
      pixels = new Pixels(image.getImageData(zoom), zoom);
      assertEquals(rgb(p.occurrence()), pixels.at(grid.x(rows.textColumn(6)), line + 1));
      painter.setPalette(Palette.DARK);
      painter.paint(
          gc,
          900,
          120,
          new HexPainter.View(grid, 0, 3, new HexSelection(0, 0, false), true, true),
          input);
      assertEquals(
          rgb(Palette.DARK.background()), new Pixels(image.getImageData(zoom), zoom).at(890, 110));
    } finally {
      gc.dispose();
      image.dispose();
    }
  }

  @Test
  void eachCellSitsAtItsMeasuredColumn() {
    Canvas canvas = new Canvas(shell, SWT.NONE);
    GC gc = new GC(canvas);
    try {
      gc.setFont(font);
      double advance = gc.textExtent("0".repeat(1000)).x / 1000.0;
      HexRows rows = new HexRows(SIZE, 32);
      HexGrid grid = new HexGrid(rows, advance, 10);
      int zoom = PlatformTraits.PLATFORM.layoutZoom(canvas);
      // One pixel in points, plus a point for rounding each position to points.
      double slack = 100.0 / zoom + 1;
      for (int column = 1; column <= rows.columns(); column++) {
        int run = gc.textExtent("0".repeat(column)).x;
        int cell = grid.x(column) - HexGrid.PAD;
        assertTrue(
            Math.abs(cell - run) <= slack,
            "column "
                + column
                + " at "
                + cell
                + ", a run of zeros ends at "
                + run
                + ", zoom "
                + zoom);
      }
      assertFalse(grid.x(rows.columns()) - HexGrid.PAD < rows.columns() * Math.floor(advance));
    } finally {
      gc.dispose();
    }
  }

  private static RGB rgb(Rgb value) {
    return new RGB(value.red(), value.green(), value.blue());
  }

  private static RGB ink(Palette p) {
    return rgb(ControlBoxes.ink(p.text(), p.background()));
  }

  private static int deviceZoom() {
    return Integer.getInteger("org.eclipse.swt.internal.deviceZoom", 100);
  }

  /**
   * Returns the zoom an Image's drawn pixels read back at, or 0 where none does. GTK draws an Image
   * at 100. win32 draws at the device zoom; a read at another zoom while the GC is open replays the
   * drawing into a new handle, which does not match it. cocoa draws at the device zoom and reads
   * back only at 100 and 200; any other read replaces the drawn representation with a blank one.
   */
  private static int readbackZoom() {
    int device = deviceZoom();
    return switch (SWT.getPlatform()) {
      case "gtk" -> 100;
      case "cocoa" -> device == 100 || device == 200 ? device : 0;
      default -> device;
    };
  }

  @Test
  void aKeyboardMenuShowsBelowTheCaretsCellInEitherColumn() {
    HexPane pane = pane(false);
    Canvas canvas = pane.canvas();
    HexRows rows = pane.rows();
    int line = pane.lineHeight();
    pane.showSelection(new HexSelection(21, 21, false));
    assertEquals(canvas.toDisplay(pane.columnX(rows.hexColumn(5)), 3 * line), menuFromKeys(canvas));
    pane.showSelection(new HexSelection(2, 2, true));
    assertEquals(
        canvas.toDisplay(pane.columnX(rows.textColumn(2)), 2 * line), menuFromKeys(canvas));
  }

  /** Sends a keyboard menu request from the canvas's top left; returns where it shows. */
  private static Point menuFromKeys(Canvas canvas) {
    Point pointer = canvas.toDisplay(0, 0);
    Event event = new Event();
    event.x = pointer.x;
    event.y = pointer.y;
    event.detail = SWT.MENU_KEYBOARD;
    canvas.notifyListeners(SWT.MenuDetect, event);
    Point shift = MenuBehavior.PLATFORM.popupLocation(new Point(0, 0));
    return new Point(event.x - shift.x, event.y - shift.y);
  }

  /** Reports whether a cell of a row holds a pixel of a color. */
  private static boolean has(Pixels pixels, HexGrid grid, int column, int row, RGB color) {
    int y0 = pixels.pixel(grid.y(row));
    int y1 = pixels.pixel(grid.y(row) + grid.lineHeight());
    for (int y = y0; y < y1; y++) {
      for (int x = pixels.pixel(grid.x(column)); x < pixels.pixel(grid.x(column + 1)); x++) {
        if (color.equals(pixels.data().palette.getRGB(pixels.data().getPixel(x, y)))) {
          return true;
        }
      }
    }
    return false;
  }

  /** An Image's pixels at a zoom, addressed in points. */
  private record Pixels(ImageData data, int zoom) {
    /** Returns the first pixel at or after a point. */
    int pixel(int point) {
      return (int) Math.ceil(point * zoom / 100.0);
    }

    /** Returns the color of a point's first pixel. */
    RGB at(int x, int y) {
      return data.palette.getRGB(data.getPixel(pixel(x), pixel(y)));
    }
  }

  /** Records the calls; row 0 holds 0x00, 'A', then rising values, byte 21 replaced. */
  private static final class Recorder implements HexInput {
    final List<String> calls = new ArrayList<String>();

    @Override
    public void attach(HexView view) {
      calls.add("attach");
    }

    @Override
    public void detach(HexView view) {
      calls.add("detach");
    }

    @Override
    public HexRow row(long row) {
      int start = (int) row * 16;
      int length = Math.min(16, SIZE - start);
      byte[] bytes = new byte[length];
      for (int i = 0; i < length; i++) {
        bytes[i] = (byte) (start + i == 1 ? 'A' : start + i);
      }
      BitSet replaced = new BitSet();
      if (row == 1) {
        replaced.set(5);
      }
      return new HexRow(start, "", bytes, replaced);
    }

    @Override
    public void resized(int rows) {
      // Not recorded: the layout reports it.
    }

    @Override
    public void scrolled(int selection) {
      calls.add("scrolled " + selection);
    }

    @Override
    public void scrollBy(long rows) {
      calls.add("scrollBy " + rows);
    }

    @Override
    public void key(HexKey key, boolean extend) {
      calls.add("key " + key + " " + extend);
    }

    @Override
    public void switchColumn() {
      calls.add("switchColumn");
    }

    @Override
    public void clicked(long offset, boolean textColumn, boolean extend) {
      calls.add("clicked " + offset + " " + textColumn + " " + extend);
    }

    @Override
    public void dragged(long offset) {
      calls.add("dragged " + offset);
    }

    @Override
    public void selectAll() {
      calls.add("selectAll");
    }

    @Override
    public void focusChanged(boolean focused) {
      // Not recorded: the window manager decides.
    }

    @Override
    public void copy(HexCopy kind) {
      calls.add("copy " + kind);
    }

    @Override
    public void goToOffset() {
      calls.add("goToOffset");
    }

    @Override
    public void openFind() {
      calls.add("openFind");
    }

    @Override
    public void find(String text, boolean hex, boolean forward) {
      calls.add("find " + text + " " + hex + " " + forward);
    }

    @Override
    public void cancel() {
      calls.add("cancel");
    }

    @Override
    public void noticeAction() {
      calls.add("noticeAction");
    }
  }

  /** Runs nothing: no drag in these tests leaves the rows. */
  private static final class Timers implements UiDispatcher {
    @Override
    public void asyncExec(Runnable task) {
      // Not used.
    }

    @Override
    public void timerExec(int delayMillis, Runnable task) {
      // Not used.
    }

    @Override
    public void cancelTimer(Runnable task) {
      // Not used.
    }

    @Override
    public boolean isUiThread() {
      return true;
    }
  }
}
