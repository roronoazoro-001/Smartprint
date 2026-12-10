package com.smartprint.service;

import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;
import com.smartprint.service.PrinterController.PrintExecutionResult;
import com.smartprint.util.FileStorageUtil;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.printing.PDFPageable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.print.Doc;
import javax.print.DocFlavor;
import javax.print.DocPrintJob;
import javax.print.PrintException;
import javax.print.PrintServiceLookup;
import javax.print.SimpleDoc;
import javax.print.attribute.HashPrintRequestAttributeSet;
import javax.print.attribute.PrintRequestAttributeSet;
import javax.print.attribute.standard.Chromaticity;
import javax.print.attribute.standard.Copies;
import javax.print.attribute.standard.JobName;
import javax.print.attribute.standard.MediaSizeName;
import javax.print.event.PrintJobAdapter;
import javax.print.event.PrintJobEvent;
import java.awt.print.PrinterException;
import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Handles actual PDF document printing via Apache PDFBox + Java Print Service (DocPrintJob),
 * tracking spooler events while clearly distinguishing spooler handoff from physical completion,
 * and supporting Simulation Mode when no hardware printer is connected.
 */
public class PrintService {
    private static final Logger log = LoggerFactory.getLogger(PrintService.class);

    public PrintExecutionResult executePrint(PrintJob job, Printer printer, boolean simulationMode) {
        if (job == null) {
            return new PrintExecutionResult(false, simulationMode, "INVALID_JOB", "Print job is null.");
        }
        if (printer == null) {
            return new PrintExecutionResult(false, simulationMode, "NO_PRINTER", "Target printer does not exist.");
        }

        // Validate file existence and PDF integrity first in BOTH physical and simulation modes
        File pdfFile = new File(job.getStoredFilePath());
        if (!pdfFile.exists() || !pdfFile.isFile()) {
            return new PrintExecutionResult(false, simulationMode, "FILE_MISSING",
                    "Stored PDF file missing: " + job.getStoredFilePath());
        }

        try (PDDocument sourceDoc = Loader.loadPDF(pdfFile)) {
            int totalPages = sourceDoc.getNumberOfPages();
            List<Integer> selectedPages = FileStorageUtil.parsePageRange(job.getPageRange(), totalPages);

            boolean runSimulated = simulationMode || printer.getConnectionType() == Printer.ConnectionType.SIMULATION;
            if (runSimulated) {
                return runSimulationPrint(job, printer, selectedPages.size());
            }

            return sendToOsSpooler(job, printer, sourceDoc, selectedPages);
        } catch (IllegalArgumentException e) {
            return new PrintExecutionResult(false, simulationMode, "INVALID_PDF_OR_RANGE", e.getMessage());
        } catch (IOException e) {
            return new PrintExecutionResult(false, simulationMode, "CORRUPT_PDF",
                    "Failed to open PDF with Apache PDFBox: " + e.getMessage());
        }
    }

    private PrintExecutionResult runSimulationPrint(PrintJob job, Printer printer, int pagesToPrint) {
        try {
            int totalSteps = Math.max(1, Math.min(pagesToPrint, 6));
            for (int i = 0; i < totalSteps; i++) {
                Thread.sleep(300);
            }
            String detail = String.format("Simulated %d page(s) x %d copies (%s, %s) on %s.",
                    pagesToPrint, job.getCopies(), job.getPaperSize(), job.getColorMode(), printer.getPrinterName());
            return new PrintExecutionResult(true, true, "SIMULATED_PRINT_COMPLETE", detail);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PrintExecutionResult(false, true, "SIMULATION_INTERRUPTED", "Simulated printing interrupted.");
        }
    }

