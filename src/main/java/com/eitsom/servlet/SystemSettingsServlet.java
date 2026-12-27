package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.SystemSettingDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.SystemSetting;
import com.eitsom.model.User;
import com.eitsom.util.JsonUtil;
import com.eitsom.util.ResponseUtil;
import com.eitsom.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@WebServlet(name = "SystemSettingsServlet", urlPatterns = "/api/settings/*")
public class SystemSettingsServlet extends HttpServlet {

    private static final Set<String> TIMEZONES = Set.of(
            "Asia/Kolkata", "UTC", "America/New_York", "America/Los_Angeles",
            "Europe/London", "Europe/Berlin", "Asia/Singapore", "Australia/Sydney");

    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can view system settings");
            return;
        }
        try {
            SystemSettingDAO.SettingsResult res = settingsDAO.findAll(req.getParameter("category"));
            ResponseUtil.sendOk(resp, JsonUtil.mapOf(
                    "items", res.getItems().stream().map(SystemSetting::toMap).toList(),
                    "persisted", res.isPersisted(),
                    "migrationHint", res.isPersisted() ? null
                            : "Run database/upgrade_admin_settings.sql in MySQL Workbench to enable saving settings."
            ));
        } catch (SQLException e) {
            getServletContext().log("SystemSettingsServlet GET error: " + e.getMessage(), e);
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load system settings");
        }
    }

    @Override
    @SuppressWarnings("unchecked")
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can update system settings");
            return;
        }

        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        Map<String, Object> rawSettings = body;
        Object nested = body.get("settings");
        if (nested instanceof Map<?, ?> mapObj) {
            rawSettings = (Map<String, Object>) mapObj;
        }

        Map<String, String> validated = new LinkedHashMap<>();
        for (Map.Entry<String, Object> entry : rawSettings.entrySet()) {
            String key = entry.getKey();
            if (!SystemSettingDAO.isKnownKey(key)) {
                continue;
            }
            SystemSetting def = SystemSettingDAO.getDefinition(key);
            String rawVal = entry.getValue() == null ? "" : String.valueOf(entry.getValue()).trim();

            String error = validateSetting(key, def.getValueType(), rawVal);
            if (error != null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        def.getLabel() + ": " + error);
                return;
            }
            String finalVal = normalizeSetting(key, def.getValueType(), rawVal);
            validated.put(key, finalVal);
        }

        if (validated.isEmpty()) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "No valid settings provided to update");
            return;
        }

        try {
            settingsDAO.upsertAll(validated, currentUser.getId());
            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "SETTINGS_UPDATED", "SYSTEM",
                    "system_settings", "Updated " + validated.size() + " system settings: "
                            + String.join(", ", validated.keySet()),
                    ResponseUtil.getClientIp(req));
            SystemSettingDAO.SettingsResult updated = settingsDAO.findAll(null);
            ResponseUtil.sendOk(resp, JsonUtil.mapOf(
                    "items", updated.getItems().stream().map(SystemSetting::toMap).toList(),
                    "persisted", true,
                    "message", "System settings saved successfully"
            ));
        } catch (SQLException e) {
            getServletContext().log("SystemSettingsServlet PUT error: " + e.getMessage(), e);
            if (e.getErrorCode() == 1146) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "The system_settings table does not exist yet. Please run database/upgrade_admin_settings.sql in MySQL Workbench.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to save system settings");
        }
    }

    private String validateSetting(String key, String type, String value) {
        if ("EMAIL".equals(type)) {
            return ValidationUtil.isValidEmail(value) ? null : "Please enter a valid email address";
        }
        if ("BOOLEAN".equals(type)) {
            if ("true".equalsIgnoreCase(value) || "false".equalsIgnoreCase(value)) {
                return null;
            }
            return "Must be true or false";
        }
        if ("NUMBER".equals(type)) {
            try {
                int num = Integer.parseInt(value);
                if ("sla.default_max_tickets".equals(key) && (num < 1 || num > 200)) {
                    return "Must be between 1 and 200";
                }
                if ("security.session_timeout_min".equals(key) && (num < 5 || num > 1440)) {
                    return "Must be between 5 and 1440 minutes";
                }
                if ("security.min_password_length".equals(key) && (num < 6 || num > 64)) {
                    return "Must be between 6 and 64 characters";
                }
                return num >= 0 ? null : "Must be a positive number";
            } catch (NumberFormatException e) {
                return "Must be a valid whole number";
            }
        }
        if ("SELECT".equals(type)) {
            if ("org.timezone".equals(key) && !TIMEZONES.contains(value)) {
                return "Unsupported timezone";
            }
            if ("sla.default_priority".equals(key)
                    && !ValidationUtil.PRIORITIES.contains(value.toUpperCase())) {
                return "Must be LOW, MEDIUM, HIGH, or CRITICAL";
            }
            return null;
        }
        if (value.isEmpty()) {
            return "Value cannot be empty";
        }
        if (value.length() > 500) {
            return "Value must be 500 characters or fewer";
        }
        return null;
    }

    private String normalizeSetting(String key, String type, String value) {
        if ("BOOLEAN".equals(type)) {
            return "true".equalsIgnoreCase(value) ? "true" : "false";
        }
        if ("EMAIL".equals(type)) {
            String clean = ValidationUtil.sanitizeEmail(value);
            return clean == null ? value : clean;
        }
        if ("sla.default_priority".equals(key)) {
            return value.toUpperCase();
        }
        return ValidationUtil.cleanWhitespace(value);
    }
}
