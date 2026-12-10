package com.smartprint;

import com.smartprint.dao.ActivityLogDAO;
import com.smartprint.dao.PrintJobDAO;
import com.smartprint.dao.PrinterDAO;
import com.smartprint.dao.SettingsDAO;
import com.smartprint.dao.UserDAO;
import com.smartprint.database.DBConnection;
import com.smartprint.database.LocalStore;
import com.smartprint.hardware.ESP32Connection;
import com.smartprint.model.Admin;
import com.smartprint.model.Employee;
import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;
import com.smartprint.model.User;
import com.smartprint.service.AuthenticationService;
import com.smartprint.service.PrintQueueService;
import com.smartprint.service.PrintService;
import com.smartprint.service.PrinterController.PrintExecutionResult;
import com.smartprint.service.PrinterService;
import com.smartprint.service.ReportService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * End-to-end integration tests covering Authentication, RBAC, FIFO submission/processing,
 * cancellation, DB persistence & startup recovery, duplicate prevention, invalid PDFs,
 * printer disconnection, and ESP32 disconnection resilience.
 */
class SmartPrintIntegrationTest {

    @TempDir
    Path tempDir;

    private UserDAO userDAO;
    private PrinterDAO printerDAO;
    private PrintJobDAO jobDAO;
    private SettingsDAO settingsDAO;
    private ActivityLogDAO logDAO;
    private AuthenticationService authService;
    private PrintService printService;
    private PrinterService printerService;
    private ESP32Connection esp32;
    private PrintQueueService queueService;
    private ReportService reportService;

    @BeforeEach
    void setUp() throws Exception {
        LocalStore.resetDemoData();
        DBConnection.initializeDatabase();

        userDAO = new UserDAO();
        printerDAO = new PrinterDAO();
        jobDAO = new PrintJobDAO();
        settingsDAO = new SettingsDAO();
        logDAO = new ActivityLogDAO();
        authService = new AuthenticationService(userDAO, logDAO);
        printService = new PrintService();
        printerService = new PrinterService(printerDAO, logDAO, printService);
        esp32 = new ESP32Connection();
        queueService = new PrintQueueService(jobDAO, printerDAO, settingsDAO, logDAO, printerService, esp32);
        reportService = new ReportService(jobDAO);

        // Disable auto background dispatch for deterministic step-by-step FIFO assertions
        settingsDAO.setValue("auto_process_queue", "false");
    }

    @AfterEach
    void tearDown() {
        queueService.shutdown();
        esp32.shutdown();
    }

    @Test
    void adminAndEmployeeLoginAndRbac() throws Exception {
        User admin = authService.login("admin", "admin123");
        assertInstanceOf(Admin.class, admin);
        assertTrue(admin.canManageUsers());
        assertTrue(admin.canManagePrinters());
        assertTrue(admin.canControlQueue());

        User created = authService.registerUser(admin, "jdoe", "John Doe", "jdoe@smartprint.local",
                "secret123", User.Role.EMPLOYEE, "Finance");
        assertTrue(created.getUserId() > 0);
        authService.logout();

        User emp = authService.login("sarah", "employee123");
        assertInstanceOf(Employee.class, emp);
        assertFalse(emp.canManageUsers());
        assertFalse(emp.canManagePrinters());
        assertFalse(emp.canControlQueue());

        assertThrows(SecurityException.class, () ->
                authService.registerUser(emp, "hacker", "Bad Actor", "bad@smartprint.local",
                        "123456", User.Role.ADMIN, "None"));
        assertThrows(SecurityException.class, () -> authService.login("sarah", "wrong-password"));
    }

    @Test
    void fifoOrderingStatusUpdatesAndCancellation() throws Exception {
        User sarah = authService.login("sarah", "employee123");
        Printer simPrinter = printerDAO.findDefaultPrinter().orElseThrow();

        File pdf1 = createValidPdf("doc1.pdf", 2);
        File pdf2 = createValidPdf("doc2.pdf", 3);
        File pdf3 = createValidPdf("doc3.pdf", 1);

        PrintJob job1 = queueService.submitPrintJob(sarah, simPrinter, pdf1, 1, "ALL", "A4", "Color");
        PrintJob job2 = queueService.submitPrintJob(sarah, simPrinter, pdf2, 2, "1-2", "Letter", "Monochrome");
        PrintJob job3 = queueService.submitPrintJob(sarah, simPrinter, pdf3, 1, "ALL", "A4", "Color");

        assertEquals(3, queueService.getFifoQueueSize());
        List<PrintJob> snapshot = queueService.getInMemoryFifoSnapshot();
        assertEquals(job1.getJobId(), snapshot.get(0).getJobId());
        assertEquals(job2.getJobId(), snapshot.get(1).getJobId());
        assertEquals(job3.getJobId(), snapshot.get(2).getJobId());

        // Cancel middle job (job2)
        assertTrue(queueService.cancelJob(sarah, job2.getJobId()));
        assertEquals(PrintJob.JobStatus.CANCELLED, jobDAO.findById(job2.getJobId()).orElseThrow().getStatus());
        assertEquals(2, queueService.getFifoQueueSize());

        // Process FIFO head -> must process job1 first
        assertTrue(queueService.processSingleNext());
        assertEquals(PrintJob.JobStatus.COMPLETED, jobDAO.findById(job1.getJobId()).orElseThrow().getStatus());

        // Next must process job3
        assertTrue(queueService.processSingleNext());
        assertEquals(PrintJob.JobStatus.COMPLETED, jobDAO.findById(job3.getJobId()).orElseThrow().getStatus());
        assertEquals(0, queueService.getFifoQueueSize());

        // Verify CSV report export works
        File csvOut = tempDir.resolve("report.csv").toFile();
        reportService.exportToCsv(jobDAO.searchHistory(null, null, null, null, null), csvOut);
        assertTrue(csvOut.exists() && csvOut.length() > 50);
    }

