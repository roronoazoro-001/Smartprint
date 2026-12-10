package com.smartprint.ui;

import com.smartprint.config.AppConfig;
import com.smartprint.database.DBConnection;
import com.smartprint.database.DBConnection.DatabaseCheckResult;
import com.smartprint.model.User;
import com.smartprint.service.AuthenticationService;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.StatusBadge;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.util.function.Consumer;

/**
 * Modern SmartPrint dark login frame with BCrypt authentication and local storage status.
 */
public class LoginFrame extends JFrame {
    private final AuthenticationService authService;
    private final Consumer<User> onLoginSuccess;

    private final JTextField usernameField = UiUtils.darkTextField("Enter username (e.g., admin or sarah)");
    private final JPasswordField passwordField = UiUtils.darkPasswordField("Enter password");
    private final JLabel errorLabel = new JLabel(" ");
    private final StatusBadge dbBadge = new StatusBadge("CHECKING");
    private final JLabel dbMessageLabel = new JLabel("Checking local storage status...");

    public LoginFrame(AuthenticationService authService, Consumer<User> onLoginSuccess) {
        this.authService = authService;
        this.onLoginSuccess = onLoginSuccess;

        setTitle("SmartPrint — Sign In");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(520, 610);
        setMinimumSize(new Dimension(480, 560));
        setLocationRelativeTo(null);
        getContentPane().setBackground(Theme.BG_APP);
        setLayout(new GridBagLayout());

        buildUi();
        checkDatabaseAsync();
    }

