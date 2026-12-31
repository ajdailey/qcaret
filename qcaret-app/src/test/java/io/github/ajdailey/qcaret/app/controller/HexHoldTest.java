package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.view.ClipboardService;
import io.github.ajdailey.qcaret.app.view.HexKey;
import io.github.ajdailey.qcaret.app.view.HexSelection;
import io.github.ajdailey.qcaret.app.view.ManualUiDispatcher;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.core.hex.HexBlocks;
import io.github.ajdailey.qcaret.core.hex.HexRow;
import io.github.ajdailey.qcaret.core.hex.HexSource;
import io.github.ajdailey.qcaret.core.hex.HexSourceChangedException;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

/**
 * The frame a hex view keeps while other rows are read ({@link HexScreen}). Each read of a {@link
 * Source} waits for the test, so every assertion between a move and {@link Source#release} sees the
 * hold; the timer that ends a hold waits for {@link ManualUiDispatcher#runLongTimers}.
 */
class HexHoldTest {
  private static final Duration BOUND = Duration.ofSeconds(30);
  private static final int BLOCK = HexBlocks.BLOCK_BYTES;
  private static final int BLOCK_ROWS = BLOCK / 16;

  /** Rows that fit; a paint asks for one more, partly visible. */
  private static final int FIT = 4;

