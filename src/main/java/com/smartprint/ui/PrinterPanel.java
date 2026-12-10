package com.smartprint.ui;

import com.smartprint.model.Printer;
import com.smartprint.model.User;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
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
 * Printer Management view integrating Java PrintServiceLookup OS printer discovery,
 * honest availability inspection, default printer selection, and Admin CRUD.
 */
public class PrinterPanel extends JPanel {
    private final AppContext ctx;

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"PRINTER NAME", "OS SERVICE NAME", "TYPE", "PORT / URI", "LOCATION", "DEFAULT", "STATUS"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private List<Printer> printers = new ArrayList<>();

    public PrinterPanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 16));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
    }

    private void buildUi() {
        JPanel topRow = new JPanel(new BorderLayout(12, 0));
        topRow.setOpaque(false);

        JPanel titleCol = new JPanel();
        titleCol.setOpaque(false);
        titleCol.setLayout(new BoxLayout(titleCol, BoxLayout.Y_AXIS));
        titleCol.add(UiUtils.overlineLabel("Infrastructure / Device Registry"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.pageTitleLabel("Printer management"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.subtitleLabel("Discover OS printers via javax.print.PrintServiceLookup and manage default routing."));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);

        JButton discoverBtn = UiUtils.secondaryButton("Discover OS Printers");
        discoverBtn.addActionListener(e -> discoverSystemPrinters());

        JButton checkBtn = UiUtils.secondaryButton("Check Availability");
        checkBtn.addActionListener(e -> checkSelectedAvailability());

        actions.add(discoverBtn);
        actions.add(checkBtn);

        User current = ctx.currentUser();
        if (current != null && current.canManagePrinters()) {
            JButton defaultBtn = UiUtils.secondaryButton("Set Default");
            defaultBtn.addActionListener(e -> setSelectedAsDefault());
            JButton addBtn = UiUtils.primaryButton("+ Register Printer");
            addBtn.addActionListener(e -> openPrinterDialog(null));
            JButton editBtn = UiUtils.secondaryButton("Edit");
            editBtn.addActionListener(e -> editSelectedPrinter());
            JButton delBtn = UiUtils.dangerButton("Delete");
            delBtn.addActionListener(e -> deleteSelectedPrinter());
            actions.add(defaultBtn);
            actions.add(editBtn);
            actions.add(delBtn);
            actions.add(addBtn);
        }

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(actions, BorderLayout.EAST);
        add(topRow, BorderLayout.NORTH);

        RoundedPanel tableCard = new RoundedPanel(new BorderLayout(), 14, Theme.BG_CARD, Theme.BORDER);
        tableCard.setBorder(BorderFactory.createEmptyBorder(12, 14, 14, 14));

        UiUtils.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(210);
        table.getColumnModel().getColumn(1).setPreferredWidth(210);
        table.getColumnModel().getColumn(2).setPreferredWidth(95);
        table.getColumnModel().getColumn(3).setPreferredWidth(110);
        table.getColumnModel().getColumn(4).setPreferredWidth(150);
        table.getColumnModel().getColumn(5).setPreferredWidth(75);
        table.getColumnModel().getColumn(6).setPreferredWidth(130);

        table.getColumnModel().getColumn(0).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.TEXT_PRIMARY));
        table.getColumnModel().getColumn(1).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_SMALL, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(2).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_SMALL, Theme.ACCENT_BLUE_LIGHT));
        table.getColumnModel().getColumn(3).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_SMALL, Theme.TEXT_MUTED));
        table.getColumnModel().getColumn(4).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(5).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.GREEN));
        table.getColumnModel().getColumn(6).setCellRenderer(UiUtils.statusCellRenderer());

        tableCard.add(UiUtils.wrapTableScroll(table), BorderLayout.CENTER);
        add(tableCard, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            printers = ctx.getPrinterService().listAllPrinters();
            int sel = table.getSelectedRow();
            tableModel.setRowCount(0);
            for (Printer p : printers) {
                tableModel.addRow(new Object[]{
                        p.getPrinterName(),
                        p.getSystemServiceName(),
                        p.getConnectionType().name(),
                        p.getPortOrUri(),
                        p.getLocation(),
                        p.isDefault() ? "DEFAULT" : "-",
                        p.getStatus().name()
                });
            }
            if (sel >= 0 && sel < tableModel.getRowCount()) {
                table.setRowSelectionInterval(sel, sel);
            }
        } catch (SQLException ignored) {
        }
    }

    private void discoverSystemPrinters() {
        try {
            List<Printer> synced = ctx.getPrinterService().discoverAndSyncSystemPrinters();
            refreshData();
            JOptionPane.showMessageDialog(this,
                    "OS printer discovery complete. Total registered printers: " + synced.size()
                            + "\nNote: Printers whose OS drivers omit telemetry report UNKNOWN rather than falsely claiming READY.",
                    "Discovery Complete", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Discovery Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void checkSelectedAvailability() {
        Printer p = getSelectedPrinter();
        if (p == null) {
            JOptionPane.showMessageDialog(this, "Select a printer first.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        Printer.PrinterStatus status = ctx.getPrinterService().checkPrinterStatus(p);
        try {
            ctx.getPrinterDAO().updateStatus(p.getPrinterId(), status);
            ctx.getEsp32().updatePrinterStatus(status.name());
            refreshData();
            JOptionPane.showMessageDialog(this,
                    "Printer: " + p.getPrinterName() + "\nVerified Status: " + status.name(),
                    "Availability Check", JOptionPane.INFORMATION_MESSAGE);
        } catch (SQLException ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Database Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void setSelectedAsDefault() {
        Printer p = getSelectedPrinter();
        if (p == null) return;
        try {
            ctx.getPrinterService().setDefaultPrinter(ctx.currentUser(), p.getPrinterId());
            ctx.refreshAll();
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void editSelectedPrinter() {
        Printer p = getSelectedPrinter();
        if (p != null) {
            openPrinterDialog(p);
        }
    }

    private void deleteSelectedPrinter() {
        Printer p = getSelectedPrinter();
        if (p == null) return;
        int confirm = JOptionPane.showConfirmDialog(this,
                "Delete printer '" + p.getPrinterName() + "'?",
                "Confirm Delete", JOptionPane.YES_NO_OPTION);
        if (confirm == JOptionPane.YES_OPTION) {
            try {
                ctx.getPrinterService().deletePrinter(ctx.currentUser(), p.getPrinterId());
                ctx.refreshAll();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, ex.getMessage(), "Cannot Delete Printer", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void openPrinterDialog(Printer existing) {
        boolean isEdit = existing != null;
        JDialog dialog = new JDialog((java.awt.Frame) null, isEdit ? "Edit Printer" : "Register Printer", true);
        dialog.setSize(450, 380);
        dialog.setLocationRelativeTo(this);
        dialog.getContentPane().setBackground(Theme.BG_CARD);
        dialog.setLayout(new BorderLayout(12, 12));

        JPanel grid = new JPanel(new GridLayout(6, 2, 10, 10));
        grid.setOpaque(false);
        grid.setBorder(BorderFactory.createEmptyBorder(16, 18, 8, 18));

        JTextField nameTf = UiUtils.darkTextField("Display name");
        JTextField svcTf = UiUtils.darkTextField("OS PrintService name");
        JComboBox<Printer.ConnectionType> typeCombo = new JComboBox<>(Printer.ConnectionType.values());
        JTextField portTf = UiUtils.darkTextField("USB001 / IP / SIM-01");
        JTextField locTf = UiUtils.darkTextField("Office location");
        JCheckBox colorChk = new JCheckBox("Supports Color", true);
        colorChk.setOpaque(false);
        colorChk.setForeground(Theme.TEXT_PRIMARY);

        if (isEdit) {
            nameTf.setText(existing.getPrinterName());
            svcTf.setText(existing.getSystemServiceName());
            typeCombo.setSelectedItem(existing.getConnectionType());
            portTf.setText(existing.getPortOrUri());
            locTf.setText(existing.getLocation());
            colorChk.setSelected(existing.isSupportsColor());
        }

        grid.add(UiUtils.subtitleLabel("Display Name:"));
        grid.add(nameTf);
        grid.add(UiUtils.subtitleLabel("OS Service Name:"));
        grid.add(svcTf);
        grid.add(UiUtils.subtitleLabel("Connection Type:"));
        grid.add(typeCombo);
        grid.add(UiUtils.subtitleLabel("Port / URI:"));
        grid.add(portTf);
        grid.add(UiUtils.subtitleLabel("Location:"));
        grid.add(locTf);
        grid.add(new JLabel(""));
        grid.add(colorChk);

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        actions.setOpaque(false);
        JButton cancel = UiUtils.secondaryButton("Cancel");
        cancel.addActionListener(e -> dialog.dispose());
        JButton save = UiUtils.primaryButton(isEdit ? "Save Changes" : "Register");
        save.addActionListener(e -> {
            try {
                Printer p = isEdit ? existing : new Printer();
                p.setPrinterName(nameTf.getText().trim());
                p.setSystemServiceName(svcTf.getText().trim());
                p.setConnectionType((Printer.ConnectionType) typeCombo.getSelectedItem());
                p.setPortOrUri(portTf.getText().trim());
                p.setLocation(locTf.getText().trim());
                p.setSupportsColor(colorChk.isSelected());
                if (!isEdit) {
                    p.setStatus(p.getConnectionType() == Printer.ConnectionType.SIMULATION
                            ? Printer.PrinterStatus.SIMULATION
                            : Printer.PrinterStatus.UNKNOWN);
                    ctx.getPrinterService().registerPrinter(ctx.currentUser(), p);
                } else {
                    ctx.getPrinterService().updatePrinter(ctx.currentUser(), p);
                }
                dialog.dispose();
                ctx.refreshAll();
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(dialog, ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
            }
        });
        actions.add(cancel);
        actions.add(save);

        dialog.add(grid, BorderLayout.CENTER);
        dialog.add(actions, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private Printer getSelectedPrinter() {
        int row = table.getSelectedRow();
        return (row >= 0 && row < printers.size()) ? printers.get(row) : null;
    }
}
