package com.smartprint.service;

import com.smartprint.dao.ActivityLogDAO;
import com.smartprint.dao.PrinterDAO;
import com.smartprint.model.ActivityLog;
import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;
import com.smartprint.model.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.print.PrintService;
import javax.print.PrintServiceLookup;
import javax.print.attribute.PrintServiceAttributeSet;
import javax.print.attribute.standard.ColorSupported;
import javax.print.attribute.standard.PrinterIsAcceptingJobs;
import javax.print.attribute.standard.PrinterState;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Discovers OS printers via javax.print.PrintServiceLookup, verifies real printer availability
 * without fabricating READY status when unknown, and manages printer registry CRUD.
 */
public class PrinterService implements PrinterController {
    private static final Logger log = LoggerFactory.getLogger(PrinterService.class);

    private final PrinterDAO printerDAO;
    private final ActivityLogDAO activityLogDAO;
    private final com.smartprint.service.PrintService documentPrintService;

    public PrinterService(PrinterDAO printerDAO, ActivityLogDAO activityLogDAO,
                          com.smartprint.service.PrintService documentPrintService) {
        this.printerDAO = printerDAO;
        this.activityLogDAO = activityLogDAO;
        this.documentPrintService = documentPrintService;
    }

    @Override
    public List<Printer> discoverAndSyncSystemPrinters() throws SQLException {
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        for (PrintService osService : services) {
            String serviceName = osService.getName();
            Printer.PrinterStatus status = inspectOsPrintServiceStatus(osService);
            boolean color = isColorSupported(osService);
            Printer.ConnectionType connType = inferConnectionType(serviceName);

            Optional<Printer> existing = printerDAO.findBySystemServiceName(serviceName);
            if (existing.isPresent()) {
                Printer p = existing.get();
                p.setStatus(status);
                p.setSupportsColor(color);
                printerDAO.updatePrinter(p);
            } else {
                Printer p = new Printer();
                p.setPrinterName(serviceName);
                p.setSystemServiceName(serviceName);
                p.setConnectionType(connType);
                p.setPortOrUri("OS-SPOOLER");
                p.setLocation("Detected Local/Network Printer");
                p.setStatus(status);
                p.setDefault(false);
                p.setSupportsColor(color);
                printerDAO.createPrinter(p);
            }
        }

        // Mark previously discovered OS printers unavailable if no longer visible in OS lookup
        List<Printer> all = printerDAO.findAll();
        for (Printer p : all) {
            if (p.getConnectionType() == Printer.ConnectionType.SIMULATION) {
                continue;
            }
            boolean stillVisible = findOsPrintService(p.getSystemServiceName()).isPresent();
            if (!stillVisible && p.getStatus() != Printer.PrinterStatus.UNAVAILABLE) {
                printerDAO.updateStatus(p.getPrinterId(), Printer.PrinterStatus.UNAVAILABLE);
                p.setStatus(Printer.PrinterStatus.UNAVAILABLE);
            }
        }
        return printerDAO.findAll();
    }

    @Override
    public Printer.PrinterStatus checkPrinterStatus(Printer printer) {
        if (printer == null) {
            return Printer.PrinterStatus.UNAVAILABLE;
        }
        if (printer.getConnectionType() == Printer.ConnectionType.SIMULATION) {
            return Printer.PrinterStatus.SIMULATION;
        }
        Optional<PrintService> osServiceOpt = findOsPrintService(printer.getSystemServiceName());
        if (osServiceOpt.isEmpty()) {
            return Printer.PrinterStatus.UNAVAILABLE;
        }
        return inspectOsPrintServiceStatus(osServiceOpt.get());
    }

    @Override
    public PrintExecutionResult printDocument(PrintJob job, Printer printer, boolean simulationMode) {
        return documentPrintService.executePrint(job, printer, simulationMode);
    }

    public Optional<PrintService> findOsPrintService(String systemServiceName) {
        if (systemServiceName == null || systemServiceName.isBlank()) {
            return Optional.empty();
        }
        PrintService[] services = PrintServiceLookup.lookupPrintServices(null, null);
        for (PrintService service : services) {
            if (service.getName().equalsIgnoreCase(systemServiceName.trim())) {
                return Optional.of(service);
            }
        }
        return Optional.empty();
    }

