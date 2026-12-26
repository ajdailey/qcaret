package io.github.ajdailey.qcaret.ui.swt;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.ajdailey.qcaret.app.command.CommandGroup;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.config.ConfigStore;
import io.github.ajdailey.qcaret.app.config.Preferences;
import io.github.ajdailey.qcaret.app.config.SettingsLocation;
import io.github.ajdailey.qcaret.app.config.SettingsMode;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.core.concurrent.MemoryBudget;
import io.github.ajdailey.qcaret.core.concurrent.Workers;
import io.github.ajdailey.qcaret.ui.swt.platform.Contrast;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.eclipse.swt.SWT;
import org.eclipse.swt.graphics.ImageData;
import org.eclipse.swt.graphics.RGB;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.MenuItem;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;

/**
 * The Tools menu in a real window: its place before Window and its cascades, the Generate dialog
 * hashing as typed, and Verify Checksums over the open document. With {@code qcaret.rm.out} set,
 * writes light and dark screenshots of both dialogs there.
 */
@Tag("swt")
class ChecksumSurfaceTest {
  private static final Duration BOUND = Duration.ofSeconds(60);
  private static final String ABC_SHA256 =
      "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";

  @TempDir Path temp;

  private Display display;
  private Workers workers;
  private MainWindow window;
  private ApplicationController controller;
  private final AtomicReference<Throwable> failure = new AtomicReference<Throwable>();

  @BeforeEach
  void open() {
    display = new Display();
    workers =
        new Workers(
            2,
            new Thread.UncaughtExceptionHandler() {
              @Override
              public void uncaughtException(Thread thread, Throwable error) {
                failure.set(error);
              }
            });
    window = new MainWindow(display, Palette.LIGHT, new RecordingPrograms());
    controller =
        new ApplicationController(
            workers,
            new SwtUiDispatcher(display),
            window,
            new ConfigStore(new SettingsLocation(SettingsMode.EXPLICIT, temp.resolve("conf"))),
            Preferences.DEFAULTS,
            SwtThemeService.open(display, ThemeMode.LIGHT),
            new MemoryBudget(Runtime.getRuntime().maxMemory(), 60),
            Keymap.defaults(PlatformTraits.PLATFORM.macKeys()),
            false);
    window.attach(controller);
    window.place(new WindowGeometry.Request(null, null, 1000, 500), null);
    window.open();
  }

  @AfterEach
  void close() {
    try {
      controller.documents().dispose();
      workers.close();
    } finally {
      display.dispose();
      assertNull(failure.get());
    }
  }

  private void await(BooleanSupplier condition, String what) {
    assertTrue(EventLoop.runUntil(display, condition, BOUND), what);
  }

