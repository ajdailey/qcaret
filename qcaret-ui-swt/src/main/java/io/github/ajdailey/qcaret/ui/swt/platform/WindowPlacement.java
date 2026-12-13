package io.github.ajdailey.qcaret.ui.swt.platform;

import java.util.List;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.widgets.Shell;

/**
 * Sizes, positions and stacks windows, one implementation per platform from {@link
 * PlatformTraits#windowPlacement}. Call on the UI thread.
 *
 * <table>
 *   <caption>Implementation per platform</caption>
 *   <tr><th>Platform</th><th>Class</th><th>Position</th><th>Trim</th><th>After open</th>
 *       <th>Restore</th><th>Open in place</th><th>Frame redraw</th><th>Restack</th></tr>
 *   <tr><td>win32</td><td>{@link Win32WindowPlacement}</td>
 *       <td>applied, then fitted into the monitor's work area</td>
 *       <td>computed, then measured from the sized shell</td><td>nothing</td>
 *       <td>to the pixel</td>
 *       <td>inactive above the replaced shell unless that one is active</td>
 *       <td>{@code SWP_FRAMECHANGED}</td><td>{@code moveAbove}</td></tr>
 *   <tr><td>cocoa</td><td>{@link NativeWindowPlacement}</td><td>applied</td><td>computed</td>
 *       <td>nothing</td><td>{@code setBounds}</td><td>{@code open}</td><td>nothing</td>
 *       <td>nothing</td></tr>
 *   <tr><td>GTK 3</td><td>{@link GtkWindowPlacement}</td><td>skipped under Wayland</td>
 *       <td>computed</td><td>maximizes again; placed size at the first unmaximize</td>
 *       <td>{@code setBounds}</td><td>{@code open}</td><td>nothing</td><td>nothing</td></tr>
 *   <tr><td>GTK 4</td><td>{@link Gtk4WindowPlacement}</td><td>skipped</td><td>computed</td>
 *       <td>maximizes again</td><td>{@code setBounds}</td><td>{@code open}</td><td>nothing</td>
 *       <td>nothing</td></tr>
 * </table>
 */
public interface WindowPlacement {
  /** The running platform's placement. */
  WindowPlacement PLATFORM = PlatformTraits.PLATFORM.windowPlacement();

  /**
   * Places a shell through a placer, which sizes it, and positions it when told to. win32's {@code
   * computeTrim} overstates the height once a menu bar is set, so there the placer runs again with
   * the trim measured from the sized shell when that differs.
   *
   * @param shell the shell
   * @param placer places the shell for a trim
   */
  void place(Shell shell, Placer placer);

  /**
   * Runs after {@code Shell.open}. GTK 4, and GTK 3 under an X11 GNOME Shell, drop a maximize
   * requested before the shell maps, so their classes maximize a shell that should be maximized and
   * opened restored. GTK 3 under Wayland unmaximizes a shell maximized before it maps to more than
   * its placed size, so {@link GtkWindowPlacement} also sets the placed size back at the first
   * unmaximize ({@link UnmaximizedSize}). win32 and cocoa do nothing.
   *
   * @param shell the opened shell
   * @param maximized {@code getMaximized()} read before {@code open}
   * @param size {@code getSize()} read before {@code open}
   */
  void afterOpen(Shell shell, boolean maximized, Point size);

  /**
   * Gives a shell the bounds of another shell it replaces, which keeps its place until the call
   * returns. win32 SWT converts bounds between pixels and whole points, so at 150 % a rectangle
   * read and set again moves or grows by 1 px; there the shell then takes the source's pixels.
   *
   * @param shell the shell
   * @param source the shell it replaces
   */
  void restore(Shell shell, Shell source);

  /**
   * Opens a shell that replaces another one, which stays open until the call returns: at the
   * other's place in the stacking order, and active only when the other is the active shell. On
   * win32 an inactive replacement shows through {@code setVisible} ({@code SW_SHOWNOACTIVATE}),
   * {@code moveAbove} puts it directly above the other, and the first focus on the shell itself
   * moves to its first control, as {@code Shell.open} does at once. Elsewhere {@code Shell.open}:
   * only win32 replaces a dialog at a live theme switch.
   *
   * @param shell the shell, not yet open, with the same parent as {@code source}
   * @param source the open shell it replaces
   */
  void openInPlace(Shell shell, Shell source);

  /**
   * Stacks shells in a given order without activating them: on win32 through {@code moveAbove},
   * elsewhere nothing.
   *
   * @param topFirst the shells, top first
   */
  void restack(List<Shell> topFirst);

  /**
   * Redraws a shell's frame and title bar: on win32 through {@code SWP_FRAMECHANGED}, which
   * repaints an inactive caption a theme rebuild left in another shade; elsewhere nothing.
   *
   * @param shell the shell
   */
  void redrawFrame(Shell shell);

  /** Places a shell for a trim. */
  interface Placer {
    /**
     * Sizes the shell, and moves it when {@code positioned}.
     *
     * @param trimWidth the trim's width
     * @param trimHeight the trim's height
     * @param positioned false where the window system ignores a position
     */
    void place(int trimWidth, int trimHeight, boolean positioned);
  }
}
