package com.smartprint.ui;

import com.smartprint.model.PrintJob;
import com.smartprint.model.User;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * FIFO Print Queue screen matching Screenshot 5:
 * Shows active worker status, duplicate protection notice, strict FIFO ordering,
 * Process Next trigger, Pause/Resume control, and job cancellation.
 */
public class QueuePanel extends JPanel {
    private final AppContext ctx;

    private final JLabel statusBannerLabel = new JLabel("● FIFO processor ready   One worker • duplicate processing protection enabled");
    private final JLabel activeRecordsLabel = new JLabel("0 ACTIVE RECORDS");
    private final JButton pauseBtn = UiUtils.secondaryButton("Pause Queue");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ORDER", "JOB / DOCUMENT", "OWNER", "PRINTER", "STATUS"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private List<PrintJob> currentJobs = new ArrayList<>();

    public QueuePanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
    }

    private void buildUi() {
        // Header
        JPanel topRow = new JPanel(new BorderLayout(12, 0));
        topRow.setOpaque(false);

        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));
        titleCol.add(UiUtils.overlineLabel("Data Structure / Queue Operations"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.pageTitleLabel("FIFO print queue"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.subtitleLabel("The database is the source of truth. Pending requests are ordered by submission time."));

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        btnRow.setOpaque(false);

        JButton cancelSelectedBtn = UiUtils.dangerButton("Cancel Selected");
        cancelSelectedBtn.addActionListener(e -> cancelSelectedJob());

        JButton processNextBtn = UiUtils.primaryButton("▶  Process next");
        processNextBtn.addActionListener(e -> {
            try {
                ctx.getQueueService().processNextSingleJobAsync();
            } catch (IllegalStateException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Queue Paused", JOptionPane.WARNING_MESSAGE);
            }
        });

        btnRow.add(cancelSelectedBtn);
        if (ctx.currentUser() != null && ctx.currentUser().canControlQueue()) {
            pauseBtn.addActionListener(e -> togglePause());
            btnRow.add(pauseBtn);
        }
        btnRow.add(processNextBtn);

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(btnRow, BorderLayout.EAST);

        // Status Banner Card
        RoundedPanel bannerCard = new RoundedPanel(new BorderLayout(), 12, Theme.BG_CARD, Theme.BORDER);
        bannerCard.setBorder(BorderFactory.createEmptyBorder(14, 18, 14, 18));
        statusBannerLabel.setFont(Theme.FONT_BODY_BOLD);
        statusBannerLabel.setForeground(Theme.GREEN);
        activeRecordsLabel.setFont(Theme.FONT_OVERLINE);
        activeRecordsLabel.setForeground(Theme.TEXT_SECONDARY);
        bannerCard.add(statusBannerLabel, BorderLayout.WEST);
        bannerCard.add(activeRecordsLabel, BorderLayout.EAST);

        JPanel northWrap = new JPanel(new BorderLayout(0, 14));
        northWrap.setOpaque(false);
        northWrap.add(topRow, BorderLayout.NORTH);
        northWrap.add(bannerCard, BorderLayout.CENTER);
        add(northWrap, BorderLayout.NORTH);

        // Table Card
        RoundedPanel tableCard = new RoundedPanel(new BorderLayout(), 14, Theme.BG_CARD, Theme.BORDER);
        tableCard.setBorder(BorderFactory.createEmptyBorder(10, 14, 14, 14));

        UiUtils.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(90);
        table.getColumnModel().getColumn(1).setPreferredWidth(360);
        table.getColumnModel().getColumn(2).setPreferredWidth(160);
        table.getColumnModel().getColumn(3).setPreferredWidth(210);
        table.getColumnModel().getColumn(4).setPreferredWidth(130);

        table.getColumnModel().getColumn(0).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.ACCENT_BLUE_LIGHT));
        table.getColumnModel().getColumn(1).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.TEXT_PRIMARY));
        table.getColumnModel().getColumn(2).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(3).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(4).setCellRenderer(UiUtils.statusCellRenderer());

        tableCard.add(UiUtils.wrapTableScroll(table), BorderLayout.CENTER);
        add(tableCard, BorderLayout.CENTER);
    }

    public void refreshData() {
        boolean paused = ctx.getQueueService().isQueuePaused();
        if (paused) {
            statusBannerLabel.setText("● FIFO queue PAUSED   Processing halted by Administrator / ESP32");
            statusBannerLabel.setForeground(Theme.AMBER);
            pauseBtn.setText("Resume Queue");
        } else {
            statusBannerLabel.setText("● FIFO processor ready   One worker • duplicate processing protection enabled");
            statusBannerLabel.setForeground(Theme.GREEN);
            pauseBtn.setText("Pause Queue");
        }

        try {
            List<PrintJob> jobs = ctx.getQueueService().getActiveQueueRecords();
            this.currentJobs = jobs;
            activeRecordsLabel.setText(jobs.size() + " ACTIVE RECORDS");

            int selectedRow = table.getSelectedRow();
            tableModel.setRowCount(0);
            int idx = 1;
            for (PrintJob job : jobs) {
                String orderText = (idx == 1 ? String.format("%02d  HEAD", idx) : String.format("%02d", idx));
                idx++;
                String docDesc = job.getJobCode() + " • " + job.getDocumentName()
                        + "  (" + job.getPageCount() + "p × " + job.getCopies() + " • " + job.getPaperSize() + ")";
                tableModel.addRow(new Object[]{
                        orderText,
                        docDesc,
                        job.getOwnerName(),
                        job.getPrinterName(),
                        job.getStatus().name()
                });
            }
            if (selectedRow >= 0 && selectedRow < tableModel.getRowCount()) {
                table.setRowSelectionInterval(selectedRow, selectedRow);
            }
        } catch (SQLException ignored) {
        }
    }

    private void togglePause() {
        try {
            ctx.getQueueService().togglePauseQueue(ctx.currentUser(), false);
            refreshData();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Action Denied", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void cancelSelectedJob() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= currentJobs.size()) {
            JOptionPane.showMessageDialog(this, "Select a pending job in the queue to cancel.",
                    "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        PrintJob job = currentJobs.get(row);
        if (!job.isCancellable()) {
            JOptionPane.showMessageDialog(this, "Only PENDING or PAUSED jobs can be cancelled.",
                    "Cannot Cancel", JOptionPane.WARNING_MESSAGE);
            return;
        }
        User user = ctx.currentUser();
        if (!user.canControlQueue() && job.getUserId() != user.getUserId()) {
            JOptionPane.showMessageDialog(this, "You can only cancel your own pending jobs.",
                    "Permission Denied", JOptionPane.ERROR_MESSAGE);
            return;
        }
        int confirm = JOptionPane.showConfirmDialog(this,
                "Cancel print job " + job.getJobCode() + " (" + job.getDocumentName() + ")?",
                "Confirm Job Cancellation", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            try {
                if (ctx.getQueueService().cancelJob(user, job.getJobId())) {
                    ctx.refreshAll();
                } else {
                    JOptionPane.showMessageDialog(this, "Job could not be cancelled (status may have changed).",
                            "Cancel Info", JOptionPane.WARNING_MESSAGE);
                }
            } catch (SQLException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }
}
