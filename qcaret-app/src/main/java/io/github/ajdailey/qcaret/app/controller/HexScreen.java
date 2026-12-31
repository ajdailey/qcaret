package io.github.ajdailey.qcaret.app.controller;

import io.github.ajdailey.qcaret.app.view.HexScroll;
import io.github.ajdailey.qcaret.app.view.HexSelection;
import io.github.ajdailey.qcaret.app.view.HexView;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.hex.HexBlocks;
import io.github.ajdailey.qcaret.core.hex.HexRow;
import io.github.ajdailey.qcaret.core.hex.HexRows;
import io.github.ajdailey.qcaret.core.hex.HexViewport;
import java.util.ArrayList;
import java.util.List;

/**
 * What one hex view shows. The wanted state is the source's cache and layout, the {@link
 * HexViewport} and the {@link HexCursor}; the shown state is the last complete {@link Frame}.
 *
 * <ul>
 *   <li>{@link #refresh} shows the wanted state when all its visible rows are cached. Otherwise it
 *       holds: the view keeps the frame's layout, top row, rows, selection, status and dimming, and
 *       only the scroll bar follows the wanted position. The end of the read refreshes again.
 *   <li>A frame owns copies of its rows, so an eviction or a replaced source leaves it paintable.
 *   <li>A hold lasts only while a read runs, and at most {@link #HOLD_MILLIS} from its start, moves
 *       of the wanted position included. After that, before the first complete frame, after a
 *       failed read, and when no read can start, the wanted state shows at once, a missing row
 *       blank.
 *   <li>The view paints and hit-tests with the one layout and top row last shown, so a click names
 *       the byte on screen.
 * </ul>
 *
 * <p>Confined to the UI thread.
 */
final class HexScreen {
  /** The longest hold; a slower read shows the wanted position with blank rows. */
  static final int HOLD_MILLIS = 300;

  /** Complete rows of one source from a top row on, the partly visible last one included. */
  private record Frame(HexBlocks blocks, HexRows layout, long topRow, List<HexRow> rows) {}

  private final HexViewport viewport;
  private final HexCursor cursor;
  private final HexReads reads;
  private final UiDispatcher ui;
  private final Runnable holdEnd =
      new Runnable() {
        @Override
        public void run() {
          release();
        }
      };
  private HexView view;
  private HexBlocks blocks;
  private HexRows layout;
  private Frame frame;

  /** {@link #frame} during a hold, else null. */
  private Frame held;

  private HexRows laidOut;
  private HexSelection selection;
  private boolean selectionDue;
  private boolean dimmed;
  private boolean shownDimmed;

  HexScreen(
      HexViewport viewport, HexCursor cursor, HexReads reads, UiDispatcher ui, HexRows layout) {
    this.viewport = viewport;
    this.cursor = cursor;
    this.reads = reads;
    this.ui = ui;
    this.layout = layout;
    this.selection = cursor.selection();
  }

  /** Returns the wanted layout. */
  HexRows layout() {
    return layout;
  }

  /** Returns the view, or null while none is attached. */
  HexView view() {
    return view;
  }

  /**
   * Shows the state in a view. A view that replaces another takes over its frame; one attached
   * after none starts without.
   *
   * @param value the view, or null for none
   */
  void attach(HexView value) {
    view = value;
    if (view == null) {
      frame = null;
      hold(null);
      return;
    }
    laidOut = null;
    selectionDue = true;
    refresh();
    if (held != null) {
      show();
    }
  }

  /** Takes another source's cache and layout. */
  void setSource(HexBlocks next, HexRows rows) {
    blocks = next;
    layout = rows;
    selectionChanged();
  }

  /** Takes another layout of the same source. */
  void setLayout(HexRows rows) {
    layout = rows;
    refresh();
  }

  /** Shows the cursor's selection, with the wanted rows. */
  void selectionChanged() {
    selectionDue = true;
    refresh();
  }

  /** Dims the rows at once; undims them once the wanted rows show. */
  void setDimmed(boolean value) {
    dimmed = value;
    if (view != null && (value || held == null)) {
      shownDimmed = value;
      view.setDimmed(value);
    }
  }

