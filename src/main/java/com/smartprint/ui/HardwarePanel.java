package com.smartprint.ui;

import com.smartprint.hardware.ESP32Connection.PortDescriptor;
import com.smartprint.hardware.HardwareStateListener;
import com.smartprint.ui.components.LcdEmulatorPanel;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.StatusBadge;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.util.List;

/**
 * ESP32 Hardware Monitoring & Simulation view matching Screenshot 4:
 * 16x2 I2C LCD emulator, READY/PAUSED/BUSY-ERROR LEDs, Button 1/Button 2/Buzzer triggers,
 * COM port selection & connect/disconnect, and live 115200 BAUD JSON-lines serial monitor.
 */
public class HardwarePanel extends JPanel implements HardwareStateListener {
    private final AppContext ctx;

    private final StatusBadge modeBadge = new StatusBadge("SIMULATION");
    private final JLabel lcdLinkLabel = new JLabel("● Simulation / COM not connected");
    private final LcdEmulatorPanel lcdPanel = new LcdEmulatorPanel(true);

    private final LedCard readyCard = new LedCard("READY", "GPIO 18", Theme.GREEN);
    private final LedCard pausedCard = new LedCard("PAUSED", "QUEUE HOLD", Theme.AMBER);
    private final LedCard busyErrorCard = new LedCard("BUSY / ERROR", "GPIO 19", Theme.RED);

    private final JLabel hwPrinterLbl = UiUtils.subtitleLabel("Printer: READY");
    private final JLabel hwJobLbl = UiUtils.subtitleLabel("Current Job: NONE");
    private final JLabel hwQueueLbl = UiUtils.subtitleLabel("Queue Length: 0");
    private final JLabel hwBuzzerLbl = UiUtils.subtitleLabel("Buzzer (GPIO 23): IDLE");

    private final JComboBox<String> portCombo = new JComboBox<>();
    private final JTextArea serialMonitorArea = new JTextArea();

