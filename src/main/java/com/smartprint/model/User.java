package com.smartprint.model;

import java.time.LocalDateTime;

/**
 * Abstract base user demonstrating Encapsulation, Inheritance, and Polymorphism.
 */
public abstract class User {
    public enum Role {
        ADMIN,
        EMPLOYEE
    }

    private int userId;
    private String username;
    private String fullName;
    private String email;
    private String passwordHash;
    private Role role;
    private String department;
    private boolean active;
    private LocalDateTime createdAt;

    protected User() {
        this.active = true;
    }

    protected User(int userId, String username, String fullName, String email,
                   String passwordHash, Role role, String department, boolean active,
                   LocalDateTime createdAt) {
        this.userId = userId;
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.department = department;
        this.active = active;
        this.createdAt = createdAt;
    }

    public abstract boolean canManageUsers();

    public abstract boolean canManagePrinters();

    public abstract boolean canControlQueue();

    public abstract boolean canConfigureHardware();

    public abstract String getPermissionSummary();

    public String getRoleDisplayName() {
        return role == Role.ADMIN ? "Admin" : "Employee";
    }

    public String getInitials() {
        if (fullName == null || fullName.isBlank()) {
            return username != null && !username.isBlank()
                    ? username.substring(0, Math.min(2, username.length())).toUpperCase()
                    : "U";
        }
        String[] parts = fullName.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase();
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public Role getRole() {
        return role;
    }

    protected void setRole(Role role) {
        this.role = role;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return fullName + " (" + getRoleDisplayName() + ")";
    }
}