    private PrintExecutionResult sendToOsSpooler(PrintJob job, Printer printer,
                                                 PDDocument sourceDoc, List<Integer> selectedPages) {
        javax.print.PrintService osService = findOsService(printer.getSystemServiceName());
        if (osService == null) {
            return new PrintExecutionResult(false, false, "PRINTER_DISCONNECTED",
                    "Physical/OS printer '" + printer.getSystemServiceName() + "' is disconnected or unavailable.");
        }

        // Note: On Windows, Microsoft Print to PDF opens a Save File dialog if invoked without a destination URI.
        // We still invoke the real OS spooler if selected, and track DocPrintJob spooler events cleanly.
        try (PDDocument filteredDoc = extractSelectedPages(sourceDoc, selectedPages)) {
            PDFPageable pageable = new PDFPageable(filteredDoc);

            PrintRequestAttributeSet attrs = new HashPrintRequestAttributeSet();
            attrs.add(new Copies(job.getCopies()));
            attrs.add(new JobName("SmartPrint-" + job.getJobCode() + "-" + job.getDocumentName(), Locale.ENGLISH));
            attrs.add(resolveMediaSize(job.getPaperSize()));
            if ("Monochrome".equalsIgnoreCase(job.getColorMode())) {
                attrs.add(Chromaticity.MONOCHROME);
            } else {
                attrs.add(Chromaticity.COLOR);
            }

            DocPrintJob docJob = osService.createPrintJob();
            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean failed = new AtomicBoolean(false);
            AtomicBoolean cancelled = new AtomicBoolean(false);
            AtomicReference<String> spoolerEvent = new AtomicReference<>("SPOOLER_SUBMITTED");

            docJob.addPrintJobListener(new PrintJobAdapter() {
                @Override
                public void printDataTransferCompleted(PrintJobEvent pje) {
                    spoolerEvent.set("SPOOLER_DATA_TRANSFERRED");
                }

                @Override
                public void printJobCompleted(PrintJobEvent pje) {
                    spoolerEvent.set("SPOOLER_JOB_COMPLETED");
                    latch.countDown();
                }

                @Override
                public void printJobFailed(PrintJobEvent pje) {
                    failed.set(true);
                    spoolerEvent.set("SPOOLER_JOB_FAILED");
                    latch.countDown();
                }

                @Override
                public void printJobCanceled(PrintJobEvent pje) {
                    cancelled.set(true);
                    spoolerEvent.set("SPOOLER_JOB_CANCELLED");
                    latch.countDown();
                }

                @Override
                public void printJobNoMoreEvents(PrintJobEvent pje) {
                    if ("SPOOLER_SUBMITTED".equals(spoolerEvent.get())) {
                        spoolerEvent.set("SPOOLER_HANDOFF_CONFIRMED");
                    }
                    latch.countDown();
                }
            });

            Doc doc = new SimpleDoc(pageable, DocFlavor.SERVICE_FORMATTED.PAGEABLE, null);
            docJob.print(doc, attrs);

            boolean completedSignal = latch.await(45, TimeUnit.SECONDS);
            if (failed.get()) {
                return new PrintExecutionResult(false, false, spoolerEvent.get(),
                        "OS print spooler reported job failure for " + printer.getPrinterName());
            }
            if (cancelled.get()) {
                return new PrintExecutionResult(false, false, spoolerEvent.get(),
                        "Print job was cancelled in the OS print spooler.");
            }
            if (!completedSignal) {
                return new PrintExecutionResult(true, false, "SPOOLER_ACCEPTED_ASYNC",
                        "Job accepted by OS spooler (" + osService.getName() + "); driver did not emit final completion within 45s.");
            }
            return new PrintExecutionResult(true, false, spoolerEvent.get(),
                    "Delivered to OS print spooler (" + osService.getName() + ") [" + spoolerEvent.get()
                            + "]. Note: Standard Java PrintService confirms spooler handoff, not physical paper-tray sensor exit.");
        } catch (PrintException | IOException e) {
            log.error("Print spooler error for {}: {}", job.getJobCode(), e.getMessage());
            return new PrintExecutionResult(false, false, "PRINT_EXCEPTION",
                    "Printer error: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new PrintExecutionResult(false, false, "INTERRUPTED", "Print monitoring interrupted.");
        }
    }

    private PDDocument extractSelectedPages(PDDocument sourceDoc, List<Integer> selectedPages) throws IOException {
        PDDocument subset = new PDDocument();
        for (int oneBasedPage : selectedPages) {
            subset.addPage(sourceDoc.getPage(oneBasedPage - 1));
        }
        return subset;
    }

    private javax.print.PrintService findOsService(String systemServiceName) {
        javax.print.PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        for (javax.print.PrintService s : services) {
            if (s.getName().equalsIgnoreCase(systemServiceName)) {
                return s;
            }
        }
        return null;
    }

    private MediaSizeName resolveMediaSize(String paperSize) {
        if (paperSize == null) {
            return MediaSizeName.ISO_A4;
        }
        return switch (paperSize.trim().toUpperCase()) {
            case "LETTER" -> MediaSizeName.NA_LETTER;
            case "LEGAL" -> MediaSizeName.NA_LEGAL;
            default -> MediaSizeName.ISO_A4;
        };
    }
}
