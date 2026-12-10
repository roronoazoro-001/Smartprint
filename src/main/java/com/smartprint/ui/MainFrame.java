package com.smartprint.ui;

import com.smartprint.config.AppConfig;
import com.smartprint.hardware.HardwareStateListener;
import com.smartprint.model.User;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.StatusBadge;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.Timer;
import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagLayout;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Primary SmartPrint Desktop Window featuring the dark sidebar navigation,
 * top operations breadcrumb & live ESP32/role pills, auto-refresh timer, and all 9 workspace views.
 */
public class MainFrame extends JFrame implements HardwareStateListener {
    private final AppContext ctx;
    private final Runnable onLogoutCallback;

    private final CardLayout cardLayout = new CardLayout();
    private final JPanel contentHost = new JPanel(cardLayout);
    private final Map<String, NavButton> navButtons = new LinkedHashMap<>();

    private final JLabel breadcrumbLabel = UiUtils.overlineLabel("Print Operations > Command Center");
    private final JLabel topTitleLabel = new JLabel("Command Center");
    private final StatusBadge esp32TopBadge = new StatusBadge("ESP32 SIMULATION");
    private final StatusBadge roleTopBadge = new StatusBadge("Employee");
    private final JLabel avatarInitialsLabel = new JLabel("U", SwingConstants.CENTER);
    private final JLabel sidebarHealthLabel = new JLabel("●  ALL SYSTEMS NOMINAL");
    private final JLabel queueCountBadge = new JLabel("0");

    private final DashboardPanel dashboardPanel;
    private final SubmitJobPanel submitJobPanel;
    private final QueuePanel queuePanel;
    private final HistoryPanel historyPanel;
    private final PrinterPanel printerPanel;
    private final HardwarePanel hardwarePanel;
    private final ReportsPanel reportsPanel;
    private final UserManagementPanel userManagementPanel;
    private final SettingsPanel settingsPanel;

    private Timer refreshTimer;
    private String activePageKey = "DASHBOARD";

