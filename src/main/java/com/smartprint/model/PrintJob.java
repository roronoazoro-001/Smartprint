package com.smartprint.model;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;

/**
 * PrintJob entity implementing Printable and encapsulating job lifecycle state.
 */
public class PrintJob implements Printable {
    public enum JobStatus {
        PENDING,
        PRINTING,
        COMPLETED,
        FAILED,
        CANCELLED,
        PAUSED
    }

    private int jobId;
    private String jobCode;
    private int userId;
    private int printerId;
    private String ownerName;
    private String printerName;
    private String documentName;
    private String storedFilePath;
    private String fileHash;
    private long fileSizeBytes;
    private int pageCount;
    private int copies;
    private String pageRange;
    private String paperSize;
    private String colorMode;
    private JobStatus status;
    private String spoolerStatus;
    private String errorMessage;
    private LocalDateTime submittedAt;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;

    public PrintJob() {
        this.pageCount = 1;
        this.copies = 1;
        this.pageRange = "ALL";
        this.paperSize = "A4";
        this.colorMode = "Color";
        this.status = JobStatus.PENDING;
        this.spoolerStatus = "QUEUED";
    }

    @Override
    public void validatePrintable() {
        if (documentName == null || documentName.isBlank()) {
            throw new IllegalArgumentException("Document name is required.");
        }
        if (storedFilePath == null || storedFilePath.isBlank()) {
            throw new IllegalArgumentException("Stored PDF file path is missing.");
        }
        Path path = Path.of(storedFilePath);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            throw new IllegalStateException("PDF file does not exist on disk: " + storedFilePath);
        }
        if (copies < 1 || copies > 500) {
            throw new IllegalArgumentException("Copies must be between 1 and 500.");
        }
        if (pageCount < 1) {
            throw new IllegalArgumentException("Page count must be at least 1.");
        }
    }

    public boolean isEligibleForQueue() {
        return status == JobStatus.PENDING || status == JobStatus.PAUSED;
    }

    public boolean isCancellable() {
        return status == JobStatus.PENDING || status == JobStatus.PAUSED;
    }

    public int getTotalPagesWithCopies() {
        return Math.max(1, pageCount) * Math.max(1, copies);
    }

    public int getJobId() {
        return jobId;
    }

    public void setJobId(int jobId) {
        this.jobId = jobId;
        if (this.jobCode == null || this.jobCode.isBlank()) {
            this.jobCode = "JOB-" + jobId;
        }
    }

    public String getJobCode() {
        return jobCode != null ? jobCode : "JOB-" + jobId;
    }

    public void setJobCode(String jobCode) {
        this.jobCode = jobCode;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public int getPrinterId() {
        return printerId;
    }

    public void setPrinterId(int printerId) {
        this.printerId = printerId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getPrinterName() {
        return printerName;
    }

    public void setPrinterName(String printerName) {
        this.printerName = printerName;
    }

    @Override
    public String getDocumentName() {
        return documentName;
    }

    public void setDocumentName(String documentName) {
        this.documentName = documentName;
    }

    @Override
    public String getStoredFilePath() {
        return storedFilePath;
    }

    public void setStoredFilePath(String storedFilePath) {
        this.storedFilePath = storedFilePath;
    }

    public String getFileHash() {
        return fileHash;
    }

    public void setFileHash(String fileHash) {
        this.fileHash = fileHash;
    }

    public long getFileSizeBytes() {
        return fileSizeBytes;
    }

    public void setFileSizeBytes(long fileSizeBytes) {
        this.fileSizeBytes = fileSizeBytes;
    }

    @Override
    public int getPageCount() {
        return pageCount;
    }

    public void setPageCount(int pageCount) {
        this.pageCount = pageCount;
    }

    @Override
    public int getCopies() {
        return copies;
    }

    public void setCopies(int copies) {
        this.copies = copies;
    }

    @Override
    public String getPageRange() {
        return pageRange;
    }

    public void setPageRange(String pageRange) {
        this.pageRange = pageRange;
    }

    @Override
    public String getPaperSize() {
        return paperSize;
    }

    public void setPaperSize(String paperSize) {
        this.paperSize = paperSize;
    }

    public String getColorMode() {
        return colorMode;
    }

    public void setColorMode(String colorMode) {
        this.colorMode = colorMode;
    }

    public JobStatus getStatus() {
        return status;
    }

    public void setStatus(JobStatus status) {
        this.status = status;
    }

    public String getSpoolerStatus() {
        return spoolerStatus;
    }

    public void setSpoolerStatus(String spoolerStatus) {
        this.spoolerStatus = spoolerStatus;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public LocalDateTime getSubmittedAt() {
        return submittedAt;
    }

    public void setSubmittedAt(LocalDateTime submittedAt) {
        this.submittedAt = submittedAt;
    }

    public LocalDateTime getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(LocalDateTime startedAt) {
        this.startedAt = startedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    @Override
    public String toString() {
        return getJobCode() + " - " + documentName + " (" + status + ")";
    }
}
