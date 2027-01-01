# Printing

The SWT side of File > Print, Print Selection and Print Rendered Markdown:
`MainWindow.choosePrinter` and `PrintJob` in `ui.swt`, and `MarkdownPrinting`
in `ui.swt.markdown` of [qcaret-ui-swt](../README.md). Pagination and the job
lifecycle are in [qcaret-app documents](../../qcaret-app/docs/documents.md#printing).

`MainWindow.choosePrinter` opens the platform's chooser through
`PrintSupport.choose` (`ui.swt.platform`) and creates the `Printer` on the UI
thread; `PrintJob` does the rest on the job's worker. All three commands use
the same chooser.

| Platform | Chooser |
|---|---|
| GTK 3, cocoa | `PrintDialog` on `PrinterData.SELECTION` while the document has a non-empty selection |
| win32 | `PrintDialog` on its default scope |
| GTK 4 | A PDF save dialog ([GTK 4](#gtk-4)) |

The Windows 11 dialog offers All pages and a custom range only; opened with
`PD_SELECTION` it shows All pages and returns Selection, so the job would print
less than the dialog shows. Print Selection reaches Selection on every
platform: `PrintController` prints the selection whatever scope comes back.
Print Rendered Markdown prints the whole rendering whatever scope comes back.

A `ProgressRow` above the status bar shows the progress and Cancel. It takes no
Esc, since the window stays usable.

| Call | Thread | Reason |
|---|---|---|
| `PrintDialog.open`, `new Printer` | UI | GTK's constructor runs `gtk_enumerate_printers` with a main loop on the default context and uses static fields; macOS's creates an `NSWindow` |
| `startJob`, `GC`, fonts, `TextLayout` measuring and drawing, images, `endJob`, `cancelJob` | One platform worker | SWT checks the thread on widgets, not on a `Device` or its `GC`. macOS sets the graphics context per thread in `startJob`, and Pango's font map is per thread, so a virtual thread is wrong |
| `Printer.dispose` | UI, or the worker when the Display is gone | The object was created there |

On GTK, `endJob` queues the spool file and the event loop delivers it, so a
quit straight after a job can lose it, and a delivery error reaches no notice.

## Page output

`PrintJob` draws the `PrintTarget.Page` rows at 10 points in the editor font's
family, with 0.75 inch margins from the paper's edge (`computeTrim`). Colors
are `Palette.LIGHT` on white whatever the window's theme or editor colors;
plain text and the header are black. A device depth of 1 prints all black.

A control char is a span of its own (`PrintLayout`), two columns wide, drawn
with `ControlBoxes.drawRuled`, whose outline is filled bands, since a 1-unit
stroke prints as a hairline.

## Rendered Markdown

`PrintJob.startMarkdown` starts the job as `start` does and returns a
`MarkdownPrintSheet` over `MarkdownPrinting`: the body is the area below the
header, and each page prints the same header. Text prints in the system font's
family at 10 points, headings at Basic's sizes, code in the editor font's
family, colored as Basic colors it with `Palette.LIGHT` on white (all black at
depth 1).

| Class | Role |
|---|---|
| `PrintLines` | Builds a rendered line's `TextLayout` on the `Printer` with styles from `MarkdownStyler.apply`, or one per cell for a table row. Basic's pixel constants scale by the printer's dpi over 96 |
| `PrintMeasurer` | All measuring: cell widths and row heights |
| `MarkdownPrinting` | Sizes and decodes images, draws placed rows clipped to the body, and paints what `MarkdownPainter` paints except block spacing and code boxes |

Measuring and drawing run on the job's worker. `TextLayout` measuring on a
`Printer` off the UI thread is verified on GTK 3, GTK 4 and win32
(`PrintMeasurerTest`); cocoa is unverified, since the macOS runners have no
printer. If it fails there, measure on the UI thread in bounded turns inside
`PrintMeasurer` alone and keep drawing on the worker.

An image prints its first frame, sized as in Basic and fitted inside the body.
The job holds the files' bytes and decodes each image twice, for its size and
where its row draws, so one image's pixels exist at a time, within the
[limits of the preview](markdown-preview.md#images). A file that was not read or
does not decode prints as a box with its file name.

## Copies and ranges

`PrintJob` passes the `PrinterData` unchanged to the `Printer`, so the print
system makes the copies. Do not loop over copies in QCaret; that multiplies
them. `PrintController` applies the page range.

## Job name

`PrintJob.start` passes the document's name to `Printer.startJob` on every
platform. On macOS that sets `NSPrintOperation.jobTitle` after `NSPrintPanel`
has closed, too late for the panel's PDF > Save as PDF sheet.

On cocoa, `CocoaPrintSupport.choose` calls `CocoaPrintJobNaming.name` before
`PrintDialog.open`. It writes `PdfPrinter.jobName` (the document's name
without its extension) into the shared `NSPrintInfo`, which `PrintDialog.open`
copies for its panel, through SWT's `internal.cocoa` bindings by reflection. A
reflective failure logs one WARN, names no later job, and the sheet proposes
"Untitled"; printing is unaffected.

Do not set `PrinterData.fileName` for the sheet: SWT passes it as
`NSPrintSavePath`, which the sheet ignores.

## GTK 4

SWT's `PrintDialog.open` throws `UnsatisfiedLinkError`
(`GTK3.gtk_dialog_run`) on GTK 4, so `Gtk4PrintSupport.choose` uses
`FileChoosers.pdfTarget`: a `FileDialog` titled Print to PDF names the file,
after its start folder answered ([File and folder
dialogs](dialogs-and-docks.md#file-and-folder-dialogs)), proposing the
document's name with its last extension replaced by `.pdf`
(`PdfPrinter.fileName`), and `PdfPrinter.printer` returns GTK's Print to File
printer (driver `GtkPrintBackendFile`) set to write it. The job prints every
page, one copy, with no printer, range or scope choice; Print Selection prints
the selection. A print system without a Print to File printer shows the
no-printer notice.

Under Xvfb on GTK 4 the save dialog opens no X window, so `PrintOutputTest`
replaces it through `NativeDialogs.setChooser`.
