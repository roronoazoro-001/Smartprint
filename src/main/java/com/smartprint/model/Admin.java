package com.smartprint.model;

import java.time.LocalDateTime;

/**
 * Administrator user with full privileges over users, printers, FIFO queue control, and ESP32 settings.
 */
public class Admin extends User {

    public Admin() {
        super();
        setRole(Role.ADMIN);
    }

    public Admin(int userId, String username, String fullName, String email,
                 String passwordHash, String department, boolean active, LocalDateTime createdAt) {
        super(userId, username, fullName, email, passwordHash, Role.ADMIN, department, active, createdAt);
    }

    @Override
    public boolean canManageUsers() {
        return true;
    }

    @Override
    public boolean canManagePrinters() {
        return true;
    }

    @Override
    public boolean canControlQueue() {
        return true;
    }

    @Override
    public boolean canConfigureHardware() {
        return true;
    }

    @Override
    public String getPermissionSummary() {
        return "Full administrative control: user provisioning, printer registry, queue pause/resume, and ESP32 hardware bridge.";
    }
}
