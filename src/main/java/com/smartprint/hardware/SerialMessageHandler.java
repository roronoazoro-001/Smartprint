package com.smartprint.hardware;

import com.google.gson.JsonObject;
import com.smartprint.util.JsonUtil;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Builds and parses structured newline-delimited JSON-lines messages
 * between Java and the ESP32 hardware monitor.
 */
public class SerialMessageHandler {

    public String buildJobUpdatePacket(int jobId, String jobCode, String fileName, String status, int queueSize) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "JOB_UPDATE");
        payload.put("jobId", jobId);
        payload.put("jobCode", jobCode);
        payload.put("file", truncateForLcd(fileName, 24));
        payload.put("status", status);
        payload.put("queueSize", queueSize);
        return JsonUtil.toJson(payload);
    }

    public String buildPrinterStatusPacket(String status) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "PRINTER_STATUS");
        payload.put("status", status);
        return JsonUtil.toJson(payload);
    }

    public String buildQueueStatePacket(boolean paused, int queueSize) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "QUEUE_STATE");
        payload.put("paused", paused);
        payload.put("queueSize", queueSize);
        return JsonUtil.toJson(payload);
    }

    public String buildAlertPacket(String event, String jobCode) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "ALERT");
        payload.put("event", event);
        payload.put("jobCode", jobCode);
        return JsonUtil.toJson(payload);
    }

    public String buildHandshakePacket() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("type", "HANDSHAKE");
        payload.put("client", "SmartPrint-Java");
        payload.put("protocol", "json-lines-v1");
        return JsonUtil.toJson(payload);
    }

    public IncomingHardwareMessage parseIncomingLine(String rawLine) {
        JsonObject obj = JsonUtil.parseObject(rawLine);
        if (obj == null || !obj.has("type")) {
            return null;
        }
        String type = obj.get("type").getAsString().trim().toUpperCase();
        String button = obj.has("button") && !obj.get("button").isJsonNull()
                ? obj.get("button").getAsString().trim().toUpperCase()
                : null;
        String status = obj.has("status") && !obj.get("status").isJsonNull()
                ? obj.get("status").getAsString().trim().toUpperCase()
                : null;
        String firmware = obj.has("firmware") && !obj.get("firmware").isJsonNull()
                ? obj.get("firmware").getAsString()
                : null;
        return new IncomingHardwareMessage(type, button, status, firmware, rawLine.trim());
    }

    private String truncateForLcd(String text, int maxLen) {
        if (text == null) {
            return "";
        }
        return text.length() <= maxLen ? text : text.substring(0, maxLen);
    }

    public record IncomingHardwareMessage(
            String type,
            String button,
            String status,
            String firmware,
            String rawJson
    ) {
    }
}
