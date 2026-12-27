-- ============================================================================
-- Enterprise IT Service Management System (EITSOM)
-- Non-Destructive Migration: Add asset_id to tickets table (MySQL 8.0+)
-- ============================================================================
-- Preserves all existing tickets and records.
-- Existing tickets keep asset_id = NULL.
-- Does NOT create or assign any assets automatically.
-- ============================================================================

USE eitsom_db;

SET @col_exists := (
    SELECT COUNT(*)
    FROM INFORMATION_SCHEMA.COLUMNS
    WHERE TABLE_SCHEMA = 'eitsom_db'
      AND TABLE_NAME = 'tickets'
      AND COLUMN_NAME = 'asset_id'
);

SET @sql := IF(
    @col_exists = 0,
    'ALTER TABLE tickets ADD COLUMN asset_id INT NULL AFTER department_id, ADD INDEX idx_tickets_asset (asset_id), ADD CONSTRAINT fk_tickets_asset FOREIGN KEY (asset_id) REFERENCES assets(id) ON DELETE SET NULL',
    'SELECT ''tickets.asset_id already exists'' AS info'
);

PREPARE stmt FROM @sql;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- Verification
SELECT 'tickets.asset_id migration completed successfully' AS status;
SELECT COUNT(*) AS total_tickets, COUNT(asset_id) AS tickets_with_asset FROM tickets;
