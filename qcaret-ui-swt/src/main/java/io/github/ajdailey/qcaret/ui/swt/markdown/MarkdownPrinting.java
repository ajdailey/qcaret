package io.github.ajdailey.qcaret.ui.swt.markdown;

import io.github.ajdailey.qcaret.app.editor.MarkdownTableLayout;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.Rgb;
import io.github.ajdailey.qcaret.app.view.MarkdownImageRequest;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewContent;
import io.github.ajdailey.qcaret.app.view.MarkdownPrintSheet;
import io.github.ajdailey.qcaret.app.view.PictureMemory;
import io.github.ajdailey.qcaret.core.markdown.MarkdownAlert;
import io.github.ajdailey.qcaret.core.markdown.MarkdownHeading;
import io.github.ajdailey.qcaret.core.markdown.RenderedMarkdown;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.GC;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.graphics.TextLayout;
import org.eclipse.swt.printing.Printer;

/**
 * Rendered Markdown on a printer page body: measures lines through {@link PrintMeasurer} and draws
 * placed lines as Basic paints them, with {@link Palette#LIGHT} on white. An image is held as its
 * file's bytes and decoded for its size and again where it draws, so one image's pixels are held at
 * a time; it draws scaled to its printed size. Confined to the print job's thread; {@link #dispose}
 * releases the fonts.
 */
public final class MarkdownPrinting {
  /** Size of the body text; headings scale from it. */
  public static final int POINTS = 10;

  private static final int BAR_WIDTH = 3;
  private static final Color BLACK = new Color(0, 0, 0);

  private final Printer printer;
  private final GC gc;
  private final Rectangle body;
  private final RenderedMarkdown rendered;
  private final boolean color;
  private final PictureMemory memory;
  private final MarkdownFonts fonts;
  private final PrintLines lines;
  private final PrintMeasurer measurer;
  private final Map<Integer, Point> sizes = new HashMap<Integer, Point>();
  private final Map<Integer, byte[]> images = new HashMap<Integer, byte[]>();
  private final Map<Integer, MarkdownImageRequest> requests =
      new HashMap<Integer, MarkdownImageRequest>();
  private final int[] headingLevels;

  /**
   * Creates the pages' drawing on a started job.
   *
   * @param printer the printer, its job started
   * @param gc the printer's GC
   * @param body the page body in printer pixels
   * @param content the render
   * @param bodyFamily the text's font family
   * @param monoFamily the code's font family
   * @param color false to print black
   * @param memory refuses a picture too large to unpack
   */
  public MarkdownPrinting(
      Printer printer,
      GC gc,
      Rectangle body,
      MarkdownPreviewContent content,
      String bodyFamily,
      String monoFamily,
      boolean color,
      PictureMemory memory) {
    this.memory = memory;
    this.printer = printer;
    this.gc = gc;
    this.body = body;
    this.rendered = content.rendered();
    this.color = color;
    this.fonts =
        new MarkdownFonts(printer, new FontData(bodyFamily, POINTS, SWT.NORMAL), monoFamily);
    this.lines =
        new PrintLines(printer, content, fonts, sizes, body.width, printer.getDPI(), color);
    this.measurer =
        new PrintMeasurer(lines, new SpanWidths(gc, fonts, rendered.text(), content.spans()));
    this.headingLevels = new int[rendered.lineCount()];
    for (MarkdownHeading heading : rendered.headings()) {
      headingLevels[heading.line()] = heading.level();
    }
  }

  /**
   * Returns the padding on each side of a table cell's text.
   *
   * @return printer pixels
   */
  public int padding() {
    return lines.padding();
  }

  /**
   * Measures a range of one rendered line, each span in its font.
   *
   * @param start the range's first offset
   * @param end the offset after it
   * @param strong true for bold
   * @return the width in printer pixels
   */
  public int width(int start, int end, boolean strong) {
    return measurer.width(start, end, strong);
  }

  /**
   * Returns the indent a line's quotes and lists take.
   *
   * @param line a rendered line
   * @return printer pixels
   */
  public int indent(int line) {
    return lines.baseIndent(line);
  }

  /**
   * Returns the height of each row a rendered line takes.
   *
   * @param line the rendered line
   * @param table the row's placement in its table, or null
   * @return at least one height
   */
  public int[] rows(int line, MarkdownTableLayout.Row table) {
    return measurer.rows(line, table);
  }

