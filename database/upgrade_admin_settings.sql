-- ============================================================================
-- Enterprise IT Service & Operations Management System (EITSOM)
-- Safe, Non-Destructive Migration: System Settings Module (MySQL 8.0+)
-- File: database/upgrade_admin_settings.sql
-- ============================================================================
-- SAFETY NOTES:
--   1. Back up eitsom_db before running (MySQL Workbench -> Server -> Data Export).
--   2. Idempotent: safe to run more than once without overwriting saved values.
--   3. Contains NO DROP, DELETE, or TRUNCATE statements.
--   4. Does NOT modify users, employees, tickets, assets, or the AGENT role.
--   5. Engine, charset, collation, and FK match live eitsom_db (InnoDB, utf8mb4_unicode_ci).
-- ============================================================================

USE eitsom_db;

-- ----------------------------------------------------------------------------
-- STEP 1: Create system_settings table (idempotent)
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS system_settings (
    setting_key VARCHAR(80) PRIMARY KEY,
    setting_value VARCHAR(500) NOT NULL,
    category ENUM('GENERAL', 'SLA', 'NOTIFICATIONS', 'SECURITY') NOT NULL DEFAULT 'GENERAL',
    label VARCHAR(120) NOT NULL,
    description VARCHAR(300) NULL,
    value_type ENUM('TEXT', 'NUMBER', 'BOOLEAN', 'EMAIL', 'SELECT') NOT NULL DEFAULT 'TEXT',
    updated_by INT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_settings_category (category),
    CONSTRAINT fk_settings_updated_by
        FOREIGN KEY (updated_by) REFERENCES users(id)
        ON DELETE SET NULL
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- STEP 2: Seed default EITSOM configuration (INSERT IGNORE preserves edits)
-- ----------------------------------------------------------------------------
INSERT IGNORE INTO system_settings
    (setting_key, setting_value, category, label, description, value_type)
VALUES
    ('org.name', 'EITSOM Enterprise', 'GENERAL', 'Organization Name',
     'Displayed across headers, reports, and outgoing alerts.', 'TEXT'),
    ('org.portal_title', 'Enterprise IT Service & Operations Management', 'GENERAL', 'Portal Title',
     'Full application title shown on login and admin screens.', 'TEXT'),
    ('org.support_email', 'support@eitsom.com', 'GENERAL', 'IT Support Email',
     'Primary service desk contact address for escalations.', 'EMAIL'),
    ('org.timezone', 'Asia/Kolkata', 'GENERAL', 'Default Timezone',
     'Timezone used for SLA due dates and audit timestamps.', 'SELECT'),

    ('sla.default_priority', 'MEDIUM', 'SLA', 'Default Ticket Priority',
     'Pre-selected priority on new service requests.', 'SELECT'),
    ('sla.default_max_tickets', '15', 'SLA', 'Default Max Active Tickets',
     'Default concurrent ticket capacity for new technicians.', 'NUMBER'),
    ('sla.auto_assign_enabled', 'false', 'SLA', 'Auto-Assign New Tickets',
     'Automatically route incoming tickets to the least-loaded technician.', 'BOOLEAN'),
    ('ticket.require_asset', 'false', 'SLA', 'Require Asset on Ticket',
     'When enabled, warn users if no asset is linked to an incident.', 'BOOLEAN'),

    ('notifications.enabled', 'true', 'NOTIFICATIONS', 'Enable In-App Notifications',
     'Master toggle for notification center alerts and badge counts.', 'BOOLEAN'),
    ('notifications.on_ticket_create', 'true', 'NOTIFICATIONS', 'Notify on Ticket Created',
     'Send notifications when a new ticket is submitted.', 'BOOLEAN'),
    ('notifications.on_ticket_assign', 'true', 'NOTIFICATIONS', 'Notify on Ticket Assigned',
     'Alert technicians and requesters when a ticket is assigned.', 'BOOLEAN'),
    ('notifications.on_status_change', 'true', 'NOTIFICATIONS', 'Notify on Status / Resolution',
     'Alert users when a ticket status changes or is resolved.', 'BOOLEAN'),

    ('security.session_timeout_min', '60', 'SECURITY', 'Session Timeout (Minutes)',
     'Recommended idle timeout for authenticated web sessions.', 'NUMBER'),
    ('security.min_password_length', '8', 'SECURITY', 'Minimum Password Length',
     'Minimum characters required for user account passwords.', 'NUMBER'),
    ('security.allow_self_registration', 'true', 'SECURITY', 'Allow Employee Self-Registration',
     'Allow new employees to create an account from the login page.', 'BOOLEAN');

-- ----------------------------------------------------------------------------
-- STEP 3: Read-only verification summary
-- ----------------------------------------------------------------------------
SELECT 'upgrade_admin_settings.sql completed successfully' AS status;
SELECT setting_key, setting_value, category, value_type, updated_at
FROM system_settings
ORDER BY FIELD(category, 'GENERAL', 'SLA', 'NOTIFICATIONS', 'SECURITY'), setting_key ASC;
