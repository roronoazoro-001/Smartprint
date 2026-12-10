package com.smartprint.hardware;

/**
 * Observer interface for real-time ESP32 LCD, LED, Buzzer, and JSON-lines serial telemetry updates.
 */
public interface HardwareStateListener {
    void onHardwareStateChanged(HardwareSnapshot snapshot);

    void onSerialPacket(String direction, String jsonLine);

    void onHardwareButtonTriggered(String buttonAction);

    record HardwareSnapshot(
            boolean physicalConnected,
            boolean simulationMode,
            String portName,
            int baudRate,
            String lcdLine1,
            String lcdLine2,
            boolean greenReadyLed,
            boolean amberPausedLed,
            boolean redBusyErrorLed,
            boolean errorAlertActive,
            String lastBuzzerPattern,
            String printerStatus,
            String currentJobCode,
            int queueSize
    ) {
    }
}