  /**
   * Finds an image's printed size; call for every image before measuring.
   *
   * @param request the image
   * @param bytes its file's content, empty when unread
   */
  public void image(MarkdownImageRequest request, byte[] bytes) {
    requests.put(request.offset(), request);
    ImageData data = Pictures.load(bytes, memory, Pictures.OWN, Pictures.ON);
    if (data == null) {
      sizes.put(
          request.offset(),
          new Point(lines.scaled(PaneImages.FAILED.x), lines.scaled(PaneImages.FAILED.y)));
      return;
    }
    int maxWidth = Math.max(1, lines.unscaled(body.width));
    int[] size = SwtImageDecoder.size(data.width, data.height, request, maxWidth);
    long w = lines.scaled(size[0]);
    long h = lines.scaled(size[1]);
    if (w > body.width) {
      h = h * body.width / w;
      w = body.width;
    }
    if (h > body.height) {
      w = w * body.height / h;
      h = body.height;
    }
    int printW = (int) Math.max(1, w);
    int printH = (int) Math.max(1, h);
    sizes.put(request.offset(), new Point(printW, printH));
    images.put(request.offset(), bytes);
  }

  /**
   * Draws a page's lines into the body.
   *
   * @param placed the lines, top to bottom
   */
  public void draw(List<MarkdownPrintSheet.Placed> placed) {
    gc.setClipping(body);
    try {
      for (MarkdownPrintSheet.Placed p : placed) {
        line(p);
      }
    } finally {
      gc.setClipping((Rectangle) null);
    }
  }

  private void line(MarkdownPrintSheet.Placed p) {
    if (p.table() != null) {
      tableRow(p);
      return;
    }
    TextLayout layout = lines.layout(p.line());
    try {
      int last = Math.min(p.firstRow() + p.rowCount(), layout.getLineCount()) - 1;
      int rowTop = layout.getLineBounds(p.firstRow()).y;
      Rectangle lastRow = layout.getLineBounds(last);
      int top = body.y + p.y();
      int height = lastRow.y + lastRow.height - rowTop;
      int base = body.x + lines.baseIndent(p.line());
      int right = body.x + body.width;
      Color rule = color(Palette.LIGHT.accents().rightMargin());
      if (rendered.code(p.line()) && color) {
        gc.setBackground(MarkdownStyler.color(Palette.LIGHT.gutter()));
        gc.fillRectangle(base, top, right - base, height);
      }
      bars(p.line(), top, height);
      int x = body.x + lines.start(p.line());
      int y = top - rowTop;
      gc.setForeground(BLACK);
      layout.draw(gc, x, y);
      images(layout, lines.lineStart(p.line()), lines.lineEnd(p.line()), x, y, p.firstRow(), last);
      if (p.firstRow() == 0) {
        marker(p.line(), base, top, layout);
      }
      gc.setForeground(rule);
      if (rendered.rule(p.line())) {
        gc.drawLine(base, top + height / 2, right, top + height / 2);
      }
      int level = headingLevels[p.line()];
      if (level > 0 && level <= 2 && last == layout.getLineCount() - 1) {
        gc.drawLine(base, top + height - 1, right, top + height - 1);
      }
    } finally {
      layout.dispose();
    }
  }

  /** Draws a table row: each cell wrapped in its column, the header row shaded when in color. */
  private void tableRow(MarkdownPrintSheet.Placed p) {
    TextLayout[] cells = lines.cells(p.line(), p.table());
    try {
      int height = 0;
      for (TextLayout cell : cells) {
        height = Math.max(height, cell.getBounds().height);
      }
      int[] edges = p.edges();
      int top = body.y + p.y();
      int base = body.x + lines.baseIndent(p.line());
      if (color && lines.styler().header(p.line())) {
        gc.setBackground(MarkdownStyler.color(Palette.LIGHT.gutter()));
        gc.fillRectangle(base + edges[0], top, edges[edges.length - 1] - edges[0], height);
      }
      bars(p.line(), top, height);
      int[] pairs = lines.cellRanges(p.line());
      gc.setForeground(BLACK);
      for (int c = 0; c < cells.length; c++) {
        int x = base + edges[c] + lines.padding();
        cells[c].draw(gc, x, top);
        images(cells[c], pairs[2 * c], pairs[2 * c + 1], x, top, 0, cells[c].getLineCount() - 1);
      }
      gc.setForeground(color(Palette.LIGHT.accents().rightMargin()));
      borders(edges, base, top, height);
    } finally {
      PrintLines.dispose(cells);
    }
  }

