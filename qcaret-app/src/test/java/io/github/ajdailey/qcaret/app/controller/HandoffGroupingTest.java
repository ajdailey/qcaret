package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Handoffs through {@link WindowSet#receiveHandoff} and the order of a request's tabs: grouped
 * handoffs open as one request, and a request's tabs take its list order however its loads end.
 */
class HandoffGroupingTest {
  @TempDir Path temp;

  private Windows windows;
  private WindowSet set;
  private ApplicationController first;

  @BeforeEach
  void setUp() {
    windows = new Windows(temp, true);
    set = windows.set;
    first = windows.first();
  }

  @AfterEach
  void tearDown() throws Exception {
    windows.close();
  }

  /**
   * Writes files whose sizes fall with their index, so the later, smaller files tend to finish
   * loading first.
   */
  private List<Path> files(String prefix, int count) throws Exception {
    List<Path> files = new ArrayList<Path>();
    for (int i = 0; i < count; i++) {
      String line = prefix + i + " " + "x".repeat(60) + "\n";
      files.add(
          Files.writeString(temp.resolve(prefix + i + ".txt"), line.repeat((count - i) * 4000))
              .toRealPath());
    }
    return files;
  }

  private static StartupRequest handoff(Path file) {
    return StartupRequest.handoff(
        List.of(new FileRequest(file)), false, null, null, null, null, null, null);
  }

  private static List<String> labels(List<Path> files) {
    List<String> labels = new ArrayList<String>();
    for (Path file : files) {
      labels.add(file.toString());
    }
    return labels;
  }

  private void awaitTabs(final ApplicationController window, final int tabs)
      throws InterruptedException {
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.documents().count() == tabs;
          }
        },
        tabs + " tabs");
    windows.settle("open");
  }

  private void assertShows(ApplicationController window, Path file) {
    DocumentController documents = window.documents();
    int index = documents.labels().indexOf(file.toString());
    assertEquals(index, documents.activeIndex());
    assertSame(windows.view(window).tabs.get(index), windows.view(window).selected);
  }

  @Test
  void sixHandoffsOpenAsOneRequestInArrivalOrderEndingOnTheLast() throws Exception {
    Path shown = files("shown", 1).get(0);
    windows.open(first, shown);
    int before = windows.view(first).selectionChanges;
    List<Path> handed = files("handed", 6);
    for (Path file : handed) {
      set.receiveHandoff(handoff(file));
    }
    awaitTabs(first, 7);
    List<String> expected = new ArrayList<String>(labels(List.of(shown)));
    expected.addAll(labels(handed));
    assertEquals(expected, first.documents().labels());
    assertShows(first, handed.get(5));
    assertEquals(before + 1, windows.view(first).selectionChanges);
  }

  @Test
  void aHandoffAfterTheQuietTimeIsANewRequest() throws Exception {
    List<Path> handed = files("handed", 2);
    set.receiveHandoff(handoff(handed.get(0)));
    awaitTabs(first, 1);
    int before = windows.view(first).selectionChanges;
    set.receiveHandoff(handoff(handed.get(1)));
    awaitTabs(first, 2);
    assertShows(first, handed.get(1));
    assertEquals(before + 1, windows.view(first).selectionChanges);
  }

  @Test
  void aNewWindowHandoffStaysSeparateAndTheNextGroupGoesToTheNewWindow() throws Exception {
    List<Path> handed = files("handed", 3);
    set.receiveHandoff(handoff(handed.get(0)));
    set.receiveHandoff(
        StartupRequest.handoff(
            List.of(new FileRequest(handed.get(1))), true, null, null, null, null, null, null));
    set.receiveHandoff(handoff(handed.get(2)));
    windows.await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return set.windows().size() == 2 && set.windows().get(1).documents().count() == 2;
          }
        },
        "the new window's tabs");
    awaitTabs(first, 1);
    assertEquals(labels(List.of(handed.get(0))), first.documents().labels());
    // Separate requests land in load-completion order.
    assertEquals(
        Set.copyOf(labels(List.of(handed.get(1), handed.get(2)))),
        Set.copyOf(set.windows().get(1).documents().labels()));
  }

  @Test
  void aQuitDuringTheWaitOpensNothingAndLogsEachHandoff() throws Exception {
    List<Path> handed = files("handed", 2);
    final List<String> dropped = new CopyOnWriteArrayList<String>();
    Handler handler =
        new Handler() {
          @Override
          public void publish(LogRecord record) {
            if (record.getLevel() == Level.WARNING
                && record.getMessage().contains("not opened: quitting")) {
              dropped.add(record.getMessage());
            }
          }

          @Override
          public void flush() {}

          @Override
          public void close() {}
        };
    Logger log = Logger.getLogger(WindowSet.class.getName());
    log.addHandler(handler);
    try {
      set.receiveHandoff(handoff(handed.get(0)));
      set.receiveHandoff(handoff(handed.get(1)));
      windows.close();
    } finally {
      log.removeHandler(handler);
    }
    assertEquals(0, first.documents().count());
    assertEquals(2, dropped.size(), dropped.toString());
  }

  @Test
  void aRequestsTabsTakeItsListOrderAfterTheTabsOpenNow() throws Exception {
    Path shown = files("shown", 1).get(0);
    windows.open(first, shown);
    List<Path> request = files("request", 8);
    first.documents().open(request);
    awaitTabs(first, 9);
    List<String> expected = new ArrayList<String>(labels(List.of(shown)));
    expected.addAll(labels(request));
    assertEquals(expected, first.documents().labels());
    assertShows(first, request.get(7));
  }

  @Test
  void aCommandLineRequestTakesItsListOrder() throws Exception {
    List<Path> request = files("argument", 8);
    List<FileRequest> files = new ArrayList<FileRequest>();
    for (Path file : request) {
      files.add(new FileRequest(file));
    }
    first
        .documents()
        .openFiles(files, Opening.Source.LAUNCH, first.documents().opener().patience());
    awaitTabs(first, 8);
    assertEquals(labels(request), first.documents().labels());
    assertTrue(windows.view(first).selectionChanges <= 2);
  }
}
