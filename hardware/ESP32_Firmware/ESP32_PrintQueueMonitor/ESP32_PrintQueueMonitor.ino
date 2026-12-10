/*
 * Smart Office Print Queue Manager - ESP32 Hardware Monitor Firmware
 *
 * Components & GPIO Wiring:
 *   - 16x2 I2C LCD Display (0x27): SDA -> GPIO 21, SCL -> GPIO 22, VCC -> 5V/VIN (or 3.3V), GND -> GND
 *   - Green LED (Ready / Idle):    GPIO 18 -> 220 Ohm resistor -> Anode (+) -> GND
 *   - Red LED (Printing / Error):  GPIO 19 -> 220 Ohm resistor -> Anode (+) -> GND
 *   - Active/Passive Buzzer:       GPIO 23 -> (+) -> GND
 *   - Button 1 (Pause / Resume):   GPIO 25 <-> Button <-> GND (uses internal INPUT_PULLUP)
 *   - Button 2 (Acknowledge):      GPIO 26 <-> Button <-> GND (uses internal INPUT_PULLUP)
 *
 * Required Arduino Libraries:
 *   1. LiquidCrystal I2C (by Frank de Brabander)
 *   2. ArduinoJson (by Benoit Blanchon, v6.21+ or v7.x)
 */

#include <Wire.h>
#include <LiquidCrystal_I2C.h>
#include <ArduinoJson.h>

// Pin Definitions
constexpr int PIN_LCD_SDA   = 21;
constexpr int PIN_LCD_SCL   = 22;
constexpr int PIN_GREEN_LED = 18;
constexpr int PIN_RED_LED   = 19;
constexpr int PIN_BUZZER    = 23;
constexpr int PIN_BTN_PAUSE = 25;
constexpr int PIN_BTN_ACK   = 26;

constexpr unsigned long BAUD_RATE = 115200;
constexpr unsigned long DEBOUNCE_MS = 55;
constexpr unsigned long LCD_ROTATE_MS = 2200;
constexpr unsigned long SERIAL_TIMEOUT_MS = 30000;

LiquidCrystal_I2C lcd(0x27, 16, 2);

// State variables
String currentJobCode = "NONE";
String currentFile = "";
String currentStatus = "IDLE";
String printerStatus = "READY";
int queueSize = 0;
bool queuePaused = false;
bool errorAlertActive = false;
bool serialActive = false;
unsigned long lastSerialRxMs = 0;

// LCD alternating screen & scrolling
String serialLineBuffer = "";
unsigned long lastLcdRotateMs = 0;
int lcdPage = 0;
int scrollOffset = 0;

// Button debounce state
bool lastBtn1State = HIGH;
bool stableBtn1State = HIGH;
unsigned long lastBtn1DebounceMs = 0;

bool lastBtn2State = HIGH;
bool stableBtn2State = HIGH;
unsigned long lastBtn2DebounceMs = 0;

// Non-blocking buzzer state machine
int buzzerRemainingPulses = 0;
bool buzzerPinHigh = false;
unsigned long buzzerNextToggleMs = 0;
unsigned long buzzerOnDurationMs = 100;
unsigned long buzzerOffDurationMs = 80;

void startBuzzerPattern(int pulses, unsigned long onMs, unsigned long offMs) {
  buzzerRemainingPulses = pulses;
  buzzerOnDurationMs = onMs;
  buzzerOffDurationMs = offMs;
  buzzerPinHigh = true;
  digitalWrite(PIN_BUZZER, HIGH);
  buzzerNextToggleMs = millis() + onMs;
}

void updateBuzzer() {
  if (buzzerRemainingPulses <= 0 && !buzzerPinHigh) {
    return;
  }
  unsigned long now = millis();
  if ((long)(now - buzzerNextToggleMs) < 0) {
    return;
  }
  if (buzzerPinHigh) {
    digitalWrite(PIN_BUZZER, LOW);
    buzzerPinHigh = false;
    buzzerRemainingPulses--;
    if (buzzerRemainingPulses > 0) {
      buzzerNextToggleMs = now + buzzerOffDurationMs;
    }
  } else if (buzzerRemainingPulses > 0) {
    digitalWrite(PIN_BUZZER, HIGH);
    buzzerPinHigh = true;
    buzzerNextToggleMs = now + buzzerOnDurationMs;
  }
}

