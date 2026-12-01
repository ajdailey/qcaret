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
family, placing each span at its column times the measured advance, with 0.75
inch margins from the paper's edge (`computeTrim`). Colors are `Palette.LIGHT`
on white whatever the window's theme or editor colors; plain text and the
header are black. A device depth of 1 prints all black. GTK reports depth 0 and
macOS the screen's depth, so there the print system converts color for a
monochrome printer.

A control char is a span of its own (`PrintLayout`), two columns wide, drawn
with `ControlBoxes.drawRuled` in `ControlBoxes.ink` of the span's color on white
(black at depth 1). The outline is four filled bands 0.75 pt thick at the
printer's dpi, at least one device pixel: a 1-unit stroke prints as a 0.24 pt
hairline at 300 dpi and thinner at 600 dpi. The label prints in the print
font's family at the largest whole point size, at most 10, at which two of the
widest hex digit fit inside the outline with one band's width of white on every
side (`ControlBoxes.labelArea`).

## Rendered Markdown

`PrintJob.startMarkdown` starts the job as `start` does and returns a
`MarkdownPrintSheet` over `MarkdownPrinting`: the body is the area below the
header, and each page prints the same header. Text prints in the system font's
family at 10 points, headings at Basic's sizes, code in the editor font's
family, colored as Basic colors it with `Palette.LIGHT` on white (all black at
depth 1).

| Class | Role |
|---|---|
| `PrintLines` | Builds a rendered line's `TextLayout` on the `Printer` with styles from `MarkdownStyler.apply`. A paragraph wraps at the body width less its quote and list indent; a table row is one `TextLayout` per cell, wrapped and aligned in its column, with 8 px cell padding (`CELL_PADDING`). Basic's pixel constants scale by the printer's dpi over 96 |
| `PrintMeasurer` | All measuring: cell widths through `SpanWidths` with the printer's `GC`, row heights through each line's `TextLayout`, a table row's height as its tallest cell's |
| `MarkdownPrinting` | Decodes images, draws placed rows clipped to the body, and paints what `MarkdownPainter` paints except block spacing and code boxes: a flat code shade, the header row's shade, quote bars, rules, heading lines, table borders, list markers, images and placeholders |

Measuring and drawing run on the job's worker. `TextLayout` measuring on a
`Printer` off the UI thread is verified on GTK 3, GTK 4 and win32
(`PrintMeasurerTest`); cocoa is unverified, since the macOS runners have no
printer. If it fails there, measure on the UI thread in bounded turns inside
`PrintMeasurer` alone and keep drawing on the worker.

An image decodes with `ImageLoader` from the bytes the job read, first frame
only, sized as `SwtImageDecoder.size` sizes it in 96-dpi pixels, scaled to the
printer's dpi and fitted inside the body. Decoded data larger than the printed
size is scaled down, never up; `drawImage` scales it on the page. An `Image`
exists only while its row draws. A file that was not read or does not decode
prints as a box with its file name.

## Copies and ranges

`PrintJob` passes the `PrinterData` unchanged to the `Printer`, so the print
system makes the copies (CUPS `cups-copies` on GTK, the DEVMODE on Windows, the
print info on macOS). Do not loop over copies in QCaret; that multiplies them.
GTK's Print to File writes one copy; Microsoft Print to PDF writes every copy
into the file, collated. `PrintController` applies the page range; GTK does not
also pass it to CUPS for a `GtkPrintJob`.

## Job name

`PrintJob.start` passes the document's name to `Printer.startJob` on every
platform. On macOS that sets `NSPrintOperation.jobTitle` after `NSPrintPanel`
has closed, too late for the panel's PDF > Save as PDF sheet.

On cocoa, `CocoaPrintSupport.choose` calls `CocoaPrintJobNaming.name` before
`PrintDialog.open`. It writes `PdfPrinter.jobName` (`PdfPrinter.fileName`
without `.pdf`: `d1d` for `d1d.txt`) into `NSPrintInfo.sharedPrintInfo`'s
`printSettings` under `com_apple_print_JobInfo_PMJobName` (Core Printing's
`kPMJobNameKey`). SWT 3.135 binds no `PMPrintSettingsSetJobName`, so the class
sends the Objective-C messages through SWT's `internal.cocoa` bindings by
reflection; `PrintDialog.open` copies the shared print info for its panel and
ignores `PrinterData.otherData`. A reflective failure logs one WARN, names no
later job, and the sheet proposes "Untitled"; printing is unaffected. win32 and
GTK name no job.

Do not set `PrinterData.fileName` for the sheet: SWT passes it as
`NSPrintSavePath`, which the sheet ignores.

`PrintJobNamingTest` on the macOS CI runner checks that the SWT members resolve
and that the name survives the copy and `updateFromPMPrintSettings` that
`PrintDialog.open` runs.

## GTK 4

SWT 3.135's `PrintDialog.open` throws `UnsatisfiedLinkError`
(`GTK3.gtk_dialog_run`) on GTK 4, so `Gtk4PrintSupport.choose` uses
`PdfPrinter`: a `FileDialog` titled Print to PDF names the file, proposing the
document's name with its last extension replaced by `.pdf`
(`PdfPrinter.fileName`), and `PdfPrinter.printer` returns GTK's Print to File
printer (driver `GtkPrintBackendFile`) set to write it. The job prints every
page, one copy, with no printer, range or scope choice; Print Selection prints
the selection. A print system without a Print to File printer shows the
no-printer notice.

The save dialog is the `FileDialog` Save As uses. Under Xvfb on GTK 4 it opens
no X window, so `PrintOutputTest` replaces it through `MainWindow.setPdfChooser`.
