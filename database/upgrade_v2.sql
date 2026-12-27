-- ============================================================================
-- Enterprise IT Service & Operations Management System (EITSOM)
-- Non-Destructive Database Upgrade Script: v1 -> v2 (MySQL 8.0+)
-- ============================================================================
-- IMPORTANT:
--   1. Back up your live database first (e.g., MySQL Workbench -> Data Export
--      or `mysqldump -u root -p eitsom_db > eitsom_db_backup_v1.sql`).
--   2. Run this script manually inside MySQL Workbench.
--   3. Preserves all existing users, tickets, comments, assets, changes,
--      knowledge articles, departments, and audit logs.
--   4. Safely migrates role 'AGENT' -> 'TECHNICIAN' (strictly 3 roles:
--      ADMIN, TECHNICIAN, EMPLOYEE).
-- ============================================================================

USE eitsom_db;

-- ----------------------------------------------------------------------------
-- 1. Migrate users.role: AGENT -> TECHNICIAN (safe 3-step ENUM transition)
-- ----------------------------------------------------------------------------
ALTER TABLE users
    MODIFY COLUMN role ENUM('ADMIN', 'AGENT', 'TECHNICIAN', 'EMPLOYEE') NOT NULL DEFAULT 'EMPLOYEE';

UPDATE users
SET role = 'TECHNICIAN'
WHERE role = 'AGENT';

ALTER TABLE users
    MODIFY COLUMN role ENUM('ADMIN', 'TECHNICIAN', 'EMPLOYEE') NOT NULL DEFAULT 'EMPLOYEE';

-- ----------------------------------------------------------------------------
-- 2. Expand assets.asset_type to include MONITOR, KEYBOARD, MOUSE, PRINTER
-- ----------------------------------------------------------------------------
ALTER TABLE assets
    MODIFY COLUMN asset_type ENUM(
        'LAPTOP', 'DESKTOP', 'MONITOR', 'KEYBOARD', 'MOUSE', 'PRINTER',
        'SERVER', 'NETWORK', 'MOBILE', 'LICENSE', 'PERIPHERAL'
    ) NOT NULL;

-- ----------------------------------------------------------------------------
-- 3. Add optional manager_user_id column to departments (idempotent)
-- ----------------------------------------------------------------------------
SET @col_exists := (
    SELECT COUNT(*)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = 'eitsom_db'
      AND TABLE_NAME = 'departments'
      AND COLUMN_NAME = 'manager_user_id'
);
SET @sql := IF(
    @col_exists = 0,
    'ALTER TABLE departments ADD COLUMN manager_user_id INT NULL AFTER description, ADD CONSTRAINT fk_dept_manager FOREIGN KEY (manager_user_id) REFERENCES users(id) ON DELETE SET NULL',
    'SELECT ''departments.manager_user_id already exists'' AS info'
);
PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- ----------------------------------------------------------------------------
-- 4. Create new table: employees
-- ----------------------------------------------------------------------------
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

-- ----------------------------------------------------------------------------
-- 5. Create new table: technicians
-- ----------------------------------------------------------------------------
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

-- ----------------------------------------------------------------------------
-- 6. Create new table: asset_assignments (full assignment/return history)
-- ----------------------------------------------------------------------------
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

-- ----------------------------------------------------------------------------
-- 7. Create new table: notifications
-- ----------------------------------------------------------------------------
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

-- ----------------------------------------------------------------------------
-- 8. Backfill employees from existing users (idempotent)
-- ----------------------------------------------------------------------------
INSERT INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status)
SELECT
    u.id,
    CONCAT('EMP-', LPAD(u.id, 4, '0')),
    u.department_id,
    COALESCE(u.job_title, CASE u.role
        WHEN 'ADMIN' THEN 'IT Administrator'
        WHEN 'TECHNICIAN' THEN 'IT Technician'
        ELSE 'Employee'
    END),
    u.phone,
    'HQ - Main Campus',
    DATE(u.created_at),
    IF(u.is_active = 1, 'ACTIVE', 'TERMINATED')
FROM users u
WHERE NOT EXISTS (
    SELECT 1 FROM employees e WHERE e.user_id = u.id
);

-- ----------------------------------------------------------------------------
-- 9. Backfill technicians from existing TECHNICIAN users (idempotent)
-- ----------------------------------------------------------------------------
INSERT INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets)
SELECT
    u.id,
    CONCAT('TECH-', LPAD(u.id, 4, '0')),
    CASE
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%security%' OR LOWER(COALESCE(u.job_title, '')) LIKE '%iam%' THEN 'SECURITY'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%network%' THEN 'NETWORK'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%cloud%' THEN 'CLOUD'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%system%' THEN 'HARDWARE'
        ELSE 'GENERAL'
    END,
    'L2',
    'AVAILABLE',
    15
FROM users u
WHERE u.role = 'TECHNICIAN'
  AND NOT EXISTS (
      SELECT 1 FROM technicians t WHERE t.user_id = u.id
  );

-- Assign default department manager (Admin for IT-OPS) if unset
UPDATE departments
SET manager_user_id = (SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id ASC LIMIT 1)
WHERE code = 'IT-OPS' AND manager_user_id IS NULL;

