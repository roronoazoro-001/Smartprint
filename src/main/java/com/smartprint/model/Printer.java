package com.smartprint.model;

import java.time.LocalDateTime;

/**
 * Represents a registered physical, virtual, or simulated printer device.
 */
public class Printer {
    public enum ConnectionType {
        USB, NETWORK, VIRTUAL, SIMULATION
    }

    public enum PrinterStatus {
        READY, BUSY, UNAVAILABLE, UNKNOWN, SIMULATION
    }

    private int printerId;
    private String printerName;
    private String systemServiceName;
    private ConnectionType connectionType;
    private String portOrUri;
    private String location;
    private PrinterStatus status;
    private boolean isDefault;
    private boolean supportsColor;
    private LocalDateTime createdAt;

    public Printer() {
        this.connectionType = ConnectionType.USB;
        this.status = PrinterStatus.UNKNOWN;
        this.supportsColor = true;
    }

    public Printer(int printerId, String printerName, String systemServiceName,
                   ConnectionType connectionType, String portOrUri, String location,
                   PrinterStatus status, boolean isDefault, boolean supportsColor) {
        this.printerId = printerId;
        this.printerName = printerName;
        this.systemServiceName = systemServiceName;
        this.connectionType = connectionType;
        this.portOrUri = portOrUri;
        this.location = location;
        this.status = status;
        this.isDefault = isDefault;
        this.supportsColor = supportsColor;
    }

    public boolean isAvailableForPrinting() {
        return status == PrinterStatus.READY || status == PrinterStatus.SIMULATION || status == PrinterStatus.UNKNOWN;
    }

    public int getPrinterId() {
        return printerId;
    }

    public void setPrinterId(int printerId) {
        this.printerId = printerId;
    }

    public String getPrinterName() {
        return printerName;
    }

    public void setPrinterName(String printerName) {
        this.printerName = printerName;
    }

    public String getSystemServiceName() {
        return systemServiceName;
    }

    public void setSystemServiceName(String systemServiceName) {
        this.systemServiceName = systemServiceName;
    }

    public ConnectionType getConnectionType() {
        return connectionType;
    }

    public void setConnectionType(ConnectionType connectionType) {
        this.connectionType = connectionType;
    }

    public String getPortOrUri() {
        return portOrUri;
    }

    public void setPortOrUri(String portOrUri) {
        this.portOrUri = portOrUri;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public PrinterStatus getStatus() {
        return status;
    }

    public void setStatus(PrinterStatus status) {
        this.status = status;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public void setDefault(boolean aDefault) {
        isDefault = aDefault;
    }

    public boolean isSupportsColor() {
        return supportsColor;
    }

    public void setSupportsColor(boolean supportsColor) {
        this.supportsColor = supportsColor;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public String toString() {
        return printerName + " [" + status + "]";
    }
}
