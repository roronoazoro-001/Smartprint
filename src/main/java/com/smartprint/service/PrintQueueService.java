package com.smartprint.service;

import com.smartprint.dao.ActivityLogDAO;
import com.smartprint.dao.PrintJobDAO;
import com.smartprint.dao.PrinterDAO;
import com.smartprint.dao.SettingsDAO;
import com.smartprint.hardware.ESP32Connection;
import com.smartprint.model.ActivityLog;
import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;
import com.smartprint.model.User;
import com.smartprint.queue.PrintQueue;
import com.smartprint.service.PrinterController.PrintExecutionResult;
import com.smartprint.util.FileStorageUtil;
import com.smartprint.util.FileStorageUtil.PdfMetadata;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates FIFO PrintQueue operations, database persistence/recovery, duplicate submission guard,
 * single-worker print execution, and real-time ESP32 telemetry updates.
 */
public class PrintQueueService {
    private static final Logger log = LoggerFactory.getLogger(PrintQueueService.class);

    private final PrintQueue printQueue = new PrintQueue();
    private final PrintJobDAO jobDAO;
    private final PrinterDAO printerDAO;
    private final SettingsDAO settingsDAO;
    private final ActivityLogDAO activityLogDAO;
    private final PrinterController printerController;
    private final ESP32Connection esp32;

