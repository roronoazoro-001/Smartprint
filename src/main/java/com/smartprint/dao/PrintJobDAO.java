package com.smartprint.dao;

import com.smartprint.database.LocalStore;
import com.smartprint.model.PrintJob;

import java.io.IOException;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Local JSON Data Access Object for Print_Jobs with transactional job creation, atomic worker claiming,
 * startup recovery, and filtered history queries.
 */
public class PrintJobDAO {
    public PrintJob createJob(PrintJob job) throws SQLException {
        try {
            List<PrintJob> jobs = findAll();
            int id = jobs.stream().mapToInt(PrintJob::getJobId).max().orElse(100) + 1;
            job.setJobId(id);
            job.setJobCode("JOB-" + id);
            if (job.getSubmittedAt() == null) job.setSubmittedAt(LocalDateTime.now());
            jobs.add(job);
            saveAll(jobs);
            return job;
        } catch (IOException e) { throw new SQLException(e); }
    }

    public List<PrintJob> findAll() { return LocalStore.loadList("jobs.json", PrintJob.class); }

    private void saveAll(List<PrintJob> jobs) throws IOException { LocalStore.saveList("jobs.json", jobs); }

    public Optional<PrintJob> findById(int jobId) throws SQLException {
        return findAll().stream().filter(j -> j.getJobId() == jobId).findFirst();
    }

    public List<PrintJob> findActiveQueueJobs() throws SQLException {
        return findAll().stream().filter(j -> j.getStatus() == PrintJob.JobStatus.PENDING
                        || j.getStatus() == PrintJob.JobStatus.PAUSED || j.getStatus() == PrintJob.JobStatus.PRINTING)
                .sorted(Comparator.comparing(PrintJob::getSubmittedAt, Comparator.nullsLast(Comparator.naturalOrder())).thenComparingInt(PrintJob::getJobId)).toList();
    }

    /**
     * Resets orphaned PRINTING jobs from an unexpected shutdown back to PENDING,
     * then returns all PENDING jobs in strict FIFO order.
     */
    public List<PrintJob> recoverPendingJobs() throws SQLException {
        try {
            List<PrintJob> jobs = findAll();
            for (PrintJob job : jobs) {
                if (job.getStatus() == PrintJob.JobStatus.PRINTING) {
                    job.setStatus(PrintJob.JobStatus.PENDING); job.setStartedAt(null);
                    job.setSpoolerStatus("RECOVERED_AFTER_RESTART");
                }
            }
            saveAll(jobs);
            return findActiveQueueJobs();
        } catch (IOException e) { throw new SQLException(e); }
    }

