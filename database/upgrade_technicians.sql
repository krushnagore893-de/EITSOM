-- ============================================================================
-- Enterprise IT Service & Operations Management System (EITSOM)
-- Safe, Non-Destructive Migration: Technician Management Module (MySQL 8.0+)
-- File: database/upgrade_technicians.sql
-- ============================================================================
-- SAFETY NOTES:
--   1. Back up eitsom_db before running (MySQL Workbench -> Server -> Data Export).
--   2. Completely idempotent: safe to run more than once without creating duplicates.
--   3. Contains NO DROP, DELETE, or TRUNCATE statements.
--   4. Preserves all existing users, employees, tickets, comments, assets,
--      departments, knowledge articles, change requests, and audit logs.
--   5. Keeps 'AGENT' in users.role ENUM so legacy code remains compatible.
--   6. Engine, charset, collation, and FK column types match live eitsom_db:
--        - users.id: INT (signed), InnoDB, utf8mb4_unicode_ci
--        - tickets.assignee_id: INT NULL, indexed by idx_tickets_assignee
-- ============================================================================

USE eitsom_db;

-- ----------------------------------------------------------------------------
-- STEP 1: Expand users.role ENUM to include 'TECHNICIAN' while keeping 'AGENT'
--         (Does NOT remove 'AGENT' and does NOT alter any existing user rows)
-- ----------------------------------------------------------------------------
ALTER TABLE users
    MODIFY COLUMN role ENUM('ADMIN', 'AGENT', 'TECHNICIAN', 'EMPLOYEE')
    NOT NULL DEFAULT 'EMPLOYEE';

-- ----------------------------------------------------------------------------
-- STEP 2: Create technicians table (idempotent)
--         Includes every column required by TechnicianDAO and TechnicianServlet.
--         Linked 1-to-1 with users(id) via UNIQUE user_id + foreign key.
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS technicians (
    id INT AUTO_INCREMENT PRIMARY KEY,
    user_id INT NOT NULL,
    employee_code VARCHAR(30) NULL,
    specialization ENUM('HARDWARE', 'SOFTWARE', 'NETWORK', 'SECURITY', 'CLOUD', 'GENERAL')
        NOT NULL DEFAULT 'GENERAL',
    skill_level ENUM('L1', 'L2', 'L3')
        NOT NULL DEFAULT 'L2',
    availability ENUM('AVAILABLE', 'BUSY', 'OFFLINE')
        NOT NULL DEFAULT 'AVAILABLE',
    max_active_tickets INT NOT NULL DEFAULT 15,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uq_technicians_user (user_id),
    UNIQUE KEY uq_technicians_code (employee_code),
    INDEX idx_tech_specialization (specialization),
    INDEX idx_tech_availability (availability),
    CONSTRAINT fk_technicians_user
        FOREIGN KEY (user_id) REFERENCES users(id)
        ON DELETE CASCADE
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- STEP 3: Safely migrate existing TECHNICIAN / AGENT users into technicians
--         (Idempotent: skips any user already linked by user_id or code)
-- ----------------------------------------------------------------------------
INSERT INTO technicians (
    user_id,
    employee_code,
    specialization,
    skill_level,
    availability,
    max_active_tickets
)
SELECT
    u.id,
    CONCAT('TECH-', LPAD(u.id, 4, '0')),
    CASE
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%security%'
          OR LOWER(COALESCE(u.job_title, '')) LIKE '%iam%' THEN 'SECURITY'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%network%' THEN 'NETWORK'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%cloud%' THEN 'CLOUD'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%software%'
          OR LOWER(COALESCE(u.job_title, '')) LIKE '%dev%' THEN 'SOFTWARE'
        WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%system%'
          OR LOWER(COALESCE(u.job_title, '')) LIKE '%hardware%' THEN 'HARDWARE'
        ELSE 'GENERAL'
    END,
    'L2',
    IF(u.is_active = 1, 'AVAILABLE', 'OFFLINE'),
    15
FROM users u
WHERE u.role IN ('TECHNICIAN', 'AGENT')
  AND NOT EXISTS (
      SELECT 1
      FROM technicians t
      WHERE t.user_id = u.id
         OR t.employee_code = CONCAT('TECH-', LPAD(u.id, 4, '0'))
  );

-- Align existing AGENT user rows to TECHNICIAN role for runtime compatibility
-- with AuthFilter.isTechnician(), UserDAO.findAgentsAndAdmins(), ReportDAO,
-- and layout.js. ('AGENT' stays in the ENUM definition above.)
UPDATE users
SET role = 'TECHNICIAN'
WHERE role = 'AGENT';

-- ----------------------------------------------------------------------------
-- STEP 4: Read-only verification queries (no data modified)
-- ----------------------------------------------------------------------------
SELECT 'upgrade_technicians.sql completed successfully' AS status;

-- 4a. Confirm user counts by role (total users unchanged)
SELECT role, COUNT(*) AS user_count
FROM users
GROUP BY role
ORDER BY role ASC;

-- 4b. Confirm migrated technicians and live ticket workload counts
SELECT
    t.id,
    t.user_id,
    t.employee_code,
    u.full_name,
    u.email,
    u.role,
    d.name AS department_name,
    t.specialization,
    t.skill_level,
    t.availability,
    t.max_active_tickets,
    (SELECT COUNT(*)
     FROM tickets tk
     WHERE tk.assignee_id = u.id
       AND tk.status = 'OPEN') AS open_tickets,
    (SELECT COUNT(*)
     FROM tickets tk
     WHERE tk.assignee_id = u.id
       AND tk.status IN ('IN_PROGRESS', 'PENDING')) AS in_progress_tickets,
    (SELECT COUNT(*)
     FROM tickets tk
     WHERE tk.assignee_id = u.id
       AND tk.status IN ('RESOLVED', 'CLOSED')) AS resolved_tickets
FROM technicians t
JOIN users u ON t.user_id = u.id
LEFT JOIN departments d ON u.department_id = d.id
ORDER BY u.full_name ASC;

-- 4c. Confirm foreign key and indexes on technicians table
SELECT
    CONSTRAINT_NAME,
    COLUMN_NAME,
    REFERENCED_TABLE_NAME,
    REFERENCED_COLUMN_NAME
FROM information_schema.KEY_COLUMN_USAGE
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'technicians'
  AND REFERENCED_TABLE_NAME IS NOT NULL;

SHOW INDEX FROM technicians;
