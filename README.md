# SMARTPRINT

SmartPrint is a complete local office print queue manager built with Java 17 and Java Swing. It includes a real FIFO implementation, printer management, print history, reports, PDF submission, and an interactive ESP32 firmware emulator.

## Local-first data

No MySQL, JDBC server, SQL database, cloud database, or paid service is used. Data is automatically stored in JSON files under:

```text
data/
```

## Run

### Windows

Double-click `run.bat`, or run:

```powershell
mvn exec:java
```

### Demo accounts

- Administrator: `admin` / `admin123`
- Employee: `sarah` / `employee123`
- Employee: `alex` / `employee123`

## Main modules

- Command Center
- Submit Print Job
- FIFO Queue
- Print History
- Printers
- ESP32 Hardware simulation
- Reports
- User Management
- Settings

## ESP32

The application starts in simulation mode and clearly labels all ESP32 state as simulated. USB serial support is available through jSerialComm for a future/attached physical ESP32. No physical device is reported as connected unless serial communication actually succeeds.

## Tests

```powershell
mvn test
```

The test suite validates queue behavior, integration flows, printer state, ESP32 fallback, reports, and local persistence.