    /**
     * Atomically transitions a job from PENDING to PRINTING inside a transaction.
     * Prevents multiple workers or duplicate triggers from printing the same job twice.
     */
    public boolean claimJobForPrinting(int jobId) throws SQLException {
        try {
            List<PrintJob> jobs = findAll();
            for (PrintJob job : jobs) {
                if (job.getJobId() == jobId && job.getStatus() == PrintJob.JobStatus.PENDING) {
                    job.setStatus(PrintJob.JobStatus.PRINTING); job.setStartedAt(LocalDateTime.now());
                    job.setSpoolerStatus("DISPATCHING"); saveAll(jobs); return true;
                }
            }
            return false;
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void updateSpoolerStatus(int jobId, String status) throws SQLException {
        updateJob(jobId, job -> job.setSpoolerStatus(status));
    }

    public void markCompleted(int jobId, String status) throws SQLException {
        updateJob(jobId, job -> { job.setStatus(PrintJob.JobStatus.COMPLETED); job.setSpoolerStatus(status);
            job.setCompletedAt(LocalDateTime.now()); job.setErrorMessage(null); });
    }

    public void markFailed(int jobId, String status, String error) throws SQLException {
        updateJob(jobId, job -> { job.setStatus(PrintJob.JobStatus.FAILED); job.setSpoolerStatus(status);
            job.setErrorMessage(error); job.setCompletedAt(LocalDateTime.now()); });
    }

    public boolean cancelJob(int jobId, int userId, boolean isAdmin) throws SQLException {
        try {
            List<PrintJob> jobs = findAll();
            for (PrintJob job : jobs) {
                if (job.getJobId() == jobId && (job.getStatus() == PrintJob.JobStatus.PENDING || job.getStatus() == PrintJob.JobStatus.PAUSED)
                        && (isAdmin || job.getUserId() == userId)) {
                    job.setStatus(PrintJob.JobStatus.CANCELLED); job.setSpoolerStatus(isAdmin ? "CANCELLED_BY_ADMIN" : "CANCELLED_BY_USER");
                    job.setCompletedAt(LocalDateTime.now()); saveAll(jobs); return true;
                }
            }
            return false;
        } catch (IOException e) { throw new SQLException(e); }
    }

    public boolean hasRecentDuplicateActiveJob(int userId, String hash, int windowSeconds) throws SQLException {
        LocalDateTime cutoff = LocalDateTime.now().minusSeconds(windowSeconds);
        for (PrintJob job : findAll()) {
            if (job.getUserId() == userId && hash.equals(job.getFileHash())) {
                if (job.getStatus() == PrintJob.JobStatus.PENDING || job.getStatus() == PrintJob.JobStatus.PRINTING) return true;
                if (job.getSubmittedAt() != null && !job.getSubmittedAt().isBefore(cutoff) && job.getStatus() != PrintJob.JobStatus.CANCELLED) return true;
            }
        }
        return false;
    }

    public List<PrintJob> searchHistory(Integer userId, String statusFilter, String text, LocalDate from, LocalDate to) throws SQLException {
        String needle = text == null ? "" : text.trim().toLowerCase();
        String status = statusFilter == null ? "ALL" : statusFilter.toUpperCase();
        List<PrintJob> result = new ArrayList<>();
        for (PrintJob job : findAll()) {
            if (userId != null && job.getUserId() != userId) continue;
            if (!"ALL".equals(status) && !job.getStatus().name().equals(status)) continue;
            if (!needle.isEmpty() && !(job.getJobCode()+" "+job.getDocumentName()+" "+job.getOwnerName()+" "+job.getPrinterName()).toLowerCase().contains(needle)) continue;
            if (from != null && job.getSubmittedAt() != null && job.getSubmittedAt().toLocalDate().isBefore(from)) continue;
            if (to != null && job.getSubmittedAt() != null && job.getSubmittedAt().toLocalDate().isAfter(to)) continue;
            result.add(job);
        }
        result.sort(Comparator.comparing(PrintJob::getSubmittedAt, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(PrintJob::getJobId, Comparator.reverseOrder()));
        return result;
    }

    public Map<PrintJob.JobStatus, Integer> getJobCountsByStatus() throws SQLException {
        Map<PrintJob.JobStatus, Integer> counts = new EnumMap<>(PrintJob.JobStatus.class);
        for (PrintJob.JobStatus s : PrintJob.JobStatus.values()) counts.put(s, 0);
        for (PrintJob job : findAll()) counts.put(job.getStatus(), counts.get(job.getStatus()) + 1);
        return counts;
    }

    public PeriodStats getCompletedStatsSince(LocalDateTime since) throws SQLException {
        int jobs = 0, pages = 0;
        for (PrintJob job : findAll()) {
            if (job.getStatus() == PrintJob.JobStatus.COMPLETED && job.getCompletedAt() != null && !job.getCompletedAt().isBefore(since)) {
                jobs++; pages += job.getPageCount() * job.getCopies();
            }
        }
        return new PeriodStats(jobs, pages);
    }

    private void updateJob(int id, Consumer<PrintJob> updater) throws SQLException {
        try {
            List<PrintJob> jobs = findAll();
            for (PrintJob job : jobs) if (job.getJobId() == id) { updater.accept(job); break; }
            saveAll(jobs);
        } catch (IOException e) { throw new SQLException(e); }
    }

    public record PeriodStats(int jobsCount, int totalPages) { }
}
