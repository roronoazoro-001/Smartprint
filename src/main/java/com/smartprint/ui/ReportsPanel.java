package com.smartprint.ui;

import com.smartprint.model.PrintJob;
import com.smartprint.service.ReportService.ReportSummary;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.GridLayout;
import java.awt.RenderingHints;
import java.io.File;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

/**
 * Reports & Throughput view matching Screenshot 1:
 * Today completed, This month, Success rate cards, Status Distribution bars, and CSV export.
 */
public class ReportsPanel extends JPanel {
    private final AppContext ctx;

    private final JLabel todayCountLbl = new JLabel("0");
    private final JLabel todayPagesLbl = new JLabel("0 pages");
    private final JLabel monthCountLbl = new JLabel("0");
    private final JLabel monthPagesLbl = new JLabel("0 pages");
    private final JLabel successRateLbl = new JLabel("0%");

    private final StatusBarRow pendingBar = new StatusBarRow("Pending");
    private final StatusBarRow printingBar = new StatusBarRow("Printing");
    private final StatusBarRow completedBar = new StatusBarRow("Completed");
    private final StatusBarRow failedBar = new StatusBarRow("Failed");
    private final StatusBarRow cancelledBar = new StatusBarRow("Cancelled");

    public ReportsPanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
    }

    private void buildUi() {
        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);

        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));
        titleCol.add(UiUtils.overlineLabel("Print Operations > Reports"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.pageTitleLabel("Reports"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.subtitleLabel("A lightweight view of throughput, status health, and page volume."));

        JButton exportBtn = UiUtils.secondaryButton("Export data");
        exportBtn.addActionListener(e -> exportAllCsv());
        JPanel btnWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btnWrap.setOpaque(false);
        btnWrap.add(exportBtn);

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(btnWrap, BorderLayout.EAST);

        // 3 KPI Cards
        JPanel kpiRow = new JPanel(new GridLayout(1, 3, 16, 0));
        kpiRow.setOpaque(false);
        kpiRow.add(makeStatCard("✓", Theme.GREEN, "Today completed", todayCountLbl, todayPagesLbl));
        kpiRow.add(makeStatCard("▮", Theme.ACCENT_BLUE_LIGHT, "This month", monthCountLbl, monthPagesLbl));
        kpiRow.add(makeStatCard("~", Theme.ACCENT_BLUE_LIGHT, "Success rate", successRateLbl, new JLabel("of all finished records")));

        JPanel northWrap = new JPanel(new BorderLayout(0, 18));
        northWrap.setOpaque(false);
        northWrap.add(topRow, BorderLayout.NORTH);
        northWrap.add(kpiRow, BorderLayout.CENTER);
        add(northWrap, BorderLayout.NORTH);

        // Queue Health / Status Distribution Card
        RoundedPanel healthCard = new RoundedPanel(new BorderLayout(0, 18), 14, Theme.BG_CARD, Theme.BORDER);
        healthCard.setBorder(BorderFactory.createEmptyBorder(22, 24, 24, 24));

        JPanel hHeader = new JPanel();
        hHeader.setOpaque(false);
        hHeader.setLayout(new BoxLayout(hHeader, BoxLayout.Y_AXIS));
        hHeader.add(UiUtils.overlineLabel("Status Distribution"));
        hHeader.add(Box.createRigidArea(new Dimension(0, 4)));
        JLabel hTitle = new JLabel("Queue health");
        hTitle.setFont(Theme.FONT_CARD_TITLE);
        hTitle.setForeground(Theme.TEXT_PRIMARY);
        hHeader.add(hTitle);

        JPanel barsPanel = new JPanel(new GridLayout(5, 1, 0, 14));
        barsPanel.setOpaque(false);
        barsPanel.add(pendingBar);
        barsPanel.add(printingBar);
        barsPanel.add(completedBar);
        barsPanel.add(failedBar);
        barsPanel.add(cancelledBar);

        healthCard.add(hHeader, BorderLayout.NORTH);
        healthCard.add(barsPanel, BorderLayout.CENTER);
        add(healthCard, BorderLayout.CENTER);
    }

    private RoundedPanel makeStatCard(String glyph, Color glyphColor, String title, JLabel valueLbl, JLabel subLbl) {
        RoundedPanel card = new RoundedPanel(new FlowLayout(FlowLayout.LEFT, 16, 12), 14, Theme.BG_CARD, Theme.BORDER);
        card.setBorder(BorderFactory.createEmptyBorder(8, 10, 8, 10));

        RoundedPanel iconBox = new RoundedPanel(new BorderLayout(), 10, Theme.BG_CARD_ALT, Theme.BORDER);
        iconBox.setPreferredSize(new Dimension(42, 42));
        JLabel icon = new JLabel(glyph, JLabel.CENTER);
        icon.setFont(Theme.FONT_CARD_TITLE);
        icon.setForeground(glyphColor);
        iconBox.add(icon, BorderLayout.CENTER);

        JPanel textCol = new JPanel();
        textCol.setOpaque(false);
        textCol.setLayout(new BoxLayout(textCol, BoxLayout.Y_AXIS));
        JLabel tLbl = UiUtils.subtitleLabel(title);
        valueLbl.setFont(Theme.FONT_KPI);
        valueLbl.setForeground(Theme.TEXT_PRIMARY);
        subLbl.setFont(Theme.FONT_SMALL);
        subLbl.setForeground(Theme.TEXT_MUTED);
        textCol.add(tLbl);
        textCol.add(valueLbl);
        textCol.add(subLbl);

        card.add(iconBox);
        card.add(textCol);
        return card;
    }

    public void refreshData() {
        try {
            ReportSummary summary = ctx.getReportService().getSummary();
            todayCountLbl.setText(String.valueOf(summary.todayCompleted().jobsCount()));
            todayPagesLbl.setText(summary.todayCompleted().totalPages() + " pages");
            monthCountLbl.setText(String.valueOf(summary.monthCompleted().jobsCount()));
            monthPagesLbl.setText(summary.monthCompleted().totalPages() + " pages");
            successRateLbl.setText(summary.successRatePercent() + "%");

            Map<PrintJob.JobStatus, Integer> c = summary.statusCounts();
            int max = Math.max(1, c.values().stream().mapToInt(Integer::intValue).max().orElse(1));
            pendingBar.setProgress(c.getOrDefault(PrintJob.JobStatus.PENDING, 0), max);
            printingBar.setProgress(c.getOrDefault(PrintJob.JobStatus.PRINTING, 0), max);
            completedBar.setProgress(c.getOrDefault(PrintJob.JobStatus.COMPLETED, 0), max);
            failedBar.setProgress(c.getOrDefault(PrintJob.JobStatus.FAILED, 0), max);
            cancelledBar.setProgress(c.getOrDefault(PrintJob.JobStatus.CANCELLED, 0), max);
        } catch (SQLException ignored) {
        }
    }

    private void exportAllCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("smartprint_report.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                List<PrintJob> allJobs = ctx.getPrintJobDAO().searchHistory(null, null, null, null, null);
                ctx.getReportService().exportToCsv(allJobs, chooser.getSelectedFile());
                JOptionPane.showMessageDialog(this, "Exported " + allJobs.size() + " records to CSV.",
                        "Export Complete", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Export Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private static class StatusBarRow extends JPanel {
        private final JLabel countLbl = new JLabel("0");
        private double ratio = 0;

        StatusBarRow(String labelText) {
            setOpaque(false);
            setLayout(new BorderLayout(16, 0));

            JLabel nameLbl = new JLabel(labelText);
            nameLbl.setFont(Theme.FONT_BODY);
            nameLbl.setForeground(Theme.TEXT_SECONDARY);
            nameLbl.setPreferredSize(new Dimension(110, 22));

            JPanel barCanvas = new JPanel() {
                @Override
                protected void paintComponent(Graphics g) {
                    super.paintComponent(g);
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                    int y = (getHeight() - 8) / 2;
                    g2.setColor(Theme.BG_CARD_ALT);
                    g2.fillRoundRect(0, y, getWidth(), 8, 8, 8);
                    int fillW = (int) Math.round(getWidth() * ratio);
                    if (fillW > 0) {
                        g2.setColor(Theme.ACCENT_BLUE);
                        g2.fillRoundRect(0, y, Math.max(8, fillW), 8, 8, 8);
                    }
                    g2.dispose();
                }
            };
            barCanvas.setOpaque(false);

            countLbl.setFont(Theme.FONT_BODY_BOLD);
            countLbl.setForeground(Theme.TEXT_PRIMARY);
            countLbl.setPreferredSize(new Dimension(40, 22));
            countLbl.setHorizontalAlignment(JLabel.RIGHT);

            add(nameLbl, BorderLayout.WEST);
            add(barCanvas, BorderLayout.CENTER);
            add(countLbl, BorderLayout.EAST);
        }

        void setProgress(int count, int maxCount) {
            countLbl.setText(String.valueOf(count));
            this.ratio = count == 0 ? 0.0 : Math.min(1.0, (double) count / Math.max(1, maxCount));
            repaint();
        }
    }
}