  private void bars(int line, int top, int height) {
    int quotes = rendered.quoteDepth(line);
    if (quotes == 0) {
      return;
    }
    MarkdownAlert alert = lines.styler().alertAt(line);
    gc.setBackground(
        !color
            ? BLACK
            : alert != null
                ? lines.styler().alertColor(alert)
                : MarkdownStyler.color(Palette.LIGHT.lineNumbers()));
    for (int q = 0; q < quotes; q++) {
      gc.fillRectangle(
          body.x + lines.scaled(q * MarkdownStyler.QUOTE_INDENT + 2),
          top,
          lines.scaled(BAR_WIDTH),
          height);
    }
  }

  /** Draws a list item's bullet, number or checkbox before its first row. */
  private void marker(int line, int x, int top, TextLayout layout) {
    String text =
        switch (rendered.task(line)) {
          case DONE -> "☑";
          case OPEN -> "☐";
          case NONE ->
              switch (rendered.marker(line)) {
                case BULLET -> "•";
                case NUMBER -> rendered.number(line) + ".";
                case NONE -> null;
              };
        };
    if (text == null) {
      return;
    }
    Font font = fonts.get(false, SWT.NORMAL, 0, false);
    gc.setFont(font);
    gc.setForeground(color(Palette.LIGHT.text()));
    int ascent = layout.getLineMetrics(0).getAscent() - gc.getFontMetrics().getAscent();
    gc.drawString(text, x, top + ascent, true);
  }

  /** Draws the images of a layout holding the rendered text from start to end, in its rows. */
  private void images(
      TextLayout layout, int start, int end, int x, int y, int firstRow, int lastRow) {
    for (int offset : lines.imagesIn(start, end)) {
      int index = offset - start;
      int row = layout.getLineIndex(index);
      if (row < firstRow || row > lastRow) {
        continue;
      }
      final Point size = sizes.get(offset);
      if (size == null) {
        continue;
      }
      Rectangle bounds = layout.getBounds(index, index);
      int ascent = layout.getLineMetrics(row).getAscent();
      int left = x + bounds.x;
      int top = y + layout.getLineBounds(row).y + ascent - size.y;
      byte[] bytes = images.get(offset);
      ImageData data =
          bytes == null
              ? null
              : Pictures.load(
                  bytes,
                  memory,
                  new Pictures.Scale() {
                    @Override
                    public int[] of(int width, int height) {
                      return size.x < width && size.y < height
                          ? new int[] {size.x, size.y}
                          : Pictures.fit(width, height);
                    }
                  },
                  Pictures.ON);
      if (data == null) {
        placeholder(requests.get(offset), left, top, size);
        continue;
      }
      Image image = new Image(printer, data);
      try {
        gc.drawImage(image, 0, 0, data.width, data.height, left, top, size.x, size.y);
      } finally {
        image.dispose();
      }
    }
  }

  private void placeholder(MarkdownImageRequest request, int x, int y, Point size) {
    gc.setForeground(color(Palette.LIGHT.lineNumbers()));
    gc.drawRectangle(x, y, size.x - 1, size.y - 1);
    Path name = request == null ? null : request.path().getFileName();
    String label = name == null ? (request == null ? "" : request.alt()) : name.toString();
    gc.setFont(fonts.get(false, SWT.NORMAL, 0, false));
    int pad = lines.scaled(6);
    gc.drawText(label, x + pad, y + pad, true);
  }

  private void borders(int[] edges, int x0, int top, int height) {
    int bottom = top + height - 1;
    gc.drawLine(x0 + edges[0], top, x0 + edges[edges.length - 1], top);
    gc.drawLine(x0 + edges[0], bottom, x0 + edges[edges.length - 1], bottom);
    for (int edge : edges) {
      gc.drawLine(x0 + edge, top, x0 + edge, bottom);
    }
  }

  private Color color(Rgb rgb) {
    return color ? MarkdownStyler.color(rgb) : BLACK;
  }

  /** Releases the fonts. */
  public void dispose() {
    fonts.dispose();
  }
}
