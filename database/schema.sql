-- ============================================================================
-- Enterprise IT Service & Operations Management System (EITSOM)
-- Database Schema v2 for MySQL 8.0+ (Fresh Install)
-- ============================================================================

CREATE DATABASE IF NOT EXISTS eitsom_db
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE eitsom_db;

-- 1. Departments
CREATE TABLE IF NOT EXISTS departments (
    id INT AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE,
    code VARCHAR(20) NOT NULL UNIQUE,
    description VARCHAR(255),
    manager_user_id INT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

-- 2. Users (Role-Based Access Control: ADMIN, TECHNICIAN, EMPLOYEE)
CREATE TABLE IF NOT EXISTS users (
    id INT AUTO_INCREMENT PRIMARY KEY,
    full_name VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role ENUM('ADMIN', 'TECHNICIAN', 'EMPLOYEE') NOT NULL DEFAULT 'EMPLOYEE',
    department_id INT NULL,
    job_title VARCHAR(100),
    phone VARCHAR(30),
    is_active TINYINT(1) NOT NULL DEFAULT 1,
    last_login_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_users_department
        FOREIGN KEY (department_id) REFERENCES departments(id)
        ON DELETE SET NULL,
    INDEX idx_users_role (role),
    INDEX idx_users_active (is_active)
) ENGINE=InnoDB;

ALTER TABLE departments
    ADD CONSTRAINT fk_dept_manager
        FOREIGN KEY (manager_user_id) REFERENCES users(id)
        ON DELETE SET NULL;

-- 3. Employees (HR & Organizational Directory Profile)
CREATE TABLE IF NOT EXISTS employees (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL UNIQUE,
    employee_code VARCHAR(30) NOT NULL UNIQUE,
    department_id INT NULL,
    designation VARCHAR(100),
    phone VARCHAR(30),
    office_location VARCHAR(120),
    hire_date DATE NULL,
    employment_status ENUM('ACTIVE', 'ON_LEAVE', 'TERMINATED') NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_employees_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_employees_department
        FOREIGN KEY (department_id) REFERENCES departments(id)
        ON DELETE SET NULL,
    INDEX idx_employees_dept (department_id),
    INDEX idx_employees_status (employment_status)
) ENGINE=InnoDB;

-- 4. Technicians (Support Engineers & Workload Profile)
CREATE TABLE IF NOT EXISTS technicians (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL UNIQUE,
    employee_code VARCHAR(30) NULL UNIQUE,
    specialization ENUM('HARDWARE', 'SOFTWARE', 'NETWORK', 'SECURITY', 'CLOUD', 'GENERAL') NOT NULL DEFAULT 'GENERAL',
    skill_level ENUM('L1', 'L2', 'L3') NOT NULL DEFAULT 'L2',
    availability ENUM('AVAILABLE', 'BUSY', 'OFFLINE') NOT NULL DEFAULT 'AVAILABLE',
    max_active_tickets INT NOT NULL DEFAULT 15,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_technicians_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE,
    INDEX idx_tech_specialization (specialization),
    INDEX idx_tech_availability (availability)
) ENGINE=InnoDB;

-- 5. SLA Policies (Response & Resolution targets in hours by priority)
CREATE TABLE IF NOT EXISTS sla_policies (
    id INT AUTO_INCREMENT PRIMARY KEY,
    priority ENUM('LOW', 'MEDIUM', 'HIGH', 'CRITICAL') NOT NULL UNIQUE,
    response_hours INT NOT NULL,
    resolution_hours INT NOT NULL,
    description VARCHAR(200)
) ENGINE=InnoDB;

-- 6. Tickets (Incidents, Service Requests & Problems)
CREATE TABLE IF NOT EXISTS tickets (
    id INT AUTO_INCREMENT PRIMARY KEY,
    ticket_number VARCHAR(24) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    type ENUM('INCIDENT', 'SERVICE_REQUEST', 'PROBLEM') NOT NULL DEFAULT 'INCIDENT',
    category ENUM('HARDWARE', 'SOFTWARE', 'NETWORK', 'ACCESS', 'EMAIL', 'SECURITY', 'CLOUD', 'OTHER') NOT NULL DEFAULT 'OTHER',
    priority ENUM('LOW', 'MEDIUM', 'HIGH', 'CRITICAL') NOT NULL DEFAULT 'MEDIUM',
    status ENUM('OPEN', 'IN_PROGRESS', 'PENDING', 'RESOLVED', 'CLOSED') NOT NULL DEFAULT 'OPEN',
    requester_id INT NOT NULL,
    assignee_id INT NULL,
    department_id INT NULL,
    asset_id INT NULL,
    due_at TIMESTAMP NULL,
    resolved_at TIMESTAMP NULL,
    closed_at TIMESTAMP NULL,
    resolution_summary TEXT NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_tickets_requester
        FOREIGN KEY (requester_id) REFERENCES users(id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_tickets_assignee
        FOREIGN KEY (assignee_id) REFERENCES users(id)
        ON DELETE SET NULL,
    CONSTRAINT fk_tickets_department
        FOREIGN KEY (department_id) REFERENCES departments(id)
        ON DELETE SET NULL,
    INDEX idx_tickets_status (status),
    INDEX idx_tickets_priority (priority),
    INDEX idx_tickets_requester (requester_id),
    INDEX idx_tickets_assignee (assignee_id),
    INDEX idx_tickets_asset (asset_id),
    INDEX idx_tickets_created (created_at),
    INDEX idx_tickets_due (due_at)
) ENGINE=InnoDB;

-- 7. Ticket Comments (Public replies & Internal notes)
CREATE TABLE IF NOT EXISTS ticket_comments (
    id INT AUTO_INCREMENT PRIMARY KEY,
    ticket_id INT NOT NULL,
    author_id INT NOT NULL,
    body TEXT NOT NULL,
    is_internal TINYINT(1) NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_comments_ticket
        FOREIGN KEY (ticket_id) REFERENCES tickets(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_comments_author
        FOREIGN KEY (author_id) REFERENCES users(id)
        ON DELETE RESTRICT,
    INDEX idx_comments_ticket (ticket_id)
) ENGINE=InnoDB;

-- 8. IT Assets (CMDB)
CREATE TABLE IF NOT EXISTS assets (
    id INT AUTO_INCREMENT PRIMARY KEY,
    asset_tag VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    asset_type ENUM(
        'LAPTOP', 'DESKTOP', 'MONITOR', 'KEYBOARD', 'MOUSE', 'PRINTER',
        'SERVER', 'NETWORK', 'MOBILE', 'LICENSE', 'PERIPHERAL'
    ) NOT NULL,
    manufacturer VARCHAR(100),
    model VARCHAR(120),
    serial_number VARCHAR(120) UNIQUE,
    status ENUM('IN_STOCK', 'ASSIGNED', 'MAINTENANCE', 'RETIRED') NOT NULL DEFAULT 'IN_STOCK',
    assigned_to INT NULL,
    department_id INT NULL,
    location VARCHAR(120),
    purchase_date DATE NULL,
    warranty_expiry DATE NULL,
    cost DECIMAL(12, 2) DEFAULT 0.00,
    notes TEXT,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_assets_user
        FOREIGN KEY (assigned_to) REFERENCES users(id)
        ON DELETE SET NULL,
    CONSTRAINT fk_assets_department
        FOREIGN KEY (department_id) REFERENCES departments(id)
        ON DELETE SET NULL,
    INDEX idx_assets_type (asset_type),
    INDEX idx_assets_status (status)
) ENGINE=InnoDB;

ALTER TABLE tickets
    ADD CONSTRAINT fk_tickets_asset
        FOREIGN KEY (asset_id) REFERENCES assets(id)
        ON DELETE SET NULL;

-- 9. Asset Assignments (Full Assign / Return History)
CREATE TABLE IF NOT EXISTS asset_assignments (
    id INT AUTO_INCREMENT PRIMARY KEY,
    asset_id INT NOT NULL,
    employee_id INT NOT NULL,
    assigned_by INT NULL,
    assigned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    unassigned_at TIMESTAMP NULL,
    status ENUM('ACTIVE', 'RETURNED') NOT NULL DEFAULT 'ACTIVE',
    condition_on_assign VARCHAR(120) DEFAULT 'Good',
    condition_on_return VARCHAR(120) NULL,
    notes VARCHAR(500) NULL,
    CONSTRAINT fk_assign_asset
        FOREIGN KEY (asset_id) REFERENCES assets(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_assign_employee
        FOREIGN KEY (employee_id) REFERENCES employees(id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_assign_by
        FOREIGN KEY (assigned_by) REFERENCES users(id)
        ON DELETE SET NULL,
    INDEX idx_assign_asset (asset_id),
    INDEX idx_assign_employee (employee_id),
    INDEX idx_assign_status (status)
) ENGINE=InnoDB;

-- 10. Notifications
CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    ticket_id INT NULL,
    type ENUM(
        'TICKET_CREATED',
        'TICKET_ASSIGNED',
        'TICKET_STATUS_UPDATED',
        'TICKET_RESOLVED',
        'ASSET_ASSIGNED',
        'SYSTEM'
    ) NOT NULL DEFAULT 'SYSTEM',
    title VARCHAR(160) NOT NULL,
    message VARCHAR(500) NOT NULL,
    is_read TINYINT(1) NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notif_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE,
    CONSTRAINT fk_notif_ticket
        FOREIGN KEY (ticket_id) REFERENCES tickets(id)
        ON DELETE SET NULL,
    INDEX idx_notif_user_read (user_id, is_read),
    INDEX idx_notif_created (created_at)
) ENGINE=InnoDB;

-- 11. Change Requests (CAB Approval Workflow)
CREATE TABLE IF NOT EXISTS change_requests (
    id INT AUTO_INCREMENT PRIMARY KEY,
    change_number VARCHAR(24) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    change_type ENUM('STANDARD', 'NORMAL', 'EMERGENCY') NOT NULL DEFAULT 'NORMAL',
    risk_level ENUM('LOW', 'MEDIUM', 'HIGH') NOT NULL DEFAULT 'MEDIUM',
    impact ENUM('LOW', 'MEDIUM', 'HIGH') NOT NULL DEFAULT 'MEDIUM',
    status ENUM('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED', 'IMPLEMENTED', 'ROLLED_BACK') NOT NULL DEFAULT 'PENDING_APPROVAL',
    requested_by INT NOT NULL,
    approved_by INT NULL,
    scheduled_start DATETIME NULL,
    scheduled_end DATETIME NULL,
    rollback_plan TEXT,
    approval_notes TEXT,
    decided_at TIMESTAMP NULL,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_changes_requester
        FOREIGN KEY (requested_by) REFERENCES users(id)
        ON DELETE RESTRICT,
    CONSTRAINT fk_changes_approver
        FOREIGN KEY (approved_by) REFERENCES users(id)
        ON DELETE SET NULL,
    INDEX idx_changes_status (status),
    INDEX idx_changes_risk (risk_level)
) ENGINE=InnoDB;

-- 12. Knowledge Base Articles
CREATE TABLE IF NOT EXISTS knowledge_articles (
    id INT AUTO_INCREMENT PRIMARY KEY,
    article_code VARCHAR(24) NOT NULL UNIQUE,
    title VARCHAR(200) NOT NULL,
    category ENUM('HARDWARE', 'SOFTWARE', 'NETWORK', 'ACCESS', 'EMAIL', 'SECURITY', 'CLOUD', 'POLICY') NOT NULL DEFAULT 'SOFTWARE',
    summary VARCHAR(300),
    content TEXT NOT NULL,
    tags VARCHAR(255),
    author_id INT NOT NULL,
    status ENUM('DRAFT', 'PUBLISHED', 'ARCHIVED') NOT NULL DEFAULT 'PUBLISHED',
    views_count INT NOT NULL DEFAULT 0,
    helpful_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_kb_author
        FOREIGN KEY (author_id) REFERENCES users(id)
        ON DELETE RESTRICT,
    INDEX idx_kb_category (category),
    INDEX idx_kb_status (status)
) ENGINE=InnoDB;

-- 13. Audit Logs (Immutable security & compliance trail)
CREATE TABLE IF NOT EXISTS audit_logs (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NULL,
    user_email VARCHAR(160),
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id VARCHAR(50),
    details VARCHAR(500),
    ip_address VARCHAR(45),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_audit_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE SET NULL,
    INDEX idx_audit_action (action),
    INDEX idx_audit_entity (entity_type),
    INDEX idx_audit_created (created_at)
) ENGINE=InnoDB;