    @Test
    void applicationRestartRecoversPendingAndOrphanedPrintingJobs() throws Exception {
        User sarah = authService.login("sarah", "employee123");
        Printer simPrinter = printerDAO.findDefaultPrinter().orElseThrow();

        File pdf1 = createValidPdf("recover1.pdf", 1);
        File pdf2 = createValidPdf("recover2.pdf", 1);

        PrintJob j1 = queueService.submitPrintJob(sarah, simPrinter, pdf1, 1, "ALL", "A4", "Color");
        PrintJob j2 = queueService.submitPrintJob(sarah, simPrinter, pdf2, 1, "ALL", "A4", "Color");

        // Simulate crash mid-print on j1
        assertTrue(jobDAO.claimJobForPrinting(j1.getJobId()));

        // Fresh PrintQueueService simulates app restart
        PrintQueueService restartedService = new PrintQueueService(
                jobDAO, printerDAO, settingsDAO, logDAO, printerService, esp32);
        try {
            restartedService.recoverQueueOnStartup();
            assertEquals(2, restartedService.getFifoQueueSize());
            List<PrintJob> recovered = restartedService.getInMemoryFifoSnapshot();
            assertEquals(j1.getJobId(), recovered.get(0).getJobId());
            assertEquals(j2.getJobId(), recovered.get(1).getJobId());
        } finally {
            restartedService.shutdown();
        }
    }

    @Test
    void rejectsInvalidPdfAndDuplicateSubmission() throws Exception {
        User sarah = authService.login("sarah", "employee123");
        Printer simPrinter = printerDAO.findDefaultPrinter().orElseThrow();

        // Corrupt / non-PDF file
        File fakePdf = tempDir.resolve("corrupt.pdf").toFile();
        Files.writeString(fakePdf.toPath(), "NOT_A_REAL_PDF_CONTENT");
        assertThrows(IllegalArgumentException.class, () ->
                queueService.submitPrintJob(sarah, simPrinter, fakePdf, 1, "ALL", "A4", "Color"));

        // Valid PDF then duplicate submission
        File validPdf = createValidPdf("unique_doc.pdf", 2);
        queueService.submitPrintJob(sarah, simPrinter, validPdf, 1, "ALL", "A4", "Color");

        assertThrows(IllegalStateException.class, () ->
                queueService.submitPrintJob(sarah, simPrinter, validPdf, 1, "ALL", "A4", "Color"));
    }

    @Test
    void handlesPrinterDisconnectionAndEsp32DisconnectionGracefully() throws Exception {
        User admin = authService.login("admin", "admin123");

        Printer disconnectedPrinter = new Printer();
        disconnectedPrinter.setPrinterName("Missing USB Laser");
        disconnectedPrinter.setSystemServiceName("NON_EXISTENT_OS_PRINTER_XYZ");
        disconnectedPrinter.setConnectionType(Printer.ConnectionType.USB);
        disconnectedPrinter.setPortOrUri("USB009");
        disconnectedPrinter.setLocation("Lab");
        disconnectedPrinter.setStatus(Printer.PrinterStatus.UNKNOWN);
        Printer savedPrinter = printerService.registerPrinter(admin, disconnectedPrinter);

        // Status check must honestly report UNAVAILABLE when missing from OS lookup
        assertEquals(Printer.PrinterStatus.UNAVAILABLE, printerService.checkPrinterStatus(savedPrinter));

        // Turn off simulation mode to test real OS spooler disconnection failure
        settingsDAO.setValue("simulation_mode", "false");
        File pdf = createValidPdf("fail_printer.pdf", 1);
        PrintJob job = queueService.submitPrintJob(admin, savedPrinter, pdf, 1, "ALL", "A4", "Color");

        PrintExecutionResult res = printService.executePrint(job, savedPrinter, false);
        assertFalse(res.success());
        assertEquals("PRINTER_DISCONNECTED", res.spoolerStatus());

        // ESP32 disconnected / non-existent COM port must fail gracefully without crashing
        assertFalse(esp32.connect("COM99_DOES_NOT_EXIST", 115200));
        assertFalse(esp32.isPhysicalConnected());
        esp32.simulateButtonPress("PAUSE");
        assertDoesNotThrow(() -> esp32.updateJobState(job.getJobId(), job.getJobCode(), job.getDocumentName(), "FAILED", 0));
    }

    private File createValidPdf(String fileName, int pageCount) throws IOException {
        File out = tempDir.resolve(fileName).toFile();
        try (PDDocument doc = new PDDocument()) {
            for (int i = 0; i < pageCount; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
        }
        return out;
    }
}