    /**
     * Inspects PrintService attributes honestly: reports READY only when the driver explicitly
     * states ACCEPTING_JOBS and is not STOPPED, UNAVAILABLE when stopped/not accepting, and
     * UNKNOWN when the OS driver omits status telemetry.
     */
    private Printer.PrinterStatus inspectOsPrintServiceStatus(PrintService service) {
        try {
            PrintServiceAttributeSet attrs = service.getAttributes();
            PrinterState state = (PrinterState) attrs.get(PrinterState.class);
            PrinterIsAcceptingJobs accepting = (PrinterIsAcceptingJobs) attrs.get(PrinterIsAcceptingJobs.class);

            if (state == PrinterState.STOPPED) {
                return Printer.PrinterStatus.UNAVAILABLE;
            }
            if (accepting == PrinterIsAcceptingJobs.NOT_ACCEPTING_JOBS) {
                return Printer.PrinterStatus.UNAVAILABLE;
            }
            if (state == PrinterState.PROCESSING) {
                return Printer.PrinterStatus.BUSY;
            }
            if (accepting == PrinterIsAcceptingJobs.ACCEPTING_JOBS) {
                return Printer.PrinterStatus.READY;
            }
            return Printer.PrinterStatus.UNKNOWN;
        } catch (Exception e) {
            log.warn("Could not query printer attributes for {}: {}", service.getName(), e.getMessage());
            return Printer.PrinterStatus.UNKNOWN;
        }
    }

    private boolean isColorSupported(PrintService service) {
        try {
            ColorSupported cs = service.getAttribute(ColorSupported.class);
            return cs == null || cs == ColorSupported.SUPPORTED;
        } catch (Exception e) {
            return true;
        }
    }

    private Printer.ConnectionType inferConnectionType(String name) {
        String lower = name.toLowerCase();
        if (lower.contains("pdf") || lower.contains("onenote") || lower.contains("xps") || lower.contains("fax")) {
            return Printer.ConnectionType.VIRTUAL;
        }
        if (name.startsWith("\\\\") || lower.contains("network")) {
            return Printer.ConnectionType.NETWORK;
        }
        return Printer.ConnectionType.USB;
    }

    public List<Printer> listAllPrinters() throws SQLException {
        return printerDAO.findAll();
    }

    public Printer registerPrinter(User actor, Printer printer) throws SQLException {
        requireAdmin(actor);
        if (printer.getPrinterName() == null || printer.getPrinterName().isBlank()) {
            throw new IllegalArgumentException("Printer display name is required.");
        }
        if (printer.getSystemServiceName() == null || printer.getSystemServiceName().isBlank()) {
            printer.setSystemServiceName(printer.getPrinterName().trim());
        }
        Printer saved = printerDAO.createPrinter(printer);
        if (saved.isDefault()) {
            printerDAO.setDefaultPrinter(saved.getPrinterId());
        }
        activityLogDAO.log(actor.getUserId(), null, "PRINTER_ADDED",
                "Registered printer '" + saved.getPrinterName() + "'", ActivityLog.Source.PRINTER);
        return saved;
    }

    public void updatePrinter(User actor, Printer printer) throws SQLException {
        requireAdmin(actor);
        printerDAO.updatePrinter(printer);
        activityLogDAO.log(actor.getUserId(), null, "PRINTER_UPDATED",
                "Updated printer '" + printer.getPrinterName() + "'", ActivityLog.Source.PRINTER);
    }

    public void setDefaultPrinter(User actor, int printerId) throws SQLException {
        requireAdmin(actor);
        printerDAO.setDefaultPrinter(printerId);
        activityLogDAO.log(actor.getUserId(), null, "PRINTER_DEFAULT",
                "Changed default printer ID to " + printerId, ActivityLog.Source.PRINTER);
    }

    public void deletePrinter(User actor, int printerId) throws SQLException {
        requireAdmin(actor);
        printerDAO.deletePrinter(printerId);
        activityLogDAO.log(actor.getUserId(), null, "PRINTER_DELETED",
                "Removed printer ID " + printerId, ActivityLog.Source.PRINTER);
    }

    private void requireAdmin(User actor) {
        if (actor == null || !actor.canManagePrinters()) {
            throw new SecurityException("Administrator privileges required for printer management.");
        }
    }
}