/*
 * LED Priority Rule:
 *   1. Error Alert OR Printer Unavailable/Disconnected OR Active Printing -> Red LED ON, Green OFF
 *   2. Queue Paused -> Both OFF (LCD shows PAUSED)
 *   3. Printer Ready & Queue Idle -> Green LED ON, Red OFF
 */
void updateLeds() {
  bool isPrinting = (currentStatus == "PRINTING");
  bool printerDown = (printerStatus == "UNAVAILABLE" || printerStatus == "DISCONNECTED");

  if (errorAlertActive || printerDown || isPrinting) {
    digitalWrite(PIN_RED_LED, HIGH);
    digitalWrite(PIN_GREEN_LED, LOW);
  } else if (queuePaused) {
    digitalWrite(PIN_RED_LED, LOW);
    digitalWrite(PIN_GREEN_LED, LOW);
  } else {
    digitalWrite(PIN_RED_LED, LOW);
    digitalWrite(PIN_GREEN_LED, HIGH);
  }
}

String pad16(const String& text) {
  if (text.length() >= 16) {
    return text.substring(0, 16);
  }
  String out = text;
  while (out.length() < 16) {
    out += ' ';
  }
  return out;
}

void renderLcd() {
  String line1;
  String line2;

  if (currentJobCode == "NONE" || currentStatus == "IDLE") {
    if (lcdPage % 2 == 0) {
      line1 = "SMART PRINT MGR ";
      char buf[17];
      snprintf(buf, sizeof(buf), "QUEUE:%02d %-7s", queueSize, queuePaused ? "PAUSED" : printerStatus.c_str());
      line2 = String(buf);
    } else {
      line1 = "PRINTER: " + printerStatus;
      line2 = serialActive ? "USB LINK: ACTIVE" : "WAITING JAVA PC ";
    }
  } else {
    if (lcdPage % 2 == 0) {
      line1 = "JOB: " + currentJobCode;
      line2 = "STATUS: " + currentStatus;
    } else {
      // Scroll long filename across line 1
      String fname = currentFile.length() > 0 ? currentFile : currentJobCode;
      if (fname.length() <= 16) {
        line1 = fname;
      } else {
        if (scrollOffset + 16 > (int)fname.length()) {
          scrollOffset = 0;
        }
        line1 = fname.substring(scrollOffset, scrollOffset + 16);
        scrollOffset++;
      }
      char buf[17];
      snprintf(buf, sizeof(buf), "QUEUE: %02d %-6s", queueSize, queuePaused ? "HOLD" : "FIFO");
      line2 = String(buf);
    }
  }

  lcd.setCursor(0, 0);
  lcd.print(pad16(line1));
  lcd.setCursor(0, 1);
  lcd.print(pad16(line2));
}

void sendButtonEvent(const char* buttonName) {
  StaticJsonDocument<128> doc;
  doc["type"] = "BUTTON_EVENT";
  doc["button"] = buttonName;
  serializeJson(doc, Serial);
  Serial.println();
}

void sendHello() {
  StaticJsonDocument<128> doc;
  doc["type"] = "HELLO";
  doc["firmware"] = "SmartPrint-ESP32";
  doc["lcd"] = "16x2-I2C";
  serializeJson(doc, Serial);
  Serial.println();
}

