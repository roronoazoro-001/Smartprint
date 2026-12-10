package com.smartprint.ui;

import com.smartprint.config.AppConfig;
import com.smartprint.database.DBConnection;
import com.smartprint.database.DBConnection.DatabaseCheckResult;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.SpinnerNumberModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;

/**
 * Application Settings & Diagnostics screen (persisted in local JSON storage).
 */
public class SettingsPanel extends JPanel {
    private final AppContext ctx;

    private final JCheckBox simModeCheck = new JCheckBox("Enable Printer Simulation Mode (when no physical USB printer is attached)");
    private final JCheckBox autoProcessCheck = new JCheckBox("Automatically dispatch next FIFO job when queue worker is idle");
    private final JCheckBox autoReconnectCheck = new JCheckBox("Auto-reconnect ESP32 serial port if unplugged/replugged");
    private final JSpinner maxCopiesSpinner = new JSpinner(new SpinnerNumberModel(100, 1, 500, 1));
    private final JSpinner dupGuardSpinner = new JSpinner(new SpinnerNumberModel(120, 0, 3600, 10));
    private final JLabel dbDiagLabel = UiUtils.subtitleLabel("Local JSON storage: data/");

    public SettingsPanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 18));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
    }

    private void buildUi() {
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(UiUtils.overlineLabel("Infrastructure / Configuration"));
        header.add(Box.createRigidArea(new Dimension(0, 4)));
        header.add(UiUtils.pageTitleLabel("Settings"));
        header.add(Box.createRigidArea(new Dimension(0, 4)));
        header.add(UiUtils.subtitleLabel("Runtime spooler behavior, hardware bridge preferences, and local storage diagnostics."));
        add(header, BorderLayout.NORTH);

        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 18), 14, Theme.BG_CARD, Theme.BORDER);
        card.setBorder(BorderFactory.createEmptyBorder(24, 26, 24, 26));

        JPanel form = new JPanel(new GridLayout(6, 1, 0, 14));
        form.setOpaque(false);

        styleCheck(simModeCheck);
        styleCheck(autoProcessCheck);
        styleCheck(autoReconnectCheck);

        JPanel copiesRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        copiesRow.setOpaque(false);
        copiesRow.add(UiUtils.subtitleLabel("Maximum Copies per Print Job:"));
        copiesRow.add(maxCopiesSpinner);

        JPanel dupRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        dupRow.setOpaque(false);
        dupRow.add(UiUtils.subtitleLabel("Duplicate File Submission Guard Window (seconds):"));
        dupRow.add(dupGuardSpinner);

        JPanel dbRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 12, 0));
        dbRow.setOpaque(false);
        dbDiagLabel.setText("Local JSON storage: " + com.smartprint.database.LocalStore.getDataDirectory()
                + " | Uploads: " + AppConfig.getUploadsDirectory());
        JButton testDbBtn = UiUtils.secondaryButton("Test Local Storage");
        testDbBtn.addActionListener(e -> {
            DatabaseCheckResult res = DBConnection.testConnection();
            JOptionPane.showMessageDialog(this, res.message(),
                    res.connected() ? "Storage Healthy" : "Storage Error",
                    res.connected() ? JOptionPane.INFORMATION_MESSAGE : JOptionPane.ERROR_MESSAGE);
        });
        dbRow.add(dbDiagLabel);
        dbRow.add(testDbBtn);

        form.add(simModeCheck);
        form.add(autoProcessCheck);
        form.add(autoReconnectCheck);
        form.add(copiesRow);
        form.add(dupRow);
        form.add(dbRow);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        footer.setOpaque(false);
        boolean isAdmin = ctx.currentUser() != null && ctx.currentUser().canManagePrinters();
        JButton saveBtn = UiUtils.primaryButton("Save Settings");
        saveBtn.setEnabled(isAdmin);
        saveBtn.addActionListener(e -> saveSettings());
        if (!isAdmin) {
            saveBtn.setToolTipText("Only Administrators can modify system settings.");
        }
        footer.add(saveBtn);

        card.add(form, BorderLayout.NORTH);
        card.add(footer, BorderLayout.SOUTH);
        add(card, BorderLayout.CENTER);
    }

    private void styleCheck(JCheckBox cb) {
        cb.setOpaque(false);
        cb.setFont(Theme.FONT_BODY);
        cb.setForeground(Theme.TEXT_PRIMARY);
    }

    public void refreshData() {
        simModeCheck.setSelected(ctx.getSettingsDAO().getBoolean("simulation_mode", true));
        autoProcessCheck.setSelected(ctx.getSettingsDAO().getBoolean("auto_process_queue", true));
        autoReconnectCheck.setSelected(ctx.getSettingsDAO().getBoolean("esp32_auto_reconnect", true));
        maxCopiesSpinner.setValue(ctx.getSettingsDAO().getInt("max_copies", 100));
        dupGuardSpinner.setValue(ctx.getSettingsDAO().getInt("duplicate_guard_seconds", 120));
    }

    private void saveSettings() {
        if (ctx.currentUser() == null || !ctx.currentUser().canManagePrinters()) {
            JOptionPane.showMessageDialog(this, "Only Administrators can modify settings.", "Permission Denied", JOptionPane.ERROR_MESSAGE);
            return;
        }
        try {
            ctx.getSettingsDAO().setValue("simulation_mode", Boolean.toString(simModeCheck.isSelected()));
            ctx.getSettingsDAO().setValue("auto_process_queue", Boolean.toString(autoProcessCheck.isSelected()));
            ctx.getSettingsDAO().setValue("esp32_auto_reconnect", Boolean.toString(autoReconnectCheck.isSelected()));
            ctx.getSettingsDAO().setValue("max_copies", String.valueOf(maxCopiesSpinner.getValue()));
            ctx.getSettingsDAO().setValue("duplicate_guard_seconds", String.valueOf(dupGuardSpinner.getValue()));
            ctx.getEsp32().setAutoReconnect(autoReconnectCheck.isSelected());

            JOptionPane.showMessageDialog(this, "Settings persisted to local JSON storage.",
                    "Settings Saved", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Save Error", JOptionPane.ERROR_MESSAGE);
        }
    }
}