  /** Drops the frame and shows the wanted state; rows that are not cached show blank. */
  void release() {
    frame = null;
    refresh();
  }

  /**
   * Scrolls the viewport to the rows shown during a hold, so that a click acts on the byte under
   * the pointer and the wanted position is dropped.
   */
  void scrollToShown() {
    if (held != null) {
      viewport.scrollToRow(layout.rowOf(held.layout().rowStart(held.topRow())));
    }
  }

  /** Shows the wanted state, or holds the frame while its rows are read. */
  void refresh() {
    if (view == null) {
      return;
    }
    Frame next = covered() ? frame : cachedFrame();
    if (next == null && frame != null) {
      request();
      next = cachedFrame();
      if (next == null && reads.running()) {
        hold(frame);
        showScroll();
        return;
      }
    }
    frame = next;
    hold(null);
    selection = selectionDue ? cursor.selection() : selection;
    shownDimmed = dimmed;
    show();
  }

  /**
   * Returns a row of the layout shown.
   *
   * @param row a row
   * @return the row, or null when it is outside the layout or not cached; a miss starts a read
   */
  HexRow row(long row) {
    if (frame != null) {
      long index = row - frame.topRow();
      if (index >= 0 && index < frame.rows().size()) {
        return frame.rows().get((int) index);
      }
    }
    HexRows rows = held != null ? held.layout() : layout;
    HexBlocks from = held != null ? held.blocks() : blocks;
    if (from == null || row < 0 || row >= rows.rowCount()) {
      return null;
    }
    HexRow built = rows.row(row, from);
    if (built == null) {
      request();
    }
    return built;
  }

  /** Holds a frame, or ends the hold with null; the bound runs from the start of the hold. */
  private void hold(Frame value) {
    boolean running = held != null;
    held = value;
    if (value != null && !running) {
      ui.timerExec(HOLD_MILLIS, holdEnd);
    } else if (value == null && running) {
      ui.cancelTimer(holdEnd);
    }
  }

  /** Reports whether the frame already has the wanted rows, cached or evicted. */
  private boolean covered() {
    return frame != null
        && frame.blocks() == blocks
        && frame.layout() == layout
        && frame.topRow() == viewport.topRow()
        && frame.rows().size() >= wantedRows();
  }

  /** Copies the wanted rows from the cache; null when one is missing. */
  private Frame cachedFrame() {
    if (blocks == null) {
      return null;
    }
    long top = viewport.topRow();
    int count = wantedRows();
    List<HexRow> rows = new ArrayList<HexRow>(count);
    for (int i = 0; i < count; i++) {
      HexRow row = layout.row(top + i, blocks);
      if (row == null) {
        return null;
      }
      rows.add(row);
    }
    return new Frame(blocks, layout, top, rows);
  }

  /** Counts the wanted rows: those that fit and the partly visible one after them. */
  private int wantedRows() {
    return (int) Math.min(viewport.rows() + 1L, layout.rowCount() - viewport.topRow());
  }

  /** Reads the wanted rows unless they are cached. */
  private void request() {
    long start = viewport.topOffset();
    long end = Math.min(layout.size(), start + (long) wantedRows() * layout.bytesPerRow());
    reads.request(start, (int) (end - start));
  }

  /**
   * Shows the frame during a hold, else the wanted state. A layout change can resize the canvas and
   * enter {@link #refresh} again, so each step reads the fields and none depends on an earlier one.
   */
  private void show() {
    HexRows rows = held != null ? held.layout() : layout;
    if (laidOut != rows) {
      laidOut = rows;
      view.showLayout(rows);
    }
    showScroll();
    if (selectionDue) {
      selectionDue = held != null;
      view.showSelection(selection);
      view.showStatus(HexOffsetText.status(laidOut, selection));
    }
    view.setDimmed(shownDimmed);
    view.redraw();
  }

  private void showScroll() {
    view.showScroll(
        new HexScroll(
            held != null ? held.topRow() : viewport.topRow(),
            viewport.scrollbarMaximum(),
            viewport.scrollbarThumb(),
            viewport.scrollbarSelection()));
  }
}
