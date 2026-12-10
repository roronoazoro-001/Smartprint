# ESP32 Hardware Connections & Firmware Guide

## 1. Bill of Materials

- 1 × ESP32 Development Board (ESP32-WROOM-32 / DevKit v1)
- 1 × 16×2 Character LCD with PCF8574 I2C Backpack (default address `0x27` or `0x3F`)
- 1 × Green LED (5mm) + 1 × 220 Ω current-limiting resistor
- 1 × Red LED (5mm) + 1 × 220 Ω current-limiting resistor
- 1 × 5V/3.3V Active Buzzer
- 2 × Tactile Push Buttons (4-pin momentary switches)
- Breadboard & Male-to-Male / Male-to-Female Jumper Wires
- Micro-USB / USB-C data cable (for flashing & serial link to PC)

## 2. GPIO Wiring Table

| Component | Pin / Terminal | ESP32 GPIO | Notes |
|---|---|---|---|
| 16×2 I2C LCD | `SDA` | **GPIO 21** | Default ESP32 I2C SDA |
| 16×2 I2C LCD | `SCL` | **GPIO 22** | Default ESP32 I2C SCL |
| 16×2 I2C LCD | `VCC` / `GND` | `VIN (5V)` / `GND` | Use `VIN` for crisp LCD backlight |
| Green LED | Anode (+) via 220 Ω | **GPIO 18** | Cathode (-) to `GND` |
| Red LED | Anode (+) via 220 Ω | **GPIO 19** | Cathode (-) to `GND` |
| Buzzer | Positive (+) | **GPIO 23** | Negative (-) to `GND` |
| Button 1 (Pause/Resume) | One side | **GPIO 25** | Other side to `GND` (`INPUT_PULLUP`) |
| Button 2 (Acknowledge) | One side | **GPIO 26** | Other side to `GND` (`INPUT_PULLUP`) |

> **Safety Note**: The ESP32 operates strictly at 3.3V logic and monitors print state over USB serial. **Never** connect the ESP32 to AC mains or internal high-voltage circuits of a physical printer.

## 3. LED Priority & Buzzer Behavior

- **LED Priority Rule**:
  1. **Error / Printer Disconnected OR Active Printing** → Red LED ON (`GPIO 19`), Green LED OFF.
  2. **Queue Paused** → Both LEDs OFF, LCD displays `PAUSED`.
  3. **Printer Ready & Queue Idle** → Green LED ON (`GPIO 18`), Red LED OFF.
- **Buzzer Patterns (`GPIO 23`)**:
  - **Job Completed**: Two short chimes (`100ms` ON, `80ms` OFF, `120ms` ON).
  - **Printing Error / Disconnection**: Three urgent alert beeps (`200ms` ON, `100ms` OFF × 3).
  - **Button Press**: Short tactile chirp (`60ms`).

## 4. Required Arduino Libraries & Flashing Instructions

1. Install **Arduino IDE 2.x** and add ESP32 Board Support (`https://espressif.github.io/arduino-esp32/package_esp32_index.json`).
2. In **Library Manager**, install:
   - `LiquidCrystal I2C` by Frank de Brabander
   - `ArduinoJson` by Benoit Blanchon (v6.21+ or v7.x)
3. Open `hardware/ESP32_Firmware/ESP32_PrintQueueMonitor/ESP32_PrintQueueMonitor.ino`.
4. Select board **ESP32 Dev Module** and your COM port, set Upload Speed `115200`, and click **Upload**.
5. Close Arduino Serial Monitor before connecting from Java (`jSerialComm` requires exclusive COM port access).

## 5. JSON-Lines Protocol (`115200` baud, `\n`-delimited)

- **Java → ESP32**:
  - `{"type":"HANDSHAKE","client":"SmartPrint-Java","protocol":"json-lines-v1"}`
  - `{"type":"JOB_UPDATE","jobId":101,"jobCode":"JOB-101","file":"Report.pdf","status":"PRINTING","queueSize":3}`
  - `{"type":"PRINTER_STATUS","status":"READY"}`
  - `{"type":"QUEUE_STATE","paused":false,"queueSize":3}`
  - `{"type":"ALERT","event":"JOB_COMPLETED","jobCode":"JOB-101"}`
- **ESP32 → Java**:
  - `{"type":"HELLO","firmware":"SmartPrint-ESP32","lcd":"16x2-I2C"}`
  - `{"type":"BUTTON_EVENT","button":"PAUSE"}`
  - `{"type":"BUTTON_EVENT","button":"ACK"}`
