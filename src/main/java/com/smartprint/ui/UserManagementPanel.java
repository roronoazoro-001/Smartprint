package com.smartprint.ui;

import com.smartprint.model.User;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin-only User Management panel for provisioning Admin and Employee accounts
 * with BCrypt password hashing and active status control.
 */
public class UserManagementPanel extends JPanel {
    private final AppContext ctx;

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"ID", "USERNAME", "FULL NAME", "EMAIL", "ROLE", "DEPARTMENT", "STATUS"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private List<User> users = new ArrayList<>();

    public UserManagementPanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
    }

    private void buildUi() {
        JPanel topRow = new JPanel(new BorderLayout());
        topRow.setOpaque(false);

        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));
        titleCol.add(UiUtils.overlineLabel("Administration / Access Control"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.pageTitleLabel("User management"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.subtitleLabel("Register employees and administrators with BCrypt hashed credentials."));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        JButton toggleBtn = UiUtils.secondaryButton("Toggle Active");
        toggleBtn.addActionListener(e -> toggleSelectedUserActive());
        JButton registerBtn = UiUtils.primaryButton("+ Register User");
        registerBtn.addActionListener(e -> openRegisterDialog());
        actions.add(toggleBtn);
        actions.add(registerBtn);

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(actions, BorderLayout.EAST);
        add(topRow, BorderLayout.NORTH);

        RoundedPanel tableCard = new RoundedPanel(new BorderLayout(), 14, Theme.BG_CARD, Theme.BORDER);
        tableCard.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));
        UiUtils.styleTable(table);

        table.getColumnModel().getColumn(0).setPreferredWidth(55);
        table.getColumnModel().getColumn(1).setPreferredWidth(130);
        table.getColumnModel().getColumn(2).setPreferredWidth(180);
        table.getColumnModel().getColumn(3).setPreferredWidth(210);
        table.getColumnModel().getColumn(4).setPreferredWidth(110);
        table.getColumnModel().getColumn(5).setPreferredWidth(140);
        table.getColumnModel().getColumn(6).setPreferredWidth(110);

        table.getColumnModel().getColumn(0).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.TEXT_MUTED));
        table.getColumnModel().getColumn(1).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.ACCENT_BLUE_LIGHT));
        table.getColumnModel().getColumn(2).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.TEXT_PRIMARY));
        table.getColumnModel().getColumn(3).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_SMALL, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(4).setCellRenderer(UiUtils.statusCellRenderer());
        table.getColumnModel().getColumn(5).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(6).setCellRenderer(UiUtils.statusCellRenderer());

        tableCard.add(UiUtils.wrapTableScroll(table), BorderLayout.CENTER);
        add(tableCard, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            users = ctx.getAuthService().listAllUsers();
            tableModel.setRowCount(0);
            for (User u : users) {
                tableModel.addRow(new Object[]{
                        u.getUserId(),
                        u.getUsername(),
                        u.getFullName(),
                        u.getEmail(),
                        u.getRole() == User.Role.ADMIN ? "ACTIVE" : "PENDING",
                        u.getDepartment(),
                        u.isActive() ? "READY" : "UNAVAILABLE"
                });
            }
        } catch (SQLException ignored) {
        }
    }

    private void toggleSelectedUserActive() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= users.size()) return;
        User target = users.get(row);
        if (target.getUserId() == ctx.currentUser().getUserId()) {
            JOptionPane.showMessageDialog(this, "You cannot deactivate your own active session.",
                    "Blocked", JOptionPane.WARNING_MESSAGE);
            return;
        }
        target.setActive(!target.isActive());
        try {
            ctx.getAuthService().updateUserAccount(ctx.currentUser(), target, null);
            refreshData();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void openRegisterDialog() {
        JDialog dialog = new JDialog((java.awt.Frame) null, "Register New User", true);
        dialog.setSize(440, 380);
        dialog.setLocationRelativeTo(this);
        dialog.getContentPane().setBackground(Theme.BG_CARD);
        dialog.setLayout(new BorderLayout(12, 12));

        JPanel grid = new JPanel(new GridLayout(6, 2, 10, 10));
        grid.setOpaque(false);
        grid.setBorder(BorderFactory.createEmptyBorder(16, 18, 8, 18));

        JTextField userTf = UiUtils.darkTextField("jdoe");
        JTextField nameTf = UiUtils.darkTextField("Jane Doe");
        JTextField emailTf = UiUtils.darkTextField("jane@smartprint.local");
        JPasswordField passPf = UiUtils.darkPasswordField("Min 6 characters");
        JComboBox<User.Role> roleCombo = new JComboBox<>(User.Role.values());
        roleCombo.setSelectedItem(User.Role.EMPLOYEE);
        JTextField deptTf = UiUtils.darkTextField("Engineering");

        grid.add(UiUtils.subtitleLabel("Username:"));
        grid.add(userTf);
        grid.add(UiUtils.subtitleLabel("Full Name:"));
        grid.add(nameTf);
        grid.add(UiUtils.subtitleLabel("Email:"));
        grid.add(emailTf);
        grid.add(UiUtils.subtitleLabel("Password:"));
        grid.add(passPf);
        grid.add(UiUtils.subtitleLabel("Role:"));
        grid.add(roleCombo);
        grid.add(UiUtils.subtitleLabel("Department:"));
        grid.add(deptTf);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        actions.setOpaque(false);
        JButton cancel = UiUtils.secondaryButton("Cancel");
        cancel.addActionListener(e -> dialog.dispose());
        JButton create = UiUtils.primaryButton("Create Account");
        create.addActionListener(e -> {
            try {
                ctx.getAuthService().registerUser(
                        ctx.currentUser(),
                        userTf.getText().trim(),
                        nameTf.getText().trim(),
                        emailTf.getText().trim(),
                        new String(passPf.getPassword()),
                        (User.Role) roleCombo.getSelectedItem(),
                        deptTf.getText().trim()
                );
                dialog.dispose();
                refreshData();
                ctx.refreshAll();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dialog, ex.getMessage(), "Registration Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        actions.add(cancel);
        actions.add(create);

        dialog.add(grid, BorderLayout.CENTER);
        dialog.add(actions, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }
}
