package com.smartprint.service;

import com.smartprint.dao.PrintJobDAO;
import com.smartprint.dao.PrintJobDAO.PeriodStats;
import com.smartprint.model.PrintJob;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Generates daily/monthly printing summaries, status distribution metrics, and CSV exports.
 */
public class ReportService {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final PrintJobDAO jobDAO;

    public ReportService(PrintJobDAO jobDAO) {
        this.jobDAO = jobDAO;
    }

    public ReportSummary getSummary() throws SQLException {
        Map<PrintJob.JobStatus, Integer> counts = jobDAO.getJobCountsByStatus();
        int total = counts.values().stream().mapToInt(Integer::intValue).sum();
        int completed = counts.getOrDefault(PrintJob.JobStatus.COMPLETED, 0);
        int failed = counts.getOrDefault(PrintJob.JobStatus.FAILED, 0);
        int finished = completed + failed;
        int successRate = finished == 0 ? (total == 0 ? 0 : (completed * 100 / Math.max(1, total))) : (completed * 100 / finished);

        LocalDate today = LocalDate.now();
        PeriodStats todayStats = jobDAO.getCompletedStatsSince(today.atStartOfDay());
        PeriodStats monthStats = jobDAO.getCompletedStatsSince(today.withDayOfMonth(1).atStartOfDay());

        return new ReportSummary(total, counts, todayStats, monthStats, successRate);
    }

    public void exportToCsv(List<PrintJob> jobs, File destination) throws IOException {
        try (BufferedWriter writer = new BufferedWriter(
                new OutputStreamWriter(new FileOutputStream(destination), StandardCharsets.UTF_8))) {
            writer.write("Job ID,Employee,Document,Printer,Pages,Copies,Paper Size,Color Mode,Status,Spooler Status,Submitted At,Completed At,Error");
            writer.newLine();
            for (PrintJob j : jobs) {
                writer.write(String.join(",",
                        csvEscape(j.getJobCode()),
                        csvEscape(j.getOwnerName()),
                        csvEscape(j.getDocumentName()),
                        csvEscape(j.getPrinterName()),
                        String.valueOf(j.getPageCount()),
                        String.valueOf(j.getCopies()),
                        csvEscape(j.getPaperSize()),
                        csvEscape(j.getColorMode()),
                        csvEscape(j.getStatus().name()),
                        csvEscape(j.getSpoolerStatus()),
                        csvEscape(formatDt(j.getSubmittedAt())),
                        csvEscape(formatDt(j.getCompletedAt())),
                        csvEscape(j.getErrorMessage())
                ));
                writer.newLine();
            }
        }
    }

    private String formatDt(LocalDateTime dt) {
        return dt == null ? "" : DT_FMT.format(dt);
    }

    private String csvEscape(String value) {
        if (value == null) {
            return "\"\"";
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    public record ReportSummary(
            int totalJobs,
            Map<PrintJob.JobStatus, Integer> statusCounts,
            PeriodStats todayCompleted,
            PeriodStats monthCompleted,
            int successRatePercent
    ) {
    }
}
