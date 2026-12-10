package com.smartprint.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Properties;

/** Local application configuration for SmartPrint; no database settings are used. */
public final class AppConfig {
    private static final Properties props = new Properties();

    static {
        loadProperties();
    }

    private AppConfig() {
    }

    private static void loadProperties() {
        try (InputStream in = AppConfig.class.getClassLoader().getResourceAsStream("application.properties")) {
            if (in != null) {
                props.load(in);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Failed to load application.properties", e);
        }
    }

    public static Path getUploadsDirectory() {
        return Paths.get(envOrProp("STORAGE_UPLOADS_DIR", "storage.uploads.dir", "storage/uploads")).toAbsolutePath().normalize();
    }

    public static int getEsp32BaudRate() {
        return Integer.parseInt(envOrProp("ESP32_BAUD_RATE", "esp32.baud.rate", "115200"));
    }

    public static int getAutoRefreshMs() {
        return Integer.parseInt(envOrProp("APP_AUTO_REFRESH_MS", "app.auto.refresh.ms", "2000"));
    }

    private static String envOrProp(String envKey, String propKey, String defaultVal) {
        String env = System.getenv(envKey);
        if (env != null && !env.isBlank()) return env.trim();
        String prop = props.getProperty(propKey);
        return prop != null && !prop.isBlank() ? prop.trim() : defaultVal;
    }
}
