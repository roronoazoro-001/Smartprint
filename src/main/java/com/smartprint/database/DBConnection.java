package com.smartprint.database;

import com.smartprint.model.Admin;
import com.smartprint.model.Employee;
import com.smartprint.model.User;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Compatibility bootstrap for the local-first prototype.
 * SmartPrint stores data in JSON files and never opens a database server connection.
 */
public final class DBConnection {
    private DBConnection() {
    }

    public static DatabaseCheckResult testConnection() {
        try {
            initializeDatabase();
            return new DatabaseCheckResult(true, "Local storage ready: " + LocalStore.getDataDirectory());
        } catch (IOException e) {
            return new DatabaseCheckResult(false, "Local storage unavailable: " + e.getMessage());
        }
    }

    public static synchronized void initializeDatabase() throws IOException {
        LocalStore.initialize();

        if (LocalStore.loadList("users.json", java.util.Map.class).isEmpty()) {
            java.util.List<User> users = new java.util.ArrayList<>();
            users.add(new Admin(1, "admin", "Marcus Vance", "admin@smartprint.local",
                    com.smartprint.util.PasswordUtil.hashPassword("admin123"), "IT Operations", true, LocalDateTime.now()));
            users.add(new Employee(2, "sarah", "Sarah Chen", "sarah.chen@smartprint.local",
                    com.smartprint.util.PasswordUtil.hashPassword("employee123"), "Operations", true, LocalDateTime.now()));
            users.add(new Employee(3, "alex", "Alex Rivera", "alex.rivera@smartprint.local",
                    com.smartprint.util.PasswordUtil.hashPassword("employee123"), "Engineering", true, LocalDateTime.now()));
            LocalStore.saveList("users.json", users);
        }

        if (LocalStore.loadList("printers.json", com.smartprint.model.Printer.class).isEmpty()) {
            java.util.List<com.smartprint.model.Printer> printers = new java.util.ArrayList<>();
            printers.add(new com.smartprint.model.Printer(1, "Office Laser HP (Simulation)", "SMARTPRINT_SIMULATOR",
                    com.smartprint.model.Printer.ConnectionType.SIMULATION, "SIM-01", "Floor 2 - Print Hub",
                    com.smartprint.model.Printer.PrinterStatus.SIMULATION, true, true));
            printers.add(new com.smartprint.model.Printer(2, "Office Color MFP (Simulation)", "SMARTPRINT_COLOR_SIM",
                    com.smartprint.model.Printer.ConnectionType.SIMULATION, "SIM-02", "Reception",
                    com.smartprint.model.Printer.PrinterStatus.READY, false, true));
            LocalStore.saveList("printers.json", printers);
        }

        Map<String, String> settings = LocalStore.loadSettings();
        if (settings.isEmpty()) {
            settings = new LinkedHashMap<>();
        }
        putIfAbsent(settings, "simulation_mode", "true");
        putIfAbsent(settings, "auto_process_queue", "true");
        putIfAbsent(settings, "queue_paused", "false");
        putIfAbsent(settings, "max_copies", "100");
        putIfAbsent(settings, "esp32_baud_rate", "115200");
        putIfAbsent(settings, "esp32_auto_reconnect", "true");
        putIfAbsent(settings, "duplicate_guard_seconds", "120");
        LocalStore.saveSettings(settings);
    }

    private static void putIfAbsent(Map<String, String> settings, String key, String value) {
        settings.putIfAbsent(key, value);
    }

    public static String humanizeSqlError(java.sql.SQLException e) {
        return e == null ? "Local storage error." : "Local storage error: " + e.getMessage();
    }

    public record DatabaseCheckResult(boolean connected, String message) {
    }
}
