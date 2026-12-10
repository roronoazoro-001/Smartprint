# System Architecture — Smart Office Print Queue Manager

## 1. Layered Architecture

The codebase separates responsibilities cleanly across six layers:

1. **UI Layer (`com.smartprint.ui`)**: Java Swing + FlatLaf dark theme (`LoginFrame`, `MainFrame`, 9 workspace panels, custom `RoundedPanel`, `StatusBadge`, `LcdEmulatorPanel`).
2. **Service Layer (`com.smartprint.service`)**: Business logic, RBAC enforcement, FIFO worker coordination (`PrintQueueService`), OS printer discovery (`PrinterService`), PDF spooler execution (`PrintService`), authentication (`AuthenticationService`), and analytics (`ReportService`).
3. **Data Structure Layer (`com.smartprint.queue`)**: Thread-safe `PrintQueue` implementing `QueueOperations<PrintJob>` backed by `java.util.LinkedList<PrintJob>` and a `ReentrantLock`.
4. **Hardware Layer (`com.smartprint.hardware`)**: `ESP32Connection` (`jSerialComm` + Firmware Emulator fallback), `SerialMessageHandler` (JSON-lines serializer/parser), and `HardwareStateListener` observer pattern.
5. **DAO & Database Layer (`com.smartprint.dao`, `com.smartprint.database`)**: `PreparedStatement`-only JDBC repositories (`UserDAO`, `PrinterDAO`, `PrintJobDAO`, `SettingsDAO`, `ActivityLogDAO`) with explicit JDBC transactions (`setAutoCommit(false)` / `commit()` / `rollback()`).
6. **Domain Model Layer (`com.smartprint.model`)**: Encapsulated entities (`User`, `Admin`, `Employee`, `Printer`, `PrintJob`, `ActivityLog`) and `Printable` interface.

## 2. Object-Oriented Programming Implementation

- **Encapsulation**: All model fields are `private` with validation inside setters/methods (e.g., `PrintJob.validatePrintable()`). Passwords are stored exclusively as BCrypt hashes (`PasswordUtil`).
- **Inheritance**: `Admin extends User` and `Employee extends User` inherit shared identity/session fields and override role-specific behavior.
- **Polymorphism**: `User` declares abstract permission contracts (`canManageUsers()`, `canManagePrinters()`, `canControlQueue()`, `canConfigureHardware()`, `getPermissionSummary()`) overridden differently by `Admin` and `Employee`. `PrinterController` allows uniform dispatch across physical and simulated print paths.
- **Abstraction**: Three core abstractions (`Printable`, `QueueOperations<T>`, `PrinterController`) and abstract `User` define contracts used directly by services and UI.

## 3. FIFO Queue & Concurrency Guarantees

- **Strict FIFO Order**: Jobs are ordered by `(submitted_at ASC, job_id ASC)` in MySQL and inserted into `LinkedList<PrintJob>`.
- **Single Worker + Atomic Claim**: `PrintQueueService` executes jobs on a single-threaded daemon `ExecutorService` guarded by `AtomicBoolean processing` AND an atomic DB transition:
  `UPDATE Print_Jobs SET status='PRINTING' WHERE job_id=? AND status='PENDING'`.
  Two workers can never process the same job even under concurrent triggers.
- **Crash & Restart Recovery**: On startup, `PrintJobDAO.recoverPendingJobs()` resets any interrupted `PRINTING` rows back to `PENDING` and reloads all `PENDING` jobs in FIFO order into `PrintQueue`.
- **Duplicate Prevention**: `FileStorageUtil` hashes each uploaded PDF with SHA-256. `PrintJobDAO.hasRecentDuplicateActiveJob` blocks identical active or recently submitted files by the same user within the configured guard window.

## 4. Printing Completion Semantics & Limitations

Standard Java `javax.print.DocPrintJob` with `PrintJobAdapter` reports OS spooler events (`printDataTransferCompleted`, `printJobCompleted`, `printJobFailed`, `printJobCanceled`). Because most consumer USB printer drivers do not return physical paper-exit optical sensor telemetry to the OS spooler, `PrintService` accurately records `spooler_status` (`SPOOLER_JOB_COMPLETED`, `SPOOLER_DATA_TRANSFERRED`, or `SIMULATED_PRINT_COMPLETE`) rather than assuming a button click equals printed paper.
