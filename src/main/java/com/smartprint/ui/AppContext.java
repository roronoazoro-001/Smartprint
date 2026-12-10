package com.smartprint.ui;

import com.smartprint.dao.ActivityLogDAO;
import com.smartprint.dao.PrintJobDAO;
import com.smartprint.dao.PrinterDAO;
import com.smartprint.dao.SettingsDAO;
import com.smartprint.dao.UserDAO;
import com.smartprint.hardware.ESP32Connection;
import com.smartprint.model.User;
import com.smartprint.service.AuthenticationService;
import com.smartprint.service.PrintQueueService;
import com.smartprint.service.PrinterService;
import com.smartprint.service.ReportService;

import java.util.function.Consumer;

/**
 * Dependency container shared across SmartPrint UI screens.
 */
public class AppContext {
    private final UserDAO userDAO;
    private final PrinterDAO printerDAO;
    private final PrintJobDAO printJobDAO;
    private final SettingsDAO settingsDAO;
    private final ActivityLogDAO activityLogDAO;
    private final AuthenticationService authService;
    private final PrinterService printerService;
    private final PrintQueueService queueService;
    private final ReportService reportService;
    private final ESP32Connection esp32;

    private Consumer<String> navigator;
    private Runnable refreshTrigger;

    public AppContext(UserDAO userDAO, PrinterDAO printerDAO, PrintJobDAO printJobDAO,
                      SettingsDAO settingsDAO, ActivityLogDAO activityLogDAO,
                      AuthenticationService authService, PrinterService printerService,
                      PrintQueueService queueService, ReportService reportService,
                      ESP32Connection esp32) {
        this.userDAO = userDAO;
        this.printerDAO = printerDAO;
        this.printJobDAO = printJobDAO;
        this.settingsDAO = settingsDAO;
        this.activityLogDAO = activityLogDAO;
        this.authService = authService;
        this.printerService = printerService;
        this.queueService = queueService;
        this.reportService = reportService;
        this.esp32 = esp32;
    }

    public void setNavigator(Consumer<String> navigator) {
        this.navigator = navigator;
    }

    public void setRefreshTrigger(Runnable refreshTrigger) {
        this.refreshTrigger = refreshTrigger;
    }

    public void navigateTo(String pageKey) {
        if (navigator != null) {
            navigator.accept(pageKey);
        }
    }

    public void refreshAll() {
        if (refreshTrigger != null) {
            refreshTrigger.run();
        }
    }

    public User currentUser() {
        return authService.getCurrentUser();
    }

    public UserDAO getUserDAO() {
        return userDAO;
    }

    public PrinterDAO getPrinterDAO() {
        return printerDAO;
    }

    public PrintJobDAO getPrintJobDAO() {
        return printJobDAO;
    }

    public SettingsDAO getSettingsDAO() {
        return settingsDAO;
    }

    public ActivityLogDAO getActivityLogDAO() {
        return activityLogDAO;
    }

    public AuthenticationService getAuthService() {
        return authService;
    }

    public PrinterService getPrinterService() {
        return printerService;
    }

    public PrintQueueService getQueueService() {
        return queueService;
    }

    public ReportService getReportService() {
        return reportService;
    }

    public ESP32Connection getEsp32() {
        return esp32;
    }
}
