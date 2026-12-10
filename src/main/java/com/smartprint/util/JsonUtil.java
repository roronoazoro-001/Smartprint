package com.smartprint.util;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;

/**
 * Shared JSON serialization helper for structured ESP32 JSON-lines communication.
 */
public final class JsonUtil {
    private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

    private JsonUtil() {
    }

    public static String toJson(Object obj) {
        return GSON.toJson(obj);
    }

    public static JsonObject parseObject(String jsonLine) {
        if (jsonLine == null || jsonLine.isBlank()) {
            return null;
        }
        try {
            var el = JsonParser.parseString(jsonLine.trim());
            return el.isJsonObject() ? el.getAsJsonObject() : null;
        } catch (JsonSyntaxException e) {
            return null;
        }
    }
}
