package com.smartprint.ui;

import com.smartprint.hardware.HardwareStateListener;
import com.smartprint.model.ActivityLog;
import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;
import com.smartprint.model.User;
import com.smartprint.ui.components.LcdEmulatorPanel;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.StatusBadge;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;

/**
 * Command Center Dashboard matching the SmartPrint screenshots:
 * greeting, live KPIs, FIFO Queue Pipeline, ESP32 Twin (LCD + LEDs + 115200 BAUD stream),
 * and Recent Activity event stream.
 */
public class DashboardPanel extends JPanel implements HardwareStateListener {
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("hh:mm a");

    private final AppContext ctx;

    private final JLabel greetingLabel = UiUtils.pageTitleLabel("Welcome");
    private final JLabel kpiTotal = new JLabel("0");
    private final JLabel kpiPending = new JLabel("0");
    private final JLabel kpiPrinting = new JLabel("0");
    private final JLabel kpiCompleted = new JLabel("0");
    private final JLabel kpiFailed = new JLabel("0");
    private final JLabel kpiUsers = new JLabel("0");
    private final JLabel kpiPrinters = new JLabel("0");
    private final JLabel kpiPrinterLink = new JLabel("READY");

    private final JLabel waitingLabel = new JLabel("0 waiting");
    private final JPanel pipelineListPanel = new JPanel();
    private final LcdEmulatorPanel miniLcd = new LcdEmulatorPanel(false);
    private final JLabel ledReadyDot = createLedRow("READY");
    private final JLabel ledPausedDot = createLedRow("PAUSED");
    private final JLabel ledBusyDot = createLedRow("ERROR / BUSY");
    private final JTextArea miniSerialArea = new JTextArea(4, 30);
    private final JPanel activityListPanel = new JPanel();

