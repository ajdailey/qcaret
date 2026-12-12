package io.github.ajdailey.qcaret.app.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.cli.FileRequest;
import io.github.ajdailey.qcaret.app.cli.StartupRequest;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** {@link HandoffGroups}: grouping by quiet time, requests that open alone, the hold and a quit. */
class HandoffGroupsTest {
  /** Records timers; {@link #elapse} stands in for the clock passing every armed delay. */
  private static final class Timers implements UiDispatcher {
    final List<Runnable> armed = new ArrayList<Runnable>();
    final List<Integer> delays = new ArrayList<Integer>();

    @Override
    public void asyncExec(Runnable task) {
      throw new IllegalStateException("no asyncExec expected");
    }

    @Override
    public void timerExec(int delayMillis, Runnable task) {
      armed.add(task);
      delays.add(delayMillis);
    }

    @Override
    public void cancelTimer(Runnable task) {
      int at = armed.indexOf(task);
      if (at >= 0) {
        armed.remove(at);
        delays.remove(at);
      }
    }

    @Override
    public boolean isUiThread() {
      return true;
    }

    void elapse() {
      List<Runnable> due = new ArrayList<Runnable>(armed);
      armed.clear();
      delays.clear();
      for (Runnable task : due) {
        task.run();
      }
    }
  }

  /** A hold that keeps each task until the test releases it. */
  private static final class Held implements HandoffGroups.Hold {
    final List<Runnable> tasks = new ArrayList<Runnable>();

    @Override
    public void whenClear(Runnable task) {
      tasks.add(task);
    }

    void release() {
      tasks.remove(0).run();
    }
  }

  private static final Object WINDOW = new Object();

  private final Timers timers = new Timers();
  private final List<StartupRequest> opened = new ArrayList<StartupRequest>();
  private final HandoffGroups groups =
      new HandoffGroups(
          timers,
          new HandoffGroups.Opener() {
            @Override
            public void open(StartupRequest request) {
              opened.add(request);
            }
          });

  private static FileRequest file(String name) {
    return new FileRequest(Path.of(name).toAbsolutePath());
  }

  private static StartupRequest handoff(FileRequest... files) {
    return StartupRequest.handoff(List.of(files), false, null, null, null, null, null, null);
  }

  private static StartupRequest newWindow(FileRequest file) {
    return StartupRequest.handoff(List.of(file), true, null, null, null, null, null, null);
  }

  private List<List<FileRequest>> openedFiles() {
    List<List<FileRequest>> files = new ArrayList<List<FileRequest>>();
    for (StartupRequest request : opened) {
      files.add(request.files());
    }
    return files;
  }

  @Test
  void sixHandoffsInsideTheQuietTimeOpenAsOneRequestInArrivalOrder() {
    List<FileRequest> expected = new ArrayList<FileRequest>();
    for (int i = 0; i < 6; i++) {
      FileRequest each = file("f" + i + ".txt");
      expected.add(each);
      groups.add(handoff(each), WINDOW);
    }
    assertTrue(opened.isEmpty());
    assertEquals(List.of(HandoffGroups.QUIET_MILLIS), timers.delays);
    timers.elapse();
    assertEquals(List.of(expected), openedFiles());
  }

  @Test
  void aHandoffAfterTheQuietTimeIsANewRequest() {
    FileRequest a = file("a.txt");
    FileRequest b = file("b.txt");
    groups.add(handoff(a), WINDOW);
    timers.elapse();
    groups.add(handoff(b), WINDOW);
    assertEquals(List.of(List.of(a)), openedFiles());
    timers.elapse();
    assertEquals(List.of(List.of(a), List.of(b)), openedFiles());
  }

  @Test
  void aNewWindowPlacedOrDiffHandoffOpensAloneInArrivalOrder() {
    FileRequest a = file("a.txt");
    FileRequest c = file("c.txt");
    List<StartupRequest> alone =
        List.of(
            newWindow(file("n.txt")),
            StartupRequest.handoff(List.of(file("p.txt")), false, 10, 20, null, null, null, null),
            StartupRequest.handoff(
                List.of(), false, null, null, null, null, Path.of("l"), Path.of("r")));
    for (StartupRequest each : alone) {
      opened.clear();
      groups.add(handoff(a), WINDOW);
      groups.add(each, WINDOW);
      groups.add(handoff(c), WINDOW);
      timers.elapse();
      assertEquals(List.of(handoff(a), each, handoff(c)), opened);
    }
  }

  @Test
  void aHandoffForAnotherWindowClosesTheGroup() {
    FileRequest a = file("a.txt");
    FileRequest b = file("b.txt");
    groups.add(handoff(a), WINDOW);
    groups.add(handoff(b), new Object());
    timers.elapse();
    assertEquals(List.of(List.of(a), List.of(b)), openedFiles());
  }

  @Test
  void eachFileKeepsItsLineReadOnlyAndEncoding() {
    FileRequest a = new FileRequest(Path.of("a.txt").toAbsolutePath(), 3, 2, true, null);
    FileRequest b = new FileRequest(Path.of("b.txt").toAbsolutePath(), 0, 0, false, "UTF-16");
    groups.add(handoff(a), WINDOW);
    groups.add(handoff(b), WINDOW);
    timers.elapse();
    assertEquals(List.of(List.of(a, b)), openedFiles());
  }

  @Test
  void heldRequestsOpenOneAtATimeInArrivalOrder() {
    Held hold = new Held();
    groups.setHold(hold);
    StartupRequest first = newWindow(file("a.txt"));
    StartupRequest second = newWindow(file("b.txt"));
    groups.add(first, WINDOW);
    groups.add(second, WINDOW);
    assertEquals(1, hold.tasks.size());
    assertTrue(opened.isEmpty());
    hold.release();
    assertEquals(List.of(first), opened);
    hold.release();
    assertEquals(List.of(first, second), opened);
  }

  @Test
  void aQuitDuringTheWaitDropsEveryWaitingRequestAndOpensNothingLater() {
    Held hold = new Held();
    groups.setHold(hold);
    groups.add(newWindow(file("held.txt")), WINDOW);
    groups.add(newWindow(file("queued.txt")), WINDOW);
    groups.add(handoff(file("grouped.txt")), WINDOW);
    groups.stop();
    assertTrue(timers.armed.isEmpty());
    hold.release();
    groups.add(handoff(file("late.txt")), WINDOW);
    timers.elapse();
    assertTrue(opened.isEmpty());
    assertTrue(hold.tasks.isEmpty());
  }
}
