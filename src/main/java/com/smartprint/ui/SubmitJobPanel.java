package com.smartprint.ui;

import com.smartprint.model.PrintJob;
import com.smartprint.model.Printer;
import com.smartprint.ui.components.RoundedPanel;
import com.smartprint.ui.components.UiUtils;
import com.smartprint.util.FileStorageUtil;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.io.File;
import java.sql.SQLException;
import java.util.List;

/**
 * Print Job submission view with PDFBox validation, page count detection,
 * printer selection, copies, page range, and paper size options.
 */
public class SubmitJobPanel extends JPanel {
    private final AppContext ctx;

    private File selectedFile;
    private int inspectedPages = 0;

    private final JLabel filePathLabel = UiUtils.subtitleLabel("No PDF document selected.");
    private final JLabel pdfInfoLabel = UiUtils.overlineLabel("Select a .pdf file to inspect pages & integrity");
    private final JComboBox<Printer> printerCombo = new JComboBox<>();
    private final JSpinner copiesSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 100, 1));
    private final JTextField pageRangeField = UiUtils.darkTextField("ALL or e.g. 1-3, 5");
    private final JComboBox<String> paperSizeCombo = new JComboBox<>(new String[]{"A4", "Letter", "Legal"});
    private final JComboBox<String> colorModeCombo = new JComboBox<>(new String[]{"Color", "Monochrome"});

    public SubmitJobPanel(AppContext ctx) {
        this.ctx = ctx;
        setBackground(Theme.BG_APP);
        setLayout(new BorderLayout(0, 20));
        setBorder(BorderFactory.createEmptyBorder(22, 26, 22, 26));
        buildUi();
    }

    private void buildUi() {
        JPanel header = new JPanel();
        header.setOpaque(false);
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(UiUtils.overlineLabel("Print Operations > Submit Job"));
        header.add(Box.createRigidArea(new Dimension(0, 4)));
        header.add(UiUtils.pageTitleLabel("Submit print job"));
        header.add(Box.createRigidArea(new Dimension(0, 4)));
        header.add(UiUtils.subtitleLabel("Validate PDF documents with Apache PDFBox and enqueue into the persistent FIFO queue."));
        add(header, BorderLayout.NORTH);

        RoundedPanel formCard = new RoundedPanel(new BorderLayout(0, 20), 14, Theme.BG_CARD, Theme.BORDER);
        formCard.setBorder(BorderFactory.createEmptyBorder(24, 26, 24, 26));

        // File Picker Row
        RoundedPanel fileBox = new RoundedPanel(new BorderLayout(14, 6), 12, Theme.BG_INPUT, Theme.BORDER);
        fileBox.setBorder(BorderFactory.createEmptyBorder(16, 18, 16, 18));

        JPanel fileTextCol = new JPanel();
        fileTextCol.setOpaque(false);
        fileTextCol.setLayout(new BoxLayout(fileTextCol, BoxLayout.Y_AXIS));
        fileTextCol.add(filePathLabel);
        fileTextCol.add(Box.createRigidArea(new Dimension(0, 4)));
        fileTextCol.add(pdfInfoLabel);

        JButton browseBtn = UiUtils.secondaryButton("Choose PDF File...");
        browseBtn.addActionListener(e -> choosePdfFile());

        fileBox.add(fileTextCol, BorderLayout.CENTER);
        fileBox.add(browseBtn, BorderLayout.EAST);

        // Options Grid
        JPanel grid = new JPanel(new GridLayout(5, 2, 16, 14));
        grid.setOpaque(false);

        pageRangeField.setText("ALL");

        grid.add(UiUtils.subtitleLabel("Target Printer:"));
        grid.add(printerCombo);
        grid.add(UiUtils.subtitleLabel("Number of Copies:"));
        grid.add(copiesSpinner);
        grid.add(UiUtils.subtitleLabel("Page Range (e.g. ALL or 1-4, 6):"));
        grid.add(pageRangeField);
        grid.add(UiUtils.subtitleLabel("Paper Size:"));
        grid.add(paperSizeCombo);
        grid.add(UiUtils.subtitleLabel("Color Mode:"));
        grid.add(colorModeCombo);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 12, 0));
        footer.setOpaque(false);
        JButton resetBtn = UiUtils.secondaryButton("Reset");
        resetBtn.addActionListener(e -> resetForm());
        JButton submitBtn = UiUtils.primaryButton("Submit Print Request");
        submitBtn.addActionListener(e -> submitJob());
        footer.add(resetBtn);
        footer.add(submitBtn);

        formCard.add(fileBox, BorderLayout.NORTH);
        formCard.add(grid, BorderLayout.CENTER);
        formCard.add(footer, BorderLayout.SOUTH);

        add(formCard, BorderLayout.CENTER);
    }

    public void refreshData() {
        try {
            Printer selected = (Printer) printerCombo.getSelectedItem();
            int selectedId = selected != null ? selected.getPrinterId() : -1;

            List<Printer> printers = ctx.getPrinterDAO().findAll();
            printerCombo.removeAllItems();
            Printer toSelect = null;
            for (Printer p : printers) {
                printerCombo.addItem(p);
                if (p.getPrinterId() == selectedId) {
                    toSelect = p;
                } else if (toSelect == null && p.isDefault()) {
                    toSelect = p;
                }
            }
            if (toSelect != null) {
                printerCombo.setSelectedItem(toSelect);
            }
        } catch (SQLException ignored) {
        }
    }

    private void choosePdfFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Select PDF Document to Print");
        chooser.setFileFilter(new FileNameExtensionFilter("PDF Documents (*.pdf)", "pdf"));
        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = chooser.getSelectedFile();
            try (PDDocument doc = Loader.loadPDF(file)) {
                int pages = doc.getNumberOfPages();
                if (pages <= 0) {
                    throw new IllegalArgumentException("PDF has 0 pages.");
                }
                this.selectedFile = file;
                this.inspectedPages = pages;
                filePathLabel.setText(file.getName() + "  (" + file.getAbsolutePath() + ")");
                pdfInfoLabel.setForeground(Theme.GREEN);
                pdfInfoLabel.setText("VALID PDF • " + pages + " PAGE(S) • " + (Math.max(1, file.length() / 1024)) + " KB");
            } catch (Exception ex) {
                this.selectedFile = null;
                this.inspectedPages = 0;
                filePathLabel.setText("Invalid PDF selected");
                pdfInfoLabel.setForeground(Theme.RED);
                pdfInfoLabel.setText("PDF ERROR: " + ex.getMessage());
                JOptionPane.showMessageDialog(this, "Invalid or corrupted PDF file:\n" + ex.getMessage(),
                        "PDF Validation Failed", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void submitJob() {
        if (selectedFile == null) {
            JOptionPane.showMessageDialog(this, "Please select a valid PDF document first.",
                    "Missing Document", JOptionPane.WARNING_MESSAGE);
            return;
        }
        Printer printer = (Printer) printerCombo.getSelectedItem();
        if (printer == null) {
            JOptionPane.showMessageDialog(this, "Please select a target printer.",
                    "Missing Printer", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String range = pageRangeField.getText().trim();
        try {
            FileStorageUtil.parsePageRange(range, inspectedPages);
            int copies = (Integer) copiesSpinner.getValue();
            String paper = (String) paperSizeCombo.getSelectedItem();
            String color = (String) colorModeCombo.getSelectedItem();

            PrintJob saved = ctx.getQueueService().submitPrintJob(
                    ctx.currentUser(), printer, selectedFile, copies, range, paper, color);

            JOptionPane.showMessageDialog(this,
                    "Print job submitted successfully!\n\nJob ID: " + saved.getJobCode()
                            + "\nDocument: " + saved.getDocumentName()
                            + "\nPrinter: " + printer.getPrinterName()
                            + "\nStatus: " + saved.getStatus(),
                    "Enqueued in FIFO Queue", JOptionPane.INFORMATION_MESSAGE);
            resetForm();
            ctx.refreshAll();
            ctx.navigateTo("QUEUE");
        } catch (Exception ex) {
            JOptionPane.showMessageDialog(this, ex.getMessage(),
                    "Submission Rejected", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void resetForm() {
        selectedFile = null;
        inspectedPages = 0;
        filePathLabel.setText("No PDF document selected.");
        pdfInfoLabel.setForeground(Theme.TEXT_MUTED);
        pdfInfoLabel.setText("SELECT A .PDF FILE TO INSPECT PAGES & INTEGRITY");
        copiesSpinner.setValue(1);
        pageRangeField.setText("ALL");
    }
}
