	package com;
	
	import java.io.IOException;
	import java.io.InputStream;
	import java.sql.Connection;
	import java.sql.DriverManager;
	import java.sql.PreparedStatement;
	import java.sql.ResultSet;
	import java.sql.SQLException;
	import java.sql.Types;
	import java.util.ArrayList;
	import java.util.LinkedHashMap;
	import java.util.List;
	import java.util.Map;
	import java.util.Properties;
	
	/**
	 * Simple centralized JDBC connection and shared SQL helper for EITSOM.
	 * Precedence:
	 *   1. Environment variables (EITSOM_DB_URL, EITSOM_DB_USER, EITSOM_DB_PASSWORD)
	 *   2. db.properties on the classpath (src/main/java/db.properties)
	 *   3. Safe localhost defaults
	 */
	public final class DBConnection {
	
	    private static final String DEFAULT_URL =
	            "jdbc:mysql://localhost:3306/eitsom_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC&characterEncoding=UTF-8";
	    private static final String DEFAULT_USER = "root";
	    private static final String DEFAULT_PASSWORD = "root";
	
	    private static final String DB_URL;
	    private static final String DB_USER;
	    private static final String DB_PASSWORD;
	
	    /** Default definitions for system_settings (used by SettingsServlet and runtime fallbacks). */
	    public static final List<String[]> DEFAULT_SETTINGS = List.of(
	            new String[]{"org.name", "EITSOM Enterprise", "GENERAL", "Organization Name",
	                    "Displayed across headers, reports, and outgoing alerts.", "TEXT"},
	            new String[]{"org.portal_title", "Enterprise IT Service & Operations Management", "GENERAL", "Portal Title",
	                    "Full application title shown on login and admin screens.", "TEXT"},
	            new String[]{"org.support_email", "support@eitsom.com", "GENERAL", "IT Support Email",
	                    "Primary service desk contact address for escalations.", "EMAIL"},
	            new String[]{"org.timezone", "Asia/Kolkata", "GENERAL", "Default Timezone",
	                    "Timezone used for SLA due dates and audit timestamps.", "SELECT"},
	
	            new String[]{"sla.default_priority", "MEDIUM", "SLA", "Default Ticket Priority",
	                    "Pre-selected priority on new service requests.", "SELECT"},
	            new String[]{"sla.default_max_tickets", "15", "SLA", "Default Max Active Tickets",
	                    "Default concurrent ticket capacity for new technicians.", "NUMBER"},
	            new String[]{"sla.auto_assign_enabled", "false", "SLA", "Auto-Assign New Tickets",
	                    "Automatically route incoming tickets to the least-loaded technician.", "BOOLEAN"},
	            new String[]{"ticket.require_asset", "false", "SLA", "Require Asset on Ticket",
	                    "When enabled, warn users if no asset is linked to an incident.", "BOOLEAN"},
	
	            new String[]{"notifications.enabled", "true", "NOTIFICATIONS", "Enable In-App Notifications",
	                    "Master toggle for notification center alerts and badge counts.", "BOOLEAN"},
	            new String[]{"notifications.on_ticket_create", "true", "NOTIFICATIONS", "Notify on Ticket Created",
	                    "Send notifications when a new ticket is submitted.", "BOOLEAN"},
	            new String[]{"notifications.on_ticket_assign", "true", "NOTIFICATIONS", "Notify on Ticket Assigned",
	                    "Alert technicians and requesters when a ticket is assigned.", "BOOLEAN"},
	            new String[]{"notifications.on_status_change", "true", "NOTIFICATIONS", "Notify on Status / Resolution",
	                    "Alert users when a ticket status changes or is resolved.", "BOOLEAN"},
	
	            new String[]{"security.session_timeout_min", "60", "SECURITY", "Session Timeout (Minutes)",
	                    "Recommended idle timeout for authenticated web sessions.", "NUMBER"},
	            new String[]{"security.min_password_length", "8", "SECURITY", "Minimum Password Length",
	                    "Minimum characters required for user account passwords.", "NUMBER"},
	            new String[]{"security.allow_self_registration", "true", "SECURITY", "Allow Employee Self-Registration",
	                    "Allow new employees to create an account from the login page.", "BOOLEAN"}
	    );
	
	    static {
	        try {
	            Class.forName("com.mysql.cj.jdbc.Driver");
	        } catch (ClassNotFoundException e) {
	            throw new IllegalStateException(
	                    "MySQL JDBC Driver (com.mysql.cj.jdbc.Driver) not found in WEB-INF/lib.", e);
	        }
	
	        Properties props = new Properties();
	        try (InputStream in = DBConnection.class.getClassLoader().getResourceAsStream("db.properties")) {
	            if (in != null) {
	                props.load(in);
	            }
	        } catch (IOException ignored) {
	            // Fall back to env vars or defaults
	        }
	
	        String rawUrl = firstNonBlank(
	                System.getenv("EITSOM_DB_URL"),
	                props.getProperty("db.url"),
	                DEFAULT_URL);
	        if (!rawUrl.contains("connectTimeout=")) {
	            rawUrl += (rawUrl.contains("?") ? "&" : "?") + "connectTimeout=3000&socketTimeout=15000";
	        }
	        DB_URL = rawUrl;
	        DB_USER = firstNonBlank(
	                System.getenv("EITSOM_DB_USER"),
	                props.getProperty("db.user"),
	                DEFAULT_USER);
	        DB_PASSWORD = firstNonNull(
	                System.getenv("EITSOM_DB_PASSWORD"),
	                props.getProperty("db.password"),
	                DEFAULT_PASSWORD);
	    }
	
	    private DBConnection() {
	    }
	
	    public static Connection getConnection() throws SQLException {
	        return DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
	    }
	
	    public static boolean testConnection() {
	        try (Connection conn = getConnection()) {
	            return conn.isValid(3);
	        } catch (SQLException e) {
	            return false;
	        }
	    }
	
	    public static String getSafeUrlSummary() {
	        int queryIdx = DB_URL.indexOf('?');
	        return queryIdx >= 0 ? DB_URL.substring(0, queryIdx) : DB_URL;
	    }
	
	    /** Writes a compliance audit log entry without breaking primary transactions. */
	    public static void logAudit(Integer userId, String userEmail, String action, String entityType,
	                                String entityId, String details, String ipAddress) {
	        String sql = "INSERT INTO audit_logs (user_id, user_email, action, entity_type, entity_id, details, ip_address) VALUES (?, ?, ?, ?, ?, ?, ?)";
	        try (Connection conn = getConnection();
	             PreparedStatement ps = conn.prepareStatement(sql)) {
	            if (userId != null) ps.setInt(1, userId);
	            else ps.setNull(1, Types.INTEGER);
	            ps.setString(2, userEmail);
	            ps.setString(3, action);
	            ps.setString(4, entityType);
	            ps.setString(5, entityId);
	            String safe = details != null && details.length() > 495 ? details.substring(0, 495) + "..." : details;
	            ps.setString(6, safe);
	            ps.setString(7, ipAddress);
	            ps.executeUpdate();
	        } catch (SQLException ignored) {
	        }
	    }
	
	    /** Writes a persistent notification entry without breaking primary transactions. */
	    public static void notifyUser(int userId, Integer ticketId, String type, String title, String message) {
	        if (!getSettingBool("notifications.enabled", true)) {
	            return;
	        }
	        insertNotification(userId, ticketId, type, title, message);
	    }
	
	    public static void insertNotification(int userId, Integer ticketId, String type, String title, String message) {
	        String sql = "INSERT INTO notifications (user_id, ticket_id, type, title, message, is_read) VALUES (?, ?, ?, ?, ?, 0)";
	        try (Connection conn = getConnection();
	             PreparedStatement ps = conn.prepareStatement(sql)) {
	            ps.setInt(1, userId);
	            if (ticketId != null) ps.setInt(2, ticketId);
	            else ps.setNull(2, Types.INTEGER);
	            ps.setString(3, type);
	            ps.setString(4, title != null && title.length() > 155 ? title.substring(0, 155) + "..." : title);
	            ps.setString(5, message != null && message.length() > 495 ? message.substring(0, 495) + "..." : message);
	            ps.executeUpdate();
	        } catch (SQLException ignored) {
	        }
	    }
	
	    public static List<Integer> findActiveAdminIds() {
	        List<Integer> ids = new ArrayList<>();
	        try (Connection conn = getConnection();
	             PreparedStatement ps = conn.prepareStatement(
	                     "SELECT id FROM users WHERE role = 'ADMIN' AND is_active = 1 ORDER BY id ASC");
	             ResultSet rs = ps.executeQuery()) {
	            while (rs.next()) {
	                ids.add(rs.getInt(1));
	            }
	        } catch (SQLException ignored) {
	        }
	        return ids;
	    }
	
	    public static Map<String, String> getSettingsMap() {
	        Map<String, String> map = new LinkedHashMap<>();
	        for (String[] def : DEFAULT_SETTINGS) {
	            map.put(def[0], def[1]);
	        }
	        try (Connection conn = getConnection();
	             PreparedStatement ps = conn.prepareStatement("SELECT setting_key, setting_value FROM system_settings");
	             ResultSet rs = ps.executeQuery()) {
	            while (rs.next()) {
	                String k = rs.getString("setting_key");
	                String v = rs.getString("setting_value");
	                if (k != null && v != null && !v.isBlank()) {
	                    map.put(k, v.trim());
	                }
	            }
	        } catch (SQLException ignored) {
	        }
	        return map;
	    }
	
	    public static String getSetting(String key, String fallback) {
	        String defaultVal = fallback;
	        for (String[] def : DEFAULT_SETTINGS) {
	            if (def[0].equals(key)) {
	                defaultVal = def[1];
	                break;
	            }
	        }
	        try (Connection conn = getConnection();
	             PreparedStatement ps = conn.prepareStatement("SELECT setting_value FROM system_settings WHERE setting_key = ?")) {
	            ps.setString(1, key);
	            try (ResultSet rs = ps.executeQuery()) {
	                if (rs.next()) {
	                    String v = rs.getString(1);
	                    return (v != null && !v.isBlank()) ? v.trim() : defaultVal;
	                }
	            }
	        } catch (SQLException ignored) {
	        }
	        return defaultVal;
	    }
	
	    public static boolean getSettingBool(String key, boolean fallback) {
	        String v = getSetting(key, String.valueOf(fallback));
	        if ("true".equalsIgnoreCase(v)) return true;
	        if ("false".equalsIgnoreCase(v)) return false;
	        return fallback;
	    }
	
	    public static int getSettingInt(String key, int fallback, int min, int max) {
	        String v = getSetting(key, String.valueOf(fallback));
	        try {
	            return Math.max(min, Math.min(max, Integer.parseInt(v)));
	        } catch (NumberFormatException e) {
	            return fallback;
	        }
	    }
	
	    /** Safely maps a user row to a JSON-ready Map without password_hash. */
	    public static Map<String, Object> mapSafeUser(ResultSet rs) throws SQLException {
	        int deptId = rs.getInt("department_id");
	        Integer deptObj = rs.wasNull() ? null : deptId;
	        return JsonUtil.mapOf(
	                "id", rs.getInt("id"),
	                "fullName", rs.getString("full_name"),
	                "email", rs.getString("email"),
	                "role", rs.getString("role"),
	                "departmentId", deptObj,
	                "departmentName", rs.getString("department_name"),
	                "jobTitle", rs.getString("job_title"),
	                "phone", rs.getString("phone"),
	                "active", rs.getBoolean("is_active"),
	                "lastLoginAt", rs.getTimestamp("last_login_at"),
	                "createdAt", rs.getTimestamp("created_at")
	        );
	    }
	
	    /** Loads a safe user map by user ID (returns null if missing). */
	    public static Map<String, Object> findSafeUserById(int userId) throws SQLException {
	        String sql = """
	                SELECT u.id, u.full_name, u.email, u.role, u.department_id, d.name AS department_name,
	                       u.job_title, u.phone, u.is_active, u.last_login_at, u.created_at
	                FROM users u
	                LEFT JOIN departments d ON u.department_id = d.id
	                WHERE u.id = ?
	                """;
	        try (Connection conn = getConnection();
	             PreparedStatement ps = conn.prepareStatement(sql)) {
	            ps.setInt(1, userId);
	            try (ResultSet rs = ps.executeQuery()) {
	                return rs.next() ? mapSafeUser(rs) : null;
	            }
	        }
	    }
	
	    private static String firstNonBlank(String... values) {
	        for (String v : values) {
	            if (v != null && !v.trim().isEmpty()) {
	                return v.trim();
	            }
	        }
	        return "";
	    }
	
	    private static String firstNonNull(String... values) {
	        for (String v : values) {
	            if (v != null) {
	                return v;
	            }
	        }
	        return "";
	    }
	}