    public MainFrame(AppContext ctx, Runnable onLogoutCallback) {
        this.ctx = ctx;
        this.onLogoutCallback = onLogoutCallback;

        setTitle("SmartPrint — Smart Office Print Queue Manager");
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setSize(1340, 840);
        setMinimumSize(new Dimension(1120, 700));
        setLocationRelativeTo(null);
        getContentPane().setBackground(Theme.BG_APP);
        setLayout(new BorderLayout());

        this.dashboardPanel = new DashboardPanel(ctx);
        this.submitJobPanel = new SubmitJobPanel(ctx);
        this.queuePanel = new QueuePanel(ctx);
        this.historyPanel = new HistoryPanel(ctx);
        this.printerPanel = new PrinterPanel(ctx);
        this.hardwarePanel = new HardwarePanel(ctx);
        this.reportsPanel = new ReportsPanel(ctx);
        this.userManagementPanel = new UserManagementPanel(ctx);
        this.settingsPanel = new SettingsPanel(ctx);

        ctx.setNavigator(this::navigateTo);
        ctx.setRefreshTrigger(this::refreshAllViews);
        ctx.getQueueService().addQueueChangeListener(() -> SwingUtilities.invokeLater(this::refreshAllViews));
        ctx.getEsp32().addListener(this);

        buildUi();
        startAutoRefresh();
        navigateTo("DASHBOARD");
        refreshAllViews();

        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                cleanupAndExit();
            }
        });
    }

    private void buildUi() {
        // Sidebar
        JPanel sidebar = new JPanel(new BorderLayout());
        sidebar.setPreferredSize(new Dimension(245, 0));
        sidebar.setBackground(Theme.BG_SIDEBAR);
        sidebar.setBorder(BorderFactory.createMatteBorder(0, 0, 0, 1, Theme.BORDER));

        // Brand Header
        JPanel brandPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 18));
        brandPanel.setOpaque(false);
        brandPanel.setBorder(BorderFactory.createEmptyBorder(4, 10, 8, 10));

        RoundedPanel logoBox = new RoundedPanel(new GridBagLayout(), 10, Theme.ACCENT_BLUE, null);
        logoBox.setPreferredSize(new Dimension(32, 32));
        JLabel bolt = new JLabel("⚡");
        bolt.setForeground(Color.WHITE);
        bolt.setFont(Theme.FONT_BRAND);
        logoBox.add(bolt);

        JLabel brandName = new JLabel("SMARTPRINT");
        brandName.setFont(Theme.FONT_BRAND);
        brandName.setForeground(Theme.ACCENT_BLUE_LIGHT);
        brandPanel.add(logoBox);
        brandPanel.add(brandName);

        // Nav Menu
        JPanel navList = new JPanel();
        navList.setOpaque(false);
        navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
        navList.setBorder(BorderFactory.createEmptyBorder(6, 14, 12, 14));

        JLabel opsLabel = UiUtils.overlineLabel("Operations Console");
        opsLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));
        opsLabel.setAlignmentX(LEFT_ALIGNMENT);
        navList.add(opsLabel);

        addNav(navList, "DASHBOARD", "⊞  Command Center", null);
        addNav(navList, "SUBMIT", "+  Submit Print Job", null);
        addNav(navList, "QUEUE", "☰  FIFO Queue", queueCountBadge);
        addNav(navList, "HISTORY", "◫  Print History", null);
        addNav(navList, "REPORTS", "◔  Reports", null);

        navList.add(Box.createRigidArea(new Dimension(0, 14)));
        JLabel infraLabel = UiUtils.overlineLabel("Infrastructure");
        infraLabel.setBorder(BorderFactory.createEmptyBorder(4, 8, 8, 8));
        infraLabel.setAlignmentX(LEFT_ALIGNMENT);
        navList.add(infraLabel);

        addNav(navList, "PRINTERS", "🖨  Printers", null);
        addNav(navList, "HARDWARE", "⏣  ESP32 Hardware", null);

        User current = ctx.currentUser();
        if (current != null && current.canManageUsers()) {
            addNav(navList, "USERS", "👥  User Management", null);
        }
        addNav(navList, "SETTINGS", "⚙  Settings", null);

        // Sidebar Footer
        JPanel sideFooter = new JPanel();
        sideFooter.setOpaque(false);
        sideFooter.setLayout(new BoxLayout(sideFooter, BoxLayout.Y_AXIS));
        sideFooter.setBorder(BorderFactory.createEmptyBorder(12, 16, 18, 16));

        JButton hubBtn = UiUtils.secondaryButton(">_  Java & ESP32 Hub   >");
        hubBtn.setAlignmentX(LEFT_ALIGNMENT);
        hubBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 38));
        hubBtn.addActionListener(e -> showArchitectureHubDialog());

        sidebarHealthLabel.setFont(Theme.FONT_OVERLINE);
        sidebarHealthLabel.setForeground(Theme.GREEN);
        sidebarHealthLabel.setBorder(BorderFactory.createEmptyBorder(12, 4, 10, 4));
        sidebarHealthLabel.setAlignmentX(LEFT_ALIGNMENT);

        JButton signOutBtn = new JButton("↪  Sign out");
        signOutBtn.setFont(Theme.FONT_BODY);
        signOutBtn.setForeground(Theme.TEXT_SECONDARY);
        signOutBtn.setBackground(Theme.BG_SIDEBAR);
        signOutBtn.setBorderPainted(false);
        signOutBtn.setContentAreaFilled(false);
        signOutBtn.setHorizontalAlignment(SwingConstants.LEFT);
        signOutBtn.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        signOutBtn.setAlignmentX(LEFT_ALIGNMENT);
        signOutBtn.addActionListener(e -> performLogout());

        sideFooter.add(hubBtn);
        sideFooter.add(sidebarHealthLabel);
        sideFooter.add(signOutBtn);

        sidebar.add(brandPanel, BorderLayout.NORTH);
        sidebar.add(navList, BorderLayout.CENTER);
        sidebar.add(sideFooter, BorderLayout.SOUTH);

        // Top Bar
        JPanel topBar = new JPanel(new BorderLayout());
        topBar.setPreferredSize(new Dimension(0, 62));
        topBar.setBackground(Theme.BG_TOPBAR);
        topBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.BORDER),
                BorderFactory.createEmptyBorder(10, 26, 10, 26)
        ));

        JPanel topLeft = new JPanel();
        topLeft.setOpaque(false);
        topLeft.setLayout(new BoxLayout(topLeft, BoxLayout.Y_AXIS));
        topTitleLabel.setFont(Theme.FONT_CARD_TITLE);
        topTitleLabel.setForeground(Theme.TEXT_PRIMARY);
        topLeft.add(breadcrumbLabel);
        topLeft.add(topTitleLabel);

        JPanel topRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 2));
        topRight.setOpaque(false);

        esp32TopBadge.setText("● ESP32 SIMULATION");
        JButton refreshBtn = UiUtils.secondaryButton("⟳");
        refreshBtn.setToolTipText("Refresh data now");
        refreshBtn.addActionListener(e -> refreshAllViews());

        if (current != null) {
            roleTopBadge.setStatus(current.canManageUsers() ? "ACTIVE" : "READY");
            roleTopBadge.setText("● " + current.getRoleDisplayName());
            avatarInitialsLabel.setText(current.getInitials());
        }

        RoundedPanel avatarCircle = new RoundedPanel(new BorderLayout(), 24, Theme.BG_CARD_ALT, Theme.BORDER);
        avatarCircle.setPreferredSize(new Dimension(34, 34));
        avatarInitialsLabel.setFont(Theme.FONT_SMALL);
        avatarInitialsLabel.setForeground(Theme.TEXT_PRIMARY);
        avatarCircle.add(avatarInitialsLabel, BorderLayout.CENTER);

        topRight.add(esp32TopBadge);
        topRight.add(refreshBtn);
        topRight.add(roleTopBadge);
        topRight.add(avatarCircle);

        topBar.add(topLeft, BorderLayout.WEST);
        topBar.add(topRight, BorderLayout.EAST);

        // Content Cards
        contentHost.setBackground(Theme.BG_APP);
        contentHost.add(dashboardPanel, "DASHBOARD");
        contentHost.add(submitJobPanel, "SUBMIT");
        contentHost.add(queuePanel, "QUEUE");
        contentHost.add(historyPanel, "HISTORY");
        contentHost.add(reportsPanel, "REPORTS");
        contentHost.add(printerPanel, "PRINTERS");
        contentHost.add(hardwarePanel, "HARDWARE");
        contentHost.add(userManagementPanel, "USERS");
        contentHost.add(settingsPanel, "SETTINGS");

        JPanel rightWorkspace = new JPanel(new BorderLayout());
        rightWorkspace.setBackground(Theme.BG_APP);
        rightWorkspace.add(topBar, BorderLayout.NORTH);
        rightWorkspace.add(contentHost, BorderLayout.CENTER);

        add(sidebar, BorderLayout.WEST);
        add(rightWorkspace, BorderLayout.CENTER);
    }

    private void addNav(JPanel container, String key, String label, JLabel trailingBadge) {
        NavButton btn = new NavButton(label, trailingBadge, () -> navigateTo(key));
        btn.setAlignmentX(LEFT_ALIGNMENT);
        navButtons.put(key, btn);
        container.add(btn);
        container.add(Box.createRigidArea(new Dimension(0, 4)));
    }

    public void navigateTo(String key) {
        if ("USERS".equals(key) && (ctx.currentUser() == null || !ctx.currentUser().canManageUsers())) {
            JOptionPane.showMessageDialog(this, "Access restricted to Administrators.", "Forbidden", JOptionPane.WARNING_MESSAGE);
            return;
        }
        this.activePageKey = key;
        cardLayout.show(contentHost, key);
        navButtons.forEach((k, btn) -> btn.setActive(k.equals(key)));

        switch (key) {
            case "DASHBOARD" -> {
                breadcrumbLabel.setText("PRINT OPERATIONS > COMMAND CENTER");
                topTitleLabel.setText("Command Center");
                dashboardPanel.refreshData();
            }
            case "SUBMIT" -> {
                breadcrumbLabel.setText("PRINT OPERATIONS > SUBMIT PRINT JOB");
                topTitleLabel.setText("Submit Print Job");
                submitJobPanel.refreshData();
            }
            case "QUEUE" -> {
                breadcrumbLabel.setText("PRINT OPERATIONS > FIFO QUEUE");
                topTitleLabel.setText("FIFO Queue");
                queuePanel.refreshData();
            }
            case "HISTORY" -> {
                breadcrumbLabel.setText("PRINT OPERATIONS > PRINT HISTORY");
                topTitleLabel.setText("Print History");
                historyPanel.refreshData();
            }
            case "REPORTS" -> {
                breadcrumbLabel.setText("PRINT OPERATIONS > REPORTS");
                topTitleLabel.setText("Reports");
                reportsPanel.refreshData();
            }
            case "PRINTERS" -> {
                breadcrumbLabel.setText("INFRASTRUCTURE > PRINTER MANAGEMENT");
                topTitleLabel.setText("Printers");
                printerPanel.refreshData();
            }
            case "HARDWARE" -> {
                breadcrumbLabel.setText("PRINT OPERATIONS > ESP32 HARDWARE");
                topTitleLabel.setText("ESP32 Hardware");
            }
            case "USERS" -> {
                breadcrumbLabel.setText("ADMINISTRATION > USER MANAGEMENT");
                topTitleLabel.setText("User Management");
                userManagementPanel.refreshData();
            }
            case "SETTINGS" -> {
                breadcrumbLabel.setText("INFRASTRUCTURE > SETTINGS");
                topTitleLabel.setText("Settings");
                settingsPanel.refreshData();
            }
        }
    }

    public void refreshAllViews() {
        int qSize = ctx.getQueueService().getFifoQueueSize();
        queueCountBadge.setText(String.valueOf(qSize));

        if (ctx.getQueueService().isQueuePaused()) {
            sidebarHealthLabel.setText("●  QUEUE PAUSED");
            sidebarHealthLabel.setForeground(Theme.AMBER);
        } else {
            sidebarHealthLabel.setText("●  ALL SYSTEMS NOMINAL");
            sidebarHealthLabel.setForeground(Theme.GREEN);
        }

        switch (activePageKey) {
            case "DASHBOARD" -> dashboardPanel.refreshData();
            case "SUBMIT" -> submitJobPanel.refreshData();
            case "QUEUE" -> queuePanel.refreshData();
            case "HISTORY" -> historyPanel.refreshData();
            case "REPORTS" -> reportsPanel.refreshData();
            case "PRINTERS" -> printerPanel.refreshData();
            case "USERS" -> userManagementPanel.refreshData();
            case "SETTINGS" -> settingsPanel.refreshData();
        }
    }

    private void startAutoRefresh() {
        int interval = Math.max(1000, AppConfig.getAutoRefreshMs());
        refreshTimer = new Timer(interval, e -> refreshAllViews());
        refreshTimer.start();
    }

    private void showArchitectureHubDialog() {
        User u = ctx.currentUser();
        String msg = String.format(
                "SmartPrint Operations Hub%n%n"
                        + "Signed in as: %s (%s)%n"
                        + "Permission Scope: %s%n%n"
                        + "FIFO In-Memory Queue Size: %d%n"
                        + "ESP32 Bridge: %s (%d baud)%n%n"
                        + "In-Memory Queue Snapshot:%n%s",
                u != null ? u.getFullName() : "N/A",
                u != null ? u.getRoleDisplayName() : "N/A",
                u != null ? u.getPermissionSummary() : "",
                ctx.getQueueService().getFifoQueueSize(),
                ctx.getEsp32().isPhysicalConnected() ? "Physical COM" : "Firmware Emulator",
                ctx.getEsp32().getSnapshot().baudRate(),
                ctx.getQueueService().displayInMemoryQueue()
        );
        JOptionPane.showMessageDialog(this, msg, "Java & ESP32 Hub", JOptionPane.INFORMATION_MESSAGE);
    }

    private void performLogout() {
        if (refreshTimer != null) {
            refreshTimer.stop();
        }
        ctx.getAuthService().logout();
        dispose();
        onLogoutCallback.run();
    }

    private void cleanupAndExit() {
        if (refreshTimer != null) {
            refreshTimer.stop();
        }
        ctx.getQueueService().shutdown();
        ctx.getEsp32().shutdown();
        dispose();
        System.exit(0);
    }

    @Override
    public void onHardwareStateChanged(HardwareSnapshot snapshot) {
        SwingUtilities.invokeLater(() -> {
            if (snapshot.physicalConnected()) {
                esp32TopBadge.setStatus("CONNECTED");
                esp32TopBadge.setText("● ESP32 " + snapshot.portName());
            } else {
                esp32TopBadge.setStatus("SIMULATION");
                esp32TopBadge.setText("● ESP32 SIMULATION");
            }
        });
    }

    @Override
    public void onSerialPacket(String direction, String jsonLine) {
    }

    @Override
    public void onHardwareButtonTriggered(String buttonAction) {
        SwingUtilities.invokeLater(() -> {
            if ("PAUSE".equalsIgnoreCase(buttonAction)) {
                try {
                    ctx.getQueueService().togglePauseQueue(ctx.currentUser(), true);
                    refreshAllViews();
                } catch (SQLException ex) {
                    JOptionPane.showMessageDialog(this, ex.getMessage(), "ESP32 Pause Error", JOptionPane.ERROR_MESSAGE);
                }
            } else if ("ACK".equalsIgnoreCase(buttonAction)) {
                ctx.getEsp32().acknowledgeAlert();
                refreshAllViews();
            }
        });
    }

    private static class NavButton extends RoundedPanel {
        private final JLabel textLbl;
        private boolean active;

        NavButton(String label, JLabel trailingBadge, Runnable onClick) {
            super(new BorderLayout(), 10, Theme.BG_SIDEBAR, null);
            setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));
            setPreferredSize(new Dimension(215, 40));
            setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
            setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));

            textLbl = new JLabel(label);
            textLbl.setFont(Theme.FONT_BODY);
            textLbl.setForeground(Theme.TEXT_SECONDARY);
            add(textLbl, BorderLayout.CENTER);

            if (trailingBadge != null) {
                trailingBadge.setFont(Theme.FONT_SMALL);
                trailingBadge.setForeground(Theme.ACCENT_BLUE_LIGHT);
                add(trailingBadge, BorderLayout.EAST);
            }

            addMouseListener(new java.awt.event.MouseAdapter() {
                @Override
                public void mouseClicked(java.awt.event.MouseEvent e) {
                    onClick.run();
                }

                @Override
                public void mouseEntered(java.awt.event.MouseEvent e) {
                    if (!active) {
                        setFillColor(Theme.BG_CARD);
                    }
                }

                @Override
                public void mouseExited(java.awt.event.MouseEvent e) {
                    if (!active) {
                        setFillColor(Theme.BG_SIDEBAR);
                    }
                }
            });
        }

        void setActive(boolean active) {
            this.active = active;
            if (active) {
                setFillColor(Theme.NAV_ACTIVE_BG);
                setBorderColor(new Color(0x25, 0x63, 0xEB, 120));
                textLbl.setFont(Theme.FONT_BODY_BOLD);
                textLbl.setForeground(Theme.TEXT_PRIMARY);
            } else {
                setFillColor(Theme.BG_SIDEBAR);
                setBorderColor(null);
                textLbl.setFont(Theme.FONT_BODY);
                textLbl.setForeground(Theme.TEXT_SECONDARY);
            }
        }
    }
}
