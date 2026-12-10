package com.smartprint.service;

import com.smartprint.dao.ActivityLogDAO;
import com.smartprint.dao.UserDAO;
import com.smartprint.model.ActivityLog;
import com.smartprint.model.Admin;
import com.smartprint.model.Employee;
import com.smartprint.model.User;
import com.smartprint.util.PasswordUtil;

import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

/**
 * Handles BCrypt authentication, user provisioning, role-based authorization, and active session state.
 */
public class AuthenticationService {
    private final UserDAO userDAO;
    private final ActivityLogDAO activityLogDAO;
    private User currentUser;

    public AuthenticationService(UserDAO userDAO, ActivityLogDAO activityLogDAO) {
        this.userDAO = userDAO;
        this.activityLogDAO = activityLogDAO;
    }

    public User login(String username, String plainPassword) throws SQLException {
        if (username == null || username.isBlank() || plainPassword == null || plainPassword.isBlank()) {
            throw new IllegalArgumentException("Username and password are required.");
        }
        Optional<User> found = userDAO.findByUsername(username.trim());
        if (found.isEmpty()) {
            throw new SecurityException("Invalid username or password.");
        }
        User user = found.get();
        if (!user.isActive()) {
            throw new SecurityException("User account is deactivated. Contact an administrator.");
        }
        if (!PasswordUtil.verifyPassword(plainPassword, user.getPasswordHash())) {
            throw new SecurityException("Invalid username or password.");
        }
        this.currentUser = user;
        activityLogDAO.log(user.getUserId(), null, "USER_LOGIN",
                user.getFullName() + " signed in as " + user.getRoleDisplayName(), ActivityLog.Source.APP);
        return user;
    }

    public void logout() {
        if (currentUser != null) {
            activityLogDAO.log(currentUser.getUserId(), null, "USER_LOGOUT",
                    currentUser.getFullName() + " signed out", ActivityLog.Source.APP);
            currentUser = null;
        }
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public boolean isAuthenticated() {
        return currentUser != null;
    }

    public User registerUser(User actor, String username, String fullName, String email,
                             String plainPassword, User.Role role, String department) throws SQLException {
        if (actor == null || !actor.canManageUsers()) {
            throw new SecurityException("Only Administrators can register new users.");
        }
        if (username == null || username.trim().length() < 3) {
            throw new IllegalArgumentException("Username must be at least 3 characters.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw new IllegalArgumentException("Full name is required.");
        }
        if (email == null || !email.contains("@")) {
            throw new IllegalArgumentException("Valid email address is required.");
        }
        if (plainPassword == null || plainPassword.length() < 6) {
            throw new IllegalArgumentException("Password must be at least 6 characters.");
        }

        User newUser = (role == User.Role.ADMIN) ? new Admin() : new Employee();
        newUser.setUsername(username.trim());
        newUser.setFullName(fullName.trim());
        newUser.setEmail(email.trim());
        newUser.setPasswordHash(PasswordUtil.hashPassword(plainPassword));
        newUser.setDepartment((department == null || department.isBlank()) ? "General" : department.trim());
        newUser.setActive(true);

        User saved = userDAO.createUser(newUser);
        activityLogDAO.log(actor.getUserId(), null, "USER_CREATED",
                "Admin " + actor.getUsername() + " created " + saved.getRoleDisplayName() + " account '" + saved.getUsername() + "'",
                ActivityLog.Source.APP);
        return saved;
    }

    public void updateUserAccount(User actor, User target, String newPasswordOptional) throws SQLException {
        if (actor == null || !actor.canManageUsers()) {
            throw new SecurityException("Only Administrators can modify users.");
        }
        userDAO.updateUser(target);
        if (newPasswordOptional != null && !newPasswordOptional.isBlank()) {
            if (newPasswordOptional.length() < 6) {
                throw new IllegalArgumentException("New password must be at least 6 characters.");
            }
            userDAO.updatePassword(target.getUserId(), PasswordUtil.hashPassword(newPasswordOptional));
        }
        activityLogDAO.log(actor.getUserId(), null, "USER_UPDATED",
                "Admin " + actor.getUsername() + " updated account '" + target.getUsername() + "'",
                ActivityLog.Source.APP);
    }

    public List<User> listAllUsers() throws SQLException {
        return userDAO.findAll();
    }
}
