package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.view.ChangeChoice;
import io.github.ajdailey.qcaret.app.view.ChangeQuestion;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * {@link ModalShells}: the innermost owner, the waits for a modal shell, a native dialog and a
 * disposed window, and a slot's deferred prompt. Ownership and visibility are read through SWT;
 * Xvfb has no window manager, so screen stacking is not checked.
 */
@Tag("swt")
class ModalShellsTest {
  private static final Duration BOUND = Duration.ofSeconds(10);

  private Display display;
  private SwtUiDispatcher ui;
  private Shell window;
  private Shell other;
  private final List<String> ran = new ArrayList<String>();

  @BeforeEach
  void open() {
    display = new Display();
    ui = new SwtUiDispatcher(display);
    window = new Shell(display);
    window.setText("window");
    window.open();
    other = new Shell(display);
    other.setText("other");
    other.open();
  }

  @AfterEach
  void close() {
    display.dispose();
  }

  private Shell modal(Shell owner, String title) {
    Shell shell = new Shell(owner, SWT.DIALOG_TRIM | SWT.APPLICATION_MODAL);
    shell.setText(title);
    shell.open();
    return shell;
  }

  private Runnable record(final String name) {
    return new Runnable() {
      @Override
      public void run() {
        ran.add(name);
      }
    };
  }

  private Supplier<Shell> current(final Shell shell) {
    return new Supplier<Shell>() {
      @Override
      public Shell get() {
        return shell;
      }
    };
  }

  private void until(BooleanSupplier condition, String what) {
    assertTrue(EventLoop.runUntil(display, condition, BOUND), what);
  }

  private BooleanSupplier ran(final String name) {
    return new BooleanSupplier() {
      @Override
      public boolean getAsBoolean() {
        return ran.contains(name);
      }
    };
  }

  @Test
  void theOwnerIsTheInnermostVisibleModal() {
    assertSame(window, ModalShells.owner(window));
    Shell outer = modal(window, "outer");
    Shell inner = modal(outer, "inner");
    assertSame(inner, ModalShells.owner(window));
    inner.setVisible(false);
    assertSame(outer, ModalShells.owner(window));
  }

  @Test
  void whenClearRunsAtOnceWithNoModal() {
    ModalShells.whenClear(ui, current(window), record("task"));
    assertEquals(List.of("task"), ran);
    assertFalse(ModalShells.shown(display));
  }

  @Test
  void whenClearWaitsForAModalOfAnyWindow() {
    Shell own = modal(window, "own");
    ModalShells.whenClear(ui, current(window), record("own"));
    assertTrue(ran.isEmpty());
    own.dispose();
    until(ran("own"), "the task after the window's modal closed");
    Shell elsewhere = modal(other, "elsewhere");
    ModalShells.whenClear(ui, display, record("display"));
    assertTrue(ran.size() == 1 && ModalShells.shown(display));
    elsewhere.dispose();
    until(ran("display"), "the task after the other window's modal closed");
  }

  @Test
  void whenReachableRunsOverTheWindowsOwnModalAndWaitsForAnother() {
    Shell own = modal(window, "own");
    ModalShells.whenReachable(ui, current(window), record("own"));
    assertEquals(List.of("own"), ran);
    own.dispose();
    Shell elsewhere = modal(other, "elsewhere");
    ModalShells.whenReachable(ui, current(window), record("later"));
    assertEquals(List.of("own"), ran);
    elsewhere.dispose();
    until(ran("later"), "the task after the other window's modal closed");
  }

  @Test
  void aNativeDialogHoldsTheWait() {
    Shell top = NativeDialogs.enter(other);
    ModalShells.whenReachable(ui, current(window), record("task"));
    assertTrue(ran.isEmpty());
    NativeDialogs.leave(top);
    until(ran("task"), "the task after the native dialog returned");
  }

  @Test
  void aWindowDisposedWhileWaitingRunsTheTask() {
    modal(other, "elsewhere");
    ModalShells.whenClear(ui, current(window), record("task"));
    window.dispose();
    until(ran("task"), "the task for a disposed window");
  }

