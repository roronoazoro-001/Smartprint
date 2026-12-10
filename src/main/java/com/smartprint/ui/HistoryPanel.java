package com.smartprint.ui;

import com.smartprint.model.PrintJob;
import com.smartprint.model.User;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Print History & Audit Trail view matching Screenshot 3:
 * Search by Job ID/document/owner, filter by Employee, Status, Date range,
 * inspect detailed job metadata/errors, cancel pending jobs, and Export CSV.
 */
public class HistoryPanel extends JPanel {
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("MMM d, hh:mm a");

    private final AppContext ctx;

    private final JTextField searchField = UiUtils.darkTextField("Search job ID, document, owner, status...");
    private final JComboBox<String> statusCombo = new JComboBox<>(new String[]{"ALL", "PENDING", "PRINTING", "COMPLETED", "FAILED", "CANCELLED"});
    private final JComboBox<UserOption> employeeCombo = new JComboBox<>();
    private final JTextField fromDateField = UiUtils.darkTextField("YYYY-MM-DD");
    private final JTextField toDateField = UiUtils.darkTextField("YYYY-MM-DD");
    private final JLabel countLabel = UiUtils.overlineLabel("0 RECORDS");

    private final DefaultTableModel tableModel = new DefaultTableModel(
            new Object[]{"JOB ID", "DOCUMENT", "EMPLOYEE", "PRINTER", "COPIES", "SUBMITTED", "COMPLETED", "STATUS"}, 0) {
        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }
    };
    private final JTable table = new JTable(tableModel);
    private List<PrintJob> displayedJobs = new ArrayList<>();

    public HistoryPanel(AppContext ctx) {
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
        titleCol.add(UiUtils.overlineLabel("Audit Trail / Persistent Records"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.pageTitleLabel("Print history"));
        titleCol.add(Box.createRigidArea(new Dimension(0, 4)));
        titleCol.add(UiUtils.subtitleLabel("Search every job, including completed, failed, and cancelled records. Double-click a row for details."));

        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        actions.setOpaque(false);
        JButton detailsBtn = UiUtils.secondaryButton("View Details");
        detailsBtn.addActionListener(e -> showSelectedDetails());
        JButton exportBtn = UiUtils.secondaryButton("Export CSV");
        exportBtn.addActionListener(e -> exportCsv());
        actions.add(detailsBtn);
        actions.add(exportBtn);

        topRow.add(titleCol, BorderLayout.WEST);
        topRow.add(actions, BorderLayout.EAST);
        add(topRow, BorderLayout.NORTH);

        RoundedPanel mainCard = new RoundedPanel(new BorderLayout(0, 14), 14, Theme.BG_CARD, Theme.BORDER);
        mainCard.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        // Filter Bar
        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        filterBar.setOpaque(false);
        searchField.setPreferredSize(new Dimension(240, 36));
        fromDateField.setPreferredSize(new Dimension(110, 36));
        toDateField.setPreferredSize(new Dimension(110, 36));

        JButton applyBtn = UiUtils.primaryButton("Filter");
        applyBtn.addActionListener(e -> refreshData());
        JButton clearBtn = UiUtils.secondaryButton("Reset");
        clearBtn.addActionListener(e -> {
            searchField.setText("");
            statusCombo.setSelectedIndex(0);
            if (employeeCombo.getItemCount() > 0) employeeCombo.setSelectedIndex(0);
            fromDateField.setText("");
            toDateField.setText("");
            refreshData();
        });

        filterBar.add(searchField);
        filterBar.add(statusCombo);
        filterBar.add(employeeCombo);
        filterBar.add(new JLabel("From:"));
        filterBar.add(fromDateField);
        filterBar.add(new JLabel("To:"));
        filterBar.add(toDateField);
        filterBar.add(applyBtn);
        filterBar.add(clearBtn);
        filterBar.add(countLabel);

        UiUtils.styleTable(table);
        table.getColumnModel().getColumn(0).setPreferredWidth(85);
        table.getColumnModel().getColumn(1).setPreferredWidth(230);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(3).setPreferredWidth(170);
        table.getColumnModel().getColumn(4).setPreferredWidth(65);
        table.getColumnModel().getColumn(5).setPreferredWidth(130);
        table.getColumnModel().getColumn(6).setPreferredWidth(130);
        table.getColumnModel().getColumn(7).setPreferredWidth(120);

        table.getColumnModel().getColumn(0).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY_BOLD, Theme.TEXT_PRIMARY));
        table.getColumnModel().getColumn(1).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_PRIMARY));
        table.getColumnModel().getColumn(2).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(3).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(4).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_BODY, Theme.TEXT_SECONDARY));
        table.getColumnModel().getColumn(5).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_SMALL, Theme.TEXT_MUTED));
        table.getColumnModel().getColumn(6).setCellRenderer(UiUtils.paddedCellRenderer(Theme.FONT_SMALL, Theme.TEXT_MUTED));
        table.getColumnModel().getColumn(7).setCellRenderer(UiUtils.statusCellRenderer());

        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    showSelectedDetails();
                }
            }
        });

        mainCard.add(filterBar, BorderLayout.NORTH);
        mainCard.add(UiUtils.wrapTableScroll(table), BorderLayout.CENTER);
        add(mainCard, BorderLayout.CENTER);
    }

    public void populateEmployeeFilter() {
        try {
            User current = ctx.currentUser();
            employeeCombo.removeAllItems();
            if (current != null && current.canControlQueue()) {
                employeeCombo.addItem(new UserOption(null, "All Employees"));
                for (User u : ctx.getUserDAO().findAll()) {
                    employeeCombo.addItem(new UserOption(u.getUserId(), u.getFullName()));
                }
            } else if (current != null) {
                employeeCombo.addItem(new UserOption(current.getUserId(), current.getFullName() + " (My Jobs)"));
            }
        } catch (Exception ignored) {
        }
    }

    public void refreshData() {
        if (employeeCombo.getItemCount() == 0) {
            populateEmployeeFilter();
        }
        try {
            UserOption selectedEmp = (UserOption) employeeCombo.getSelectedItem();
            Integer userIdFilter = selectedEmp != null ? selectedEmp.userId() : null;
            String status = (String) statusCombo.getSelectedItem();
            String search = searchField.getText().trim();

            LocalDate fromDate = parseOptionalDate(fromDateField.getText().trim());
            LocalDate toDate = parseOptionalDate(toDateField.getText().trim());

            List<PrintJob> jobs = ctx.getPrintJobDAO().searchHistory(userIdFilter, status, search, fromDate, toDate);
            this.displayedJobs = jobs;
            countLabel.setText(jobs.size() + " RECORDS");

            int selectedRow = table.getSelectedRow();
            tableModel.setRowCount(0);
            for (PrintJob j : jobs) {
                tableModel.addRow(new Object[]{
                        j.getJobCode(),
                        j.getDocumentName(),
                        j.getOwnerName(),
                        j.getPrinterName(),
                        j.getCopies() + "×" + j.getPageCount() + "p",
                        j.getSubmittedAt() != null ? DT_FMT.format(j.getSubmittedAt()) : "-",
                        j.getCompletedAt() != null ? DT_FMT.format(j.getCompletedAt()) : "-",
                        j.getStatus().name()
                });
            }
            if (selectedRow >= 0 && selectedRow < tableModel.getRowCount()) {
                table.setRowSelectionInterval(selectedRow, selectedRow);
            }
        } catch (Exception ex) {
            // Invalid date input or DB query issue
        }
    }

    private LocalDate parseOptionalDate(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        return LocalDate.parse(text.trim());
    }

    private void showSelectedDetails() {
        int row = table.getSelectedRow();
        if (row < 0 || row >= displayedJobs.size()) {
            JOptionPane.showMessageDialog(this, "Select a job row to inspect its details.", "No Selection", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        PrintJob j = displayedJobs.get(row);
        String msg = String.format(
                "Job Code: %s%nDocument: %s%nEmployee: %s%nPrinter: %s%nPages: %d | Copies: %d | Range: %s | Paper: %s (%s)%nStatus: %s%nSpooler Status: %s%nSubmitted: %s%nStarted: %s%nCompleted: %s%nError: %s",
                j.getJobCode(), j.getDocumentName(), j.getOwnerName(), j.getPrinterName(),
                j.getPageCount(), j.getCopies(), j.getPageRange(), j.getPaperSize(), j.getColorMode(),
                j.getStatus(), j.getSpoolerStatus(),
                j.getSubmittedAt(), j.getStartedAt(), j.getCompletedAt(),
                j.getErrorMessage() == null ? "None" : j.getErrorMessage()
        );
        JOptionPane.showMessageDialog(this, msg, "Print Job Details — " + j.getJobCode(), JOptionPane.INFORMATION_MESSAGE);
    }

    private void exportCsv() {
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new File("smartprint_history.csv"));
        chooser.setFileFilter(new FileNameExtensionFilter("CSV Files (*.csv)", "csv"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                ctx.getReportService().exportToCsv(displayedJobs, chooser.getSelectedFile());
                JOptionPane.showMessageDialog(this,
                        "Exported " + displayedJobs.size() + " print job record(s) to CSV.",
                        "Export Complete", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "CSV export failed: " + ex.getMessage(),
                        "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private record UserOption(Integer userId, String label) {
        @Override
        public String toString() {
            return label;
        }
    }
}
