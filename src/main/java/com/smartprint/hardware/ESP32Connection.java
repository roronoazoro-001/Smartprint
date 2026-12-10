package com.smartprint.hardware;

import com.fazecast.jSerialComm.SerialPort;
import com.smartprint.config.AppConfig;
import com.smartprint.hardware.HardwareStateListener.HardwareSnapshot;
import com.smartprint.hardware.SerialMessageHandler.IncomingHardwareMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Manages USB serial communication with the ESP32 via jSerialComm, while seamlessly providing
 * a faithful Firmware Emulator / Simulation Mode when physical hardware is disconnected.
 */
public class ESP32Connection {
    private static final Logger log = LoggerFactory.getLogger(ESP32Connection.class);

    private final SerialMessageHandler messageHandler = new SerialMessageHandler();
    private final List<HardwareStateListener> listeners = new CopyOnWriteArrayList<>();
    private final List<String> recentPackets = Collections.synchronizedList(new ArrayList<>());

    private SerialPort activePort;
    private PrintWriter serialWriter;
    private Thread readerThread;
    private volatile boolean running;
    private volatile boolean autoReconnect = true;
    private String lastPortName = "SIMULATION";
    private int baudRate = AppConfig.getEsp32BaudRate();

    // Hardware twin state (mirrored to both physical ESP32 and UI emulator)
    private volatile String lcdLine1 = "SMART PRINT MGR";
    private volatile String lcdLine2 = "Q:00 READY";
    private volatile boolean greenReadyLed = true;
    private volatile boolean amberPausedLed = false;
    private volatile boolean redBusyErrorLed = false;
    private volatile boolean errorAlertActive = false;
    private volatile String lastBuzzerPattern = "IDLE";
    private volatile String printerStatus = "READY";
    private volatile String currentJobCode = "NONE";
    private volatile int currentQueueSize = 0;
    private volatile boolean queuePaused = false;
    private volatile boolean activePrinting = false;