  @Test
  void aPromptClosedWhileWaitingNeverOpens() {
    Shell elsewhere = modal(other, "elsewhere");
    Runnable close =
        ModalShells.whenClearClosable(
            ui,
            current(window),
            new Supplier<Runnable>() {
              @Override
              public Runnable get() {
                ran.add("opened");
                return record("closed");
              }
            });
    close.run();
    elsewhere.dispose();
    EventLoop.runUntil(display, ran("opened"), Duration.ofMillis(4 * ModalShells.RECHECK_MILLIS));
    assertTrue(ran.isEmpty(), ran.toString());
  }

  @Test
  void anOpenPromptCloses() {
    Runnable close =
        ModalShells.whenClearClosable(
            ui,
            current(window),
            new Supplier<Runnable>() {
              @Override
              public Runnable get() {
                ran.add("opened");
                return record("closed");
              }
            });
    close.run();
    assertEquals(List.of("opened", "closed"), ran);
  }

  @Test
  void theStackingCheckNamesAShellNotOwnedByAVisibleModal() {
    Shell dialog = modal(window, "dialog");
    Shell owned = new Shell(dialog);
    Shell tool = new Shell(window);
    tool.setText("tool");
    assertNull(ModalStackingCheck.violation(owned));
    assertEquals("'tool' over 'dialog'", ModalStackingCheck.violation(tool));
  }

  @Test
  void aSlotsChangePromptWaitsForAModalInAnotherWindow() {
    MainWindow main = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    main.place(
        new WindowGeometry.Request(0, 0, 800, 500),
        new WindowGeometry.Request(null, null, null, null));
    main.open();
    MainWindowSlot slot = new MainWindowSlot(main);
    Shell elsewhere = modal(other, "elsewhere");
    final List<ChangeChoice> answers = new ArrayList<ChangeChoice>();
    slot.askExternalChange(
        "mock.txt",
        ChangeQuestion.EDITED,
        new Consumer<ChangeChoice>() {
          @Override
          public void accept(ChangeChoice choice) {
            answers.add(choice);
          }
        });
    assertNull(main.changeDialog());
    elsewhere.dispose();
    until(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return main.changeDialog() != null;
          }
        },
        "the prompt after the modal closed");
    assertNotNull(main.changeDialog().shell());
    assertTrue(main.changeDialog().shell().isVisible());
    assertTrue(answers.isEmpty());
  }

  /** A file dialog that waited for its folder opens over a dialog that showed before only. */
  @Test
  void openedReportsAModalOrNativeDialogShownSince() {
    Shell before = modal(window, "before");
    List<Shell> modals = ModalShells.modals(display);
    assertEquals(List.of(before), modals);
    assertFalse(ModalShells.opened(display, modals));
    Shell inner = modal(before, "inner");
    assertTrue(ModalShells.opened(display, modals));
    inner.dispose();
    assertFalse(ModalShells.opened(display, modals));
    Shell top = NativeDialogs.enter(before);
    assertTrue(ModalShells.opened(display, modals));
    NativeDialogs.leave(top);
    before.dispose();
    assertFalse(ModalShells.opened(display, modals));
  }

  @Test
  void aConfirmDialogRunsItsActionOnTheActionButtonOnly() {
    ConfirmDialog dialog =
        new ConfirmDialog(window, "mock title", "mock & question", "&Mock", record("accepted"));
    dialog.open();
    assertTrue(ModalShells.modal(dialog.shell()));
    assertFalse(dialog.shell().getDefaultButton() == dialog.accept());
    dialog.shell().close();
    assertEquals(List.of(), ran);
    dialog = new ConfirmDialog(window, "mock title", "mock", "&Mock", record("accepted"));
    dialog.open();
    dialog.accept().notifyListeners(SWT.Selection, new Event());
    assertEquals(List.of("accepted"), ran);
    assertTrue(dialog.shell().isDisposed());
  }
}