-- ----------------------------------------------------------------------------
-- 10. Backfill active asset_assignments from existing assets.assigned_to
-- ----------------------------------------------------------------------------
INSERT INTO asset_assignments (asset_id, employee_id, assigned_by, assigned_at, status, condition_on_assign, notes)
SELECT
    a.id,
    e.id,
    (SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id ASC LIMIT 1),
    COALESCE(a.updated_at, a.created_at, CURRENT_TIMESTAMP),
    'ACTIVE',
    'Good',
    'Migrated from existing asset assignment'
FROM assets a
JOIN employees e ON e.user_id = a.assigned_to
WHERE a.assigned_to IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM asset_assignments aa
      WHERE aa.asset_id = a.id AND aa.status = 'ACTIVE'
  );

-- ----------------------------------------------------------------------------
-- 11. Seed additional hardware asset categories (Monitor, Keyboard, Mouse, Printer)
-- ----------------------------------------------------------------------------
INSERT INTO assets (asset_tag, name, asset_type, manufacturer, model, serial_number, status, assigned_to, department_id, location, purchase_date, warranty_expiry, cost, notes)
VALUES
('AST-MON-001', 'Dell UltraSharp 27" 4K Monitor', 'MONITOR', 'Dell', 'U2723QE', 'DL-U27-44012', 'ASSIGNED',
    (SELECT id FROM users WHERE email = 'user@eitsom.com' LIMIT 1),
    (SELECT id FROM departments WHERE code = 'FIN' LIMIT 1),
    'HQ - Floor 4', '2025-07-12', '2028-07-12', 580.00, 'USB-C hub monitor'),
('AST-KBD-001', 'Logitech MX Keys Wireless Keyboard', 'KEYBOARD', 'Logitech', 'MX Keys S', 'LG-MXK-99301', 'ASSIGNED',
    (SELECT id FROM users WHERE email = 'rohit.verma@eitsom.com' LIMIT 1),
    (SELECT id FROM departments WHERE code = 'ENG' LIMIT 1),
    'HQ - Floor 5', '2025-09-01', '2027-09-01', 110.00, 'Ergonomic wireless keyboard'),
('AST-MOU-001', 'Logitech MX Master 3S Mouse', 'MOUSE', 'Logitech', 'MX Master 3S', 'LG-MXM-88410', 'IN_STOCK',
    NULL,
    (SELECT id FROM departments WHERE code = 'IT-OPS' LIMIT 1),
    'IT Storage Room 3B', '2026-01-15', '2028-01-15', 99.00, 'Ready for deployment'),
('AST-PRT-001', 'HP LaserJet Enterprise M507dn', 'PRINTER', 'HP', 'LaserJet M507dn', 'HP-LJ507-22019', 'ASSIGNED',
    NULL,
    (SELECT id FROM departments WHERE code = 'FIN' LIMIT 1),
    'HQ - Floor 4 Print Bay', '2024-11-05', '2027-11-05', 890.00, 'Shared department network printer')
ON DUPLICATE KEY UPDATE name = VALUES(name);

-- Ensure active assignment rows exist for the newly seeded assigned monitor/keyboard
INSERT INTO asset_assignments (asset_id, employee_id, assigned_by, status, condition_on_assign, notes)
SELECT a.id, e.id, (SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id ASC LIMIT 1), 'ACTIVE', 'New', 'Initial v2 seed assignment'
FROM assets a
JOIN employees e ON e.user_id = a.assigned_to
WHERE a.asset_tag IN ('AST-MON-001', 'AST-KBD-001')
  AND NOT EXISTS (SELECT 1 FROM asset_assignments aa WHERE aa.asset_id = a.id AND aa.status = 'ACTIVE');

-- ----------------------------------------------------------------------------
-- 12. Seed initial real notifications based on existing tickets (idempotent)
-- ----------------------------------------------------------------------------
INSERT INTO notifications (user_id, ticket_id, type, title, message, is_read)
SELECT
    t.requester_id,
    t.id,
    CASE
        WHEN t.status IN ('RESOLVED', 'CLOSED') THEN 'TICKET_RESOLVED'
        WHEN t.assignee_id IS NOT NULL THEN 'TICKET_ASSIGNED'
        ELSE 'TICKET_CREATED'
    END,
    CONCAT(t.ticket_number, ': ', LEFT(t.title, 80)),
    CASE
        WHEN t.status IN ('RESOLVED', 'CLOSED') THEN CONCAT('Your ticket ', t.ticket_number, ' has been marked ', t.status, '.')
        WHEN t.assignee_id IS NOT NULL THEN CONCAT('Your ticket ', t.ticket_number, ' has been assigned to a technician.')
        ELSE CONCAT('Your ticket ', t.ticket_number, ' has been created and queued for triage.')
    END,
    0
FROM tickets t
WHERE NOT EXISTS (SELECT 1 FROM notifications LIMIT 1)
LIMIT 5;

-- ----------------------------------------------------------------------------
-- Verification Summary
-- ----------------------------------------------------------------------------
SELECT 'EITSOM v2 upgrade completed successfully' AS status;
SELECT role, COUNT(*) AS count FROM users GROUP BY role;
SELECT
    (SELECT COUNT(*) FROM employees) AS employees,
    (SELECT COUNT(*) FROM technicians) AS technicians,
    (SELECT COUNT(*) FROM assets) AS assets,
    (SELECT COUNT(*) FROM asset_assignments) AS asset_assignments,
    (SELECT COUNT(*) FROM tickets) AS tickets,
    (SELECT COUNT(*) FROM notifications) AS notifications;