  private final ManualUiDispatcher ui = new ManualUiDispatcher();
  private final List<Throwable> failures = new CopyOnWriteArrayList<Throwable>();
  private final Workers workers =
      new Workers(
          2,
          new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
              failures.add(error);
            }
          });
  private final Host host = new Host();

  /** Queues on {@link #ui}, counts the read ends that ran and holds each timer for the test. */
  private final UiDispatcher counting =
      new UiDispatcher() {
        @Override
        public void asyncExec(final Runnable task) {
          ui.asyncExec(
              new Runnable() {
                @Override
                public void run() {
                  task.run();
                  ended++;
                }
              });
        }

        @Override
        public void timerExec(int delayMillis, Runnable task) {
          delays.add(delayMillis);
          ui.timerExec(ManualUiDispatcher.LONG_MILLIS, task);
        }

        @Override
        public void cancelTimer(Runnable task) {
          ui.cancelTimer(task);
        }

        @Override
        public boolean isUiThread() {
          return ui.isUiThread();
        }
      };

  private final List<Integer> delays = new ArrayList<Integer>();
  private int ended;
  private HexController c;
  private FakeHexView view;

  /** Bytes that differ between sources and blocks; each read waits for a permit. */
  private static final class Source implements HexSource {
    final long size;
    final int salt;
    final Semaphore permits = new Semaphore(0);
    final List<Long> reads = new CopyOnWriteArrayList<Long>();
    volatile IOException failure;

    Source(long size, int salt) {
      this.size = size;
      this.salt = salt;
    }

    byte at(long position) {
      return (byte) (position + position / BLOCK * 7 + salt);
    }

    void release(int count) {
      permits.release(count);
    }

    @Override
    public long size() {
      return size;
    }

    @Override
    public Charset charset() {
      return StandardCharsets.ISO_8859_1;
    }

    @Override
    public void read(long position, byte[] dst, int length, BitSet replaced) throws IOException {
      reads.add(position);
      try {
        if (!permits.tryAcquire(BOUND.toSeconds(), TimeUnit.SECONDS)) {
          throw new IllegalStateException("read of " + position + " never released");
        }
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IOException(e);
      }
      IOException error = failure;
      if (error != null) {
        throw error;
      }
      for (int i = 0; i < length; i++) {
        dst[i] = at(position + i);
      }
      if (replaced != null) {
        replaced.clear(0, length);
      }
    }
  }

  private static final class Host implements HexController.Host {
    int changed;

    @Override
    public ClipboardService clipboard() {
      throw new UnsupportedOperationException();
    }

    @Override
    public void selectionChanged(HexSelection selection) {
      // Nothing follows the caret.
    }

    @Override
    public void focusChanged(boolean focused) {
      // Not read.
    }

    @Override
    public void sourceChanged() {
      changed++;
    }

    @Override
    public void noticeAction() {
      // Not pressed.
    }

    @Override
    public void viewClosed() {
      // Not read.
    }
  }

  @AfterEach
  void close() {
    c.dispose();
    workers.close();
    assertTrue(failures.isEmpty(), failures.toString());
  }

  /** Opens a source and shows its first frame. */
  private void open(Source source) throws InterruptedException {
    c = new HexController(workers, counting, host, true, 16);
    c.setSource(source);
    view = new FakeHexView(c, "t");
    c.attach(view);
    c.resized(FIT);
    source.release(1);
    awaitFrame(source, 0);
  }

  private void await(BooleanSupplier condition, String what) throws InterruptedException {
    assertTrue(ui.runUntil(condition, BOUND), what);
  }

  private void awaitFrame(final Source source, final long top) throws InterruptedException {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return shows(source, top);
          }
        },
        "source " + source.salt + " at row " + top);
  }

  private void awaitReads(final Source source, final int count) throws InterruptedException {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return source.reads.size() >= count;
          }
        },
        count + " reads");
  }

  /** Waits until the ends of a number of reads, dropped ones included, ran on the UI thread. */
  private void awaitEnded(final int count) throws InterruptedException {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return ended >= count;
          }
        },
        count + " read ends");
  }

  /** Paints as the canvas does; true when every row shows the source's bytes from a top row on. */
  private boolean shows(Source source, long top) {
    if (view.rows.size() != source.size || view.scroll.topRow() != top) {
      return false;
    }
    for (long r = top; r < Math.min(view.rows.rowCount(), top + FIT + 1); r++) {
      HexRow row = c.row(r);
      if (row == null
          || row.offset() != view.rows.rowStart(r)
          || row.length() != view.rows.rowLength(r)) {
        return false;
      }
      for (int i = 0; i < row.length(); i++) {
        if (row.bytes()[i] != source.at(row.offset() + i)) {
          return false;
        }
      }
    }
    return true;
  }

  private void assertHolds(Source source, long top, HexSelection selection) {
    assertTrue(shows(source, top), "the frame at row " + top);
    assertEquals(selection, view.selection);
  }

  private static HexSelection caret(long offset) {
    return new HexSelection(offset, offset, false);
  }

  @Test
  void aJumpKeepsTheFrameUntilItsRowsAreRead() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    String status = view.status;
    long offset = 3L * BLOCK + 5;
    c.goToOffset();
    view.offsetAnswer.accept(Long.toString(offset));
    long top = offset / 16 - FIT + 1;
    assertHolds(source, 0, caret(0));
    assertEquals(status, view.status);
    assertEquals(top, view.scroll.selection());
    awaitReads(source, 2);
    source.release(2);
    awaitFrame(source, top);
    assertEquals(caret(offset), view.selection);
    assertFalse(status.equals(view.status), view.status);
  }

  @Test
  void aSourceChangeKeepsTheFrameAndItsDimming() throws Exception {
    Source first = new Source(4L * BLOCK, 1);
    open(first);
    Source larger = new Source(6L * BLOCK, 2);
    c.setDimmed(true);
    c.setSource(larger);
    c.setDimmed(false);
    c.select(20, 22);
    assertHolds(first, 0, caret(0));
    assertTrue(view.dimmed);
    assertEquals(6 * BLOCK_ROWS, view.scroll.maximum());
    larger.release(1);
    awaitFrame(larger, 0);
    assertEquals(new HexSelection(20, 22, false), view.selection);
    assertFalse(view.dimmed);
  }

  @Test
  void aSmallerSourceClampsThePositionWhenItShows() throws Exception {
    Source first = new Source(4L * BLOCK, 1);
    open(first);
    first.release(1);
    c.key(HexKey.SOURCE_END, false);
    long end = 4L * BLOCK_ROWS - FIT;
    awaitFrame(first, end);
    Source smaller = new Source(100, 2);
    c.setSource(smaller);
    assertHolds(first, end, caret(first.size));
    smaller.release(1);
    awaitFrame(smaller, 3);
    assertEquals(caret(100), view.selection);
  }

  @Test
  void anEmptySourceShowsAtOnce() throws Exception {
    open(new Source(4L * BLOCK, 1));
    c.setDimmed(true);
    c.setSource(new Source(0, 2));
    c.setDimmed(false);
    assertEquals(0, view.rows.size());
    assertEquals(caret(0), view.selection);
    assertFalse(view.dimmed);
    assertNull(c.row(0));
  }

  @Test
  void aReplacedSourceNeverShows() throws Exception {
    Source first = new Source(4L * BLOCK, 1);
    open(first);
    Source second = new Source(5L * BLOCK, 2);
    c.setSource(second);
    assertHolds(first, 0, caret(0));
    awaitReads(second, 1);
    Source third = new Source(6L * BLOCK, 3);
    c.setSource(third);
    awaitReads(third, 1);
    second.release(1);
    awaitEnded(2);
    assertHolds(first, 0, caret(0));
    third.release(1);
    awaitFrame(third, 0);
  }

  @Test
  void aDragShowsOnlyItsLastPosition() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    for (int block = 1; block <= 3; block++) {
      c.scrolled(block * BLOCK_ROWS + 9);
      assertEquals(block * BLOCK_ROWS + 9, view.scroll.selection());
      assertHolds(source, 0, caret(0));
    }
    awaitReads(source, 2);
    source.release(1);
    awaitReads(source, 3);
    assertHolds(source, 0, caret(0));
    assertEquals(3 * BLOCK_ROWS + 9, view.scroll.selection());
    source.release(1);
    awaitFrame(source, 3 * BLOCK_ROWS + 9);
    assertEquals(List.of(0L, (long) BLOCK, 3L * BLOCK), source.reads);
  }

  @Test
  void aSlowReadEndsTheHoldAndFillsTheRowsLater() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    c.scrolled(BLOCK_ROWS);
    c.scrolled(2 * BLOCK_ROWS);
    c.clicked(3, false, false);
    assertTrue(ui.longTimerDelays().isEmpty(), "a click ends the hold and its timer");
    c.scrolled(2 * BLOCK_ROWS);
    awaitReads(source, 2);
    c.scrolled(3 * BLOCK_ROWS);
    assertHolds(source, 0, caret(3));
    assertEquals(List.of(HexScreen.HOLD_MILLIS, HexScreen.HOLD_MILLIS), delays);
    ui.runLongTimers();
    assertEquals(3 * BLOCK_ROWS, view.scroll.topRow());
    assertEquals(0, view.paint());
    c.scrolled(4 * BLOCK_ROWS);
    assertEquals(4 * BLOCK_ROWS, view.scroll.topRow());
    assertEquals(0, view.paint());
    assertTrue(ui.longTimerDelays().isEmpty(), "nothing held");
    source.release(2);
    awaitFrame(source, 4 * BLOCK_ROWS);
    c.scrolled(5 * BLOCK_ROWS);
    assertHolds(source, 4 * BLOCK_ROWS, caret(3));
    assertEquals(1, ui.longTimerDelays().size());
    source.release(1);
    awaitFrame(source, 5 * BLOCK_ROWS);
    assertTrue(ui.longTimerDelays().isEmpty(), "the read ended the hold");
  }

  @Test
  void aSlowSourceChangeEndsTheHold() throws Exception {
    open(new Source(4L * BLOCK, 1));
    Source second = new Source(5L * BLOCK, 2);
    c.setDimmed(true);
    c.setSource(second);
    c.setDimmed(false);
    ui.runLongTimers();
    assertEquals(second.size, view.rows.size());
    assertFalse(view.dimmed);
    assertEquals(0, view.paint());
    second.release(1);
    awaitFrame(second, 0);
  }

  @Test
  void aFailedReadShowsTheWantedPositionBlank() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    source.failure = new IOException("mock failure");
    c.scrolled(2 * BLOCK_ROWS);
    assertHolds(source, 0, caret(0));
    source.release(1);
    awaitMessage(UiText.HEX_READ_FAILED.format("mock failure"));
    assertEquals(2 * BLOCK_ROWS, view.scroll.topRow());
    assertEquals(0, view.paint());
    c.scrolled(3 * BLOCK_ROWS);
    assertEquals(3 * BLOCK_ROWS, view.scroll.topRow());
    assertEquals(0, view.paint());
  }

  private void awaitMessage(final String text) throws InterruptedException {
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return view.messages.contains(text);
          }
        },
        text);
  }

  @Test
  void aChangedFileDropsTheFrame() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    source.failure = new HexSourceChangedException("changed");
    c.scrolled(2 * BLOCK_ROWS);
    view.paint();
    source.release(1);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return host.changed == 1;
          }
        },
        "change reported");
    assertEquals(2 * BLOCK_ROWS, view.scroll.topRow());
    assertEquals(0, view.paint());
  }

  @Test
  void aReadThatCannotStartDoesNotHold() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    workers.close();
    c.scrolled(2 * BLOCK_ROWS);
    assertEquals(2 * BLOCK_ROWS, view.scroll.topRow());
    assertEquals(0, view.paint());
  }

  @Test
  void aReplacementViewAndATallerOneTakeOverTheFrame() throws Exception {
    Source first = new Source(4L * BLOCK, 1);
    open(first);
    c.setDimmed(true);
    c.setSource(new Source(5L * BLOCK, 2));
    c.setDimmed(false);
    view = new FakeHexView(c, "t");
    c.attach(view);
    assertHolds(first, 0, caret(0));
    assertTrue(view.dimmed);
    assertFalse(view.status.isEmpty());
    c.resized(3 * FIT);
    assertHolds(first, 0, caret(0));
    HexRow added = c.row(3 * FIT);
    assertNotNull(added);
    assertEquals(first.at(added.offset()), added.bytes()[0]);
  }

  @Test
  void theFrameOutlivesTheEvictionOfItsBlocks() throws Exception {
    Source source = new Source(40L * BLOCK, 1);
    open(source);
    int last = HexBlocks.CAPACITY + 2;
    for (int block = 1; block <= last; block++) {
      c.scrolled(block * BLOCK_ROWS);
      assertHolds(source, 0, caret(0));
      if (block > 1) {
        source.release(1);
      }
      awaitReads(source, block + 1);
    }
    source.release(1);
    awaitFrame(source, last * BLOCK_ROWS);
    int reads = source.reads.size();
    c.scrolled(0);
    awaitReads(source, reads + 1);
    assertEquals(0L, source.reads.get(reads));
    source.release(1);
  }

  @Test
  void aClickDuringAJumpActsOnTheRowsShown() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    c.scrolled(2 * BLOCK_ROWS);
    assertHolds(source, 0, caret(0));
    awaitReads(source, 2);
    c.clicked(20, false, false);
    assertHolds(source, 0, caret(20));
    assertEquals(0, view.scroll.selection());
    c.dragged(23);
    assertHolds(source, 0, new HexSelection(20, 24, false));
    source.release(1);
    awaitEnded(2);
    assertHolds(source, 0, new HexSelection(20, 24, false));
  }

  @Test
  void aClickDuringASourceChangeStaysInsideTheNewSource() throws Exception {
    Source first = new Source(4L * BLOCK, 1);
    open(first);
    Source smaller = new Source(30, 2);
    c.setSource(smaller);
    c.clicked(60, false, false);
    assertEquals(caret(30), c.selection());
    c.dragged(70);
    assertEquals(caret(30), c.selection());
    assertHolds(first, 0, caret(0));
    smaller.release(1);
    awaitFrame(smaller, 0);
    assertEquals(caret(30), view.selection);
  }

  @Test
  void aKeyDuringAHoldMovesOnFromTheWantedPosition() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    c.key(HexKey.SOURCE_END, false);
    c.key(HexKey.LEFT, false);
    assertHolds(source, 0, caret(0));
    source.release(1);
    awaitFrame(source, 8L * BLOCK_ROWS - FIT);
    assertEquals(caret(source.size - 1), view.selection);
  }

  @Test
  void bytesPerRowChangesWithItsRows() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    source.release(1);
    c.scrolled(BLOCK_ROWS - FIT - 1);
    awaitFrame(source, BLOCK_ROWS - FIT - 1);
    source.permits.drainPermits();
    int reads = source.reads.size();
    c.setBytesPerRow(32);
    assertEquals(16, view.rows.bytesPerRow());
    assertHolds(source, BLOCK_ROWS - FIT - 1, caret(0));
    awaitReads(source, reads + 1);
    source.release(1);
    awaitFrame(source, (BLOCK_ROWS - FIT - 1) / 2);
    assertEquals(32, view.rows.bytesPerRow());
  }

  @Test
  void thePartlyVisibleLastRowIsReadToo() throws Exception {
    Source source = new Source(8L * BLOCK, 1);
    open(source);
    c.scrolled(BLOCK_ROWS - FIT);
    assertHolds(source, 0, caret(0));
    source.release(1);
    awaitFrame(source, BLOCK_ROWS - FIT);
  }
}
