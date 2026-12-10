package com.smartprint.model;

import java.time.LocalDateTime;

/**
 * Audit event persisted in Activity_Logs and rendered in the Dashboard Recent Activity stream.
 */
public class ActivityLog {
    public enum Source {
        APP, QUEUE, PRINTER, ESP32, SYSTEM
    }

    private long logId;
    private Integer userId;
    private Integer jobId;
    private String eventType;
    private String message;
    private Source source;
    private LocalDateTime createdAt;

    public ActivityLog() {
        this.source = Source.APP;
    }

    public ActivityLog(long logId, Integer userId, Integer jobId, String eventType,
                       String message, Source source, LocalDateTime createdAt) {
        this.logId = logId;
        this.userId = userId;
        this.jobId = jobId;
        this.eventType = eventType;
        this.message = message;
        this.source = source;
        this.createdAt = createdAt;
    }

    public long getLogId() {
        return logId;
    }

    public void setLogId(long logId) {
        this.logId = logId;
    }

    public Integer getUserId() {
        return userId;
    }

    public void setUserId(Integer userId) {
        this.userId = userId;
    }

    public Integer getJobId() {
        return jobId;
    }

    public void setJobId(Integer jobId) {
        this.jobId = jobId;
    }

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public Source getSource() {
        return source;
    }

    public void setSource(Source source) {
        this.source = source;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
