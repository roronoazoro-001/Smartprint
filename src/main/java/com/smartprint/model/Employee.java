package com.smartprint.model;

import java.time.LocalDateTime;

/**
 * Standard office employee able to submit PDF jobs, monitor queue status, and cancel own pending jobs.
 */
public class Employee extends User {

    public Employee() {
        super();
        setRole(Role.EMPLOYEE);
    }

    public Employee(int userId, String username, String fullName, String email,
                    String passwordHash, String department, boolean active, LocalDateTime createdAt) {
        super(userId, username, fullName, email, passwordHash, Role.EMPLOYEE, department, active, createdAt);
    }

    @Override
    public boolean canManageUsers() {
        return false;
    }

    @Override
    public boolean canManagePrinters() {
        return false;
    }

    @Override
    public boolean canControlQueue() {
        return false;
    }

    @Override
    public boolean canConfigureHardware() {
        return false;
    }

    @Override
    public String getPermissionSummary() {
        return "Employee access: submit PDF print requests, view live FIFO queue, inspect personal history, and cancel own pending jobs.";
    }
}