    public DashboardPanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));

        buildUi();
        ctx.getEsp32().addListener(this);
    }

    private void buildUi() {
        // Top Header + Quick Actions
        JPanel topRow = new JPanel(new BorderLayout(12, 8));
        topRow.setOpaque(false);

        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));
        titleCol.add(UiUtils.overlineLabel("Print Operations > Command Center"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(greetingLabel);

        JPanel quickActions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        quickActions.setOpaque(false);

        JButton submitBtn = UiUtils.primaryButton("+ Submit Print Job");
        submitBtn.addActionListener(e -> ctx.navigateTo("SUBMIT"));
        JButton processBtn = UiUtils.secondaryButton("Process Next");
        processBtn.addActionListener(e -> {
            try {
                ctx.getQueueService().processNextSingleJobAsync();
            } catch (IllegalStateException ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Queue Paused", JOptionPane.WARNING_MESSAGE);
            }
        });
        quickActions.add(processBtn);
        quickActions.add(submitBtn);

        if (ctx.currentUser() != null && ctx.currentUser().canControlQueue()) {
            JButton pauseBtn = UiUtils.secondaryButton("Pause / Resume");
            pauseBtn.addActionListener(e -> {
                try {
                    ctx.getQueueService().togglePauseQueue(ctx.currentUser(), false);
                    refreshData();
                } catch (SQLException ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                }
            });
            quickActions.add(pauseBtn);
        }

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(quickActions, BorderLayout.EAST);

        // KPI Grid (2 rows x 4 cards)
        JPanel kpiGrid = new JPanel(new GridLayout(2, 4, 12, 12));
        kpiGrid.setOpaque(false);
        kpiGrid.add(buildKpiCard("TOTAL PRINT JOBS", kpiTotal, Theme.TEXT_PRIMARY));
        kpiGrid.add(buildKpiCard("PENDING IN FIFO", kpiPending, Theme.AMBER));
        kpiGrid.add(buildKpiCard("CURRENTLY PRINTING", kpiPrinting, Theme.ACCENT_BLUE_LIGHT));
        kpiGrid.add(buildKpiCard("COMPLETED JOBS", kpiCompleted, Theme.GREEN));
        kpiGrid.add(buildKpiCard("FAILED JOBS", kpiFailed, Theme.RED));
        kpiGrid.add(buildKpiCard("REGISTERED USERS", kpiUsers, Theme.TEXT_PRIMARY));
        kpiGrid.add(buildKpiCard("AVAILABLE PRINTERS", kpiPrinters, Theme.GREEN));
        kpiGrid.add(buildKpiCard("PRINTER STATUS", kpiPrinterLink, Theme.ACCENT_BLUE_LIGHT));

        JPanel northContainer = new JPanel(new BorderLayout(0, 16));
        northContainer.setOpaque(false);
        northContainer.add(topRow, BorderLayout.NORTH);
        northContainer.add(kpiGrid, BorderLayout.CENTER);
        add(northContainer, BorderLayout.NORTH);

        // Main Split: Left = Queue Pipeline, Right = ESP32 Twin + Recent Activity
        JPanel mainSplit = new JPanel(new GridLayout(1, 2, 18, 0));
        mainSplit.setOpaque(false);

        // Left: Queue Pipeline
        RoundedPanel pipelineCard = new RoundedPanel(new BorderLayout(0, 14), 14, Theme.BG_CARD, Theme.BORDER);
        pipelineCard.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        JPanel pipeHeader = new JPanel(new BorderLayout());
        pipeHeader.setOpaque(false);
        JLabel pipeTitle = new JLabel("Queue pipeline");
        pipeTitle.setFont(Theme.FONT_CARD_TITLE);
        pipeTitle.setForeground(Theme.TEXT_PRIMARY);
        JButton viewQueueLink = new JButton("View full queue ->");
        viewQueueLink.setFont(Theme.FONT_BODY_BOLD);
        viewQueueLink.setForeground(Theme.ACCENT_BLUE_LIGHT);
        viewQueueLink.setBorderPainted(false);
        viewQueueLink.setContentAreaFilled(false);
        viewQueueLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        viewQueueLink.addActionListener(e -> ctx.navigateTo("QUEUE"));
        pipeHeader.add(pipeTitle, BorderLayout.WEST);
        pipeHeader.add(viewQueueLink, BorderLayout.EAST);

        JPanel subStrip = new JPanel(new BorderLayout());
        subStrip.setOpaque(false);
        JLabel frontLabel = new JLabel("● FRONT OF QUEUE   Earliest eligible job processes first");
        frontLabel.setFont(Theme.FONT_SMALL);
        frontLabel.setForeground(Theme.GREEN);
        waitingLabel.setFont(Theme.FONT_SMALL);
        waitingLabel.setForeground(Theme.TEXT_SECONDARY);
        subStrip.add(frontLabel, BorderLayout.WEST);
        subStrip.add(waitingLabel, BorderLayout.EAST);

        pipelineListPanel.setOpaque(false);
        pipelineListPanel.setLayout(new BoxLayout(pipelineListPanel, BoxLayout.Y_AXIS));
        JScrollPane pipeScroll = new JScrollPane(pipelineListPanel);
        pipeScroll.setBorder(BorderFactory.createEmptyBorder());
        pipeScroll.getViewport().setBackground(Theme.BG_CARD);
        pipeScroll.setOpaque(false);

        JPanel pipeNorth = new JPanel();
        pipeNorth.setOpaque(false);
        pipeNorth.setLayout(new BoxLayout(pipeNorth, BoxLayout.Y_AXIS));
        pipeNorth.add(pipeHeader);
        pipeNorth.add(Box.createRigidArea(new Dimension(0, 10)));
        pipeNorth.add(subStrip);

        pipelineCard.add(pipeNorth, BorderLayout.NORTH);
        pipelineCard.add(pipeScroll, BorderLayout.CENTER);

        // Right column: ESP32 Twin (top) + Recent Activity (bottom)
        JPanel rightCol = new JPanel(new GridLayout(2, 1, 0, 16));
        rightCol.setOpaque(false);

        RoundedPanel twinCard = new RoundedPanel(new BorderLayout(0, 12), 14, Theme.BG_CARD, Theme.BORDER);
        twinCard.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        JPanel twinHeader = new JPanel(new BorderLayout());
        twinHeader.setOpaque(false);
        JLabel twinTitle = new JLabel("ESP32 twin");
        twinTitle.setFont(Theme.FONT_CARD_TITLE);
        twinTitle.setForeground(Theme.TEXT_PRIMARY);
        JButton openHwLink = new JButton("Open ->");
        openHwLink.setFont(Theme.FONT_BODY_BOLD);
        openHwLink.setForeground(Theme.ACCENT_BLUE_LIGHT);
        openHwLink.setBorderPainted(false);
        openHwLink.setContentAreaFilled(false);
        openHwLink.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        openHwLink.addActionListener(e -> ctx.navigateTo("HARDWARE"));
        twinHeader.add(twinTitle, BorderLayout.WEST);
        twinHeader.add(openHwLink, BorderLayout.EAST);

        JPanel lcdAndLeds = new JPanel(new BorderLayout(14, 0));
        lcdAndLeds.setOpaque(false);
        lcdAndLeds.add(miniLcd, BorderLayout.CENTER);

        JPanel ledCol = new JPanel(new GridLayout(3, 1, 0, 6));
        ledCol.setOpaque(false);
        ledCol.add(ledReadyDot);
        ledCol.add(ledPausedDot);
        ledCol.add(ledBusyDot);
        lcdAndLeds.add(ledCol, BorderLayout.EAST);

        JPanel serialHeader = new JPanel(new BorderLayout());
        serialHeader.setOpaque(false);
        serialHeader.add(UiUtils.overlineLabel(">_ SERIAL STREAM"), BorderLayout.WEST);
        JLabel baudLbl = UiUtils.overlineLabel("115200 BAUD");
        baudLbl.setForeground(Theme.ACCENT_BLUE_LIGHT);
        serialHeader.add(baudLbl, BorderLayout.EAST);

        miniSerialArea.setEditable(false);
        miniSerialArea.setBackground(Theme.BG_INPUT);
        miniSerialArea.setForeground(Theme.TEXT_SECONDARY);
        miniSerialArea.setFont(Theme.FONT_MONO.deriveFont(11f));
        miniSerialArea.setBorder(BorderFactory.createEmptyBorder(6, 8, 6, 8));
        JScrollPane serialScroll = new JScrollPane(miniSerialArea);
        serialScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER, 1, true));

        JPanel twinBottom = new JPanel(new BorderLayout(0, 6));
        twinBottom.setOpaque(false);
        twinBottom.add(serialHeader, BorderLayout.NORTH);
        twinBottom.add(serialScroll, BorderLayout.CENTER);

        twinCard.add(twinHeader, BorderLayout.NORTH);
        twinCard.add(lcdAndLeds, BorderLayout.CENTER);
        twinCard.add(twinBottom, BorderLayout.SOUTH);

        // Recent Activity card
        RoundedPanel activityCard = new RoundedPanel(new BorderLayout(0, 10), 14, Theme.BG_CARD, Theme.BORDER);
        activityCard.setBorder(BorderFactory.createEmptyBorder(18, 20, 18, 20));

        JPanel actTop = new JPanel();
        actTop.setOpaque(false);
        actTop.setLayout(new BoxLayout(actTop, BoxLayout.Y_AXIS));
        actTop.add(UiUtils.overlineLabel("Event Stream"));
        actTop.add(Box.createRigidArea(new Dimension(0, 4)));
        JLabel actTitle = new JLabel("Recent activity");
        actTitle.setFont(Theme.FONT_CARD_TITLE);
        actTitle.setForeground(Theme.TEXT_PRIMARY);
        actTop.add(actTitle);

        activityListPanel.setOpaque(false);
        activityListPanel.setLayout(new BoxLayout(activityListPanel, BoxLayout.Y_AXIS));
        JScrollPane actScroll = new JScrollPane(activityListPanel);
        actScroll.setBorder(BorderFactory.createEmptyBorder());
        actScroll.getViewport().setBackground(Theme.BG_CARD);
        actScroll.setOpaque(false);

        activityCard.add(actTop, BorderLayout.NORTH);
        activityCard.add(actScroll, BorderLayout.CENTER);

        rightCol.add(twinCard);
        rightCol.add(activityCard);

        mainSplit.add(pipelineCard);
        mainSplit.add(rightCol);
        add(mainSplit, BorderLayout.CENTER);
    }

    private RoundedPanel buildKpiCard(String label, JLabel valueLabel, Color accent) {
        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 6), 12, Theme.BG_CARD, Theme.BORDER);
        card.setBorder(BorderFactory.createEmptyBorder(12, 16, 12, 16));
        card.add(UiUtils.overlineLabel(label), BorderLayout.NORTH);
        valueLabel.setFont(new java.awt.Font("Segoe UI", java.awt.Font.BOLD, 22));
        valueLabel.setForeground(accent);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    private JLabel createLedRow(String label) {
        JLabel lbl = new JLabel("● " + label);
        lbl.setFont(Theme.FONT_OVERLINE);
        lbl.setForeground(Theme.TEXT_MUTED);
        return lbl;
    }

    public void refreshData() {
        User user = ctx.currentUser();
        String firstName = user != null && user.getFullName() != null
                ? user.getFullName().split("\\s+")[0]
                : "Operator";
        greetingLabel.setText(getTimeGreeting() + ", " + firstName);

        try {
            Map<PrintJob.JobStatus, Integer> counts = ctx.getPrintJobDAO().getJobCountsByStatus();
            int total = counts.values().stream().mapToInt(Integer::intValue).sum();
            int pending = counts.getOrDefault(PrintJob.JobStatus.PENDING, 0);
            int printing = counts.getOrDefault(PrintJob.JobStatus.PRINTING, 0);
            int completed = counts.getOrDefault(PrintJob.JobStatus.COMPLETED, 0);
            int failed = counts.getOrDefault(PrintJob.JobStatus.FAILED, 0);
            int usersCount = ctx.getUserDAO().countUsers();

            List<Printer> printers = ctx.getPrinterDAO().findAll();
            long availableCount = printers.stream().filter(Printer::isAvailableForPrinting).count();
            String defaultStatus = printers.stream().filter(Printer::isDefault)
                    .map(p -> p.getStatus().name())
                    .findFirst()
                    .orElse("NONE");

            List<PrintJob> activeJobs = ctx.getQueueService().getActiveQueueRecords();
            List<ActivityLog> logs = ctx.getActivityLogDAO().findRecent(10);

            kpiTotal.setText(String.valueOf(total));
            kpiPending.setText(String.valueOf(pending));
            kpiPrinting.setText(String.valueOf(printing));
            kpiCompleted.setText(String.valueOf(completed));
            kpiFailed.setText(String.valueOf(failed));
            kpiUsers.setText(String.valueOf(usersCount));
            kpiPrinters.setText(availableCount + " / " + printers.size());
            kpiPrinterLink.setText(defaultStatus);

            waitingLabel.setText(pending + " waiting");
            rebuildPipeline(activeJobs);
            rebuildActivity(logs);
            refreshSerialText();
        } catch (SQLException ignored) {
        }
    }

    private void rebuildPipeline(List<PrintJob> jobs) {
        pipelineListPanel.removeAll();
        if (jobs.isEmpty()) {
            JLabel empty = UiUtils.subtitleLabel("FIFO queue is currently empty. Submit a PDF to begin.");
            empty.setBorder(BorderFactory.createEmptyBorder(24, 6, 24, 6));
            pipelineListPanel.add(empty);
        } else {
            int idx = 1;
            for (PrintJob job : jobs) {
                boolean isPrinting = job.getStatus() == PrintJob.JobStatus.PRINTING;
                RoundedPanel row = new RoundedPanel(new BorderLayout(12, 0), 12,
                        isPrinting ? new Color(0x0D, 0x22, 0x35) : Theme.BG_CARD_ALT,
                        isPrinting ? Theme.GREEN : Theme.BORDER);
                row.setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));
                row.setMaximumSize(new Dimension(Integer.MAX_VALUE, 68));

                JLabel orderLbl = new JLabel(String.format("%02d", idx++));
                orderLbl.setFont(Theme.FONT_BODY_BOLD);
                orderLbl.setForeground(isPrinting ? Theme.GREEN : Theme.TEXT_MUTED);

                JPanel info = new JPanel();
                info.setOpaque(false);
                info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
                JLabel docLbl = new JLabel(job.getDocumentName());
                docLbl.setFont(Theme.FONT_BODY_BOLD);
                docLbl.setForeground(Theme.TEXT_PRIMARY);
                JLabel metaLbl = new JLabel(job.getOwnerName() + " • " + job.getPageCount()
                        + " pages • " + job.getCopies() + "x • " + job.getPaperSize());
                metaLbl.setFont(Theme.FONT_SMALL);
                metaLbl.setForeground(Theme.TEXT_SECONDARY);
                info.add(docLbl);
                info.add(metaLbl);

                StatusBadge badge = new StatusBadge(job.getStatus().name());

                JPanel leftWrap = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
                leftWrap.setOpaque(false);
                leftWrap.add(orderLbl);
                leftWrap.add(info);

                row.add(leftWrap, BorderLayout.CENTER);
                row.add(badge, BorderLayout.EAST);

                pipelineListPanel.add(row);
                pipelineListPanel.add(Box.createRigidArea(new Dimension(0, 8)));
            }
        }
        pipelineListPanel.revalidate();
        pipelineListPanel.repaint();
    }

    private void rebuildActivity(List<ActivityLog> logs) {
        activityListPanel.removeAll();
        if (logs.isEmpty()) {
            activityListPanel.add(UiUtils.subtitleLabel("No activity recorded yet."));
        } else {
            for (ActivityLog log : logs) {
                JPanel item = new JPanel(new BorderLayout(8, 2));
                item.setOpaque(false);
                item.setBorder(BorderFactory.createEmptyBorder(5, 2, 5, 2));
                item.setMaximumSize(new Dimension(Integer.MAX_VALUE, 46));

                JLabel msg = new JLabel("●  " + log.getMessage());
                msg.setFont(Theme.FONT_BODY);
                msg.setForeground(Theme.TEXT_PRIMARY);

                String ts = log.getCreatedAt() != null ? TIME_FMT.format(log.getCreatedAt()) : "";
                JLabel meta = new JLabel("    " + ts + "  •  " + log.getSource().name());
                meta.setFont(Theme.FONT_SMALL);
                meta.setForeground(Theme.TEXT_MUTED);

                item.add(msg, BorderLayout.NORTH);
                item.add(meta, BorderLayout.SOUTH);
                activityListPanel.add(item);
            }
        }
        activityListPanel.revalidate();
        activityListPanel.repaint();
    }

    private void refreshSerialText() {
        List<String> pkts = ctx.getEsp32().getRecentPackets();
        int start = Math.max(0, pkts.size() - 4);
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < pkts.size(); i++) {
            sb.append(pkts.get(i)).append("\n");
        }
        miniSerialArea.setText(sb.toString().trim());
    }

    private String getTimeGreeting() {
        int hour = LocalTime.now().getHour();
        if (hour < 12) return "Good morning";
        if (hour < 17) return "Good afternoon";
        return "Good evening";
    }

    @Override
    public void onHardwareStateChanged(HardwareSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> {
            miniLcd.updateLines(snapshot.lcdLine1(), snapshot.lcdLine2());
            ledReadyDot.setForeground(snapshot.greenReadyLed() ? Theme.GREEN : Theme.TEXT_MUTED);
            ledPausedDot.setForeground(snapshot.amberPausedLed() ? Theme.AMBER : Theme.TEXT_MUTED);
            ledBusyDot.setForeground(snapshot.redBusyErrorLed() ? Theme.RED : Theme.TEXT_MUTED);
        });
    }

    @Override
    public void onSerialPacket(String direction, String jsonLine) {
        SwingUtilities.invokeLater(this::refreshSerialText);
    }

    @Override
    public void onHardwareButtonTriggered(String buttonAction) {
    }
}