    public HardwarePanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
        ctx.getEsp32().addListener(this);
        refreshPorts();
    }

    private void buildUi() {
        // Header + COM connection bar
        JPanel northWrap = new JPanel(new BorderLayout(0, 12));
        northWrap.setOpaque(false);

        JPanel topRow = new JPanel(new BorderLayout(12, 0));
        topRow.setOpaque(false);
        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));
        titleCol.add(UiUtils.overlineLabel("Print Operations > ESP32 Hardware"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.pageTitleLabel("ESP32 hardware"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.subtitleLabel("Exercise the same pause, resume, and alert packets used by the Java jSerialComm bridge."));

        JPanel badgeWrap = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 8));
        badgeWrap.setOpaque(false);
        badgeWrap.add(modeBadge);

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(badgeWrap, BorderLayout.EAST);

        // COM port toolbar
        RoundedPanel portBar = new RoundedPanel(new BorderLayout(10, 0), 12, Theme.BG_CARD, Theme.BORDER);
        portBar.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));

        JPanel portLeft = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        portLeft.setOpaque(false);
        portLeft.add(UiUtils.overlineLabel("Serial Bridge (jSerialComm)"));
        portCombo.setPreferredSize(new Dimension(240, 34));
        JButton refreshPortsBtn = UiUtils.secondaryButton("Refresh Ports");
        refreshPortsBtn.addActionListener(e -> refreshPorts());
        JButton connectBtn = UiUtils.primaryButton("Connect");
        connectBtn.addActionListener(e -> connectSelectedPort());
        JButton disconnectBtn = UiUtils.secondaryButton("Use Emulator");
        disconnectBtn.addActionListener(e -> ctx.getEsp32().disconnect());

        portLeft.add(portCombo);
        portLeft.add(refreshPortsBtn);
        portLeft.add(connectBtn);
        portLeft.add(disconnectBtn);

        JPanel telemetryRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 14, 4));
        telemetryRow.setOpaque(false);
        telemetryRow.add(hwPrinterLbl);
        telemetryRow.add(hwJobLbl);
        telemetryRow.add(hwQueueLbl);
        telemetryRow.add(hwBuzzerLbl);

        portBar.add(portLeft, BorderLayout.WEST);
        portBar.add(telemetryRow, BorderLayout.EAST);

        northWrap.add(topRow, BorderLayout.NORTH);
        northWrap.add(portBar, BorderLayout.CENTER);
        add(northWrap, BorderLayout.NORTH);

        // Main Split: Left = Device Face, Right = USB Serial Monitor
        JPanel split = new JPanel(new GridLayout(1, 2, 18, 0));
        split.setOpaque(false);

        // Left Card: Device Face
        RoundedPanel deviceCard = new RoundedPanel(new BorderLayout(0, 18), 14, Theme.BG_CARD, Theme.BORDER);
        deviceCard.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        JPanel devHeader = new JPanel(new BorderLayout());
        devHeader.setOpaque(false);
        JPanel devTitles = new JPanel();
        devTitles.setOpaque(false);
        devTitles.setLayout(new BoxLayout(devTitles, BoxLayout.Y_AXIS));
        devTitles.add(UiUtils.overlineLabel("16x2 I2C LCD Emulator"));
        devTitles.add(Box.createRigidArea(new Dimension(0, 4)));
        JLabel devTitle = new JLabel("Device face");
        devTitle.setFont(Theme.FONT_CARD_TITLE);
        devTitle.setForeground(Theme.TEXT_PRIMARY);
        devTitles.add(devTitle);

        lcdLinkLabel.setFont(Theme.FONT_SMALL);
        lcdLinkLabel.setForeground(Theme.AMBER);
        devHeader.add(devTitles, BorderLayout.WEST);
        devHeader.add(lcdLinkLabel, BorderLayout.EAST);

        JPanel centerStack = new JPanel();
        centerStack.setOpaque(false);
        centerStack.setLayout(new BoxLayout(centerStack, BoxLayout.Y_AXIS));
        lcdPanel.setMaximumSize(new Dimension(Integer.MAX_VALUE, 120));

        JPanel ledGrid = new JPanel(new GridLayout(1, 3, 12, 0));
        ledGrid.setOpaque(false);
        ledGrid.setMaximumSize(new Dimension(Integer.MAX_VALUE, 90));
        ledGrid.add(readyCard);
        ledGrid.add(pausedCard);
        ledGrid.add(busyErrorCard);

        centerStack.add(lcdPanel);
        centerStack.add(Box.createRigidArea(new Dimension(0, 18)));
        centerStack.add(ledGrid);

        // Buttons row
        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        btnRow.setOpaque(false);
        JButton btn1 = UiUtils.primaryButton("⏸ Button 1 - pause / resume");
        btn1.addActionListener(e -> ctx.getEsp32().simulateButtonPress("PAUSE"));
        JButton btn2 = UiUtils.secondaryButton("🔔 Button 2 - acknowledge alert");
        btn2.addActionListener(e -> ctx.getEsp32().simulateButtonPress("ACK"));
        JButton buzzerBtn = UiUtils.secondaryButton("🔊 Test buzzer");
        buzzerBtn.addActionListener(e -> ctx.getEsp32().triggerTestBuzzer());
        btnRow.add(btn1);
        btnRow.add(btn2);
        btnRow.add(buzzerBtn);

        deviceCard.add(devHeader, BorderLayout.NORTH);
        deviceCard.add(centerStack, BorderLayout.CENTER);
        deviceCard.add(btnRow, BorderLayout.SOUTH);

        // Right Card: USB Serial Monitor
        RoundedPanel serialCard = new RoundedPanel(new BorderLayout(0, 14), 14, Theme.BG_CARD, Theme.BORDER);
        serialCard.setBorder(BorderFactory.createEmptyBorder(20, 22, 20, 22));

        JPanel serHeader = new JPanel(new BorderLayout());
        serHeader.setOpaque(false);
        JPanel serTitles = new JPanel();
        serTitles.setOpaque(false);
        serTitles.setLayout(new BoxLayout(serTitles, BoxLayout.Y_AXIS));
        serTitles.add(UiUtils.overlineLabel("USB Serial Monitor"));
        serTitles.add(Box.createRigidArea(new Dimension(0, 4)));
        JLabel serTitle = new JLabel("JSON-lines packets");
        serTitle.setFont(Theme.FONT_CARD_TITLE);
        serTitle.setForeground(Theme.TEXT_PRIMARY);
        serTitles.add(serTitle);

        StatusBadge baudBadge = new StatusBadge("115200 BAUD");
        baudBadge.setStatus("PENDING");
        baudBadge.setText("115200 BAUD");

        serHeader.add(serTitles, BorderLayout.WEST);
        serHeader.add(baudBadge, BorderLayout.EAST);

        serialMonitorArea.setEditable(false);
        serialMonitorArea.setBackground(Theme.BG_INPUT);
        serialMonitorArea.setForeground(Theme.TEXT_SECONDARY);
        serialMonitorArea.setFont(Theme.FONT_MONO);
        serialMonitorArea.setLineWrap(true);
        serialMonitorArea.setWrapStyleWord(true);
        serialMonitorArea.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JScrollPane monitorScroll = new JScrollPane(serialMonitorArea);
        monitorScroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER, 1, true));

        JPanel serActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        serActions.setOpaque(false);
        JButton handshakeBtn = UiUtils.primaryButton("Send handshake");
        handshakeBtn.addActionListener(e -> ctx.getEsp32().sendHandshake());
        JButton clearBtn = UiUtils.secondaryButton("Clear");
        clearBtn.addActionListener(e -> serialMonitorArea.setText(""));
        serActions.add(handshakeBtn);
        serActions.add(clearBtn);

        serialCard.add(serHeader, BorderLayout.NORTH);
        serialCard.add(monitorScroll, BorderLayout.CENTER);
        serialCard.add(serActions, BorderLayout.SOUTH);

        split.add(deviceCard);
        split.add(serialCard);
        add(split, BorderLayout.CENTER);

        loadInitialPackets();
    }

    private void loadInitialPackets() {
        StringBuilder sb = new StringBuilder();
        for (String pkt : ctx.getEsp32().getRecentPackets()) {
            sb.append(pkt).append("\n\n");
        }
        serialMonitorArea.setText(sb.toString());
    }

    private void refreshPorts() {
        portCombo.removeAllItems();
        portCombo.addItem("SIMULATION (Firmware Emulator)");
        List<PortDescriptor> ports = ctx.getEsp32().discoverPorts();
        for (PortDescriptor pd : ports) {
            portCombo.addItem(pd.portName() + " — " + pd.description());
        }
    }

    private void connectSelectedPort() {
        String sel = (String) portCombo.getSelectedItem();
        if (sel == null || sel.startsWith("SIMULATION")) {
            ctx.getEsp32().disconnect();
            return;
        }
        String portName = sel.split(" — ")[0].trim();
        boolean ok = ctx.getEsp32().connect(portName, 115200);
        if (!ok) {
            JOptionPane.showMessageDialog(this,
                    "Could not open serial port " + portName + ". Continuing in Firmware Emulator mode.",
                    "Serial Connection Failed", JOptionPane.WARNING_MESSAGE);
        }
    }

    @Override
    public void onHardwareStateChanged(HardwareSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> {
            lcdPanel.updateLines(snapshot.lcdLine1(), snapshot.lcdLine2());
            readyCard.setLit(snapshot.greenReadyLed());
            pausedCard.setLit(snapshot.amberPausedLed());
            busyErrorCard.setLit(snapshot.redBusyErrorLed());

            if (snapshot.physicalConnected()) {
                modeBadge.setStatus("CONNECTED");
                modeBadge.setText("Connected: " + snapshot.portName());
                lcdLinkLabel.setText("● Connected via " + snapshot.portName());
                lcdLinkLabel.setForeground(Theme.GREEN);
            } else {
                modeBadge.setStatus("SIMULATION");
                modeBadge.setText("Firmware emulator");
                lcdLinkLabel.setText("● Simulation / COM not connected");
                lcdLinkLabel.setForeground(Theme.AMBER);
            }

            hwPrinterLbl.setText("Printer: " + snapshot.printerStatus());
            hwJobLbl.setText("Current Job: " + snapshot.currentJobCode());
            hwQueueLbl.setText("Queue: " + snapshot.queueSize());
            hwBuzzerLbl.setText("Buzzer (GPIO 23): " + snapshot.lastBuzzerPattern());
        });
    }

    @Override
    public void onSerialPacket(String direction, String jsonLine) {
        SwingUtilities.invokeLater(() -> {
            serialMonitorArea.append("[" + direction + "] " + jsonLine + "\n\n");
            serialMonitorArea.setCaretPosition(serialMonitorArea.getDocument().getLength());
        });
    }

    @Override
    public void onHardwareButtonTriggered(String buttonAction) {
    }

    private static class LedCard extends RoundedPanel {
        private final JLabel dot = new JLabel("●");
        private final Color activeColor;

        LedCard(String title, String gpio, Color activeColor) {
            super(null, 12, Theme.BG_INPUT, Theme.BORDER);
            this.activeColor = activeColor;
            setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
            setBorder(BorderFactory.createEmptyBorder(12, 14, 12, 14));

            dot.setFont(new java.awt.Font("Segoe UI", java.awt.Font.BOLD, 16));
            dot.setForeground(Theme.TEXT_MUTED);
            JLabel titleLbl = new JLabel(title);
            titleLbl.setFont(Theme.FONT_OVERLINE);
            titleLbl.setForeground(Theme.TEXT_PRIMARY);
            JLabel gpioLbl = new JLabel(gpio);
            gpioLbl.setFont(Theme.FONT_SMALL);
            gpioLbl.setForeground(Theme.TEXT_MUTED);

            add(dot);
            add(Box.createRigidArea(new Dimension(0, 6)));
            add(titleLbl);
            add(gpioLbl);
        }

        void setLit(boolean lit) {
            dot.setForeground(lit ? activeColor : Theme.TEXT_MUTED);
            setBorderColor(lit ? activeColor : Theme.BORDER);
        }
    }
}