    private void buildUi() {
        RoundedPanel card = new RoundedPanel(new BorderLayout(0, 18), 16, Theme.BG_CARD, Theme.BORDER);
        card.setPreferredSize(new Dimension(430, 515));
        card.setBorder(BorderFactory.createEmptyBorder(28, 30, 26, 30));

        // Header
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));

        JPanel brandRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
        brandRow.setOpaque(false);
        RoundedPanel iconBox = new RoundedPanel(new GridBagLayout(), 10, Theme.ACCENT_BLUE, null);
        iconBox.setPreferredSize(new Dimension(34, 34));
        JLabel bolt = new JLabel("⚡");
        bolt.setForeground(Color.WHITE);
        bolt.setFont(Theme.FONT_BRAND);
        iconBox.add(bolt);

        JLabel brandText = new JLabel("SMARTPRINT");
        brandText.setFont(Theme.FONT_BRAND);
        brandText.setForeground(Theme.ACCENT_BLUE_LIGHT);
        brandRow.add(iconBox);
        brandRow.add(brandText);

        JLabel title = new JLabel("Operations Console Sign In");
        title.setFont(new java.awt.Font("Segoe UI", java.awt.Font.BOLD, 22));
        title.setForeground(Theme.TEXT_PRIMARY);
        title.setBorder(BorderFactory.createEmptyBorder(14, 0, 4, 0));

        JLabel sub = UiUtils.subtitleLabel("FIFO Print Queue & ESP32 Hardware Monitor");

        header.add(brandRow);
        header.add(title);
        header.add(sub);

        // Form
        JPanel form = new JPanel();
        form.setOpaque(false);
        form.setLayout(new BoxLayout(form, BoxLayout.Y_AXIS));

        JLabel userLbl = UiUtils.overlineLabel("Username");
        userLbl.setAlignmentX(LEFT_ALIGNMENT);
        usernameField.setAlignmentX(LEFT_ALIGNMENT);
        usernameField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));

        JLabel passLbl = UiUtils.overlineLabel("Password");
        passLbl.setAlignmentX(LEFT_ALIGNMENT);
        passwordField.setAlignmentX(LEFT_ALIGNMENT);
        passwordField.setMaximumSize(new Dimension(Integer.MAX_VALUE, 40));

        errorLabel.setFont(Theme.FONT_SMALL);
        errorLabel.setForeground(Theme.RED);
        errorLabel.setAlignmentX(LEFT_ALIGNMENT);

        JButton loginBtn = UiUtils.primaryButton("Sign In to SmartPrint");
        loginBtn.setAlignmentX(LEFT_ALIGNMENT);
        loginBtn.setMaximumSize(new Dimension(Integer.MAX_VALUE, 42));
        loginBtn.addActionListener(e -> attemptLogin());
        getRootPane().setDefaultButton(loginBtn);

        JPanel quickDemo = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        quickDemo.setOpaque(false);
        quickDemo.setAlignmentX(LEFT_ALIGNMENT);
        JButton fillAdmin = UiUtils.secondaryButton("Fill Admin");
        fillAdmin.addActionListener(e -> {
            usernameField.setText("admin");
            passwordField.setText("admin123");
        });
        JButton fillEmployee = UiUtils.secondaryButton("Fill Employee (Sarah)");
        fillEmployee.addActionListener(e -> {
            usernameField.setText("sarah");
            passwordField.setText("employee123");
        });
        quickDemo.add(fillAdmin);
        quickDemo.add(fillEmployee);

        form.add(userLbl);
        form.add(Box.createRigidArea(new Dimension(0, 6)));
        form.add(usernameField);
        form.add(Box.createRigidArea(new Dimension(0, 14)));
        form.add(passLbl);
        form.add(Box.createRigidArea(new Dimension(0, 6)));
        form.add(passwordField);
        form.add(Box.createRigidArea(new Dimension(0, 10)));
        form.add(errorLabel);
        form.add(Box.createRigidArea(new Dimension(0, 10)));
        form.add(loginBtn);
        form.add(Box.createRigidArea(new Dimension(0, 12)));
        form.add(quickDemo);

        // Footer DB status strip
        RoundedPanel dbBox = new RoundedPanel(new BorderLayout(8, 6), 10, Theme.BG_INPUT, Theme.BORDER);
        dbBox.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));

        JPanel dbTop = new JPanel(new BorderLayout());
        dbTop.setOpaque(false);
        dbTop.add(UiUtils.overlineLabel("Local JSON Storage"), BorderLayout.WEST);
        dbTop.add(dbBadge, BorderLayout.EAST);

        dbMessageLabel.setFont(Theme.FONT_SMALL);
        dbMessageLabel.setForeground(Theme.TEXT_SECONDARY);

        JButton configDbBtn = UiUtils.secondaryButton("Configure DB");
        configDbBtn.addActionListener(e -> openDbConfigDialog());

        JPanel dbBottom = new JPanel(new BorderLayout(8, 0));
        dbBottom.setOpaque(false);
        dbBottom.add(dbMessageLabel, BorderLayout.CENTER);
        dbBottom.add(configDbBtn, BorderLayout.EAST);

        dbBox.add(dbTop, BorderLayout.NORTH);
        dbBox.add(dbBottom, BorderLayout.CENTER);

        card.add(header, BorderLayout.NORTH);
        card.add(form, BorderLayout.CENTER);
        card.add(dbBox, BorderLayout.SOUTH);

        add(card, new GridBagConstraints());
    }

    private void checkDatabaseAsync() {
        dbBadge.setStatus("PENDING");
        dbBadge.setText("Checking");
        new Thread(() -> {
            DatabaseCheckResult res = DBConnection.testConnection();
            if (res.connected()) {
                try {
                    DBConnection.initializeDatabase();
                } catch (java.io.IOException ex) {
                    res = new DatabaseCheckResult(false, "Local storage error: " + ex.getMessage());
                }
            }
            DatabaseCheckResult finalRes = res;
            SwingUtilities.invokeLater(() -> {
                if (finalRes.connected()) {
                    dbBadge.setStatus("READY");
                    dbBadge.setText("Connected");
                    dbMessageLabel.setText("Local JSON storage ready");
                    errorLabel.setText(" ");
                } else {
                    dbBadge.setStatus("ERROR");
                    dbBadge.setText("Offline");
                    dbMessageLabel.setText("Click 'Configure DB' to enter credentials");
                    errorLabel.setText("<html>" + finalRes.message() + "</html>");
                }
            });
        }, "db-health-check").start();
    }

    private void openDbConfigDialog() {
        JDialog dialog = new JDialog(this, "Local Storage Status", true);
        dialog.setSize(460, 220);
        dialog.setLocationRelativeTo(this);
        dialog.getContentPane().setBackground(Theme.BG_CARD);
        dialog.setLayout(new BorderLayout(12, 12));

        JLabel message = UiUtils.subtitleLabel("<html><b>SmartPrint uses local JSON storage.</b><br>No database server or cloud account is required.<br><br>Data folder:<br>" + com.smartprint.database.LocalStore.getDataDirectory() + "</html>");
        message.setBorder(BorderFactory.createEmptyBorder(18, 18, 18, 18));
        dialog.add(message, BorderLayout.CENTER);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        actions.setOpaque(false);
        JButton close = UiUtils.primaryButton("Close");
        close.addActionListener(e -> dialog.dispose());
        actions.add(close);
        dialog.add(actions, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void attemptLogin() {
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());
        errorLabel.setText(" ");

        try {
            DBConnection.initializeDatabase();
            User user = authService.login(username, password);
            dispose();
            onLoginSuccess.accept(user);
        } catch (IllegalArgumentException | SecurityException ex) {
            errorLabel.setText(ex.getMessage());
        } catch (java.io.IOException ex) {
            errorLabel.setText("<html>Local storage error: " + ex.getMessage() + "</html>");
        } catch (java.sql.SQLException ex) {
            errorLabel.setText("<html>Local storage error: " + ex.getMessage() + "</html>");
        }
    }
}