void handleJsonLine(const String& line) {
  StaticJsonDocument<512> doc;
  DeserializationError err = deserializeJson(doc, line);
  if (err) {
    return;
  }

  serialActive = true;
  lastSerialRxMs = millis();

  const char* typeC = doc["type"];
  if (!typeC) {
    return;
  }
  String type = String(typeC);

  if (type == "HANDSHAKE") {
    sendHello();
  } else if (type == "JOB_UPDATE") {
    currentJobCode = doc["jobCode"] | "NONE";
    currentFile = doc["file"] | "";
    currentStatus = doc["status"] | "IDLE";
    queueSize = doc["queueSize"] | 0;
    scrollOffset = 0;
    if (currentStatus == "FAILED") {
      errorAlertActive = true;
      startBuzzerPattern(3, 200, 100);
    } else if (currentStatus == "COMPLETED") {
      startBuzzerPattern(2, 100, 80);
    }
  } else if (type == "PRINTER_STATUS") {
    printerStatus = doc["status"] | "UNKNOWN";
    if (printerStatus == "UNAVAILABLE" || printerStatus == "DISCONNECTED") {
      errorAlertActive = true;
      startBuzzerPattern(3, 180, 100);
    } else if (printerStatus == "READY" || printerStatus == "SIMULATION") {
      errorAlertActive = false;
    }
  } else if (type == "QUEUE_STATE") {
    queuePaused = doc["paused"] | false;
    queueSize = doc["queueSize"] | queueSize;
  } else if (type == "ALERT") {
    String event = doc["event"] | "";
    if (event == "JOB_COMPLETED") {
      startBuzzerPattern(2, 100, 80);
    } else if (event == "PRINT_ERROR") {
      errorAlertActive = true;
      startBuzzerPattern(3, 200, 100);
    } else if (event == "TEST_BUZZER") {
      startBuzzerPattern(1, 140, 60);
    }
  } else if (type == "ALERT_ACK") {
    errorAlertActive = false;
  }

  updateLeds();
  renderLcd();
}

void pollButtons() {
  unsigned long now = millis();

  bool reading1 = digitalRead(PIN_BTN_PAUSE);
  if (reading1 != lastBtn1State) {
    lastBtn1DebounceMs = now;
  }
  if ((now - lastBtn1DebounceMs) > DEBOUNCE_MS) {
    if (reading1 != stableBtn1State) {
      stableBtn1State = reading1;
      if (stableBtn1State == LOW) {
        sendButtonEvent("PAUSE");
        startBuzzerPattern(1, 60, 40);
      }
    }
  }
  lastBtn1State = reading1;

  bool reading2 = digitalRead(PIN_BTN_ACK);
  if (reading2 != lastBtn2State) {
    lastBtn2DebounceMs = now;
  }
  if ((now - lastBtn2DebounceMs) > DEBOUNCE_MS) {
    if (reading2 != stableBtn2State) {
      stableBtn2State = reading2;
      if (stableBtn2State == LOW) {
        errorAlertActive = false;
        updateLeds();
        sendButtonEvent("ACK");
        startBuzzerPattern(1, 60, 40);
      }
    }
  }
  lastBtn2State = reading2;
}

void setup() {
  Serial.begin(BAUD_RATE);
  Wire.begin(PIN_LCD_SDA, PIN_LCD_SCL);

  pinMode(PIN_GREEN_LED, OUTPUT);
  pinMode(PIN_RED_LED, OUTPUT);
  pinMode(PIN_BUZZER, OUTPUT);
  pinMode(PIN_BTN_PAUSE, INPUT_PULLUP);
  pinMode(PIN_BTN_ACK, INPUT_PULLUP);

  digitalWrite(PIN_GREEN_LED, HIGH);
  digitalWrite(PIN_RED_LED, LOW);
  digitalWrite(PIN_BUZZER, LOW);

  lcd.init();
  lcd.backlight();
  renderLcd();

  startBuzzerPattern(1, 80, 40);
  sendHello();
}

void loop() {
  while (Serial.available() > 0) {
    char c = (char)Serial.read();
    if (c == '\n') {
      serialLineBuffer.trim();
      if (serialLineBuffer.length() > 0) {
        handleJsonLine(serialLineBuffer);
      }
      serialLineBuffer = "";
    } else if (c != '\r') {
      if (serialLineBuffer.length() < 512) {
        serialLineBuffer += c;
      }
    }
  }

  pollButtons();
  updateBuzzer();

  unsigned long now = millis();
  if (serialActive && (now - lastSerialRxMs) > SERIAL_TIMEOUT_MS) {
    serialActive = false;
  }

  if ((now - lastLcdRotateMs) >= LCD_ROTATE_MS) {
    lastLcdRotateMs = now;
    lcdPage++;
    renderLcd();
  }
}
