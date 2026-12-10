package com.smartprint.main;

import com.smartprint.dao.ActivityLogDAO;
import com.smartprint.dao.PrintJobDAO;
import com.smartprint.dao.PrinterDAO;
import com.smartprint.dao.SettingsDAO;
import com.smartprint.dao.UserDAO;
import com.smartprint.hardware.ESP32Connection;
import com.smartprint.service.AuthenticationService;
import com.smartprint.service.PrintQueueService;
import com.smartprint.service.PrintService;
import com.smartprint.service.PrinterService;
import com.smartprint.service.ReportService;
import com.smartprint.ui.AppContext;
import com.smartprint.ui.LoginFrame;
import com.smartprint.ui.MainFrame;
import com.smartprint.ui.Theme;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.swing.SwingUtilities;
import java.sql.SQLException;

/**
 * Application entry point wiring DAOs, Services, FIFO Queue, PrintService, ESP32 Bridge, and Swing UI.
 */
public class Main {
    private static final Logger log = LoggerFactory.getLogger(Main.class);

    public static void main(String[] args) {
        Theme.install();

        UserDAO userDAO = new UserDAO();
        PrinterDAO printerDAO = new PrinterDAO();
        PrintJobDAO printJobDAO = new PrintJobDAO();
        SettingsDAO settingsDAO = new SettingsDAO();
        ActivityLogDAO activityLogDAO = new ActivityLogDAO();

        AuthenticationService authService = new AuthenticationService(userDAO, activityLogDAO);
        PrintService documentPrintService = new PrintService();
        PrinterService printerService = new PrinterService(printerDAO, activityLogDAO, documentPrintService);
        ESP32Connection esp32 = new ESP32Connection();
        PrintQueueService queueService = new PrintQueueService(
                printJobDAO, printerDAO, settingsDAO, activityLogDAO, printerService, esp32);
        ReportService reportService = new ReportService(printJobDAO);

        AppContext ctx = new AppContext(
                userDAO, printerDAO, printJobDAO, settingsDAO, activityLogDAO,
                authService, printerService, queueService, reportService, esp32);

        SwingUtilities.invokeLater(() -> showLogin(ctx));
    }

    private static void showLogin(AppContext ctx) {
        LoginFrame loginFrame = new LoginFrame(ctx.getAuthService(), authenticatedUser -> {
            try {
                ctx.getPrinterService().discoverAndSyncSystemPrinters();
            } catch (SQLException e) {
                log.warn("OS printer discovery warning on startup: {}", e.getMessage());
            }
            try {
                ctx.getQueueService().recoverQueueOnStartup();
            } catch (SQLException e) {
                log.error("Failed to recover FIFO queue on startup: {}", e.getMessage());
            }
            MainFrame mainFrame = new MainFrame(ctx, () -> showLogin(ctx));
            mainFrame.setVisible(true);
        });
        loginFrame.setVisible(true);
    }
}
