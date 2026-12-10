# Setup, Printer & Testing Guide

## 1. Prerequisites

- **Java**: JDK 17 or newer (`JAVA_HOME` configured)
- **Maven**: Apache Maven 3.8+
- **Database**: MySQL Server 8.0 & MySQL Workbench 8.0 CE

## 2. Database Setup (MySQL 8)

1. Ensure the `MySQL80` Windows service is running.
2. Open **MySQL Workbench** and run `database/schema.sql` (or let the application create `print_queue_db` automatically on first connection).
3. Configure credentials using **one** of these methods (never commit real passwords to Git):
   - Environment variables: `DB_HOST=localhost`, `DB_PORT=3306`, `DB_NAME=print_queue_db`, `DB_USER=root`, `DB_PASSWORD=<your_password>`
   - Or click **Configure DB** directly in the SmartPrint Login window.

## 3. Running Automated Tests

The test suite uses JUnit 5 and an in-memory H2 database configured in `MODE=MySQL` so tests run cleanly without altering your production `print_queue_db`:

```powershell
cd OfficePrintQueueManager
mvn test
```

Verified automated test scenarios:
- Admin & Employee BCrypt authentication + RBAC enforcement (`PrintQueueUnitTest`, `SmartPrintIntegrationTest`)
- FIFO queue ordering (`enqueue`, `dequeue`, `peek`, `isEmpty`, `size`, `displayQueue`)
- Mid-queue job cancellation & status persistence
- Application restart & recovery of `PENDING` and interrupted `PRINTING` jobs
- Invalid/corrupted PDF rejection via Apache PDFBox
- SHA-256 duplicate submission prevention
- Disconnected printer detection (`UNAVAILABLE` / `PRINTER_DISCONNECTED`)
- Disconnected ESP32 graceful fallback to Firmware Emulator

## 4. Demonstration Mode (No Physical Printer or ESP32 Required)

1. Launch the app via `.\run.bat` (or `mvn exec:java`).
2. Sign in with `admin / admin123` or `sarah / employee123`.
3. Select **Office Laser HP (Simulation)** or enable **Simulation Mode** in Settings.
4. Submit any valid `.pdf` file on **Submit Print Job** and observe:
   - Real-time FIFO queue updates on **Command Center** and **FIFO Queue**
   - Live 16×2 LCD, LEDs, and JSON-lines packets on **ESP32 Hardware**
   - Physical button simulation via **Button 1 - pause / resume** and **Button 2 - acknowledge alert**
   - Filtered audit records and CSV export on **Print History** and **Reports**
