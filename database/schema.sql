-- =============================================================================
-- Smart Office Print Queue Manager - MySQL 8 Database Schema
-- =============================================================================

CREATE DATABASE IF NOT EXISTS print_queue_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE print_queue_db;

-- 1. Users Table (Supports Admin and Employee roles with BCrypt password hashes)
CREATE TABLE IF NOT EXISTS Users (
    user_id INT AUTO_INCREMENT PRIMARY KEY,
    username VARCHAR(50) NOT NULL UNIQUE,
    full_name VARCHAR(100) NOT NULL,
    email VARCHAR(120) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    role ENUM('ADMIN', 'EMPLOYEE') NOT NULL DEFAULT 'EMPLOYEE',
    department VARCHAR(80) NOT NULL DEFAULT 'General',
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. Printers Table (Registered OS PrintService and Simulation printers)
CREATE TABLE IF NOT EXISTS Printers (
    printer_id INT AUTO_INCREMENT PRIMARY KEY,
    printer_name VARCHAR(120) NOT NULL,
    system_service_name VARCHAR(200) NOT NULL UNIQUE,
    connection_type ENUM('USB', 'NETWORK', 'VIRTUAL', 'SIMULATION') NOT NULL DEFAULT 'USB',
    port_or_uri VARCHAR(150) NOT NULL DEFAULT 'LOCAL',
    location VARCHAR(100) NOT NULL DEFAULT 'Main Office',
    status ENUM('READY', 'BUSY', 'UNAVAILABLE', 'UNKNOWN', 'SIMULATION') NOT NULL DEFAULT 'UNKNOWN',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    supports_color BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 3. Print_Jobs Table (Persistent source of truth for FIFO Queue and Print History)
CREATE TABLE IF NOT EXISTS Print_Jobs (
    job_id INT AUTO_INCREMENT PRIMARY KEY,
    job_code VARCHAR(20) NOT NULL UNIQUE,
    user_id INT NOT NULL,
    printer_id INT NOT NULL,
    document_name VARCHAR(255) NOT NULL,
    stored_file_path VARCHAR(512) NOT NULL,
    file_hash VARCHAR(64) NOT NULL,
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    page_count INT NOT NULL DEFAULT 1,
    copies INT NOT NULL DEFAULT 1,
    page_range VARCHAR(64) NOT NULL DEFAULT 'ALL',
    paper_size VARCHAR(20) NOT NULL DEFAULT 'A4',
    color_mode VARCHAR(20) NOT NULL DEFAULT 'Color',
    status ENUM('PENDING', 'PRINTING', 'COMPLETED', 'FAILED', 'CANCELLED', 'PAUSED') NOT NULL DEFAULT 'PENDING',
    spooler_status VARCHAR(150) DEFAULT 'QUEUED',
    error_message TEXT NULL,
    submitted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at TIMESTAMP NULL,
    completed_at TIMESTAMP NULL,
    CONSTRAINT chk_copies_positive CHECK (copies >= 1 AND copies <= 500),
    CONSTRAINT chk_pages_positive CHECK (page_count >= 1),
    CONSTRAINT fk_jobs_user FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE RESTRICT,
    CONSTRAINT fk_jobs_printer FOREIGN KEY (printer_id) REFERENCES Printers(printer_id) ON DELETE RESTRICT
) ENGINE=InnoDB AUTO_INCREMENT=101;

CREATE INDEX idx_print_jobs_status_submitted ON Print_Jobs(status, submitted_at, job_id);
CREATE INDEX idx_print_jobs_user ON Print_Jobs(user_id);
CREATE INDEX idx_print_jobs_hash ON Print_Jobs(file_hash, user_id, status);

-- 4. Print_Settings Table (Application & Queue configuration)
CREATE TABLE IF NOT EXISTS Print_Settings (
    setting_key VARCHAR(64) PRIMARY KEY,
    setting_value VARCHAR(255) NOT NULL,
    description VARCHAR(255) NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 5. Activity_Logs Table (Audit trail across Queue, Printer, Auth, and ESP32 Hardware)
CREATE TABLE IF NOT EXISTS Activity_Logs (
    log_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NULL,
    job_id INT NULL,
    event_type VARCHAR(50) NOT NULL,
    message TEXT NOT NULL,
    source ENUM('APP', 'QUEUE', 'PRINTER', 'ESP32', 'SYSTEM') NOT NULL DEFAULT 'APP',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_logs_user FOREIGN KEY (user_id) REFERENCES Users(user_id) ON DELETE SET NULL,
    CONSTRAINT fk_logs_job FOREIGN KEY (job_id) REFERENCES Print_Jobs(job_id) ON DELETE SET NULL
) ENGINE=InnoDB;

CREATE INDEX idx_activity_logs_created ON Activity_Logs(created_at DESC);
