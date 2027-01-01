package io.github.ajdailey.qcaret.ui.swt;

import io.github.ajdailey.qcaret.app.about.AboutInfo;
import io.github.ajdailey.qcaret.app.command.CommandId;
import io.github.ajdailey.qcaret.app.command.KeyStroke;
import io.github.ajdailey.qcaret.app.command.KeyTarget;
import io.github.ajdailey.qcaret.app.command.Keymap;
import io.github.ajdailey.qcaret.app.command.MenuTable;
import io.github.ajdailey.qcaret.app.controller.ApplicationController;
import io.github.ajdailey.qcaret.app.controller.CommandStates;
import io.github.ajdailey.qcaret.app.controller.EncodingChoices;
import io.github.ajdailey.qcaret.app.editor.DisplayProjection;
import io.github.ajdailey.qcaret.app.i18n.Mnemonics;
import io.github.ajdailey.qcaret.app.i18n.UiText;
import io.github.ajdailey.qcaret.app.theme.Palette;
import io.github.ajdailey.qcaret.app.theme.PaletteListener;
import io.github.ajdailey.qcaret.app.theme.ThemeMode;
import io.github.ajdailey.qcaret.app.view.BinaryChoice;
import io.github.ajdailey.qcaret.app.view.BookmarksInput;
import io.github.ajdailey.qcaret.app.view.BusyCounter;
import io.github.ajdailey.qcaret.app.view.ChangeChoice;
import io.github.ajdailey.qcaret.app.view.ChangeQuestion;
import io.github.ajdailey.qcaret.app.view.ChecksumDisplay;
import io.github.ajdailey.qcaret.app.view.ChecksumInput;
import io.github.ajdailey.qcaret.app.view.Comparison;
import io.github.ajdailey.qcaret.app.view.DialogSize;
import io.github.ajdailey.qcaret.app.view.EditorInput;
import io.github.ajdailey.qcaret.app.view.HashTextDisplay;
import io.github.ajdailey.qcaret.app.view.HashTextInput;
import io.github.ajdailey.qcaret.app.view.HexInput;
import io.github.ajdailey.qcaret.app.view.HexMode;
import io.github.ajdailey.qcaret.app.view.HexView;
import io.github.ajdailey.qcaret.app.view.MacroManagerDisplay;
import io.github.ajdailey.qcaret.app.view.MacroManagerInput;
import io.github.ajdailey.qcaret.app.view.MainView;
import io.github.ajdailey.qcaret.app.view.MarkdownPreviewInput;
import io.github.ajdailey.qcaret.app.view.MemoryFields;
import io.github.ajdailey.qcaret.app.view.NoticeQueue;
import io.github.ajdailey.qcaret.app.view.OutlineInput;
import io.github.ajdailey.qcaret.app.view.PaletteInput;
import io.github.ajdailey.qcaret.app.view.PreferencesInput;
import io.github.ajdailey.qcaret.app.view.PrintTarget;
import io.github.ajdailey.qcaret.app.view.QuickOpenInput;
import io.github.ajdailey.qcaret.app.view.RecoveryInput;
import io.github.ajdailey.qcaret.app.view.ReplaceInput;
import io.github.ajdailey.qcaret.app.view.ReportInput;
import io.github.ajdailey.qcaret.app.view.ResultsInput;
import io.github.ajdailey.qcaret.app.view.RunMacroForm;
import io.github.ajdailey.qcaret.app.view.SaveMacroForm;
import io.github.ajdailey.qcaret.app.view.SearchForm;
import io.github.ajdailey.qcaret.app.view.SequenceForm;
import io.github.ajdailey.qcaret.app.view.StartFolders;
import io.github.ajdailey.qcaret.app.view.StatisticsDisplay;
import io.github.ajdailey.qcaret.app.view.StatisticsInput;
import io.github.ajdailey.qcaret.app.view.StatusFields;
import io.github.ajdailey.qcaret.app.view.TabInput;
import io.github.ajdailey.qcaret.app.view.TabView;
import io.github.ajdailey.qcaret.app.view.TipDisplay;
import io.github.ajdailey.qcaret.app.view.TipInput;
import io.github.ajdailey.qcaret.app.view.UiDispatcher;
import io.github.ajdailey.qcaret.app.view.UnsavedChoice;
import io.github.ajdailey.qcaret.app.view.WindowGeometry;
import io.github.ajdailey.qcaret.app.view.WorkspaceInput;
import io.github.ajdailey.qcaret.app.view.WorkspaceNode;
import io.github.ajdailey.qcaret.core.document.SelectionModel;
import io.github.ajdailey.qcaret.core.text.BidiControls;
import io.github.ajdailey.qcaret.core.util.os.OsTraits;
import io.github.ajdailey.qcaret.ui.swt.editor.EditorPane;
import io.github.ajdailey.qcaret.ui.swt.editor.SwtKeys;
import io.github.ajdailey.qcaret.ui.swt.markdown.MarkdownPane;
import io.github.ajdailey.qcaret.ui.swt.platform.ChromeColors;
import io.github.ajdailey.qcaret.ui.swt.platform.ElevatedDrop;
import io.github.ajdailey.qcaret.ui.swt.platform.FullScreen;
import io.github.ajdailey.qcaret.ui.swt.platform.KeyBehavior;
import io.github.ajdailey.qcaret.ui.swt.platform.PlatformTraits;
import io.github.ajdailey.qcaret.ui.swt.platform.PrintSupport;
import io.github.ajdailey.qcaret.ui.swt.platform.SystemPrograms;
import io.github.ajdailey.qcaret.ui.swt.platform.WindowPlacement;
import io.github.ajdailey.qcaret.ui.swt.platform.WindowRaise;
import io.github.ajdailey.qcaret.ui.swt.platform.WindowStacking;
import io.github.ajdailey.qcaret.ui.swt.search.ReplaceDialog;
import io.github.ajdailey.qcaret.ui.swt.search.ReportWindow;
import io.github.ajdailey.qcaret.ui.swt.search.ResultsDock;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.eclipse.swt.SWT;
import org.eclipse.swt.SWTError;
import org.eclipse.swt.SWTException;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.dnd.Clipboard;
import org.eclipse.swt.dnd.DND;
import org.eclipse.swt.dnd.DropTarget;
import org.eclipse.swt.dnd.DropTargetAdapter;
import org.eclipse.swt.dnd.DropTargetEvent;
import org.eclipse.swt.dnd.FileTransfer;
import org.eclipse.swt.dnd.TextTransfer;
import org.eclipse.swt.dnd.Transfer;
import org.eclipse.swt.graphics.Color;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.Image;
import org.eclipse.swt.graphics.Point;
import org.eclipse.swt.graphics.Rectangle;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.printing.Printer;
import org.eclipse.swt.printing.PrinterData;
import org.eclipse.swt.widgets.Combo;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Display;
import org.eclipse.swt.widgets.Event;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Link;
import org.eclipse.swt.widgets.Listener;
import org.eclipse.swt.widgets.Menu;
import org.eclipse.swt.widgets.Monitor;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Text;
import org.eclipse.swt.widgets.ToolBar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The main window: the {@link TabStrip}, one tab per document, over the {@link ResultsDock}, hidden
 * until a HyperSearch shows it, beside the {@link BookmarksDock}, hidden until Bookmarks List shows
 * it, with the {@link WorkspaceDock} on the left, hidden until View > Workspace Browser shows it;
 * the {@link MainMenuBar} built from {@link MenuTable} and the {@link Keymap}, the {@link
 * MainToolBar} above the rest, the {@link FindBar} and a status bar. Every editor shares the {@link
 * EditorMenu}. The editors take their colors from the {@link Palette}; native controls follow
 * {@link SwtThemeService}. {@link ToolIcons} owned by the window re-ink on the UI turn after a
 * palette change, once native controls have restyled.
 *
 * <p>{@link WindowDialogs} opens the prompts and dialogs. The file choosers are native dialogs and
 * run a nested event loop; the unsaved-changes and binary-file prompts do not.
 *
 * <p>Menu enablement syncs on {@link #documentStateChanged} and when the shell is activated, so an
 * accelerator works without a menu having been shown; {@link CommandStates#EDIT_STATE} also syncs
 * on each status read. The status bar shows the selected document's {@link StatusFields}, read once
 * per UI turn however many caret moves or state changes arrive in it; a notice; and a Warnings link
 * to Show Log while a warning is unseen. A Display key filter runs window bindings that are not
 * accelerators. {@link #setFontSize} replaces the editor font in every editor in place, without
 * rebuilding the menus or the window, and keeps the focus.
 *
 * <p>{@link #setActive} and {@link #setIdle} count overlapping operations through a {@link
 * BusyCounter}: while any is active the {@link WindowBusyCursor} shows over the window, its editors
 * and the shells it owns, and the window stays usable.
 *
 * <p>Files dropped on the window open a tab each ({@link #dropped}); the shell is the only drop
 * target, and a drag offering no file never reaches it. The title follows the selected document
 * with the status fields. A {@link ProgressRow} above the status bar shows loads past a short
 * delay.
 *
 * <p>{@link #place} sizes and positions the shell before {@link #open}; the normal bounds are kept
 * on every unmaximized move and resize for {@link #windowBounds}. Dialogs open without a nested
 * event loop; a text window opened over a modal dialog is modal and owned by it, because GTK gives
 * input only to the newest modal shell.
 */
public final class MainWindow implements MainView {
  private static final Logger LOG = LoggerFactory.getLogger(MainWindow.class);

  /** Finds the control under a released tab drag. */
  interface PointerProbe {
    /**
     * Returns the control under a point.
     *
     * @param point the point in display coordinates
     * @return the control, or null outside every QCaret shell
     */
    Control controlAt(Point point);
  }

  private final Shell shell;
  private final PendingFocus pendingFocus;
  private final ViewFocus viewFocus;
  private final CTabFolder tabs;
  private final List<Image> icons;
  private final ToolIcons toolIcons;
  private final MenuIcons menuIcons;
  private final ChromeColors chrome;
  private final SwtUiDispatcher dispatcher;
  private final SystemPrograms programs;
  private final WindowHexViews hexViews;
  private final WindowMacroDialogs macroDialogs;

  private final Composite statusBar;
  private ProgressRow printBar;
  private Supplier<PrinterData> printerChooser;
  private final Label position;
  private final Label selection;
  private final Label encoding;
  private final Label lineEnding;
  private final Label language;
  private final Label preview;
  private MarkdownSwitch markdownSwitch;
  private BrowserFactory browserFactory = BrowserFactory.BROWSER;
  private UiDispatcher browserDispatcher;
  private final MemoryGauge memoryGauge;
  private final Label readOnly;
  private final Label notice;
  private final Link warnings;
  private final BusyCounter busy;
  private final WindowBusyCursor busyCursor;
  private final PaneFocus paneFocus;
  private OpenLinkDialog openLinkDialog;
  private final int baseFontSize;
  private final List<TextWindow> textWindows = new ArrayList<TextWindow>();
  private int fontPoints;
  private String fontName;
  private Font font;
  private final TabStrip tabStrip;
  private final WindowDialogs dialogs;
  private final FileChoosers choosers;
  private final FullScreen fullScreen;
  private ApplicationController controller;
  private MainMenuBar menuBar;
  private ToolMenuBars toolMenus;
  private MainToolBar mainToolBar;
  private TabStripButtons tabButtons;
  private EditorMenu editorMenu;
  private StatusMenus statusMenus;
  private final ToolBar toolBar;
  private final ToolbarOverflow toolbarRow;
  private boolean lineNumbersShown = true;
  private int rightMargin;
  private boolean indentGuides;
  private boolean lineChangesShown;

  /** True from the shell's Dispose event on. */
  private boolean released;

  private StatisticsDialog statisticsDialog;
  private HashTextDialog hashTextDialog;
  private ChecksumDialog checksumDialog;
  private DateFormatChooser dateFormatChooser;
  private Keymap keymap;
  private TabMenu tabMenu;
  private TextWindow logWindow;
  private final StatusUpdates statusUpdates;
  private final StatusText statusText;
  private NoticeQueue notices;
  private final NoticeQueue.Line noticeLine =
      new NoticeQueue.Line() {
        @Override
        public void show(String text) {
          if (!notice.isDisposed()) {
            notice.setText(Mnemonics.literal(text));
            statusBar.layout(new Control[] {notice});
          }
        }
      };
  private PaletteListener paletteListener;
  private Palette palette;
  private Clipboard clipboard;
  private WindowGeometry.Request normalBounds = new WindowGeometry.Request(null, null, null, null);
  private FindBar findBar;
  private ProgressRow loadBar;
  private final SashForm body;
  private final SashForm side;
  private WorkspaceDock workspaceDock;
  private BrowserSideWidth browserWidth;
  private SashForm docks;
  private ResultsDock resultsDock;
  private BookmarksDock bookmarksDock;
  private final SashForm center;
  private OutlineDock outlineDock;

  /**
   * Creates the window, not yet visible.
   *
   * @param display the Display
   * @param palette the palette the text view starts with
   * @param programs starts the window's desktop programs
   */
  public MainWindow(Display display, Palette palette, SystemPrograms programs) {
    this.palette = palette;
    this.programs = programs;
    this.dispatcher = new SwtUiDispatcher(display);
    this.browserDispatcher = dispatcher;
    this.statusUpdates = new StatusUpdates(dispatcher, this::showStatus);
    shell = new Shell(display, SWT.SHELL_TRIM);
    pendingFocus = new PendingFocus(shell);
    fullScreen = PlatformTraits.PLATFORM.fullScreen(shell, dispatcher);
    shell.setText(UiText.WINDOW_TITLE.text());
    icons = Icons.load(display, Icons.Variant.DARK);
    shell.setImages(icons.toArray(new Image[0]));
    GridLayout layout = new GridLayout(1, false);
    layout.marginWidth = 0;
    layout.marginHeight = 0;
    layout.verticalSpacing = 0;
    shell.setLayout(layout);
    toolbarRow = new ToolbarOverflow(shell, SWT.FLAT | SWT.HORIZONTAL | SWT.RIGHT);
    toolBar = toolbarRow.bar();
    side = new SashForm(shell, SWT.HORIZONTAL);
    side.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
    center = new SashForm(side, SWT.HORIZONTAL);
    body = new SashForm(center, SWT.VERTICAL);
    tabStrip =
        new TabStrip(
            body,
            dispatcher,
            new TabStrip.Host() {
              @Override
              public EditorPane newPane(
                  SashForm sash,
                  DisplayProjection projection,
                  SelectionModel selections,
                  EditorInput editor) {
                // The current palette; the constructor's palette parameter is the first one.
                EditorPane added =
                    new EditorPane(
                        sash,
                        projection,
                        selections,
                        editor,
                        keymap,
                        font,
                        MainWindow.this.palette,
                        dispatcher,
                        lineNumbersShown);
                added.setRightMargin(rightMargin);
                added.setIndentGuides(indentGuides);
                added.setLineChangesShown(lineChangesShown);
                added.setWheelZoom(
                    new IntConsumer() {
                      @Override
                      public void accept(int steps) {
                        controller.wheelZoom(false, steps);
                      }
                    });
                PaneFocus.mark(added.text(), false);
                busyCursor.paneAdded(added);
                return added;
              }

              @Override
              public void showEditorMenu(EditorPane pane, EditorInput editor, Event event) {
                MainWindow.this.showEditorMenu(pane, editor, event);
              }

              @Override
              public MarkdownPane newPreview(Composite frame, MarkdownPreviewInput input) {
                MarkdownPane pane =
                    new MarkdownPane(frame, input, MainWindow.this.palette, dispatcher, fontName);
                PaneFocus.mark(pane.text(), true);
                PreviewWheel.attach(pane.text(), controller);
                chrome.add(pane.notice());
                return pane;
              }

              @Override
              public BrowserPane newBrowserPreview(
                  Composite frame, MarkdownPreviewInput input, Runnable failure) {
                BrowserPane pane =
                    new BrowserPane(frame, input, browserFactory, browserDispatcher, failure);
                PaneFocus.mark(pane.control(), true);
                PreviewWheel.attach(pane.browser(), controller);
                chrome.add(pane.notice());
                return pane;
              }

              @Override
              public void scheduleStatus() {
                MainWindow.this.scheduleStatus();
              }

              @Override
              public void holdStatus(boolean held) {
                statusUpdates.hold(held);
              }

              @Override
              public ApplicationController controller() {
                return controller;
              }

              @Override
              public TabMenu tabMenu() {
                return tabMenu;
              }

              @Override
              public ViewFocus viewFocus() {
                return MainWindow.this.viewFocus;
              }
            });
    tabs = tabStrip.folder();
    viewFocus = new ViewFocus(shell, tabs);
    choosers = new FileChoosers(shell, this::askStartFolder, this::showNotice, this::dialogChose);
    dialogs =
        new WindowDialogs(
            shell,
            dispatcher,
            this,
            choosers,
            new WindowDialogs.Sizes() {
              @Override
              public DialogSize size(String name) {
                return controller.dialogSize(name);
              }

              @Override
              public void remember(String name, DialogSize size) {
                controller.rememberDialogSize(name, size);
              }
            });
    baseFontSize = Dialogs.monospaceSize();
    fontPoints = baseFontSize;
    fontName = Dialogs.monospaceName();
    font = new Font(display, fontName, fontPoints, SWT.NORMAL);
    statusBar = new Composite(shell, SWT.NONE);
    statusBar.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    GridLayout statusLayout = new GridLayout(11, false);
    statusLayout.marginHeight = 1;
    statusLayout.marginWidth = 6;
    statusLayout.horizontalSpacing = 14;
    statusBar.setLayout(statusLayout);
    notice = new Label(statusBar, SWT.NONE);
    notice.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
    notices = new NoticeQueue(dispatcher, noticeLine);
    warnings = new Link(statusBar, SWT.NONE);
    SwtThemeService.colorLink(warnings);
    warnings.setText("<a>" + UiText.STATUS_WARNINGS.text() + "</a>");
    warnings.setToolTipText(UiText.STATUS_WARNINGS_TIP.text());
    GridData warningsData = new GridData(SWT.END, SWT.CENTER, false, false);
    warningsData.exclude = true;
    warnings.setLayoutData(warningsData);
    warnings.setVisible(false);
    warnings.addListener(
        SWT.Selection,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (controller != null) {
              controller.execute(CommandId.SHOW_LOG);
            }
          }
        });
    statusText = new StatusText(statusBar);
    macroDialogs = new WindowMacroDialogs(shell, statusBar, statusText);
    readOnly = statusLabel();
    position = statusLabel();
    selection = statusLabel();
    statusText.counter(position);
    statusText.counter(selection);
    encoding = statusLabel();
    lineEnding = statusLabel();
    language = statusLabel();
    language.setToolTipText(UiText.STATUS_LANGUAGE_TIP.text());
    preview = statusLabel();
    language.addListener(
        SWT.MouseUp,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (menuBar != null && event.button == 1) {
              menuBar.showSyntaxMenu(language);
            }
          }
        });
    memoryGauge =
        new MemoryGauge(
            statusBar,
            new Runnable() {
              @Override
              public void run() {
                if (controller != null) {
                  controller.collectGarbage();
                }
              }
            });
    busyCursor = new WindowBusyCursor(shell, tabStrip);
    paneFocus =
        new PaneFocus(
            shell,
            new Runnable() {
              @Override
              public void run() {
                documentStateChanged();
              }
            });
    busy = new BusyCounter(dispatcher, busyCursor);
    toolIcons = new ToolIcons(toolBar);
    menuIcons = new MenuIcons(toolBar);
    chrome = PlatformTraits.PLATFORM.chromeColors(display);
    hexViews = new WindowHexViews(shell, dispatcher, chrome);
    hexViews.setFont(font);
    applyPalette(palette);
    trackWindowState();
    acceptDroppedFiles();
    shell.addListener(
        SWT.Dispose,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            released = true;
            if (controller != null) {
              controller.theme().removeListener(paletteListener);
            }
            chrome.dispose();
            font.dispose();
            for (Image image : icons) {
              image.dispose();
            }
            if (clipboard != null) {
              clipboard.dispose();
            }
            notices.clear();
          }
        });
  }

  /**
   * Connects the window to its controller: builds the menu bar, starts listing the charsets, routes
   * close requests to {@link ApplicationController#closeWindow}, and follows the controller's
   * palette. Call once, before {@link #open} and before the first tab.
   *
   * @param owner the controller
   */
  public void attach(ApplicationController owner) {
    controller = owner;
    keymap = owner.keymap();
    hexViews.setKeymap(keymap);
    macroDialogs.setKeymap(keymap);
    menuBar = new MainMenuBar(shell, owner, menuIcons);
    tabMenu = new TabMenu(shell, owner, menuBar.states());
    menuBar.build(keymap);
    toolMenus = new ToolMenuBars(shell, owner, menuIcons, keymap);
    mainToolBar = new MainToolBar(toolBar, toolIcons, owner, menuBar.states(), this::focusPane);
    mainToolBar.setKeymap(keymap);
    markdownSwitch = new MarkdownSwitch(toolBar, toolIcons, menuIcons, owner, menuBar.states());
    markdownSwitch.setKeymap(keymap);
    toolbarRow.attach(toolIcons, menuIcons, menuBar.states());
    setToolbarShown(owner.toolbarShown());
    editorMenu = new EditorMenu(shell, owner, menuBar.states(), menuIcons, keymap);
    statusMenus = new StatusMenus(shell, menuBar, owner, keymap);
    statusMenus.hook(encoding, lineEnding);
    statusMenus.hookPreview(preview);
    int fontSize = owner.fontSize();
    if (fontSize != 0) {
      setFontSize(fontSize);
    }
    setFontFamily(owner.fontFamily());
    owner.loadEncodings(
        new EncodingChoices.Listener() {
          @Override
          public void loaded(EncodingChoices choices) {
            if (!shell.isDisposed()) {
              menuBar.encodingsLoaded(choices);
              toolMenus.encodingsLoaded(choices);
            }
          }
        });
    tabButtons =
        new TabStripButtons(
            tabs,
            palette,
            new Consumer<CommandId>() {
              @Override
              public void accept(CommandId command) {
                controller.execute(command);
              }
            });
    tabButtons.setKeymap(keymap);
    dispatchWindowKeys();
    findBar = new FindBar(shell, owner.find(), viewFocus);
    findBar.control().moveAbove(statusBar);
    loadBar = new ProgressRow(shell, true);
    loadBar.control().moveAbove(statusBar);
    printBar = new ProgressRow(shell, false);
    printBar.control().moveAbove(statusBar);
    docks = new SashForm(body, SWT.HORIZONTAL);
    resultsDock = new ResultsDock(docks, palette);
    bookmarksDock = new BookmarksDock(docks);
    resultsDock.control().setVisible(false);
    bookmarksDock.control().setVisible(false);
    docks.setWeights(new int[] {3, 2});
    body.setWeights(new int[] {3, 1});
    body.setMaximizedControl(tabs);
    outlineDock = new OutlineDock(center, dispatcher);
    center.setWeights(new int[] {4, 1});
    center.setMaximizedControl(body);
    workspaceDock = new WorkspaceDock(side, toolBar);
    workspaceDock.control().moveAbove(center);
    browserWidth = new BrowserSideWidth(side, workspaceDock.buttons(), workspaceDock.bar());
    side.setMaximizedControl(center);
    if (menuBar.states().checked(CommandId.WORKSPACE_BROWSER)) {
      showWorkspace(owner.workspace(), true);
    }
    shell.addListener(
        SWT.Activate,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            // Windows activates the shell while its disposal destroys a focused child, after
            // the toolbar's items are released.
            if (released) {
              return;
            }
            syncCommands();
            controller.windowActivated();
          }
        });
    onCloseRequest(
        new Runnable() {
          @Override
          public void run() {
            controller.closeWindow();
          }
        });
    paletteListener =
        new PaletteListener() {
          @Override
          public void paletteChanged(Palette next) {
            applyPalette(next);
          }

          @Override
          public void themeChanged(boolean dark) {
            chrome.apply(dark);
          }
        };
    controller.theme().addListener(paletteListener);
    applyPalette(controller.theme().palette());
    chrome.add(toolbarRow.row());
    chrome.add(statusBar);
    chrome.add(findBar.control());
    chrome.add(loadBar.control());
    chrome.add(printBar.control());
    chrome.add(side);
    chrome.add(toolIcons);
    chrome.add(workspaceDock.icons());
    chrome.apply(controller.theme().dark());
  }

  /**
   * Opens files dropped on the window, through {@link ElevatedDrop} when it registers and through a
   * {@code DropTarget} otherwise; an OLE target on the shell would keep the classic drop from
   * arriving. A drop always copies: accepting a move would have the source delete the file.
   */
  private void acceptDroppedFiles() {
    if (ElevatedDrop.PLATFORM.register(shell, this::dropped)) {
      return;
    }
    DropTarget target = new DropTarget(shell, DND.DROP_COPY | DND.DROP_MOVE | DND.DROP_DEFAULT);
    target.setTransfer(FileTransfer.getInstance());
    target.addDropListener(
        new DropTargetAdapter() {
          @Override
          public void dragEnter(DropTargetEvent event) {
            event.detail = DND.DROP_COPY;
          }

          @Override
          public void dragOperationChanged(DropTargetEvent event) {
            event.detail = DND.DROP_COPY;
          }

          @Override
          public void drop(DropTargetEvent event) {
            if (event.data instanceof String[] names) {
              dropped(names);
            }
          }
        });
  }

  /**
   * Opens dropped files, as a drop does; a path that does not parse shows why.
   *
   * @param names the dropped paths as the platform gives them
   */
  void dropped(String[] names) {
    if (controller == null) {
      return;
    }
    List<Path> paths = new ArrayList<Path>();
    for (String name : names) {
      try {
        paths.add(Path.of(name));
      } catch (InvalidPathException e) {
        showInfo(UiText.OPEN_TITLE.text(), UiText.OPEN_FAILED.format(name, e.getReason()));
      }
    }
    controller.openDropped(paths);
  }

  @Override
  public void showLoadProgress(String text, int percent, Runnable cancel) {
    if (!shell.isDisposed()) {
      loadBar.show(text, percent, cancel);
    }
  }

  @Override
  public void hideLoadProgress() {
    if (!shell.isDisposed()) {
      loadBar.hide();
    }
  }

  /**
   * Returns the row showing running loads.
   *
   * @return the row
   */
  ProgressRow loadBar() {
    return loadBar;
  }

  /**
   * Returns the status bar.
   *
   * @return the bar
   */
  Composite statusBar() {
    return statusBar;
  }

  private Label statusLabel() {
    Label label = new Label(statusBar, SWT.NONE);
    label.setLayoutData(new GridData(SWT.END, SWT.CENTER, false, false));
    return label;
  }

  private void applyPalette(Palette next) {
    palette = next;
    tabStrip.colorTabs(next);
    if (tabButtons != null) {
      tabButtons.setPalette(next);
    }
    if (resultsDock != null) {
      resultsDock.setPalette(next);
    }
    dialogs.setPalette(next);
    tabStrip.setPalette(next);
    for (MarkdownPane pane : tabStrip.allPreviews()) {
      pane.setPalette(next);
    }
    hexViews.setPalette(next);
    // Native controls restyle after the theme call returns; re-ink the icons on the next turn.
    dispatcher.asyncExec(
        new Runnable() {
          @Override
          public void run() {
            if (!shell.isDisposed()) {
              toolIcons.reink();
              menuIcons.reink();
              if (workspaceDock != null) {
                workspaceDock.reink();
              }
            }
          }
        });
  }

  /**
   * Returns the palette the text view paints with.
   *
   * @return the palette
   */
  public Palette palette() {
    return palette;
  }

  /**
   * Returns the selected tab's editor.
   *
   * @return the editor, or null without a tab
   */
  public EditorPane activeEditor() {
    return tabStrip.activeEditor();
  }

  /**
   * Returns the selected tab's text widget.
   *
   * @return the widget, or null without a tab
   */
  public StyledText activeText() {
    EditorPane pane = activeEditor();
    return pane == null ? null : pane.text();
  }

  /**
   * Returns the tab strip.
   *
   * @return the folder holding one item per document
   */
  CTabFolder tabs() {
    return tabs;
  }

  @Override
  public TabView addTab(
      DisplayProjection projection,
      SelectionModel selections,
      EditorInput editor,
      TabInput input,
      int index) {
    return tabStrip.addTab(projection, selections, editor, input, index);
  }

  /** Sets the title at once, so it paints with the tab selection; the status fields follow. */
  @Override
  public void documentStateChanged() {
    if (menuBar != null && !shell.isDisposed()) {
      syncCommands();
      showTitle();
    }
    scheduleStatus();
  }

  @Override
  public void editStateChanged() {
    scheduleStatus();
  }

  /** Enables the menu items and the toolbar's buttons from the command states. */
  private void syncCommands() {
    menuBar.syncEnablement();
    toolMenus.syncEnablement();
    mainToolBar.sync();
    markdownSwitch.sync();
  }

  private void focusEditor() {
    EditorPane pane = activeEditor();
    if (pane != null) {
      pane.focus();
    }
  }

  /** Focuses the pane that had the focus last: the selected tab's preview, else its editor. */
  private void focusPane() {
    viewFocus.cancel();
    Control last = paneFocus.last();
    if (paneFocus.preview() && last != null) {
      last.setFocus();
    } else {
      focusEditor();
    }
  }

  /**
   * Opens the editor menu over a view. The pointer's point first places the caret, unless it lies
   * in a selection; a menu opened from the keyboard shows below the caret and moves nothing.
   */
  private void showEditorMenu(EditorPane pane, EditorInput input, Event event) {
    viewFocus.cancel();
    pane.focus();
    Point at = new Point(event.x, event.y);
    if (event.detail == SWT.MENU_KEYBOARD) {
      at = pane.menuLocation();
    } else {
      pane.menuAt(event.x, event.y);
    }
    editorMenu.show(input, at.x, at.y);
  }

  /**
   * Returns the editor menu.
   *
   * @return the menu's owner, or null before {@link #attach}
   */
  EditorMenu editorMenu() {
    return editorMenu;
  }

  /**
   * Returns the status bar's encoding and line-ending popups.
   *
   * @return their owner, or null before {@link #attach}
   */
  StatusMenus statusMenus() {
    return statusMenus;
  }

  /**
   * Returns the status bar's encoding field and line-ending field.
   *
   * @return the two labels
   */
  Label[] encodingFields() {
    return new Label[] {encoding, lineEnding};
  }

  /**
   * Returns the main toolbar.
   *
   * @return the toolbar's owner, or null before {@link #attach}
   */
  MainToolBar mainToolBar() {
    return mainToolBar;
  }

  /**
   * Returns the toolbar's Markdown view switch.
   *
   * @return the switch, or null before {@link #attach}
   */
  MarkdownSwitch markdownSwitch() {
    return markdownSwitch;
  }

  /**
   * Returns the toolbar's row and its More button.
   *
   * @return the row
   */
  ToolbarOverflow toolbarRow() {
    return toolbarRow;
  }

  /**
   * Returns the selected tab's Markdown preview pane.
   *
   * @return the pane, or null before the tab showed a preview
   */
  public MarkdownPane activePreview() {
    return tabStrip.activePreview();
  }

  /**
   * Sets how Browser preview panes create their browser control.
   *
   * @param factory the factory
   */
  void setPreviewBrowserFactory(BrowserFactory factory) {
    browserFactory = factory;
  }

  /**
   * Sets the dispatcher Browser preview panes created from now on run their timers on.
   *
   * @param ui the dispatcher
   */
  void setPreviewBrowserDispatcher(UiDispatcher ui) {
    browserDispatcher = ui;
  }

  /**
   * Returns the status bar's preview field.
   *
   * @return the label
   */
  Label previewField() {
    return preview;
  }

  /**
   * Fails every Browser preview pane of this window, each then showing Basic, and makes the Browser
   * renderer unavailable on this Display ({@link BrowserPreview#failed}).
   *
   * @param reason the failure, one line
   */
  public void failBrowserPreview(String reason) {
    BrowserPreview.failed(shell.getDisplay(), reason);
    for (BrowserPane pane : tabStrip.browserPreviews()) {
      pane.fail(reason);
    }
  }

  @Override
  public String previewBrowserUnavailable() {
    return BrowserPreview.unavailable(shell.getDisplay());
  }

  @Override
  public boolean previewFocused() {
    return paneFocus.preview();
  }

  @Override
  public void askOpenUrl(String url, Runnable open) {
    if (shell.isDisposed()) {
      return;
    }
    openLinkDialog =
        new OpenLinkDialog(
            shell, UiText.OPEN_LINK_TITLE.text(), UiText.OPEN_LINK_MESSAGE.text(), url, open);
    openLinkDialog.open();
  }

  @Override
  public void askOpenNetworkFile(String path, Runnable open) {
    if (shell.isDisposed()) {
      return;
    }
    openLinkDialog =
        new OpenLinkDialog(
            shell,
            UiText.OPEN_NETWORK_FILE_TITLE.text(),
            UiText.OPEN_NETWORK_FILE_MESSAGE.text(),
            path,
            open);
    openLinkDialog.open();
  }

  /**
   * Regions in order: the selected tab's views, the file tab row, Workspace Browser, Search
   * Results, Bookmarks, Outline.
   */
  @Override
  public void cycleFocus(boolean forward) {
    viewFocus.cancel();
    FocusCycle cycle = new WindowFocusCycle(shell, pendingFocus);
    tabStrip.addRegions(cycle);
    cycle.addTabRow(tabs);
    if (workspaceDock != null) {
      cycle.addRegion(workspaceDock.control(), workspaceDock.tree());
      cycle.addRegion(resultsDock.control(), resultsDock.table());
      cycle.addRegion(bookmarksDock.control(), bookmarksDock.table());
      cycle.addRegion(outlineDock.control(), outlineDock.tree());
    }
    cycle.move(forward);
  }

  /**
   * Returns the last dialog that asked before opening a preview link.
   *
   * @return the dialog, or null before one opened
   */
  OpenLinkDialog openLinkDialog() {
    return openLinkDialog;
  }

  /**
   * Returns the buttons at the end of the tab strip.
   *
   * @return the buttons, or null before {@link #attach}
   */
  TabStripButtons tabButtons() {
    return tabButtons;
  }

  @Override
  public void setToolbarShown(boolean shown) {
    Composite row = toolbarRow.row();
    if (shell.isDisposed() || row.getVisible() == shown) {
      return;
    }
    row.setVisible(shown);
    ((GridData) row.getLayoutData()).exclude = !shown;
    shell.layout(true);
    toolIcons.reink();
    menuIcons.reink();
  }

  @Override
  public void setMemoryShown(boolean shown) {
    if (memoryGauge.setShown(shown)) {
      statusBar.layout(true);
    }
  }

  @Override
  public void showMemory(MemoryFields fields) {
    if (memoryGauge.show(fields)) {
      statusBar.layout(true);
    }
  }

  /**
   * Returns the status bar's memory indicator.
   *
   * @return the indicator
   */
  MemoryGauge memoryGauge() {
    return memoryGauge;
  }

  @Override
  public void setLineNumbersShown(boolean shown) {
    lineNumbersShown = shown;
    for (EditorPane pane : allPanes()) {
      pane.setLineNumbersShown(shown);
    }
  }

  @Override
  public void setRightMargin(int column) {
    rightMargin = column;
    for (EditorPane pane : allPanes()) {
      pane.setRightMargin(column);
    }
  }

  @Override
  public void setIndentGuides(boolean shown) {
    indentGuides = shown;
    for (EditorPane pane : allPanes()) {
      pane.setIndentGuides(shown);
    }
  }

  @Override
  public void setLineChangesShown(boolean shown) {
    lineChangesShown = shown;
    for (EditorPane pane : allPanes()) {
      pane.setLineChangesShown(shown);
    }
  }

  /** Returns every editor of every tab. */
  private List<EditorPane> allPanes() {
    return tabStrip.allPanes();
  }

  @Override
  public StatisticsDisplay showStatistics(StatisticsInput input) {
    if (shell.isDisposed()) {
      return StatisticsDialog.NONE;
    }
    statisticsDialog = new StatisticsDialog(shell, input);
    statisticsDialog.open();
    return statisticsDialog;
  }

  @Override
  public HashTextDisplay showHashText(String title, String note, HashTextInput input) {
    if (shell.isDisposed()) {
      return HashTextDialog.NONE;
    }
    hashTextDialog = new HashTextDialog(shell, title, note, input);
    hashTextDialog.open();
    return hashTextDialog;
  }

  @Override
  public ChecksumDisplay showChecksums(
      String title, String note, String chooseLabel, ChecksumInput input) {
    if (shell.isDisposed()) {
      return ChecksumDialog.NONE;
    }
    checksumDialog = new ChecksumDialog(shell, title, note, chooseLabel, input);
    checksumDialog.open();
    return checksumDialog;
  }

  /**
   * Returns the newest Tools > Generate dialog.
   *
   * @return the dialog, or null before one opened
   */
  HashTextDialog hashTextDialog() {
    return hashTextDialog;
  }

  /**
   * Returns the newest checksum list dialog.
   *
   * @return the dialog, or null before one opened
   */
  ChecksumDialog checksumDialog() {
    return checksumDialog;
  }

  @Override
  public void chooseDateFormat(List<String> rows, int selected, Consumer<Integer> chosen) {
    if (!shell.isDisposed()) {
      dateFormatChooser = new DateFormatChooser(shell, rows, selected, chosen);
      dateFormatChooser.open();
    }
  }

  /**
   * Returns the newest Document Statistics dialog.
   *
   * @return the dialog, or null before one opened
   */
  StatisticsDialog statisticsDialog() {
    return statisticsDialog;
  }

  /**
   * Returns the newest date format chooser.
   *
   * @return the dialog, or null before one opened
   */
  DateFormatChooser dateFormatChooser() {
    return dateFormatChooser;
  }

  /** Shows the status fields on a later UI turn, deferred while an editor holds its redraws. */
  private void scheduleStatus() {
    if (!shell.isDisposed()) {
      statusUpdates.request();
    }
  }

  /** Shows the title and the status fields now, before the event loop runs. */
  public void showStatusNow() {
    showStatus();
  }

  private void showStatus() {
    if (shell.isDisposed() || menuBar == null) {
      return;
    }
    menuBar.syncEditState();
    mainToolBar.syncEditState();
    showTitle();
    StatusFields fields = menuBar.states().status();
    statusText.show(
        List.of(position, selection, encoding, lineEnding, language, readOnly, preview),
        List.of(
            fields.position(),
            fields.selection(),
            fields.encoding(),
            fields.lineEnding(),
            fields.language(),
            fields.readOnly(),
            fields.preview()));
  }

  private void showTitle() {
    String title = BidiControls.visible(menuBar.states().windowTitle());
    if (!title.equals(shell.getText())) {
      shell.setText(title);
    }
  }

  /**
   * Sets how a released tab drag finds the control under it; for tests.
   *
   * @param probe the probe
   */
  void setPointerProbe(PointerProbe probe) {
    tabStrip.setPointerProbe(probe);
  }

  /**
   * Opens the context menu of the tab at an index; for tests.
   *
   * @param index the tab index
   * @return the menu
   */
  Menu showTabMenu(int index) {
    return tabStrip.showTabMenu(index);
  }

  /**
   * Recreates a tab at another index, as a drag within the strip does.
   *
   * @param source the dragged item
   * @param index the drop index
   */
  void moveTab(CTabItem source, int index) {
    tabStrip.moveTab(source, index);
  }

  /** Tells the controller, attached after the window is built. */
  private void dialogChose(StartFolders.Kind kind, Path folder) {
    controller.dialogChose(kind, folder);
  }

  /** Asks the controller, attached after the window is built. */
  private void askStartFolder(
      Path folder,
      StartFolders.Kind kind,
      BooleanSupplier covered,
      Consumer<String> notice,
      Consumer<Path> open,
      Runnable dropped) {
    controller.withStartFolder(folder, kind, covered, notice, open, dropped);
  }

  @Override
  public void chooseFilesToOpen(Path directory, Consumer<List<Path>> chosen) {
    if (shell.isDisposed()) {
      return;
    }
    choosers.files(directory, chosen);
  }

  @Override
  public void chooseSaveTarget(Path directory, String name, Consumer<Path> chosen) {
    if (shell.isDisposed()) {
      chosen.accept(null);
      return;
    }
    choosers.saveTarget(directory, name, chosen);
  }

  @Override
  public void choosePrinter(final String document, final Consumer<PrintTarget> chosen) {
    if (shell.isDisposed()) {
      return;
    }
    try {
      if (PrintSupport.PLATFORM.noPrinter()) {
        showNotice(UiText.PRINT_NO_PRINTER.text());
      } else if (printerChooser != null) {
        printTo(printerChooser.get(), chosen);
      } else {
        EditorPane pane = activeEditor();
        PrintSupport.PLATFORM.choose(
            shell,
            PdfPrinter.jobName(document),
            pane != null && pane.hasSelection(),
            NativeDialogs::open,
            new Consumer<Consumer<PrinterData>>() {
              @Override
              public void accept(final Consumer<PrinterData> printer) {
                choosers.pdfTarget(
                    PdfPrinter.fileName(document),
                    new Consumer<Path>() {
                      @Override
                      public void accept(Path file) {
                        printer.accept(file == null ? null : PdfPrinter.printer(file.toString()));
                      }
                    });
              }
            },
            new Consumer<PrinterData>() {
              @Override
              public void accept(PrinterData data) {
                printTo(data, chosen);
              }
            });
      }
    } catch (SWTError | SWTException | IllegalArgumentException e) {
      noPrinter(e);
    }
  }

  /** Opens a chosen printer; null for a cancel. */
  private void printTo(PrinterData data, Consumer<PrintTarget> chosen) {
    if (data == null || shell.isDisposed()) {
      return;
    }
    Printer printer;
    try {
      printer = new Printer(data);
    } catch (SWTError | SWTException | IllegalArgumentException e) {
      noPrinter(e);
      return;
    }
    String family = font.getFontData()[0].getName();
    chosen.accept(new PrintJob(printer, data, family, shell.getDisplay()));
  }

  private void noPrinter(Throwable e) {
    LOG.warn("The printer did not open", e);
    showNotice(UiText.PRINT_NO_PRINTER.text());
  }

  /** Replaces the print dialog; the supplier returns what the dialog would. */
  void setPrinterChooser(Supplier<PrinterData> chooser) {
    printerChooser = chooser;
  }

  @Override
  public void showPrintProgress(String text, int percent, Runnable cancel) {
    if (!shell.isDisposed()) {
      printBar.show(text, percent, cancel);
    }
  }

  @Override
  public void hidePrintProgress() {
    if (!shell.isDisposed()) {
      printBar.hide();
    }
  }

  /** Returns the print row. */
  ProgressRow printBar() {
    return printBar;
  }

  @Override
  public void askUnsaved(String name, Consumer<UnsavedChoice> answer) {
    if (shell.isDisposed()) {
      answer.accept(UnsavedChoice.CANCEL);
      return;
    }
    new UnsavedDialog(shell, name, answer).open();
  }

  @Override
  public void askReplaceOpenFile(String name, Runnable replace, Runnable declined) {
    if (shell.isDisposed()) {
      declined.run();
      return;
    }
    new ReplaceOpenDialog(shell, name, replace, declined).open();
  }

  @Override
  public void askBinaryOpen(String name, Consumer<BinaryChoice> answer) {
    hexViews.askBinaryOpen(name, answer);
  }

  @Override
  public void showTooLarge(String message, Runnable openInHexViewer) {
    hexViews.showTooLarge(message, openInHexViewer);
  }

  @Override
  public HexView hexPane(TabView tab, HexInput input) {
    return hexViews.hexPane(tab, input);
  }

  @Override
  public void showHexMode(TabView tab, HexMode mode) {
    hexViews.showHexMode(tab, mode);
  }

  @Override
  public HexView openHexViewer(String title, HexInput input) {
    return hexViews.openHexViewer(title, input);
  }

  @Override
  public void showMacroStatus(String text) {
    macroDialogs.showStatus(text);
  }

  @Override
  public void askRunMacro(
      RunMacroForm initial, Function<RunMacroForm, String> problem, Consumer<RunMacroForm> answer) {
    macroDialogs.askRunMacro(ModalShells.owner(shell), initial, problem, answer);
  }

  @Override
  public void askSaveMacro(
      SaveMacroForm initial,
      Function<SaveMacroForm, String> problem,
      Consumer<SaveMacroForm> answer) {
    macroDialogs.askSaveMacro(ModalShells.owner(shell), initial, problem, answer);
  }

  @Override
  public MacroManagerDisplay showManageMacros(MacroManagerInput input) {
    return macroDialogs.showManageMacros(ModalShells.owner(shell), input);
  }

  /**
   * Returns the window's Macros dialogs and status-bar macro field.
   *
   * @return the dialogs
   */
  WindowMacroDialogs macroDialogs() {
    return macroDialogs;
  }

  /** Runs a key's command or saved macro when it is enabled. */
  void runKey(KeyTarget target) {
    if (target.command() != null) {
      if (menuBar.states().enabled(target.command())) {
        controller.execute(target.command());
      }
    } else if (menuBar.states().savedMacroEnabled()) {
      controller.runMacro(target.macro());
    }
  }

  /**
   * Returns the window's hex panes and Hex Viewer windows.
   *
   * @return the views
   */
  WindowHexViews hexViews() {
    return hexViews;
  }

  @Override
  public void setActive() {
    busy.setActive();
  }

  @Override
  public void setIdle() {
    busy.setIdle();
  }

  /**
   * Returns the operation counter behind the busy cursor.
   *
   * @return the counter
   */
  BusyCounter busy() {
    return busy;
  }

  /**
   * Returns the busy cursor, for a {@link MainWindowSlot}'s count.
   *
   * @return the indicator
   */
  BusyCounter.Indicator busyIndicator() {
    return busyCursor;
  }

  @Override
  public void showNotice(String message) {
    if (!shell.isDisposed()) {
      notices.showNow(message);
    }
  }

  @Override
  public void queueNotice(String message) {
    if (!shell.isDisposed()) {
      notices.add(message);
    }
  }

  @Override
  public void endNotice(String message) {
    notices.end(message);
  }

  @Override
  public void confirm(String title, String message, String action, Runnable accepted) {
    if (!shell.isDisposed()) {
      new ConfirmDialog(ModalShells.owner(shell), title, message, action, accepted).open();
    }
  }

  @Override
  public void restingNotice(String message) {
    if (!shell.isDisposed()) {
      notices.rest(message);
    }
  }

  /**
   * Takes over another window's notices, the one showing included, and gives it this window's.
   *
   * @param old the window this one replaces
   */
  void takeNoticesFrom(MainWindow old) {
    NoticeQueue own = notices;
    notices = old.notices;
    old.notices = own;
    notices.moveTo(noticeLine);
    own.moveTo(old.noticeLine);
  }

  /**
   * Returns the notice queue.
   *
   * @return the queue
   */
  NoticeQueue notices() {
    return notices;
  }

  @Override
  public void showLog(String text) {
    if (shell.isDisposed()) {
      return;
    }
    if (logWindow == null || logWindow.shell().isDisposed()) {
      Shell owner = ModalShells.owner(shell);
      logWindow = textWindow(owner, UiText.SHOW_LOG_TITLE.text(), text);
      logWindow.open();
      dialogs.rememberSize(logWindow.shell(), "log");
      logWindow.showStart();
    } else {
      logWindow.setContent(text);
      logWindow.shell().setActive();
    }
  }

  @Override
  public void showWarningMarker(boolean shown) {
    if (warnings.isDisposed() || warnings.getVisible() == shown) {
      return;
    }
    warnings.setVisible(shown);
    ((GridData) warnings.getLayoutData()).exclude = !shown;
    statusBar.layout(true);
  }

  @Override
  public boolean launch(Path target) {
    return programs.launch(target.toString());
  }

  @Override
  public boolean launchUrl(String url) {
    return programs.launch(url);
  }

  /**
   * Creates a hidden top-level shell with the application icons, which a message box shown when no
   * main window is open takes. Disposing the shell disposes the icons.
   *
   * @param display the Display
   * @return the shell
   */
  static Shell iconShell(Display display) {
    final Shell owner = new Shell(display, SWT.NO_TRIM);
    final List<Image> images = Icons.load(display, Icons.Variant.DARK);
    owner.setImages(images.toArray(new Image[0]));
    owner.addListener(
        SWT.Dispose,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            for (Image image : images) {
              image.dispose();
            }
          }
        });
    return owner;
  }

  @Override
  public int defaultFontSize() {
    return baseFontSize;
  }

  @Override
  public void setFontSize(int points) {
    if (shell.isDisposed()) {
      return;
    }
    fontPoints = points == 0 ? baseFontSize : points;
    replaceFont();
  }

  @Override
  public void setFontFamily(String family) {
    if (shell.isDisposed()) {
      return;
    }
    String next = EditorFonts.family(shell.getDisplay(), family);
    if (next.equals(fontName)) {
      return;
    }
    fontName = next;
    replaceFont();
    dialogs.setFont(next, font);
    for (TextWindow window : textWindows) {
      window.setFontName(next);
    }
  }

  private void replaceFont() {
    Font old = font;
    font = new Font(shell.getDisplay(), fontName, fontPoints, SWT.NORMAL);
    for (EditorPane pane : allPanes()) {
      pane.setFont(font);
    }
    hexViews.setFont(font);
    old.dispose();
    if (menuBar != null) {
      syncCommands();
    }
  }

  /**
   * Returns the editor font.
   *
   * @return the font every editor uses
   */
  Font editorFont() {
    return font;
  }

  /**
   * Returns the find bar.
   *
   * @return the bar, or null before {@link #attach}
   */
  FindBar findBar() {
    return findBar;
  }

  /**
   * Returns the selected tab's editor views.
   *
   * @return the views, empty without a tab
   */
  List<EditorPane> activeEditors() {
    return tabStrip.activeEditors();
  }

  /**
   * Returns the menu bar.
   *
   * @return the menu bar's owner
   */
  MainMenuBar menuBar() {
    return menuBar;
  }

  /**
   * Returns the status update schedule.
   *
   * @return the schedule
   */
  StatusUpdates statusUpdates() {
    return statusUpdates;
  }

  /**
   * Returns the status bar's fields as shown, joined by {@code |}.
   *
   * @return read-only marker, position, selection, encoding, line endings and language
   */
  String statusText() {
    return readOnly.getText()
        + "|"
        + position.getText()
        + "|"
        + selection.getText()
        + "|"
        + encoding.getText()
        + "|"
        + lineEnding.getText()
        + "|"
        + language.getText();
  }

  /**
   * Returns the status bar's notice.
   *
   * @return the notice, empty when none shows
   */
  String noticeText() {
    return notice.getText();
  }

  /**
   * Reports whether the status bar shows the warning marker.
   *
   * @return true while shown
   */
  boolean warningMarkerShown() {
    return !warnings.isDisposed() && warnings.getVisible();
  }

  /**
   * Returns the log window.
   *
   * @return the window, or null before Show Log
   */
  TextWindow logWindow() {
    return logWindow;
  }

  /**
   * Returns the open text windows, the log window included, oldest first.
   *
   * @return the windows
   */
  List<TextWindow> textWindows() {
    return new ArrayList<TextWindow>(textWindows);
  }

  /** Reports a plain Esc outside a text field, whose own Esc closes a bar or a list. */
  static boolean escapesNoField(Event event, Control control) {
    return event.keyCode == SWT.ESC
        && event.stateMask == 0
        && !(control instanceof Text || control instanceof Combo);
  }

  /**
   * Runs the window command or saved macro {@link KeyBehavior#windowTarget} names for a key from a
   * Display filter while this window has a key event. Esc in a window without a tab gives up the
   * files that do not answer. The key is consumed; a disabled command or macro does not run.
   */
  private void dispatchWindowKeys() {
    final Display display = shell.getDisplay();
    final Listener filter =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (controller == null
                || !(event.widget instanceof Control control)
                || control.isDisposed()
                || control.getShell() != shell) {
              return;
            }
            KeyStroke stroke = SwtKeys.stroke(event.stateMask, event.keyCode, event.character);
            if (escapesNoField(event, control) && controller.stopWaitingWithoutTab()) {
              event.type = SWT.None;
              event.doit = false;
              return;
            }
            KeyTarget target =
                stroke == null ? null : KeyBehavior.PLATFORM.windowTarget(keymap, stroke, control);
            if (target != null) {
              event.type = SWT.None;
              event.doit = false;
              runKey(target);
            }
          }
        };
    display.addFilter(SWT.KeyDown, filter);
    shell.addListener(
        SWT.Dispose,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            display.removeFilter(SWT.KeyDown, filter);
          }
        });
  }

  /**
   * Returns the icons drawn on the window's native controls.
   *
   * @return the icon set
   */
  ToolIcons toolIcons() {
    return toolIcons;
  }

  /**
   * Returns the menu icons.
   *
   * @return the icons
   */
  MenuIcons menuIcons() {
    return menuIcons;
  }

  /**
   * Sizes and positions the window from a request; call before {@link #open}. The position is not
   * applied where the window system ignores it: Wayland, and SWT on GTK 4, which has no window
   * move.
   *
   * @param request command-line geometry; null fields are not given
   * @param persisted geometry from the previous session, or null
   * @return the placement applied
   */
  public WindowGeometry.Placement place(
      final WindowGeometry.Request request, final WindowGeometry.Request persisted) {
    Display display = shell.getDisplay();
    final List<WindowGeometry.Screen> screens = new ArrayList<WindowGeometry.Screen>();
    for (Monitor monitor : display.getMonitors()) {
      screens.add(screen(monitor));
    }
    final WindowGeometry.Screen primary = screen(display.getPrimaryMonitor());
    final List<WindowGeometry.Placement> placed = new ArrayList<WindowGeometry.Placement>();
    WindowPlacement.PLATFORM.place(
        shell,
        new WindowPlacement.Placer() {
          @Override
          public void place(int trimWidth, int trimHeight, boolean positioned) {
            WindowGeometry.Placement placement =
                WindowGeometry.place(
                    request, persisted, screens, primary, trimWidth, trimHeight, positioned);
            apply(placement);
            placed.add(placement);
          }
        });
    return placed.get(placed.size() - 1);
  }

  private void apply(WindowGeometry.Placement placement) {
    WindowGeometry.Rect bounds = placement.bounds();
    if (placement.setLocation()) {
      shell.setBounds(bounds.x(), bounds.y(), bounds.width(), bounds.height());
    } else {
      shell.setSize(bounds.width(), bounds.height());
    }
  }

  private static WindowGeometry.Screen screen(Monitor monitor) {
    return new WindowGeometry.Screen(rect(monitor.getBounds()), rect(monitor.getClientArea()));
  }

  private static WindowGeometry.Rect rect(Rectangle r) {
    return new WindowGeometry.Rect(r.x, r.y, r.width, r.height);
  }

  /** Keeps the normal bounds whenever the window moves or resizes unmaximized, not full screen. */
  private void trackWindowState() {
    Listener track =
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            if (shell.isDisposed() || shell.getMinimized() || fullScreen.on()) {
              return;
            }
            fullScreen.track();
            if (shell.getMaximized()) {
              return;
            }
            Point location = shell.getLocation();
            Rectangle client = shell.getClientArea();
            if (client.width > 0 && client.height > 0) {
              normalBounds =
                  new WindowGeometry.Request(location.x, location.y, client.width, client.height);
            }
          }
        };
    shell.addListener(SWT.Move, track);
    shell.addListener(SWT.Resize, track);
  }

  /** Shows the window, then runs {@link WindowPlacement#afterOpen}. */
  public void open() {
    boolean maximized = shell.getMaximized();
    if (findBar != null) {
      MainWindowMinimum.apply(
          shell, toolbarRow.more(), findBar.fieldHistory().control(), statusBar, notice);
    }
    Point size = shell.getSize();
    shell.open();
    WindowPlacement.PLATFORM.afterOpen(shell, maximized, size);
  }

  /**
   * Returns the SWT shell, for the event loop and tests.
   *
   * @return the shell
   */
  public Shell shell() {
    return shell;
  }

  /**
   * Routes window-system close requests to a handler instead of closing.
   *
   * @param handler runs on the UI thread for each close request
   */
  public void onCloseRequest(final Runnable handler) {
    shell.addListener(
        SWT.Close,
        new Listener() {
          @Override
          public void handleEvent(Event event) {
            event.doit = false;
            handler.run();
          }
        });
  }

  @Override
  public void hide() {
    if (!shell.isDisposed()) {
      shell.setVisible(false);
    }
  }

  @Override
  public void toFront() {
    if (shell.isDisposed()) {
      return;
    }
    if (shell.getMinimized()) {
      shell.setMinimized(false);
    }
    WindowRaise.PLATFORM.raise(shell);
    viewFocus.raised();
  }

  @Override
  public void dispose() {
    if (!shell.isDisposed()) {
      shell.dispose();
    }
  }

  @Override
  public void showInfo(String title, String message) {
    if (!shell.isDisposed()) {
      new ErrorDialog(ModalShells.owner(shell), title, message).open();
    }
  }

  @Override
  public void showText(String title, String value) {
    if (shell.isDisposed()) {
      return;
    }
    Shell owner = ModalShells.owner(shell);
    TextWindow window = textWindow(owner, title, value);
    window.open();
    dialogs.rememberSize(window.shell(), "text");
  }

  /** Creates a text window that follows the font family while it is open. */
  private TextWindow textWindow(Shell owner, String title, String value) {
    final TextWindow window = new TextWindow(owner, title, value, this, owner != shell, fontName);
    textWindows.add(window);
    window
        .shell()
        .addListener(
            SWT.Dispose,
            new Listener() {
              @Override
              public void handleEvent(Event event) {
                textWindows.remove(window);
              }
            });
    return window;
  }

  @Override
  public void showAbout(AboutInfo info) {
    if (shell.isDisposed()) {
      return;
    }
    Runnable licenses =
        new Runnable() {
          @Override
          public void run() {
            controller.showLicenses();
          }
        };
    new AboutDialog(shell, info, logoVariant(Dialogs.background(shell)), licenses, this, programs)
        .open();
  }

  /**
   * Picks the About logo for a dialog background. Native chrome can differ from the palette (a
   * win32 window waiting for its rebuild, a GTK theme with no dark variant), so the background
   * decides, not the theme setting.
   *
   * @param background the dialog's background
   * @return the navy-tile logo on a dark background, the light logo otherwise
   */
  static Icons.Variant logoVariant(Color background) {
    return ToolIcons.dark(background) ? Icons.Variant.DARK : Icons.Variant.LIGHT;
  }

  @Override
  public String toolkitDescription() {
    String toolkit = PlatformTraits.PLATFORM.toolkitVersion();
    return "SWT "
        + SWT.getVersion()
        + " "
        + PlatformTraits.PLATFORM.name()
        + (toolkit.isEmpty() ? "" : " (" + toolkit + ")");
  }

  @Override
  public WindowGeometry.Request windowBounds() {
    return normalBounds;
  }

  @Override
  public boolean windowMaximized() {
    return !shell.isDisposed() && fullScreen.maximized();
  }

  @Override
  public boolean fullScreen() {
    return !shell.isDisposed() && fullScreen.shown();
  }

  @Override
  public void setFullScreen(boolean on) {
    fullScreen.set(on);
  }

  @Override
  public void askNumberSequence(
      SequenceForm initial, Predicate<SequenceForm> valid, Consumer<SequenceForm> answer) {
    dialogs.askNumberSequence(initial, valid, answer);
  }

  /**
   * Returns the newest Insert Number Sequence dialog.
   *
   * @return the dialog, or null before one opened
   */
  NumberSequenceDialog numberSequenceDialog() {
    return dialogs.numberSequenceDialog();
  }

  @Override
  public void setText(String value) {
    // SWT's clipboard throws for an empty text.
    if (shell.isDisposed() || value.isEmpty()) {
      return;
    }
    if (clipboard == null) {
      clipboard = new Clipboard(shell.getDisplay());
    }
    clipboard.setContents(new Object[] {value}, new Transfer[] {TextTransfer.getInstance()});
  }

  @Override
  public String clipboardText() {
    if (shell.isDisposed()) {
      return null;
    }
    if (clipboard == null) {
      clipboard = new Clipboard(shell.getDisplay());
    }
    Object value = clipboard.getContents(TextTransfer.getInstance());
    return value instanceof String string ? string : null;
  }

  // Editing prompts and Keyboard Shortcuts.

  @Override
  public void askGoToLine(int lines, Predicate<String> valid, Consumer<String> answer) {
    dialogs.askGoToLine(lines, valid, answer);
  }

  @Override
  public void askTabWidth(int current, int max, IntConsumer answer) {
    dialogs.askTabWidth(current, max, answer);
  }

  @Override
  public void askReload(String name, Runnable reload, Runnable declined) {
    dialogs.askReload(name, reload, declined);
  }

  @Override
  public void showKeyboardShortcuts(Keymap bindings) {
    dialogs.showKeyboardShortcuts(bindings);
  }

  /**
   * Returns the Keyboard Shortcuts window.
   *
   * @return the window, or null before it opened
   */
  ShortcutsWindow shortcutsWindow() {
    return dialogs.shortcutsWindow();
  }

  // Preferences.

  @Override
  public void showPreferences(PreferencesInput input) {
    dialogs.showPreferences(input);
  }

  @Override
  public void showThemeMode(ThemeMode mode) {
    dialogs.showThemeMode(mode);
  }

  /**
   * Returns the Preferences dialog.
   *
   * @return the dialog, or null before it opened
   */
  PreferencesDialog preferencesDialog() {
    return dialogs.preferencesDialog();
  }

  @Override
  public void setKeymap(Keymap bindings) {
    if (shell.isDisposed()) {
      return;
    }
    keymap = bindings;
    menuBar.apply(bindings);
    toolMenus.rebuild(bindings);
    mainToolBar.setKeymap(bindings);
    tabButtons.setKeymap(bindings);
    editorMenu.setKeymap(bindings);
    statusMenus.setKeymap(bindings);
    for (EditorPane pane : allPanes()) {
      pane.setKeymap(bindings);
    }
    dialogs.setKeymap(bindings);
    hexViews.setKeymap(bindings);
    macroDialogs.setKeymap(bindings);
  }

  // Command palette.

  @Override
  public void showCommandPalette(PaletteInput input) {
    dialogs.showCommandPalette(input);
  }

  /**
   * Returns the command palette.
   *
   * @return the palette, or null before it opened
   */
  CommandPaletteWindow commandPalette() {
    return dialogs.commandPalette();
  }

  // Workspace browser and Quick Open.

  @Override
  public void showWorkspace(WorkspaceInput input, boolean shown) {
    if (shell.isDisposed() || workspaceDock == null) {
      return;
    }
    workspaceDock.setInput(input);
    side.setMaximizedControl(shown ? null : center);
    browserWidth.fit();
    side.layout(true);
    if (shown) {
      workspaceDock.reink();
    }
  }

  @Override
  public void workspaceChanged(WorkspaceNode directory) {
    if (workspaceDock != null && !shell.isDisposed()) {
      workspaceDock.changed(directory);
    }
  }

  @Override
  public int[] sideWeights() {
    return side.getWeights();
  }

  @Override
  public void setSideWeights(int[] weights) {
    if (browserWidth == null) {
      side.setWeights(weights);
    } else {
      browserWidth.restore(weights);
    }
  }

  @Override
  public int[] dockWeights() {
    return body.getWeights();
  }

  @Override
  public void setDockWeights(int[] weights) {
    body.setWeights(weights);
  }

  @Override
  public int[] resultsWeights() {
    return docks.getWeights();
  }

  @Override
  public void setResultsWeights(int[] weights) {
    docks.setWeights(weights);
  }

  @Override
  public List<WorkspaceNode> expandedWorkspace() {
    return workspaceDock == null ? List.of() : workspaceDock.expanded();
  }

  @Override
  public void expandWorkspace(WorkspaceNode directory) {
    if (workspaceDock != null && !shell.isDisposed()) {
      workspaceDock.expand(directory);
    }
  }

  @Override
  public void showRecovery(RecoveryInput input) {
    dialogs.showRecovery(input);
  }

  @Override
  public void recoveryChanged() {
    dialogs.recoveryChanged();
  }

  /**
   * Returns the recovery dialog.
   *
   * @return the dialog last opened, or null
   */
  RecoveryDialog recoveryDialog() {
    return dialogs.recoveryDialog();
  }

  @Override
  public void revealWorkspace(List<WorkspaceNode> chain) {
    if (workspaceDock != null && !shell.isDisposed()) {
      workspaceDock.reveal(chain);
    }
  }

  @Override
  public void showQuickOpen(QuickOpenInput input) {
    dialogs.showQuickOpen(input);
  }

  @Override
  public void quickOpenChanged() {
    dialogs.quickOpenChanged();
  }

  @Override
  public OsTraits system() {
    return OsTraits.current();
  }

  /**
   * Returns the workspace browser.
   *
   * @return the dock, or null before {@link #attach}
   */
  WorkspaceDock workspaceDock() {
    return workspaceDock;
  }

  /**
   * Reports whether the workspace browser shows.
   *
   * @return true while shown
   */
  boolean workspaceShown() {
    return workspaceDock != null && side.getMaximizedControl() == null;
  }

  /**
   * Returns the Quick Open popup opened last.
   *
   * @return the popup, or null before one opened
   */
  QuickOpenWindow quickOpen() {
    return dialogs.quickOpen();
  }

  // HyperSearch.

  @Override
  public void showSearchDialog(SearchForm form, Consumer<SearchForm> run) {
    dialogs.showSearchDialog(form, run);
  }

  /**
   * Returns the HyperSearch dialog.
   *
   * @return the dialog, or null before it opened
   */
  SearchDialog searchDialog() {
    return dialogs.searchDialog();
  }

  @Override
  public void chooseFolder(Path start, Consumer<Path> chosen) {
    if (shell.isDisposed()) {
      return;
    }
    choosers.folder(start, chosen);
  }

  @Override
  public void showResults(ResultsInput results, boolean shown) {
    if (shell.isDisposed() || resultsDock == null) {
      return;
    }
    resultsDock.setInput(results);
    resultsDock.control().setVisible(shown);
    layoutDocks();
  }

  /** Lays out the shown docks below the tabs; the tabs fill the body while no dock shows. */
  private void layoutDocks() {
    boolean any = resultsDock.control().getVisible() || bookmarksDock.control().getVisible();
    body.setMaximizedControl(any ? null : tabs);
    docks.layout(true);
  }

  @Override
  public void showBookmarks(BookmarksInput input, boolean shown) {
    if (shell.isDisposed() || bookmarksDock == null) {
      return;
    }
    bookmarksDock.setInput(input);
    bookmarksDock.control().setVisible(shown);
    layoutDocks();
  }

  @Override
  public void bookmarksChanged() {
    if (bookmarksDock != null && !shell.isDisposed()) {
      bookmarksDock.refresh();
    }
  }

  @Override
  public void askBookmarkComment(int line, String current, int maxLength, Consumer<String> answer) {
    dialogs.askBookmarkComment(line, current, maxLength, answer);
  }

  @Override
  public void askFileName(
      String title, String message, String name, int selectEnd, Consumer<String> answer) {
    dialogs.askFileName(title, message, name, selectEnd, answer);
  }

  @Override
  public void askDelete(String message, Runnable delete) {
    dialogs.askDelete(message, delete);
  }

  @Override
  public void askOpenMany(int count, Runnable open) {
    dialogs.askOpenMany(count, open);
  }

  /**
   * Returns the last Open in Default Application prompt for many files.
   *
   * @return the dialog, or null before one opened
   */
  OpenManyDialog openManyDialog() {
    return dialogs.openManyDialog();
  }

  @Override
  public void resultsChanged(boolean structure) {
    if (resultsDock != null && !shell.isDisposed()) {
      resultsDock.refresh(structure);
    }
  }

  @Override
  public void revealResult(int set, int file, int match) {
    if (resultsDock != null && !shell.isDisposed()) {
      resultsDock.reveal(set, file, match);
    }
  }

  @Override
  public void showReplacePreview(ReplaceInput input) {
    dialogs.showReplacePreview(input, palette, fontName);
  }

  @Override
  public void replacePreviewChanged() {
    dialogs.replacePreviewChanged();
  }

  /**
   * Returns the replace preview.
   *
   * @return the dialog, or null before it opened
   */
  ReplaceDialog replaceDialog() {
    return dialogs.replaceDialog();
  }

  @Override
  public void showReplaceReport(ReportInput input) {
    dialogs.showReplaceReport(input);
  }

  @Override
  public void replaceReportChanged(ReportInput input) {
    dialogs.replaceReportChanged(input);
  }

  /**
   * Returns the open report windows, oldest first.
   *
   * @return the windows
   */
  List<ReportWindow> reportWindows() {
    return dialogs.reportWindows();
  }

  @Override
  public void chooseReplaceRun(List<String> runs, Consumer<Integer> chosen) {
    dialogs.chooseReplaceRun(runs, chosen);
  }

  /**
   * Returns the results dock.
   *
   * @return the dock, or null before {@link #attach}
   */
  ResultsDock resultsDock() {
    return resultsDock;
  }

  /**
   * Reports whether the results dock shows.
   *
   * @return true while shown
   */
  boolean resultsShown() {
    return resultsDock.control().getVisible() && body.getMaximizedControl() == null;
  }

  /**
   * Returns the Bookmarks list dock.
   *
   * @return the dock, or null before {@link #attach}
   */
  BookmarksDock bookmarksDock() {
    return bookmarksDock;
  }

  /**
   * Returns the bookmark comment prompt opened last.
   *
   * @return the dialog, or null before one opened
   */
  BookmarkCommentDialog commentDialog() {
    return dialogs.commentDialog();
  }

  /**
   * Returns the name dialog opened last.
   *
   * @return the dialog, or null before one opened
   */
  FileNameDialog fileNameDialog() {
    return dialogs.fileNameDialog();
  }

  /**
   * Returns the delete prompt opened last.
   *
   * @return the dialog, or null before one opened
   */
  DeleteDialog deleteDialog() {
    return dialogs.deleteDialog();
  }

  /**
   * Reports whether the Bookmarks list shows.
   *
   * @return true while shown
   */
  boolean bookmarksShown() {
    return bookmarksDock.control().getVisible() && body.getMaximizedControl() == null;
  }

  // Outline dock.

  @Override
  public void showOutline(OutlineInput input, boolean shown) {
    if (shell.isDisposed() || outlineDock == null) {
      return;
    }
    outlineDock.setInput(input);
    center.setMaximizedControl(shown ? null : body);
    center.layout(true);
  }

  @Override
  public void outlineChanged() {
    if (outlineDock != null && !shell.isDisposed()) {
      outlineDock.refresh();
    }
  }

  @Override
  public void outlineSelected(int index) {
    if (outlineDock != null && !shell.isDisposed()) {
      outlineDock.select(index);
    }
  }

  /**
   * Returns the Outline dock.
   *
   * @return the dock, or null before {@link #attach}
   */
  OutlineDock outlineDock() {
    return outlineDock;
  }

  /**
   * Reports whether the Outline dock shows.
   *
   * @return true while shown
   */
  boolean outlineShown() {
    return outlineDock != null && center.getMaximizedControl() == null;
  }

  @Override
  public void askExternalChange(
      String name, ChangeQuestion question, Consumer<ChangeChoice> answer) {
    dialogs.askExternalChange(name, question, answer);
  }

  @Override
  public void chooseDocument(List<String> names, Consumer<Integer> chosen) {
    dialogs.chooseDocument(names, chosen);
  }

  @Override
  public void showComparison(Comparison comparison) {
    dialogs.showComparison(comparison, palette, font);
  }

  /**
   * Returns the newest external-change prompt.
   *
   * @return the dialog, or null before one opened
   */
  ChangeDialog changeDialog() {
    return dialogs.changeDialog();
  }

  /**
   * Returns the newest Compare Documents chooser.
   *
   * @return the dialog, or null before one opened
   */
  DocumentChooser documentChooser() {
    return dialogs.documentChooser();
  }

  /**
   * Returns the open comparison windows, oldest first.
   *
   * @return the windows
   */
  List<DiffWindow> diffWindows() {
    return dialogs.diffWindows();
  }

  @Override
  public boolean onTopSupported() {
    return WindowStacking.PLATFORM.supported();
  }

  @Override
  public void setOnTop(boolean onTop) {
    WindowStacking.PLATFORM.setOnTop(shell, onTop);
  }

  @Override
  public boolean minimizeSupported() {
    return WindowStacking.PLATFORM.minimizeSupported();
  }

  @Override
  public void minimize() {
    if (!shell.isDisposed()) {
      WindowStacking.PLATFORM.minimize(
          ActiveWindow.ownedBy(shell, shell.getDisplay().getActiveShell()));
    }
  }

  @Override
  public void zoom() {
    if (!shell.isDisposed()) {
      Shell target = ActiveWindow.ownedBy(shell, shell.getDisplay().getActiveShell());
      target.setMaximized(!target.getMaximized());
    }
  }

  @Override
  public TipDisplay showTips(TipInput input) {
    return dialogs.showTips(input);
  }

  /**
   * Returns the newest Tip of the Day dialog.
   *
   * @return the dialog, or null before one opened
   */
  TipDialog tipDialog() {
    return dialogs.tipDialog();
  }

  @Override
  public boolean promptShown() {
    return !shell.isDisposed() && ModalShells.owner(shell) != shell;
  }

  @Override
  public Runnable askUnfinishedCopies(List<String> targets, Runnable quit, Runnable wait) {
    return dialogs.askUnfinishedCopies(targets, quit, wait);
  }
}