  private void openFile(Path file) {
    final int before = window.tabs().getItemCount();
    controller.documents().open(List.of(file));
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return window.tabs().getItemCount() == before + 1
                && controller.documents().loading() == 0;
          }
        },
        "opened");
  }

  /** Writes a list of good.txt (OK), bad.txt (FAILED) and gone.txt (MISSING) and opens it. */
  private void openList() throws Exception {
    Files.writeString(temp.resolve("good.txt"), "abc", StandardCharsets.US_ASCII);
    Files.writeString(temp.resolve("bad.txt"), "abd", StandardCharsets.US_ASCII);
    Path list = temp.resolve("SHA256SUMS");
    Files.writeString(
        list,
        ABC_SHA256 + "  good.txt\n" + ABC_SHA256 + "  bad.txt\n" + ABC_SHA256 + "  gone.txt\n",
        StandardCharsets.UTF_8);
    openFile(list);
  }

  private ChecksumDialog verified() {
    controller.execute(CommandId.VERIFY_CHECKSUMS);
    final ChecksumDialog dialog = window.checksumDialog();
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return !dialog.status().isEmpty();
          }
        },
        "verified");
    return dialog;
  }

  private HashTextDialog hashed(CommandId command, String text, final String expected) {
    controller.execute(command);
    final HashTextDialog dialog = window.hashTextDialog();
    dialog.field().setText(text);
    await(
        new BooleanSupplier() {
          @Override
          public boolean getAsBoolean() {
            return dialog.hash().equals(expected);
          }
        },
        "hashed");
    return dialog;
  }

  @Test
  void theToolsMenuSitsBeforeMacrosAndWindowWithACascadePerAlgorithm() {
    List<String> headers = new ArrayList<String>();
    MenuItem tools = null;
    for (MenuItem header : window.shell().getMenuBar().getItems()) {
      headers.add(header.getText());
      if (header.getText().equals(CommandGroup.TOOLS.label())) {
        tools = header;
      }
    }
    assertEquals(
        headers.indexOf(CommandGroup.MACROS.label()) - 1,
        headers.indexOf(CommandGroup.TOOLS.label()),
        headers.toString());
    assertEquals(
        headers.indexOf(CommandGroup.WINDOW.label()) - 1,
        headers.indexOf(CommandGroup.MACROS.label()),
        headers.toString());
    List<String> cascades = new ArrayList<String>();
    for (MenuItem item : tools.getMenu().getItems()) {
      if (item.getMenu() != null) {
        cascades.add(item.getText());
        assertTrue(item.getEnabled(), item.getText());
        assertNull(item.getToolTipText(), item.getText());
        assertEquals(3, item.getMenu().getItemCount(), item.getText());
      }
    }
    assertEquals(List.of("&MD5", "SHA-&1", "SHA-&256", "SHA-&512"), cascades);
  }

  @Test
  void generateHashesAsTypedAndEscCloses() {
    HashTextDialog dialog = hashed(CommandId.SHA256_TEXT, "abc", ABC_SHA256);
    Event escape = new Event();
    escape.detail = SWT.TRAVERSE_ESCAPE;
    dialog.shell().notifyListeners(SWT.Traverse, escape);
    assertTrue(dialog.shell().isDisposed());
  }

  @Test
  void verifyShowsEachLineAndTheTotals() throws Exception {
    openList();
    ChecksumDialog dialog = verified();
    assertEquals(
        "good.txt: OK"
            + Text.DELIMITER
            + "bad.txt: FAILED"
            + Text.DELIMITER
            + "gone.txt: MISSING"
            + Text.DELIMITER,
        dialog.lines());
    assertEquals("1 OK, 1 FAILED, 1 MISSING, 0 unreadable, 0 lines not parsed.", dialog.status());
    assertFalse(dialog.progress().shown());
  }

  /**
   * Lines added to the empty field, then after existing lines, keep its monospace font and a
   * readable color in both themes. On cocoa (SWT 3.136) {@code Text.append} on an empty field drew
   * Helvetica in black, unreadable on the dark field.
   */
  @Test
  void addedLinesKeepTheMonospaceFontAndAReadableColor() throws Exception {
    openList();
    for (String theme : new String[] {"light", "dark"}) {
      if (theme.equals("dark")) {
        controller.execute(CommandId.THEME_DARK);
      }
      ChecksumDialog dialog = verified();
      dialog.clear("mock");
      // Blank lines keep the two text lines and the caret apart in the print.
      dialog.addLines(List.of("MMMMMMMMMMMM", ""));
      dialog.addLines(List.of("iiiiiiiiiiii", ""));
      Text field = dialog.field();
      // The client area, which starts inside the border, less one pixel on each side.
      int border = field.getBorderWidth();
      Rectangle client = field.getClientArea();
      final Rectangle area =
          new Rectangle(border + 1, border + 1, client.width - 2, client.height - 2);
      assertTrue(EventLoop.awaitPaint(display, field, BOUND), "painted " + theme);
      ImageData data =
          ControlPrint.until(
              display,
              field,
              new Predicate<ImageData>() {
                @Override
                public boolean test(ImageData printed) {
                  return inkBands(printed, area, Pixels.mode(printed, area)).size() >= 2;
                }
              });
      assertNotNull(data, "printed " + theme);
      List<int[]> bands = inkBands(data, area, Pixels.mode(data, area));
      StringBuilder found = new StringBuilder();
      for (int[] band : bands) {
        found.append(" row ").append(band[0]).append(" x ").append(band[1]);
        found.append('-').append(band[2]);
      }
      assertTrue(
          bands.size() >= 2,
          theme
              + " lines drawn in "
              + area
              + " of "
              + data.width
              + "x"
              + data.height
              + ":"
              + found);
      int[] wide = bands.get(0);
      int[] narrow = bands.get(1);
      assertTrue(wide[3] >= 3, theme + " first line contrast: " + wide[3]);
      assertTrue(narrow[3] >= 3, theme + " second line contrast: " + narrow[3]);
      int wideWidth = wide[2] - wide[1];
      int narrowWidth = narrow[2] - narrow[1];
      assertTrue(
          narrowWidth * 10 >= wideWidth * 8,
          theme + " monospace: i line " + narrowWidth + " px, M line " + wideWidth + " px");
      dialog.shell().dispose();
    }
  }

  /**
   * Returns each run of rows holding ink inside an area, top to bottom, as {first row, leftmost ink
   * x, rightmost ink x, highest contrast with the ground rounded down}.
   */
  private static List<int[]> inkBands(ImageData data, Rectangle area, RGB ground) {
    List<int[]> bands = new ArrayList<int[]>();
    int[] band = null;
    for (int y = area.y; y < area.y + area.height; y++) {
      int left = Integer.MAX_VALUE;
      int right = -1;
      double strongest = 1;
      for (int x = area.x; x < area.x + area.width; x++) {
        double ratio = Contrast.ratio(data.palette.getRGB(data.getPixel(x, y)), ground);
        if (ratio > 1.1) {
          left = Math.min(left, x);
          right = Math.max(right, x);
          strongest = Math.max(strongest, ratio);
        }
      }
      if (right < 0) {
        band = null;
        continue;
      }
      if (band == null) {
        band = new int[] {y, left, right, 0};
        bands.add(band);
      }
      band[1] = Math.min(band[1], left);
      band[2] = Math.max(band[2], right);
      band[3] = Math.max(band[3], (int) strongest);
    }
    return bands;
  }

  @Test
  @EnabledIfSystemProperty(named = "qcaret.rm.out", matches = ".+")
  void screenshots() throws Exception {
    Path out = Files.createDirectories(Path.of(System.getProperty("qcaret.rm.out")));
    openList();
    for (String theme : new String[] {"light", "dark"}) {
      if (theme.equals("dark")) {
        controller.execute(CommandId.THEME_DARK);
      }
      HashTextDialog text = hashed(CommandId.SHA256_TEXT, "abc", ABC_SHA256);
      save(text.shell(), out.resolve("checksum-text-" + theme + ".png"));
      text.shell().dispose();
      ChecksumDialog list = verified();
      save(list.shell(), out.resolve("checksum-verify-" + theme + ".png"));
      list.shell().dispose();
    }
  }

  private void save(Shell shell, Path file) {
    assertTrue(EventLoop.awaitPaint(display, shell, BOUND), "painted " + file);
    ControlPrint.save(display, shell, file);
  }
}