    private final ScheduledExecutorService reconnectScheduler = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread t = new Thread(r, "esp32-reconnect");
        t.setDaemon(true);
        return t;
    });

    public ESP32Connection() {
        recordPacket("EMULATOR", "{\"event\":\"SYSTEM_READY\",\"message\":\"ESP32 firmware emulator initialized\",\"job_code\":null}");
        reconnectScheduler.scheduleWithFixedDelay(this::attemptAutoReconnectIfNeeded, 8, 8, TimeUnit.SECONDS);
    }

    public void addListener(HardwareStateListener listener) {
        if (listener != null) {
            listeners.add(listener);
            listener.onHardwareStateChanged(getSnapshot());
        }
    }

    public void removeListener(HardwareStateListener listener) {
        listeners.remove(listener);
    }

    public List<PortDescriptor> discoverPorts() {
        List<PortDescriptor> ports = new ArrayList<>();
        try {
            SerialPort[] commPorts = SerialPort.getCommPorts();
            for (SerialPort p : commPorts) {
                ports.add(new PortDescriptor(p.getSystemPortName(), p.getDescriptivePortName()));
            }
        } catch (Throwable t) {
            log.warn("Serial port discovery warning: {}", t.getMessage());
        }
        return ports;
    }

    public synchronized boolean connect(String portName, int baud) {
        disconnectInternal(false);
        if (portName == null || portName.isBlank() || "SIMULATION".equalsIgnoreCase(portName)) {
            this.lastPortName = "SIMULATION";
            notifyStateChanged();
            return true;
        }

        this.lastPortName = portName;
        this.baudRate = baud > 0 ? baud : 115200;

        try {
            SerialPort port = SerialPort.getCommPort(portName);
            port.setBaudRate(this.baudRate);
            port.setNumDataBits(8);
            port.setNumStopBits(SerialPort.ONE_STOP_BIT);
            port.setParity(SerialPort.NO_PARITY);
            port.setComPortTimeouts(SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 1000, 1000);

            if (!port.openPort()) {
                log.warn("Failed to open serial port {}", portName);
                notifyStateChanged();
                return false;
            }

            this.activePort = port;
            this.serialWriter = new PrintWriter(new OutputStreamWriter(port.getOutputStream(), StandardCharsets.UTF_8), true);
            this.running = true;

            this.readerThread = new Thread(() -> readLoop(port), "esp32-serial-reader");
            this.readerThread.setDaemon(true);
            this.readerThread.start();

            sendHandshake();
            pushCurrentStateToHardware();
            notifyStateChanged();
            return true;
        } catch (Throwable e) {
            log.error("Error connecting to ESP32 on {}: {}", portName, e.getMessage());
            disconnectInternal(false);
            return false;
        }
    }

    public synchronized void disconnect() {
        this.lastPortName = "SIMULATION";
        disconnectInternal(true);
    }

    private synchronized void disconnectInternal(boolean resetPortToSim) {
        running = false;
        if (readerThread != null) {
            readerThread.interrupt();
            readerThread = null;
        }
        if (serialWriter != null) {
            try {
                serialWriter.close();
            } catch (Exception ignored) {
            }
            serialWriter = null;
        }
        if (activePort != null) {
            try {
                activePort.closePort();
            } catch (Exception ignored) {
            }
            activePort = null;
        }
        if (resetPortToSim) {
            lastPortName = "SIMULATION";
        }
        notifyStateChanged();
    }

    private void attemptAutoReconnectIfNeeded() {
        if (!autoReconnect || isPhysicalConnected() || "SIMULATION".equalsIgnoreCase(lastPortName)) {
            return;
        }
        for (PortDescriptor pd : discoverPorts()) {
            if (pd.portName().equalsIgnoreCase(lastPortName)) {
                log.info("ESP32 port {} reappeared; attempting auto-reconnect.", lastPortName);
                connect(lastPortName, baudRate);
                break;
            }
        }
    }

    private void readLoop(SerialPort port) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(port.getInputStream(), StandardCharsets.UTF_8))) {
            while (running && port.isOpen()) {
                try {
                    String line = reader.readLine();
                    if (line == null) {
                        break;
                    }
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty()) {
                        handleIncomingJsonLine(trimmed);
                    }
                } catch (IOException timeoutOrIo) {
                    if (!port.isOpen()) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("ESP32 serial reader terminated: {}", e.getMessage());
        } finally {
            if (running) {
                log.warn("ESP32 disconnected unexpectedly; falling back to simulation mode.");
                disconnectInternal(false);
            }
        }
    }

    public void handleIncomingJsonLine(String jsonLine) {
        recordPacket("RX", jsonLine);
        IncomingHardwareMessage msg = messageHandler.parseIncomingLine(jsonLine);
        if (msg == null) {
            log.debug("Ignored invalid/non-JSON serial line: {}", jsonLine);
            return;
        }
        if ("BUTTON_EVENT".equals(msg.type()) && msg.button() != null) {
            if ("ACK".equals(msg.button())) {
                acknowledgeAlert();
            }
            for (HardwareStateListener listener : listeners) {
                listener.onHardwareButtonTriggered(msg.button());
            }
        }
    }

    public void simulateButtonPress(String buttonAction) {
        String json = "{\"type\":\"BUTTON_EVENT\",\"button\":\"" + buttonAction + "\"}";
        handleIncomingJsonLine(json);
    }

    public void sendHandshake() {
        sendRawJsonLine(messageHandler.buildHandshakePacket());
    }

    public void triggerTestBuzzer() {
        lastBuzzerPattern = "TEST_BEEP";
        sendRawJsonLine(messageHandler.buildAlertPacket("TEST_BUZZER", currentJobCode));
        notifyStateChanged();
    }

    public void updateJobState(int jobId, String jobCode, String fileName, String status, int queueSize) {
        this.currentJobCode = (jobCode == null || jobCode.isBlank()) ? "NONE" : jobCode;
        this.currentQueueSize = Math.max(0, queueSize);
        this.activePrinting = "PRINTING".equalsIgnoreCase(status);

        if ("FAILED".equalsIgnoreCase(status)) {
            this.errorAlertActive = true;
            this.lastBuzzerPattern = "ERROR_TRIPLE_BEEP";
        } else if ("COMPLETED".equalsIgnoreCase(status)) {
            this.lastBuzzerPattern = "COMPLETION_CHIME";
        }

        if ("NONE".equals(this.currentJobCode) || "IDLE".equalsIgnoreCase(status)) {
            this.lcdLine1 = "SMART PRINT MGR";
            this.lcdLine2 = String.format("Q:%02d %s", this.currentQueueSize, queuePaused ? "PAUSED" : "READY");
        } else {
            this.lcdLine1 = fit16("JOB:" + this.currentJobCode + " " + safeShortName(fileName));
            this.lcdLine2 = fit16(String.format("Q:%d %s", this.currentQueueSize, formatStatusLabel(status)));
        }
        recomputeLedPriority();

        sendRawJsonLine(messageHandler.buildJobUpdatePacket(jobId, this.currentJobCode, fileName, status, this.currentQueueSize));
        notifyStateChanged();
    }

    public void updatePrinterStatus(String status) {
        this.printerStatus = status != null ? status.toUpperCase() : "UNKNOWN";
        if ("UNAVAILABLE".equals(this.printerStatus) || "DISCONNECTED".equals(this.printerStatus)) {
            this.errorAlertActive = true;
        } else if ("READY".equals(this.printerStatus) || "SIMULATION".equals(this.printerStatus)) {
            if (!activePrinting) {
                this.errorAlertActive = false;
            }
        }
        recomputeLedPriority();
        sendRawJsonLine(messageHandler.buildPrinterStatusPacket(this.printerStatus));
        notifyStateChanged();
    }

    public void updateQueuePauseState(boolean paused, int queueSize) {
        this.queuePaused = paused;
        this.currentQueueSize = Math.max(0, queueSize);
        if (!activePrinting) {
            this.lcdLine1 = "SMART PRINT MGR";
            this.lcdLine2 = fit16(String.format("Q:%02d %s", this.currentQueueSize, paused ? "PAUSED" : "READY"));
        }
        recomputeLedPriority();
        sendRawJsonLine(messageHandler.buildQueueStatePacket(paused, this.currentQueueSize));
        notifyStateChanged();
    }

    public void sendJobAlert(String event, String jobCode) {
        if ("PRINT_ERROR".equalsIgnoreCase(event)) {
            this.errorAlertActive = true;
            this.lastBuzzerPattern = "ERROR_TRIPLE_BEEP";
        } else if ("JOB_COMPLETED".equalsIgnoreCase(event)) {
            this.lastBuzzerPattern = "COMPLETION_CHIME";
        }
        recomputeLedPriority();
        sendRawJsonLine(messageHandler.buildAlertPacket(event, jobCode));
        notifyStateChanged();
    }

    public void acknowledgeAlert() {
        this.errorAlertActive = false;
        this.lastBuzzerPattern = "ACKNOWLEDGED";
        recomputeLedPriority();
        sendRawJsonLine("{\"type\":\"ALERT_ACK\",\"status\":\"CLEARED\"}");
        notifyStateChanged();
    }

    /**
     * Explicit LED priority rule:
     * 1. Error/Disconnected OR Active Printing -> Red LED ON (GPIO 19)
     * 2. Queue Paused (when no error/printing) -> Amber virtual indicator ON, Green OFF
     * 3. Printer Ready & Queue Idle -> Green LED ON (GPIO 18)
     */
    private void recomputeLedPriority() {
        if (errorAlertActive || activePrinting || "UNAVAILABLE".equalsIgnoreCase(printerStatus)) {
            redBusyErrorLed = true;
            greenReadyLed = false;
            amberPausedLed = queuePaused;
        } else if (queuePaused) {
            redBusyErrorLed = false;
            greenReadyLed = false;
            amberPausedLed = true;
        } else {
            redBusyErrorLed = false;
            amberPausedLed = false;
            greenReadyLed = true;
        }
    }

    private void pushCurrentStateToHardware() {
        sendRawJsonLine(messageHandler.buildPrinterStatusPacket(printerStatus));
        sendRawJsonLine(messageHandler.buildQueueStatePacket(queuePaused, currentQueueSize));
    }

    private synchronized void sendRawJsonLine(String jsonLine) {
        if (jsonLine == null || jsonLine.isBlank()) {
            return;
        }
        if (isPhysicalConnected() && serialWriter != null) {
            try {
                serialWriter.println(jsonLine);
                serialWriter.flush();
                recordPacket("TX", jsonLine);
                return;
            } catch (Exception e) {
                log.warn("Failed sending to ESP32 over serial: {}", e.getMessage());
                disconnectInternal(false);
            }
        }
        recordPacket("SIM-TX", jsonLine);
    }

    private void recordPacket(String direction, String jsonLine) {
        synchronized (recentPackets) {
            recentPackets.add(jsonLine);
            if (recentPackets.size() > 100) {
                recentPackets.remove(0);
            }
        }
        for (HardwareStateListener listener : listeners) {
            listener.onSerialPacket(direction, jsonLine);
        }
    }

    private void notifyStateChanged() {
        HardwareSnapshot snap = getSnapshot();
        for (HardwareStateListener listener : listeners) {
            listener.onHardwareStateChanged(snap);
        }
    }

    public HardwareSnapshot getSnapshot() {
        boolean connected = isPhysicalConnected();
        return new HardwareSnapshot(
                connected,
                !connected,
                connected ? lastPortName : "SIMULATION",
                baudRate,
                lcdLine1,
                lcdLine2,
                greenReadyLed,
                amberPausedLed,
                redBusyErrorLed,
                errorAlertActive,
                lastBuzzerPattern,
                printerStatus,
                currentJobCode,
                currentQueueSize
        );
    }

    public List<String> getRecentPackets() {
        synchronized (recentPackets) {
            return new ArrayList<>(recentPackets);
        }
    }

    public boolean isPhysicalConnected() {
        return activePort != null && activePort.isOpen() && running;
    }

    public void setAutoReconnect(boolean autoReconnect) {
        this.autoReconnect = autoReconnect;
    }

    public boolean isAutoReconnect() {
        return autoReconnect;
    }

    public void shutdown() {
        autoReconnect = false;
        disconnectInternal(true);
        reconnectScheduler.shutdownNow();
    }

    private String fit16(String s) {
        if (s == null) {
            return "";
        }
        return s.length() <= 16 ? s : s.substring(0, 16);
    }

    private String safeShortName(String name) {
        if (name == null) {
            return "";
        }
        return name.replace(".pdf", "").replace(".PDF", "");
    }

    private String formatStatusLabel(String status) {
        if (status == null) {
            return "READY";
        }
        return switch (status.toUpperCase()) {
            case "PRINTING" -> "Printing";
            case "PENDING" -> "Pending";
            case "COMPLETED" -> "Completed";
            case "FAILED" -> "Failed";
            case "CANCELLED" -> "Cancelled";
            case "PAUSED" -> "Paused";
            default -> status;
        };
    }

    public record PortDescriptor(String portName, String description) {
        @Override
        public String toString() {
            return portName + " - " + description;
        }
    }
}
