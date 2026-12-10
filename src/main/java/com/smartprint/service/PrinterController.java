package com.smartprint.service;

import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;

import java.sql.SQLException;
import java.util.List;

/**
 * Abstraction for printer discovery, availability monitoring, and document print execution.
 */
public interface PrinterController {
    List<Printer> discoverAndSyncSystemPrinters() throws SQLException;

    Printer.PrinterStatus checkPrinterStatus(Printer printer);

    PrintExecutionResult printDocument(PrintJob job, Printer printer, boolean simulationMode);

    record PrintExecutionResult(
            boolean success,
            boolean simulated,
            String spoolerStatus,
            String detailMessage
    ) {
    }
}
