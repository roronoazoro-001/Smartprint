-- =============================================================================
-- Smart Office Print Queue Manager - Sample Seed Data
-- Note: Demo account passwords below are hashed with BCrypt ($2a$10$...).
-- Default credentials for testing:
--   Admin:    admin / admin123
--   Employee: sarah / employee123
--   Employee: alex  / employee123
-- =============================================================================

USE print_queue_db;

INSERT INTO Users (username, full_name, email, password_hash, role, department, is_active)
VALUES
    ('admin', 'Marcus Vance', 'admin@smartprint.local', '$2a$10$jqmiDopL1CMPPelf1ThQAu3wd0NhYhkV.GckmSsJWVymUmSWAJ8Ja', 'ADMIN', 'IT Operations', TRUE),
    ('sarah', 'Sarah Chen', 'sarah.chen@smartprint.local', '$2a$10$EhjGpz2ouG9sfIb/I2usKujhBrCukn48UaFB.0XfJw.mkBWuB8NlW', 'EMPLOYEE', 'Operations', TRUE),
    ('alex', 'Alex Rivera', 'alex.rivera@smartprint.local', '$2a$10$EhjGpz2ouG9sfIb/I2usKujhBrCukn48UaFB.0XfJw.mkBWuB8NlW', 'EMPLOYEE', 'Engineering', TRUE)
ON DUPLICATE KEY UPDATE full_name = VALUES(full_name);

INSERT INTO Printers (printer_name, system_service_name, connection_type, port_or_uri, location, status, is_default, supports_color)
VALUES
    ('Office Laser HP (Simulation)', 'SMARTPRINT_SIMULATOR', 'SIMULATION', 'SIM-01', 'Floor 2 - Print Hub', 'SIMULATION', TRUE, TRUE)
ON DUPLICATE KEY UPDATE printer_name = VALUES(printer_name);

INSERT INTO Print_Settings (setting_key, setting_value, description)
VALUES
    ('simulation_mode', 'true', 'Use simulated physical printing when no hardware printer is selected'),
    ('auto_process_queue', 'true', 'Automatically dispatch the next FIFO pending job when worker is idle'),
    ('queue_paused', 'false', 'Global FIFO queue pause state'),
    ('max_copies', '100', 'Maximum copies permitted per job submission'),
    ('esp32_baud_rate', '115200', 'USB serial baud rate for ESP32 hardware monitor'),
    ('esp32_auto_reconnect', 'true', 'Automatically attempt to reconnect to last selected COM port'),
    ('duplicate_guard_seconds', '120', 'Block identical file hash re-submission by same user while active')
ON DUPLICATE KEY UPDATE description = VALUES(description);