    private final ExecutorService workerExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "fifo-print-worker");
        t.setDaemon(true);
        return t;
    });
    private final AtomicBoolean processing = new AtomicBoolean(false);
    private final List<Runnable> queueChangeListeners = new CopyOnWriteArrayList<>();
    private volatile boolean queuePaused = false;

    public PrintQueueService(PrintJobDAO jobDAO, PrinterDAO printerDAO, SettingsDAO settingsDAO,
                             ActivityLogDAO activityLogDAO, PrinterController printerController,
                             ESP32Connection esp32) {
        this.jobDAO = jobDAO;
        this.printerDAO = printerDAO;
        this.settingsDAO = settingsDAO;
        this.activityLogDAO = activityLogDAO;
        this.printerController = printerController;
        this.esp32 = esp32;
    }

    public void addQueueChangeListener(Runnable listener) {
        if (listener != null) {
            queueChangeListeners.add(listener);
        }
    }

    public void recoverQueueOnStartup() throws SQLException {
        this.queuePaused = settingsDAO.getBoolean("queue_paused", false);
        List<PrintJob> pending = jobDAO.recoverPendingJobs();
        printQueue.clearAndRebuild(pending);

        if (!pending.isEmpty()) {
            activityLogDAO.log(null, null, "QUEUE_RECOVERED",
                    "Recovered " + pending.size() + " pending FIFO job(s) from local storage after startup",
                    ActivityLog.Source.QUEUE);
        }
        syncHardwareWithQueueState();
        notifyListeners();
    }

    public PrintJob submitPrintJob(User user, Printer printer, File pdfFile,
                                   int copies, String pageRange, String paperSize,
                                   String colorMode) throws IOException, SQLException {
        if (user == null) {
            throw new SecurityException("Must be signed in to submit print jobs.");
        }
        if (printer == null) {
            throw new IllegalArgumentException("Please select a target printer.");
        }
        int maxCopies = settingsDAO.getInt("max_copies", 100);
        if (copies < 1 || copies > maxCopies) {
            throw new IllegalArgumentException("Copies must be between 1 and " + maxCopies + ".");
        }

        // Validate PDF & store copy in uploads dir
        PdfMetadata meta = FileStorageUtil.validateAndStorePdf(pdfFile);

        // Validate page range against actual page count
        String normalizedRange = (pageRange == null || pageRange.isBlank()) ? "ALL" : pageRange.trim();
        FileStorageUtil.parsePageRange(normalizedRange, meta.pageCount());

        // Prevent duplicate accidental re-submission
        int dupWindow = settingsDAO.getInt("duplicate_guard_seconds", 120);
        if (jobDAO.hasRecentDuplicateActiveJob(user.getUserId(), meta.sha256Hash(), dupWindow)) {
            throw new IllegalStateException("Duplicate submission prevented: this exact PDF is already queued or was recently submitted.");
        }

        PrintJob job = new PrintJob();
        job.setUserId(user.getUserId());
        job.setPrinterId(printer.getPrinterId());
        job.setDocumentName(meta.originalName());
        job.setStoredFilePath(meta.storedFilePath());
        job.setFileHash(meta.sha256Hash());
        job.setFileSizeBytes(meta.fileSizeBytes());
        job.setPageCount(meta.pageCount());
        job.setCopies(copies);
        job.setPageRange(normalizedRange);
        job.setPaperSize((paperSize == null || paperSize.isBlank()) ? "A4" : paperSize.trim());
        job.setColorMode((colorMode == null || colorMode.isBlank()) ? "Color" : colorMode.trim());
        job.setStatus(PrintJob.JobStatus.PENDING);
        job.setSpoolerStatus("QUEUED_FIFO");
        job.validatePrintable();

        PrintJob saved = jobDAO.createJob(job);
        printQueue.enqueue(saved);

        activityLogDAO.log(user.getUserId(), saved.getJobId(), "JOB_ENQUEUED",
                saved.getJobCode() + " joined the FIFO queue (" + saved.getDocumentName() + ")",
                ActivityLog.Source.QUEUE);

        syncHardwareWithQueueState();
        notifyListeners();

        if (settingsDAO.getBoolean("auto_process_queue", true) && !queuePaused) {
            triggerWorkerAsync();
        }
        return saved;
    }

    public void triggerWorkerAsync() {
        if (queuePaused) {
            return;
        }
        workerExecutor.submit(this::processLoop);
    }

    public void processNextSingleJobAsync() {
        if (queuePaused) {
            throw new IllegalStateException("Queue is currently paused. Resume the queue before processing.");
        }
        workerExecutor.submit(this::processSingleNext);
    }

    private void processLoop() {
        while (!queuePaused && !printQueue.isEmpty()) {
            boolean processed = processSingleNext();
            if (!processed) {
                break;
            }
        }
    }

    public boolean processSingleNext() {
        if (queuePaused) {
            return false;
        }
        if (!processing.compareAndSet(false, true)) {
            return false;
        }
        try {
            PrintJob candidate = printQueue.dequeue();
            if (candidate == null) {
                syncHardwareWithQueueState();
                return false;
            }

            // Atomically claim job in DB so no duplicate worker can process it
            if (!jobDAO.claimJobForPrinting(candidate.getJobId())) {
                log.info("Skipped job {} because DB status was no longer PENDING.", candidate.getJobCode());
                notifyListeners();
                return true;
            }

            candidate.setStatus(PrintJob.JobStatus.PRINTING);
            Optional<Printer> printerOpt = printerDAO.findById(candidate.getPrinterId());
            Printer targetPrinter = printerOpt.orElse(null);

            boolean simulationMode = settingsDAO.getBoolean("simulation_mode", true);
            activityLogDAO.log(candidate.getUserId(), candidate.getJobId(), "JOB_START",
                    candidate.getJobCode() + " sent to " + (simulationMode || (targetPrinter != null && targetPrinter.getConnectionType() == Printer.ConnectionType.SIMULATION) ? "simulation spooler" : "OS print spooler"),
                    ActivityLog.Source.PRINTER);

            esp32.updateJobState(candidate.getJobId(), candidate.getJobCode(),
                    candidate.getDocumentName(), "PRINTING", printQueue.size());
            notifyListeners();

            PrintExecutionResult result = printerController.printDocument(candidate, targetPrinter, simulationMode);
            if (result.success()) {
                jobDAO.markCompleted(candidate.getJobId(), result.spoolerStatus());
                activityLogDAO.log(candidate.getUserId(), candidate.getJobId(), "JOB_COMPLETED",
                        candidate.getJobCode() + " completed (" + result.detailMessage() + ")",
                        ActivityLog.Source.PRINTER);
                esp32.sendJobAlert("JOB_COMPLETED", candidate.getJobCode());
            } else {
                jobDAO.markFailed(candidate.getJobId(), result.spoolerStatus(), result.detailMessage());
                activityLogDAO.log(candidate.getUserId(), candidate.getJobId(), "JOB_FAILED",
                        candidate.getJobCode() + " failed: " + result.detailMessage(),
                        ActivityLog.Source.PRINTER);
                esp32.sendJobAlert("PRINT_ERROR", candidate.getJobCode());
            }

            syncHardwareWithQueueState();
            notifyListeners();
            return true;
        } catch (Exception e) {
            log.error("Unexpected queue worker error: {}", e.getMessage(), e);
            return false;
        } finally {
            processing.set(false);
        }
    }

    public boolean cancelJob(User actor, int jobId) throws SQLException {
        if (actor == null) {
            throw new SecurityException("Not authenticated.");
        }
        boolean cancelled = jobDAO.cancelJob(jobId, actor.getUserId(), actor.canControlQueue());
        if (cancelled) {
            printQueue.removeByJobId(jobId);
            activityLogDAO.log(actor.getUserId(), jobId, "JOB_CANCELLED",
                    "JOB-" + jobId + " cancelled by " + actor.getFullName(),
                    ActivityLog.Source.QUEUE);
            syncHardwareWithQueueState();
            notifyListeners();
        }
        return cancelled;
    }

    public boolean togglePauseQueue(User actor, boolean fromEsp32Button) throws SQLException {
        if (!fromEsp32Button && (actor == null || !actor.canControlQueue())) {
            throw new SecurityException("Only Administrators or ESP32 hardware control can pause/resume the queue.");
        }
        this.queuePaused = !this.queuePaused;
        settingsDAO.setValue("queue_paused", Boolean.toString(this.queuePaused));

        String actorLabel = fromEsp32Button ? "ESP32 Push Button (GPIO 25)" : actor.getFullName();
        activityLogDAO.log(actor != null ? actor.getUserId() : null, null,
                queuePaused ? "QUEUE_PAUSED" : "QUEUE_RESUMED",
                "FIFO queue " + (queuePaused ? "PAUSED" : "RESUMED") + " by " + actorLabel,
                fromEsp32Button ? ActivityLog.Source.ESP32 : ActivityLog.Source.QUEUE);

        esp32.updateQueuePauseState(queuePaused, printQueue.size());
        notifyListeners();

        if (!queuePaused && settingsDAO.getBoolean("auto_process_queue", true)) {
            triggerWorkerAsync();
        }
        return queuePaused;
    }

    public List<PrintJob> getActiveQueueRecords() throws SQLException {
        return jobDAO.findActiveQueueJobs();
    }

    public List<PrintJob> getInMemoryFifoSnapshot() {
        return printQueue.snapshot();
    }

    public int getFifoQueueSize() {
        return printQueue.size();
    }

    public boolean isQueuePaused() {
        return queuePaused;
    }

    public boolean isProcessing() {
        return processing.get();
    }

    public String displayInMemoryQueue() {
        return printQueue.displayQueue();
    }

    private void syncHardwareWithQueueState() {
        PrintJob head = printQueue.peek();
        if (head != null) {
            esp32.updateJobState(head.getJobId(), head.getJobCode(), head.getDocumentName(),
                    queuePaused ? "PAUSED" : head.getStatus().name(), printQueue.size());
        } else {
            esp32.updateJobState(0, "NONE", "", queuePaused ? "PAUSED" : "IDLE", 0);
        }
    }

    private void notifyListeners() {
        for (Runnable r : queueChangeListeners) {
            try {
                r.run();
            } catch (Exception ignored) {
            }
        }
    }

    public void shutdown() {
        workerExecutor.shutdownNow();
    }
}
