package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.controller.EncodingChoices;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.eclipse.swt.SWT;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * The Other cascade's fill: in order, at most {@link EncodingCascade#SLICE} items per UI turn,
 * stopped by a disposed shell or a rebuild. Each {@code readAndDispatch} runs one posted task.
 */
@Tag("swt")
class EncodingCascadeTest {
  /** Turns a fill may take; the runtime lists a few hundred charsets. */
  private static final int TURNS = 10_000;

  private Display display;
  private Shell shell;
  private EncodingChoices choices;

  @BeforeEach
  void open() {
    display = new Display();
    shell = new Shell(display);
    choices = EncodingChoices.available();
  }

  @AfterEach
  void close() {
    display.dispose();
  }

  private EncodingCascade built(Menu menu) {
    EncodingCascade cascade = new EncodingCascade(null, shell, null, false);
    cascade.build(menu, UiText.MENU_SAVE_ENCODING);
    return cascade;
  }

  private List<String> expected() {
    Set<String> common = new HashSet<String>();
    for (Charset charset : EncodingChoices.commonCharsets()) {
      common.add(charset.name());
    }
    List<String> names = new ArrayList<String>();
    for (Charset charset : choices.other()) {
      if (common.add(charset.name())) {
        names.add(charset.name().replace("&", "&&"));
      }
    }
    return names;
  }

  private static List<String> texts(Menu menu) {
    List<String> texts = new ArrayList<String>();
    for (MenuItem item : menu.getItems()) {
      texts.add(item.getText());
    }
    return texts;
  }

  /** Runs posted tasks until none is left. */
  private void drain() {
    int turns = 0;
    while (display.readAndDispatch()) {
      turns++;
      assertTrue(turns < TURNS, "still dispatching");
    }
  }

  @Test
  void otherFillsInOrderASliceAtATime() {
    EncodingCascade cascade = built(new Menu(shell, SWT.POP_UP));
    MenuItem other = cascade.other();
    cascade.fill(choices);
    cascade.fill(choices);
    assertEquals(0, other.getMenu().getItemCount());
    int previous = 0;
    int turns = 0;
    while (!other.getEnabled()) {
      display.readAndDispatch();
      int count = other.getMenu().getItemCount();
      assertTrue(count - previous <= EncodingCascade.SLICE, (count - previous) + " in one turn");
      previous = count;
      turns++;
      assertTrue(turns < TURNS, "Other still disabled at " + count + " items");
    }
    assertTrue(turns > 1, turns + " turns");
    assertEquals(expected(), texts(other.getMenu()));
    drain();
    assertEquals(expected(), texts(other.getMenu()));
  }

  @Test
  void aShellDisposedMidFillStopsIt() {
    EncodingCascade cascade = built(new Menu(shell, SWT.POP_UP));
    MenuItem other = cascade.other();
    cascade.fill(choices);
    while (other.getMenu().getItemCount() == 0) {
      assertTrue(display.readAndDispatch(), "no slice ran");
    }
    shell.dispose();
    drain();
    assertTrue(other.isDisposed());
  }

  @Test
  void aRebuildMidFillStopsTheEarlierFill() {
    Menu first = new Menu(shell, SWT.POP_UP);
    EncodingCascade cascade = built(first);
    MenuItem stale = cascade.other();
    cascade.fill(choices);
    assertTrue(display.readAndDispatch(), "no slice ran");
    int partial = stale.getMenu().getItemCount();
    cascade.build(new Menu(shell, SWT.POP_UP), UiText.MENU_SAVE_ENCODING);
    cascade.fill(choices);
    drain();
    assertEquals(partial, stale.getMenu().getItemCount());
    assertFalse(stale.getEnabled());
    assertTrue(cascade.other().getEnabled());
    assertEquals(expected(), texts(cascade.other().getMenu()));
  }
}
