# Smart Office Print Queue Manager — Mini-Project Report & Presentation

## 1. Project Abstract
In shared office and academic environments, multiple employees frequently send print requests simultaneously to shared USB or network printers, leading to unorganized printouts, duplicate submissions, lost documents, and uncertainty about printer status. The **Smart Office Print Queue Manager (SmartPrint)** solves this by combining a **Java 17 Swing desktop application**, a **MySQL 8 relational database**, an explicit **FIFO Queue data structure**, **Apache PDFBox** document rendering, and an **ESP32 IoT hardware monitor** with a 16×2 I2C LCD, LEDs, buzzer, and tactile push buttons.

## 2. Problem Statement
- Employees lack visibility into whether a shared printer is busy, offline, or holding pending jobs.
- Duplicate clicks generate wasted paper and toner.
- Without centralized persistent queueing, crashes or restarts lose pending print jobs.
- Hardware status is invisible from across the room without walking up to the printer PC.

## 3. Objectives
1. Implement role-based authentication (`Admin` and `Employee`) backed by BCrypt password hashing.
2. Manage all print requests in strict **First-In, First-Out (FIFO)** order using a synchronized queue synchronized with MySQL 8.
3. Support real PDF validation and OS print spooler execution via Apache PDFBox and `javax.print`, alongside a realistic Simulation Mode.
4. Provide a physical ESP32 status unit displaying job IDs, queue depth, LED states, audible completion/error alerts, and physical Pause/Acknowledge controls over JSON-lines USB serial (`jSerialComm`).

## 4. Existing System vs. Proposed System

| Aspect | Existing Ad-Hoc Printing | Proposed SmartPrint System |
|---|---|---|
| Job Ordering | Uncoordinated OS spooler races | Deterministic FIFO queue + atomic DB claiming |
| Duplicate Guard | None | SHA-256 content hash check prevents duplicate active jobs |
| Crash Recovery | Jobs lost if app closes | Startup recovery restores `PENDING` & interrupted jobs from MySQL |
| Status Visibility | Check PC manually | Desktop Command Center + live ESP32 16×2 LCD & LEDs |
| Audit & Reports | No employee attribution | Full MySQL history, search/date filters, & CSV export |

## 5. Hardware & Software Requirements

**Software**: JDK 17+, Java Swing + FlatLaf, Apache Maven, MySQL 8 & MySQL Workbench, Apache PDFBox 3, jSerialComm 2, jBCrypt, Gson, JUnit 5 + H2.  
**Hardware**: ESP32 DevKit, 16×2 I2C LCD (`0x27`), Green LED + 220 Ω, Red LED + 220 Ω, Buzzer, 2 Push Buttons, Breadboard, Jumper Wires, USB Printer (optional Simulation Mode supported).

## 6. Module Descriptions
1. **Authentication & User Management**: BCrypt login, session management, Admin-only registration/activation.
2. **Dashboard (Command Center)**: Live KPIs, FIFO Queue Pipeline, ESP32 Twin widget, Recent Activity stream.
3. **Printer Management**: `PrintServiceLookup` discovery, honest availability checks, default printer transactions.
4. **Print Job Submission**: PDFBox validation, page count detection, copies/page range/paper size, managed disk storage.
5. **FIFO Queue Engine**: `LinkedList`-backed `PrintQueue`, single-worker thread, pause/resume, cancellation.
6. **Actual Printing & Simulation**: `PDFPageable` + `DocPrintJob` + `PrintJobListener` spooler lifecycle tracking.
7. **Print History & Reports**: Search, Employee/Status/Date filtering, throughput KPIs, CSV export.
8. **ESP32 Hardware & Serial Bridge**: `jSerialComm` bidirectional JSON-lines protocol + UI Firmware Emulator.

## 7. OOP Concepts & Data Structure
- **Encapsulation**: Private entity fields + validation + hashed secrets.
- **Inheritance & Polymorphism**: Abstract `User` → `Admin` / `Employee` overriding RBAC behavior.
- **Abstraction**: `Printable`, `QueueOperations<T>`, `PrinterController`, `HardwareStateListener`.
- **Data Structure**: FIFO `Queue<PrintJob>` (`LinkedList<PrintJob>`) with `enqueue`, `dequeue`, `peek`, `isEmpty`, `size`, `displayQueue`, and `ReentrantLock` thread safety.

## 8. Future Enhancements
- Network REST/WebSocket submission portal so employees can submit PDFs from mobile or browser clients.
- Department print quotas and cost-per-page analytics.
- Bidirectional IPP/SNMP printer toner & paper-tray telemetry integration.
