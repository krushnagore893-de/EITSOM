package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.SystemSetting;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class SystemSettingDAO {

    public static final List<SystemSetting> DEFAULT_SETTINGS = List.of(
            new SystemSetting("org.name", "EITSOM Enterprise", "GENERAL",
                    "Organization Name", "Displayed across headers, reports, and outgoing alerts.", "TEXT"),
            new SystemSetting("org.portal_title", "Enterprise IT Service & Operations Management", "GENERAL",
                    "Portal Title", "Full application title shown on login and admin screens.", "TEXT"),
            new SystemSetting("org.support_email", "support@eitsom.com", "GENERAL",
                    "IT Support Email", "Primary service desk contact address for escalations.", "EMAIL"),
            new SystemSetting("org.timezone", "Asia/Kolkata", "GENERAL",
                    "Default Timezone", "Timezone used for SLA due dates and audit timestamps.", "SELECT"),

            new SystemSetting("sla.default_priority", "MEDIUM", "SLA",
                    "Default Ticket Priority", "Pre-selected priority on new service requests.", "SELECT"),
            new SystemSetting("sla.default_max_tickets", "15", "SLA",
                    "Default Max Active Tickets", "Default concurrent ticket capacity for new technicians.", "NUMBER"),
            new SystemSetting("sla.auto_assign_enabled", "false", "SLA",
                    "Auto-Assign New Tickets", "Automatically route incoming tickets to the least-loaded technician.", "BOOLEAN"),
            new SystemSetting("ticket.require_asset", "false", "SLA",
                    "Require Asset on Ticket", "When enabled, warn users if no asset is linked to an incident.", "BOOLEAN"),

            new SystemSetting("notifications.enabled", "true", "NOTIFICATIONS",
                    "Enable In-App Notifications", "Master toggle for notification center alerts and badge counts.", "BOOLEAN"),
            new SystemSetting("notifications.on_ticket_create", "true", "NOTIFICATIONS",
                    "Notify on Ticket Created", "Send notifications when a new ticket is submitted.", "BOOLEAN"),
            new SystemSetting("notifications.on_ticket_assign", "true", "NOTIFICATIONS",
                    "Notify on Ticket Assigned", "Alert technicians and requesters when a ticket is assigned.", "BOOLEAN"),
            new SystemSetting("notifications.on_status_change", "true", "NOTIFICATIONS",
                    "Notify on Status / Resolution", "Alert users when a ticket status changes or is resolved.", "BOOLEAN"),

            new SystemSetting("security.session_timeout_min", "60", "SECURITY",
                    "Session Timeout (Minutes)", "Recommended idle timeout for authenticated web sessions.", "NUMBER"),
            new SystemSetting("security.min_password_length", "8", "SECURITY",
                    "Minimum Password Length", "Minimum characters required for user account passwords.", "NUMBER"),
            new SystemSetting("security.allow_self_registration", "true", "SECURITY",
                    "Allow Employee Self-Registration", "Allow new employees to create an account from the login page.", "BOOLEAN")
    );

    private static final Map<String, SystemSetting> DEFAULTS_BY_KEY = new LinkedHashMap<>();

    static {
        for (SystemSetting s : DEFAULT_SETTINGS) {
            DEFAULTS_BY_KEY.put(s.getSettingKey(), s);
        }
    }

    public static boolean isKnownKey(String key) {
        return key != null && DEFAULTS_BY_KEY.containsKey(key);
    }

    public static SystemSetting getDefinition(String key) {
        return DEFAULTS_BY_KEY.get(key);
    }

    public static class SettingsResult {
        private final List<SystemSetting> items;
        private final boolean persisted;

        public SettingsResult(List<SystemSetting> items, boolean persisted) {
            this.items = items;
            this.persisted = persisted;
        }

        public List<SystemSetting> getItems() { return items; }
        public boolean isPersisted() { return persisted; }
    }

    public SettingsResult findAll(String category) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT s.setting_key, s.setting_value, s.category, s.label,
                       s.description, s.value_type, s.updated_by,
                       u.full_name AS updated_by_name, s.updated_at
                FROM system_settings s
                LEFT JOIN users u ON s.updated_by = u.id
                WHERE 1=1
                """);
        boolean hasCat = category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category);
        if (hasCat) {
            sql.append(" AND s.category = ? ");
        }
        sql.append(" ORDER BY FIELD(s.category,'GENERAL','SLA','NOTIFICATIONS','SECURITY'), s.setting_key ASC ");

        Map<String, SystemSetting> merged = new LinkedHashMap<>();
        for (SystemSetting def : DEFAULT_SETTINGS) {
            if (!hasCat || def.getCategory().equalsIgnoreCase(category.trim())) {
                merged.put(def.getSettingKey(), copyOf(def));
            }
        }

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (hasCat) {
                ps.setString(1, category.trim().toUpperCase());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    SystemSetting s = mapRow(rs);
                    merged.put(s.getSettingKey(), s);
                }
            }
            return new SettingsResult(new ArrayList<>(merged.values()), true);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return new SettingsResult(new ArrayList<>(merged.values()), false);
            }
            throw e;
        }
    }

    public void upsertAll(Map<String, String> updates, int adminUserId) throws SQLException {
        String sql = """
                INSERT INTO system_settings
                    (setting_key, setting_value, category, label, description, value_type, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    setting_value = VALUES(setting_value),
                    updated_by = VALUES(updated_by),
                    updated_at = CURRENT_TIMESTAMP
                """;
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                for (Map.Entry<String, String> entry : updates.entrySet()) {
                    SystemSetting def = DEFAULTS_BY_KEY.get(entry.getKey());
                    if (def == null) continue;
                    ps.setString(1, def.getSettingKey());
                    ps.setString(2, entry.getValue());
                    ps.setString(3, def.getCategory());
                    ps.setString(4, def.getLabel());
                    ps.setString(5, def.getDescription());
                    ps.setString(6, def.getValueType());
                    ps.setInt(7, adminUserId);
                    ps.addBatch();
                }
                ps.executeBatch();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private SystemSetting mapRow(ResultSet rs) throws SQLException {
        SystemSetting s = new SystemSetting();
        s.setSettingKey(rs.getString("setting_key"));
        s.setSettingValue(rs.getString("setting_value"));
        s.setCategory(rs.getString("category"));
        s.setLabel(rs.getString("label"));
        s.setDescription(rs.getString("description"));
        s.setValueType(rs.getString("value_type"));
        int uid = rs.getInt("updated_by");
        s.setUpdatedBy(rs.wasNull() ? null : uid);
        s.setUpdatedByName(rs.getString("updated_by_name"));
        s.setUpdatedAt(rs.getTimestamp("updated_at"));
        return s;
    }

    private SystemSetting copyOf(SystemSetting d) {
        return new SystemSetting(
                d.getSettingKey(),
                d.getSettingValue(),
                d.getCategory(),
                d.getLabel(),
                d.getDescription(),
                d.getValueType()
        );
    }

    /**
     * Reads a single persisted setting value, falling back to DEFAULT_SETTINGS
     * or the supplied default if system_settings has not been migrated yet.
     */
    public String getValue(String key, String fallback) {
        SystemSetting def = DEFAULTS_BY_KEY.get(key);
        String defaultVal = def != null ? def.getSettingValue() : fallback;
        String sql = "SELECT setting_value FROM system_settings WHERE setting_key = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    String v = rs.getString(1);
                    return (v != null && !v.isBlank()) ? v.trim() : defaultVal;
                }
            }
        } catch (SQLException ignored) {
            // Gracefully use defaults when table is missing or DB temporarily unavailable
        }
        return defaultVal;
    }

    public boolean getBoolean(String key, boolean fallback) {
        String v = getValue(key, String.valueOf(fallback));
        if ("true".equalsIgnoreCase(v)) return true;
        if ("false".equalsIgnoreCase(v)) return false;
        return fallback;
    }

    public int getInt(String key, int fallback, int min, int max) {
        String v = getValue(key, String.valueOf(fallback));
        try {
            int parsed = Integer.parseInt(v);
            return Math.max(min, Math.min(max, parsed));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /**
     * Loads all settings (defaults merged with persisted DB overrides) in a single query.
     */
    public Map<String, String> getValuesMap() {
        Map<String, String> map = new LinkedHashMap<>();
        for (SystemSetting def : DEFAULT_SETTINGS) {
            map.put(def.getSettingKey(), def.getSettingValue());
        }
        String sql = "SELECT setting_key, setting_value FROM system_settings";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String k = rs.getString("setting_key");
                String v = rs.getString("setting_value");
                if (k != null && v != null && !v.isBlank()) {
                    map.put(k, v.trim());
                }
            }
        } catch (SQLException ignored) {
            // Fall back to defaults cleanly if table is missing or DB unreachable
        }
        return map;
    }
}
