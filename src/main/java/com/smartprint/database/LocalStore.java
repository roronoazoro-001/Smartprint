package com.smartprint.database;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonIOException;
import com.google.gson.JsonSyntaxException;
import com.google.gson.reflect.TypeToken;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Single local JSON document store for the complete SmartPrint prototype.
 * No database server, JDBC, SQL, or network service is required.
 */
public final class LocalStore {
    private static final Path DATA_DIR = Path.of("data").toAbsolutePath().normalize();

    private static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .registerTypeAdapter(LocalDateTime.class,
                    (com.google.gson.JsonSerializer<LocalDateTime>) (src, type, context) ->
                            src == null ? null : new com.google.gson.JsonPrimitive(src.format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)))
            .registerTypeAdapter(LocalDateTime.class,
                    (com.google.gson.JsonDeserializer<LocalDateTime>) (json, type, context) ->
                            json == null || json.isJsonNull() ? null : LocalDateTime.parse(json.getAsString(), DateTimeFormatter.ISO_LOCAL_DATE_TIME))
            .create();

    private LocalStore() {
    }

    public static Path getDataDirectory() {
        return DATA_DIR;
    }

    public static synchronized void initialize() throws IOException {
        Files.createDirectories(DATA_DIR);
        ensureFile("printers.json", "[]");
        ensureFile("jobs.json", "[]");
        ensureFile("users.json", "[]");
        ensureFile("settings.json", "{}");
        ensureFile("activity.json", "[]");
        ensureFile("hardware-events.json", "[]");
    }

    private static void ensureFile(String name, String defaultContent) throws IOException {
        Path file = DATA_DIR.resolve(name);
        if (!Files.exists(file) || Files.size(file) == 0) {
            Files.writeString(file, defaultContent, StandardCharsets.UTF_8);
        }
    }

    public static synchronized <T> List<T> loadList(String name, Class<T> type) {
        try {
            initialize();
            String json = Files.readString(DATA_DIR.resolve(name), StandardCharsets.UTF_8);
            if (json.isBlank()) return new ArrayList<>();
            Type listType = TypeToken.getParameterized(List.class, type).getType();
            List<T> value = GSON.fromJson(json, listType);
            return value != null ? value : new ArrayList<>();
        } catch (IOException | JsonIOException | JsonSyntaxException e) {
            return new ArrayList<>();
        }
    }

    public static synchronized <T> void saveList(String name, List<T> values) throws IOException {
        initialize();
        writeAtomic(DATA_DIR.resolve(name), GSON.toJson(values));
    }

    public static synchronized Map<String, String> loadSettings() {
        try {
            initialize();
            String json = Files.readString(DATA_DIR.resolve("settings.json"), StandardCharsets.UTF_8);
            Map<String, String> value = GSON.fromJson(json, new TypeToken<Map<String, String>>() { }.getType());
            return value != null ? value : new LinkedHashMap<>();
        } catch (IOException | JsonIOException | JsonSyntaxException e) {
            return new LinkedHashMap<>();
        }
    }

    public static synchronized void saveSettings(Map<String, String> settings) throws IOException {
        initialize();
        writeAtomic(DATA_DIR.resolve("settings.json"), GSON.toJson(settings));
    }

    public static synchronized void resetDemoData() throws IOException {
        Files.createDirectories(DATA_DIR);
        Files.writeString(DATA_DIR.resolve("printers.json"), "[]", StandardCharsets.UTF_8);
        Files.writeString(DATA_DIR.resolve("jobs.json"), "[]", StandardCharsets.UTF_8);
        Files.writeString(DATA_DIR.resolve("users.json"), "[]", StandardCharsets.UTF_8);
        Files.writeString(DATA_DIR.resolve("settings.json"), "{}", StandardCharsets.UTF_8);
        Files.writeString(DATA_DIR.resolve("activity.json"), "[]", StandardCharsets.UTF_8);
        Files.writeString(DATA_DIR.resolve("hardware-events.json"), "[]", StandardCharsets.UTF_8);
    }

    public static Gson gson() {
        return GSON;
    }

    private static void writeAtomic(Path file, String content) throws IOException {
        Path temp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(temp, content, StandardCharsets.UTF_8);
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (java.nio.file.AtomicMoveNotSupportedException | java.nio.file.AccessDeniedException e) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }
}
