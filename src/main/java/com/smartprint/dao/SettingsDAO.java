package com.smartprint.dao;

import com.smartprint.database.LocalStore;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

/**
 * Local JSON Data Access Object for Print_Settings key-value configuration.
 */
public class SettingsDAO {
    public String getValue(String key, String defaultValue) throws SQLException {
        return LocalStore.loadSettings().getOrDefault(key, defaultValue);
    }

    public boolean getBoolean(String key, boolean defaultValue) {
        try { return Boolean.parseBoolean(getValue(key, Boolean.toString(defaultValue))); }
        catch (SQLException e) { return defaultValue; }
    }

    public int getInt(String key, int defaultValue) {
        try { return Integer.parseInt(getValue(key, Integer.toString(defaultValue)).trim()); }
        catch (Exception e) { return defaultValue; }
    }

    public void setValue(String key, String value) throws SQLException {
        try {
            Map<String, String> settings = LocalStore.loadSettings();
            settings.put(key, value);
            LocalStore.saveSettings(settings);
        } catch (IOException e) { throw new SQLException(e); }
    }

    public Map<String, String> findAll() throws SQLException {
        return LocalStore.loadSettings();
    }
}
