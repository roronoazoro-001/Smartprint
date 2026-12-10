package com.smartprint.dao;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.smartprint.database.LocalStore;
import com.smartprint.model.Admin;
import com.smartprint.model.Employee;
import com.smartprint.model.User;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class UserDAO {
    public Optional<User> findByUsername(String username) throws SQLException {
        return findAll().stream().filter(u -> u.getUsername().equalsIgnoreCase(username)).findFirst();
    }

    public Optional<User> findById(int id) throws SQLException {
        return findAll().stream().filter(u -> u.getUserId() == id).findFirst();
    }

    public List<User> findAll() throws SQLException {
        try {
            Path file = LocalStore.getDataDirectory().resolve("users.json");
            if (!Files.exists(file) || Files.size(file) == 0) return new ArrayList<>();
            JsonArray array = LocalStore.gson().fromJson(Files.readString(file, StandardCharsets.UTF_8), JsonArray.class);
            List<User> users = new ArrayList<>();
            if (array == null) return users;
            for (JsonElement element : array) {
                JsonObject o = element.getAsJsonObject();
                int id = o.has("userId") ? o.get("userId").getAsInt() : 0;
                String username = str(o, "username");
                String name = str(o, "fullName");
                String email = str(o, "email");
                String hash = str(o, "passwordHash");
                String dept = str(o, "department");
                boolean active = !o.has("active") || o.get("active").getAsBoolean();
                LocalDateTime created = o.has("createdAt") && !o.get("createdAt").isJsonNull()
                        ? LocalDateTime.parse(o.get("createdAt").getAsString()) : LocalDateTime.now();
                boolean admin = o.has("role") && "ADMIN".equalsIgnoreCase(o.get("role").getAsString());
                users.add(admin ? new Admin(id, username, name, email, hash, dept, active, created)
                        : new Employee(id, username, name, email, hash, dept, active, created));
            }
            return users;
        } catch (IOException | RuntimeException e) { throw new SQLException(e); }
    }

    private String str(JsonObject o, String key) { return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : ""; }

    public int countUsers() throws SQLException { return (int) findAll().stream().filter(User::isActive).count(); }

    public User createUser(User user) throws SQLException {
        try {
            List<User> users = findAll();
            int id = users.stream().mapToInt(User::getUserId).max().orElse(0) + 1;
            user.setUserId(id); users.add(user); saveAll(users); return user;
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void updateUser(User user) throws SQLException {
        try {
            List<User> users = findAll();
            for (int i = 0; i < users.size(); i++) if (users.get(i).getUserId() == user.getUserId()) users.set(i, user);
            saveAll(users);
        } catch (IOException e) { throw new SQLException(e); }
    }

    public void updatePassword(int id, String hash) throws SQLException {
        try {
            List<User> users = findAll();
            for (User user : users) if (user.getUserId() == id) user.setPasswordHash(hash);
            saveAll(users);
        } catch (IOException e) { throw new SQLException(e); }
    }

    private void saveAll(List<User> users) throws IOException { LocalStore.saveList("users.json", users); }
}
