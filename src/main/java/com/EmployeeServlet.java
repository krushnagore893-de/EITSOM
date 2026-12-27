package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@WebServlet(name = "EmployeeServlet", urlPatterns = "/api/employees/*")
public class EmployeeServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT e.id, e.user_id, e.employee_code, u.full_name, u.email, u.role,
                   e.department_id, d.name AS department_name, e.designation, e.phone,
                   e.office_location, e.hire_date, e.employment_status, u.is_active AS user_active,
                   (SELECT COUNT(*) FROM assets a WHERE a.assigned_to = u.id) AS assigned_asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.requester_id = u.id) AS ticket_count,
                   e.created_at, e.updated_at
            FROM employees e
            JOIN users u ON e.user_id = u.id
            LEFT JOIN departments d ON e.department_id = d.id
            """;

    private static final String SELECT_LEGACY = """
            SELECT u.id AS id, u.id AS user_id, CONCAT('EMP-', LPAD(u.id, 4, '0')) AS employee_code,
                   u.full_name, u.email, u.role,
                   u.department_id, d.name AS department_name, u.job_title AS designation, u.phone,
                   NULL AS office_location, DATE(u.created_at) AS hire_date,
                   IF(u.is_active = 1, 'ACTIVE', 'TERMINATED') AS employment_status,
                   u.is_active AS user_active,
                   (SELECT COUNT(*) FROM assets a WHERE a.assigned_to = u.id) AS assigned_asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.requester_id = u.id) AS ticket_count,
                   u.created_at, u.updated_at
            FROM users u
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, 403, "Employee directory is restricted to Admin and Technician staff");
            return;
        }
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                Integer deptId = null;
                String dp = req.getParameter("departmentId");
                if (dp != null && !dp.isBlank() && !"ALL".equalsIgnoreCase(dp)) {
                    try { deptId = Integer.parseInt(dp.trim()); } catch (NumberFormatException ignored) {}
                }
                ResponseUtil.sendOk(resp, findAll(req.getParameter("search"), deptId, req.getParameter("status")));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid employee ID"); return; }
            Map<String, Object> emp = findById(id);
            if (emp == null) { ResponseUtil.sendError(resp, 404, "Employee not found"); return; }
            ResponseUtil.sendOk(resp, emp);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, e.getErrorCode() == 1146
                    ? "Employees table is missing. Please run database/upgrade_v2.sql in MySQL Workbench."
                    : "Failed to load employees");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can add employees"); return; }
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
        String role = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "role"), ValidationUtil.ROLES, "EMPLOYEE");
        String empStatus = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "employmentStatus"),
                ValidationUtil.EMPLOYMENT_STATUSES, "ACTIVE");
        if (role == null || empStatus == null) { ResponseUtil.sendError(resp, 400, "Invalid role or employment status"); return; }

        Integer deptId = JsonUtil.getInt(body, "departmentId");
        String desig = ValidationUtil.blankToNull(JsonUtil.getString(body, "designation"));
        String phone = ValidationUtil.blankToNull(JsonUtil.getString(body, "phone"));
        String loc = ValidationUtil.blankToNull(JsonUtil.getString(body, "officeLocation"));
        Date hire = ValidationUtil.parseSqlDate(JsonUtil.getString(body, "hireDate"));
        String empCode = ValidationUtil.blankToNull(JsonUtil.getString(body, "employeeCode"));

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int userId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO users (full_name, email, password_hash, role, department_id, job_title, phone, is_active) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, fullName);
                    ps.setString(2, email);
                    ps.setString(3, PasswordUtil.hashPassword(password));
                    ps.setString(4, role);
                    if (deptId != null) ps.setInt(5, deptId); else ps.setNull(5, Types.INTEGER);
                    ps.setString(6, desig);
                    ps.setString(7, phone);
                    ps.setBoolean(8, !"TERMINATED".equals(empStatus));
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) { conn.rollback(); ResponseUtil.sendError(resp, 500, "Failed to create employee"); return; }
                        userId = keys.getInt(1);
                    }
                }
                String code = empCode != null ? empCode.toUpperCase() : String.format("EMP-%04d", userId);
                Integer empId = null;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, userId);
                    ps.setString(2, code);
                    if (deptId != null) ps.setInt(3, deptId); else ps.setNull(3, Types.INTEGER);
                    ps.setString(4, desig);
                    ps.setString(5, phone);
                    ps.setString(6, loc);
                    if (hire != null) ps.setDate(7, hire); else ps.setNull(7, Types.DATE);
                    ps.setString(8, empStatus);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) { if (keys.next()) empId = keys.getInt(1); }
                } catch (SQLException e) {
                    if (e.getErrorCode() != 1146) throw e;
                }
                if (empId != null && "TECHNICIAN".equals(role)) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT IGNORE INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets) VALUES (?, ?, 'GENERAL', 'L2', 'AVAILABLE', 15)")) {
                        ps.setInt(1, userId);
                        ps.setString(2, String.format("TECH-%04d", userId));
                        ps.executeUpdate();
                    } catch (SQLException e) { if (e.getErrorCode() != 1146) throw e; }
                }
                conn.commit();
                Map<String, Object> created = empId != null ? findById(empId) : findByUserId(userId);
                DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "EMPLOYEE_CREATED",
                        "EMPLOYEE", code, "Added employee " + fullName + " (" + role + ")", ResponseUtil.getClientIp(req));
                ResponseUtil.sendCreated(resp, created, "Employee " + code + " created");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                String detail = e.getMessage() != null && e.getMessage().toLowerCase().contains("employee_code")
                        ? "An employee with this employee code already exists"
                        : "An account with this email already exists (" + email + ")";
                ResponseUtil.sendError(resp, 409, detail); return;
            }
            if (e.getErrorCode() == 1265 || (e.getMessage() != null && e.getMessage().contains("Data truncated for column 'role'"))) {
                ResponseUtil.sendError(resp, 400, "Role TECHNICIAN requires running database/upgrade_v2.sql in MySQL Workbench first."); return;
            }
            ResponseUtil.sendError(resp, 500, "Failed to create employee");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can edit employees"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid employee ID"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Employee not found"); return; }

            String fullName = ValidationUtil.isBlank(JsonUtil.getString(body, "fullName"))
                    ? String.valueOf(ex.get("fullName")) : JsonUtil.getString(body, "fullName");
            String email = ValidationUtil.sanitizeEmail(JsonUtil.getString(body, "email"));
            if (ValidationUtil.isBlank(email)) email = String.valueOf(ex.get("email"));
            else if (!ValidationUtil.isValidEmail(email)) {
                ResponseUtil.sendError(resp, 400, "Please enter a valid email address (e.g., name@example.com)"); return;
            }
            String empCode = ValidationUtil.isBlank(JsonUtil.getString(body, "employeeCode"))
                    ? String.valueOf(ex.get("employeeCode")) : JsonUtil.getString(body, "employeeCode").toUpperCase();
            String role = String.valueOf(ex.get("role"));
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "role"))) {
                role = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "role"), ValidationUtil.ROLES, null);
                if (role == null) { ResponseUtil.sendError(resp, 400, "Invalid role"); return; }
            }
            String status = String.valueOf(ex.get("employmentStatus"));
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "employmentStatus"))) {
                status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "employmentStatus"),
                        ValidationUtil.EMPLOYMENT_STATUSES, null);
                if (status == null) { ResponseUtil.sendError(resp, 400, "Invalid status"); return; }
            }
            Integer deptId = body.containsKey("departmentId") ? JsonUtil.getInt(body, "departmentId") : (Integer) ex.get("departmentId");
            String desig = body.containsKey("designation") ? ValidationUtil.blankToNull(JsonUtil.getString(body, "designation")) : (String) ex.get("designation");
            String phone = body.containsKey("phone") ? ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")) : (String) ex.get("phone");
            String loc = body.containsKey("officeLocation") ? ValidationUtil.blankToNull(JsonUtil.getString(body, "officeLocation")) : (String) ex.get("officeLocation");
            Date hire = body.containsKey("hireDate") ? ValidationUtil.parseSqlDate(JsonUtil.getString(body, "hireDate")) : (Date) ex.get("hireDate");
            int targetUserId = (Integer) ex.get("userId");

            try (Connection conn = DBConnection.getConnection()) {
                conn.setAutoCommit(false);
                try {
                    boolean hasEmp = true;
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE employees SET employee_code=?, department_id=?, designation=?, phone=?, office_location=?, hire_date=?, employment_status=? WHERE id=?")) {
                        ps.setString(1, empCode);
                        if (deptId != null) ps.setInt(2, deptId); else ps.setNull(2, Types.INTEGER);
                        ps.setString(3, desig);
                        ps.setString(4, phone);
                        ps.setString(5, loc);
                        if (hire != null) ps.setDate(6, hire); else ps.setNull(6, Types.DATE);
                        ps.setString(7, status);
                        ps.setInt(8, id);
                        ps.executeUpdate();
                    } catch (SQLException e) {
                        if (e.getErrorCode() == 1146) hasEmp = false; else throw e;
                    }
                    try (PreparedStatement ps = conn.prepareStatement(
                            "UPDATE users SET full_name=?, email=?, role=?, department_id=?, job_title=?, phone=?, is_active=? WHERE id=?")) {
                        ps.setString(1, fullName);
                        ps.setString(2, email);
                        ps.setString(3, role);
                        if (deptId != null) ps.setInt(4, deptId); else ps.setNull(4, Types.INTEGER);
                        ps.setString(5, desig);
                        ps.setString(6, phone);
                        ps.setBoolean(7, Boolean.TRUE.equals(ex.get("userActive")) && !"TERMINATED".equals(status));
                        ps.setInt(8, targetUserId);
                        ps.executeUpdate();
                    }
                    if (hasEmp && "TECHNICIAN".equals(role)) {
                        try (PreparedStatement ps = conn.prepareStatement(
                                "INSERT IGNORE INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets) VALUES (?, ?, 'GENERAL', 'L2', 'AVAILABLE', 15)")) {
                            ps.setInt(1, targetUserId);
                            ps.setString(2, String.format("TECH-%04d", targetUserId));
                            ps.executeUpdate();
                        } catch (SQLException e) { if (e.getErrorCode() != 1146) throw e; }
                    }
                    conn.commit();
                    Map<String, Object> updated = hasEmp ? findById(id) : findByUserId(targetUserId);
                    DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "EMPLOYEE_UPDATED",
                            "EMPLOYEE", empCode, "Updated employee " + fullName, ResponseUtil.getClientIp(req));
                    ResponseUtil.sendOk(resp, updated);
                } catch (SQLException e) { conn.rollback(); throw e; }
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) { ResponseUtil.sendError(resp, 409, "Email or employee code already in use"); return; }
            ResponseUtil.sendError(resp, 500, "Failed to update employee");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can delete employees"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid employee ID"); return; }
        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Employee not found"); return; }
            int targetUid = (Integer) ex.get("userId");
            if (targetUid == AuthFilter.getUserId(user)) {
                ResponseUtil.sendError(resp, 400, "You cannot delete your own employee record"); return;
            }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
                ps.setInt(1, targetUid);
                ps.executeUpdate();
            }
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "EMPLOYEE_DELETED",
                    "EMPLOYEE", String.valueOf(ex.get("employeeCode")),
                    "Deleted employee " + ex.get("email"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, 200, "Employee " + ex.get("employeeCode") + " deleted");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1451) {
                ResponseUtil.sendError(resp, 409,
                        "Cannot delete employee with linked tickets, comments, or asset history. Set status to TERMINATED instead.");
                return;
            }
            ResponseUtil.sendError(resp, 500, "Failed to delete employee");
        }
    }

    private List<Map<String, Object>> findAll(String search, Integer deptId, String status) throws SQLException {
        try { return queryAll(false, search, deptId, status); }
        catch (SQLException e) { if (e.getErrorCode() == 1146) return queryAll(true, search, deptId, status); throw e; }
    }

    private List<Map<String, Object>> queryAll(boolean legacy, String search, Integer deptId, String status) throws SQLException {
        StringBuilder sql = new StringBuilder(legacy ? SELECT_LEGACY : SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (search != null && !search.trim().isEmpty()) {
            sql.append(legacy
                    ? " AND (LOWER(CONCAT('EMP-',LPAD(u.id,4,'0'))) LIKE ? OR LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(u.job_title,'')) LIKE ? OR LOWER(COALESCE(d.name,'')) LIKE ?) "
                    : " AND (LOWER(e.employee_code) LIKE ? OR LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(e.designation,'')) LIKE ? OR LOWER(COALESCE(d.name,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 5; i++) params.add(like);
        }
        if (deptId != null) { sql.append(legacy ? " AND u.department_id = ? " : " AND e.department_id = ? "); params.add(deptId); }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            String upper = status.trim().toUpperCase();
            if (legacy) {
                if ("ACTIVE".equals(upper)) sql.append(" AND u.is_active = 1 ");
                else if ("TERMINATED".equals(upper)) sql.append(" AND u.is_active = 0 ");
                else return new ArrayList<>();
            } else {
                sql.append(" AND e.employment_status = ? "); params.add(upper);
            }
        }
        sql.append(" ORDER BY u.full_name ASC ");
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(mapRow(rs)); }
        }
        return list;
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try { return queryOne(SELECT_BASE + " WHERE e.id = ?", id); }
        catch (SQLException e) { if (e.getErrorCode() == 1146) return queryOne(SELECT_LEGACY + " WHERE u.id = ?", id); throw e; }
    }

    private Map<String, Object> findByUserId(int uid) throws SQLException {
        try { return queryOne(SELECT_BASE + " WHERE e.user_id = ?", uid); }
        catch (SQLException e) { if (e.getErrorCode() == 1146) return queryOne(SELECT_LEGACY + " WHERE u.id = ?", uid); throw e; }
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
        return JsonUtil.mapOf(
                "id", rs.getInt("id"), "userId", rs.getInt("user_id"),
                "employeeCode", rs.getString("employee_code"), "fullName", rs.getString("full_name"),
                "email", rs.getString("email"), "role", rs.getString("role"),
                "departmentId", rs.wasNull() ? null : did, "departmentName", rs.getString("department_name"),
                "designation", rs.getString("designation"), "phone", rs.getString("phone"),
                "officeLocation", rs.getString("office_location"), "hireDate", rs.getDate("hire_date"),
                "employmentStatus", rs.getString("employment_status"), "userActive", rs.getBoolean("user_active"),
                "assignedAssetCount", rs.getInt("assigned_asset_count"), "ticketCount", rs.getInt("ticket_count"),
                "createdAt", rs.getTimestamp("created_at"), "updatedAt", rs.getTimestamp("updated_at")
        );
    }
}
