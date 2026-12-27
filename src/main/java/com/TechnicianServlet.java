package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@WebServlet(name = "TechnicianServlet", urlPatterns = "/api/technicians/*")
public class TechnicianServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT tech.id, tech.user_id, tech.employee_code, u.full_name, u.email, u.phone,
                   u.department_id, d.name AS department_name,
                   tech.specialization, tech.skill_level, tech.availability,
                   tech.max_active_tickets, u.is_active AS user_active,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status = 'OPEN') AS open_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('IN_PROGRESS','PENDING')) AS in_progress_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('RESOLVED','CLOSED')) AS resolved_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id) AS total_assigned,
                   tech.created_at, tech.updated_at
            FROM technicians tech
            JOIN users u ON tech.user_id = u.id
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    private static final String SELECT_LEGACY = """
            SELECT u.id AS id, u.id AS user_id, CONCAT('TECH-', LPAD(u.id, 4, '0')) AS employee_code,
                   u.full_name, u.email, u.phone,
                   u.department_id, d.name AS department_name,
                   CASE
                       WHEN LOWER(COALESCE(u.job_title,'')) LIKE '%security%' OR LOWER(COALESCE(u.job_title,'')) LIKE '%iam%' THEN 'SECURITY'
                       WHEN LOWER(COALESCE(u.job_title,'')) LIKE '%network%' THEN 'NETWORK'
                       WHEN LOWER(COALESCE(u.job_title,'')) LIKE '%cloud%' THEN 'CLOUD'
                       WHEN LOWER(COALESCE(u.job_title,'')) LIKE '%software%' OR LOWER(COALESCE(u.job_title,'')) LIKE '%dev%' THEN 'SOFTWARE'
                       WHEN LOWER(COALESCE(u.job_title,'')) LIKE '%system%' OR LOWER(COALESCE(u.job_title,'')) LIKE '%hardware%' THEN 'HARDWARE'
                       ELSE 'GENERAL'
                   END AS specialization,
                   'L2' AS skill_level, IF(u.is_active = 1, 'AVAILABLE', 'OFFLINE') AS availability,
                   15 AS max_active_tickets, u.is_active AS user_active,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status = 'OPEN') AS open_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('IN_PROGRESS','PENDING')) AS in_progress_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('RESOLVED','CLOSED')) AS resolved_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id) AS total_assigned,
                   u.created_at, u.updated_at
            FROM users u
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, 403, "Technician roster is restricted to IT staff");
            return;
        }
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                ResponseUtil.sendOk(resp, findAll(req.getParameter("search"),
                        req.getParameter("specialization"), req.getParameter("availability")));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid technician ID"); return; }
            Map<String, Object> tech = findById(id);
            if (tech == null) { ResponseUtil.sendError(resp, 404, "Technician not found"); return; }
            ResponseUtil.sendOk(resp, tech);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, e.getErrorCode() == 1146
                    ? "Technicians table is missing. Please run database/upgrade_technicians.sql in MySQL Workbench."
                    : "Failed to load technicians");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can add technicians"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String fullName = ValidationUtil.cleanWhitespace(JsonUtil.getString(body, "fullName"));
        String email = ValidationUtil.sanitizeEmail(JsonUtil.getString(body, "email"));
        String password = JsonUtil.getStringRaw(body, "password");
        int minPwdLen = DBConnection.getSettingInt("security.min_password_length", 8, 6, 64);

        if (ValidationUtil.isBlank(fullName) || fullName.length() < 2) {
            ResponseUtil.sendError(resp, 400, "Full name must be at least 2 characters"); return;
        }
        if (!ValidationUtil.isValidEmail(email)) {
            ResponseUtil.sendError(resp, 400, "Please enter a valid email address (e.g., name@example.com)"); return;
        }
        if (password == null || password.length() < minPwdLen) {
            ResponseUtil.sendError(resp, 400, "Initial password must be at least " + minPwdLen + " characters"); return;
        }
        String spec = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "specialization"),
                ValidationUtil.TECH_SPECIALIZATIONS, "GENERAL");
        String level = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "skillLevel"),
                ValidationUtil.TECH_SKILL_LEVELS, "L2");
        String avail = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "availability"),
                ValidationUtil.TECH_AVAILABILITIES, "AVAILABLE");
        if (spec == null || level == null || avail == null) {
            ResponseUtil.sendError(resp, 400, "Invalid specialization, skill level, or availability"); return;
        }
        Integer deptId = JsonUtil.getInt(body, "departmentId");
        String phone = ValidationUtil.blankToNull(JsonUtil.getString(body, "phone"));
        String codeIn = ValidationUtil.blankToNull(JsonUtil.getString(body, "employeeCode"));
        Integer maxIn = JsonUtil.getInt(body, "maxActiveTickets");
        int defaultMax = DBConnection.getSettingInt("sla.default_max_tickets", 15, 1, 200);
        int maxTickets = (maxIn != null && maxIn > 0) ? maxIn : defaultMax;

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int userId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO users (full_name, email, password_hash, role, department_id, job_title, phone, is_active) VALUES (?, ?, ?, 'TECHNICIAN', ?, ?, ?, 1)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, fullName);
                    ps.setString(2, email);
                    ps.setString(3, PasswordUtil.hashPassword(password));
                    if (deptId != null) ps.setInt(4, deptId); else ps.setNull(4, Types.INTEGER);
                    ps.setString(5, level + " " + spec + " Technician");
                    ps.setString(6, phone);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) { conn.rollback(); ResponseUtil.sendError(resp, 500, "Failed to create technician"); return; }
                        userId = keys.getInt(1);
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT IGNORE INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status) VALUES (?, ?, ?, ?, ?, 'HQ - IT Support Center', CURDATE(), 'ACTIVE')")) {
                    ps.setInt(1, userId);
                    ps.setString(2, String.format("EMP-%04d", userId));
                    if (deptId != null) ps.setInt(3, deptId); else ps.setNull(3, Types.INTEGER);
                    ps.setString(4, level + " " + spec + " Technician");
                    ps.setString(5, phone);
                    ps.executeUpdate();
                } catch (SQLException e) { if (e.getErrorCode() != 1146) throw e; }

                String code = codeIn != null ? codeIn.toUpperCase() : String.format("TECH-%04d", userId);
                int techId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets) VALUES (?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, userId);
                    ps.setString(2, code);
                    ps.setString(3, spec);
                    ps.setString(4, level);
                    ps.setString(5, avail);
                    ps.setInt(6, maxTickets);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) { conn.rollback(); ResponseUtil.sendError(resp, 500, "Failed to create technician"); return; }
                        techId = keys.getInt(1);
                    }
                }
                conn.commit();
                Map<String, Object> created = findById(techId);
                DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "TECHNICIAN_CREATED",
                        "TECHNICIAN", code, "Added technician " + fullName, ResponseUtil.getClientIp(req));
                ResponseUtil.sendCreated(resp, created, "Technician " + fullName + " added");
            } catch (SQLException e) { conn.rollback(); throw e; }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                String detail = e.getMessage() != null && e.getMessage().toLowerCase().contains("employee_code")
                        ? "A technician with this technician code already exists"
                        : "An account with this email already exists (" + email + ")";
                ResponseUtil.sendError(resp, 409, detail); return;
            }
            if (e.getErrorCode() == 1146 || e.getErrorCode() == 1265
                    || (e.getMessage() != null && e.getMessage().contains("Data truncated for column 'role'"))) {
                ResponseUtil.sendError(resp, 400, "Please run database/upgrade_technicians.sql in MySQL Workbench before adding technicians."); return;
            }
            ResponseUtil.sendError(resp, 500, "Failed to create technician");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can update technicians"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid technician ID"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Technician not found"); return; }
            String fullName = ValidationUtil.isBlank(JsonUtil.getString(body, "fullName"))
                    ? String.valueOf(ex.get("fullName")) : JsonUtil.getString(body, "fullName");
            String phone = body.containsKey("phone") ? ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")) : (String) ex.get("phone");
            Integer deptId = body.containsKey("departmentId") ? JsonUtil.getInt(body, "departmentId") : (Integer) ex.get("departmentId");
            String spec = String.valueOf(ex.get("specialization"));
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "specialization"))) {
                spec = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "specialization"), ValidationUtil.TECH_SPECIALIZATIONS, null);
                if (spec == null) { ResponseUtil.sendError(resp, 400, "Invalid specialization"); return; }
            }
            String level = String.valueOf(ex.get("skillLevel"));
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "skillLevel"))) {
                level = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "skillLevel"), ValidationUtil.TECH_SKILL_LEVELS, null);
                if (level == null) { ResponseUtil.sendError(resp, 400, "Invalid skill level"); return; }
            }
            String avail = String.valueOf(ex.get("availability"));
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "availability"))) {
                avail = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "availability"), ValidationUtil.TECH_AVAILABILITIES, null);
                if (avail == null) { ResponseUtil.sendError(resp, 400, "Invalid availability"); return; }
            }
            Integer maxIn = JsonUtil.getInt(body, "maxActiveTickets");
            int maxTickets = (maxIn != null && maxIn > 0) ? maxIn : (Integer) ex.get("maxActiveTickets");
            Boolean activeIn = JsonUtil.getBoolean(body, "userActive");
            boolean active = activeIn != null ? activeIn : Boolean.TRUE.equals(ex.get("userActive"));

            try (Connection conn = DBConnection.getConnection()) {
                conn.setAutoCommit(false);
                try {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE technicians SET specialization=?, skill_level=?, availability=?, max_active_tickets=? WHERE id=?")) {
                        ps.setString(1, spec);
                        ps.setString(2, level);
                        ps.setString(3, avail);
                        ps.setInt(4, maxTickets);
                        ps.setInt(5, id);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE users SET full_name=?, phone=?, department_id=?, is_active=? WHERE id=?")) {
                        ps.setString(1, fullName);
                        ps.setString(2, phone);
                        if (deptId != null) ps.setInt(3, deptId); else ps.setNull(3, Types.INTEGER);
                        ps.setBoolean(4, active);
                        ps.setInt(5, (Integer) ex.get("userId"));
                        ps.executeUpdate();
                    }
                    conn.commit();
                } catch (SQLException e) { conn.rollback(); throw e; }
            }
            Map<String, Object> updated = findById(id);
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "TECHNICIAN_UPDATED",
                    "TECHNICIAN", String.valueOf(updated.get("employeeCode")),
                    "Updated technician availability to " + avail, ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, e.getErrorCode() == 1146
                    ? "Please run database/upgrade_technicians.sql in MySQL Workbench before editing technician profiles."
                    : "Failed to update technician");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can remove technicians"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid technician ID"); return; }
        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Technician not found"); return; }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM technicians WHERE id = ?")) {
                ps.setInt(1, id);
                if (ps.executeUpdate() == 0) { ResponseUtil.sendError(resp, 404, "Technician not found"); return; }
            }
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "TECHNICIAN_DELETED",
                    "TECHNICIAN", String.valueOf(ex.get("employeeCode")),
                    "Removed technician " + ex.get("fullName"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, 200, "Technician removed from roster");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to remove technician");
        }
    }

    private List<Map<String, Object>> findAll(String search, String spec, String avail) throws SQLException {
        try { return queryAll(false, search, spec, avail); }
        catch (SQLException e) { if (e.getErrorCode() == 1146) return queryAll(true, search, spec, avail); throw e; }
    }

    private List<Map<String, Object>> queryAll(boolean legacy, String search, String spec, String avail) throws SQLException {
        StringBuilder sql = new StringBuilder(legacy ? SELECT_LEGACY : SELECT_BASE)
                .append(legacy ? " WHERE u.role IN ('TECHNICIAN','AGENT') " : " WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (search != null && !search.trim().isEmpty()) {
            sql.append(legacy
                    ? " AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(CONCAT('TECH-',LPAD(u.id,4,'0'))) LIKE ?) "
                    : " AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(tech.employee_code,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 3; i++) params.add(like);
        }
        if (!legacy && spec != null && !spec.isBlank() && !"ALL".equalsIgnoreCase(spec)) {
            sql.append(" AND tech.specialization = ? "); params.add(spec.trim().toUpperCase());
        }
        if (!legacy && avail != null && !avail.isBlank() && !"ALL".equalsIgnoreCase(avail)) {
            sql.append(" AND tech.availability = ? "); params.add(avail.trim().toUpperCase());
        }
        sql.append(" ORDER BY (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('OPEN','IN_PROGRESS','PENDING')) ASC, u.full_name ASC ");

        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> t = mapRow(rs);
                    if (legacy) {
                        if (spec != null && !spec.isBlank() && !"ALL".equalsIgnoreCase(spec)
                                && !spec.trim().equalsIgnoreCase(String.valueOf(t.get("specialization")))) continue;
                        if (avail != null && !avail.isBlank() && !"ALL".equalsIgnoreCase(avail)
                                && !avail.trim().equalsIgnoreCase(String.valueOf(t.get("availability")))) continue;
                    }
                    list.add(t);
                }
            }
        }
        return list;
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try { return queryOne(SELECT_BASE + " WHERE tech.id = ?", id); }
        catch (SQLException e) {
            if (e.getErrorCode() == 1146) return queryOne(SELECT_LEGACY + " WHERE u.id = ? AND u.role IN ('TECHNICIAN','AGENT')", id);
            throw e;
        }
    }

    private Map<String, Object> queryOne(String sql, int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? mapRow(rs) : null; }
        }
    }

    private Map<String, Object> mapRow(ResultSet rs) throws SQLException {
        int did = rs.getInt("department_id");
        int open = rs.getInt("open_tickets");
        int prog = rs.getInt("in_progress_tickets");
        return JsonUtil.mapOf(
                "id", rs.getInt("id"), "userId", rs.getInt("user_id"),
                "employeeCode", rs.getString("employee_code"), "fullName", rs.getString("full_name"),
                "email", rs.getString("email"), "phone", rs.getString("phone"),
                "departmentId", rs.wasNull() ? null : did, "departmentName", rs.getString("department_name"),
                "specialization", rs.getString("specialization"), "skillLevel", rs.getString("skill_level"),
                "availability", rs.getString("availability"), "maxActiveTickets", rs.getInt("max_active_tickets"),
                "openTickets", open, "inProgressTickets", prog, "activeTickets", open + prog,
                "resolvedTickets", rs.getInt("resolved_tickets"), "totalAssignedTickets", rs.getInt("total_assigned"),
                "userActive", rs.getBoolean("user_active"), "createdAt", rs.getTimestamp("created_at"),
                "updatedAt", rs.getTimestamp("updated_at")
        );
    }
}
