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

@WebServlet(name = "DepartmentServlet", urlPatterns = "/api/departments/*")
public class DepartmentServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT d.id, d.name, d.code, d.description, d.manager_user_id,
                   m.full_name AS manager_name, d.created_at,
                   (SELECT COUNT(*) FROM users u WHERE u.department_id = d.id) AS user_count,
                   (SELECT COUNT(*) FROM assets a WHERE a.department_id = d.id) AS asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id) AS ticket_count
            FROM departments d
            LEFT JOIN users m ON d.manager_user_id = m.id
            """;

    private static final String SELECT_LEGACY = """
            SELECT d.id, d.name, d.code, d.description, NULL AS manager_user_id,
                   NULL AS manager_name, d.created_at,
                   (SELECT COUNT(*) FROM users u WHERE u.department_id = d.id) AS user_count,
                   (SELECT COUNT(*) FROM assets a WHERE a.department_id = d.id) AS asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id) AS ticket_count
            FROM departments d
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            List<Map<String, Object>> list;
            try { list = queryList(SELECT_BASE + " ORDER BY d.name ASC"); }
            catch (SQLException e) {
                if (e.getErrorCode() == 1054) list = queryList(SELECT_LEGACY + " ORDER BY d.name ASC");
                else throw e;
            }
            ResponseUtil.sendOk(resp, list);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to load departments");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can manage departments"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String name = JsonUtil.getString(body, "name");
        String code = JsonUtil.getString(body, "code");
        String desc = ValidationUtil.blankToNull(JsonUtil.getString(body, "description"));
        Integer mgrId = JsonUtil.getInt(body, "managerUserId");
        if (ValidationUtil.isBlank(name) || ValidationUtil.isBlank(code)) {
            ResponseUtil.sendError(resp, 400, "Department name and code are required");
            return;
        }
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO departments (name, code, description, manager_user_id) VALUES (?, ?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, code.toUpperCase());
            ps.setString(3, desc);
            if (mgrId != null) ps.setInt(4, mgrId); else ps.setNull(4, Types.INTEGER);
            ps.executeUpdate();
            int id;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                id = keys.next() ? keys.getInt(1) : 0;
            }
            Map<String, Object> created = findById(id);
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "DEPARTMENT_CREATED",
                    "DEPARTMENT", code.toUpperCase(), "Created department " + name, ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created, "Department created");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) { ResponseUtil.sendError(resp, 409, "Department name or code already exists"); return; }
            ResponseUtil.sendError(resp, 500, "Failed to create department");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can manage departments"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid department ID"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String name = JsonUtil.getString(body, "name");
        String code = JsonUtil.getString(body, "code");
        String desc = ValidationUtil.blankToNull(JsonUtil.getString(body, "description"));
        Integer mgrId = JsonUtil.getInt(body, "managerUserId");
        if (ValidationUtil.isBlank(name) || ValidationUtil.isBlank(code)) {
            ResponseUtil.sendError(resp, 400, "Department name and code are required");
            return;
        }
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE departments SET name=?, code=?, description=?, manager_user_id=? WHERE id=?")) {
            ps.setString(1, name);
            ps.setString(2, code.toUpperCase());
            ps.setString(3, desc);
            if (mgrId != null) ps.setInt(4, mgrId); else ps.setNull(4, Types.INTEGER);
            ps.setInt(5, id);
            if (ps.executeUpdate() == 0) { ResponseUtil.sendError(resp, 404, "Department not found"); return; }
            Map<String, Object> updated = findById(id);
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "DEPARTMENT_UPDATED",
                    "DEPARTMENT", code.toUpperCase(), "Updated department " + name, ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) { ResponseUtil.sendError(resp, 409, "Department name or code already exists"); return; }
            ResponseUtil.sendError(resp, 500, "Failed to update department");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can delete departments"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid department ID"); return; }
        try {
            Map<String, Object> existing = findById(id);
            if (existing == null) { ResponseUtil.sendError(resp, 404, "Department not found"); return; }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM departments WHERE id = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "DEPARTMENT_DELETED",
                    "DEPARTMENT", String.valueOf(existing.get("code")),
                    "Deleted department " + existing.get("name"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, 200, "Department deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to delete department");
        }
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try { return queryOne(SELECT_BASE + " WHERE d.id = ?", id); }
        catch (SQLException e) {
            if (e.getErrorCode() == 1054) return queryOne(SELECT_LEGACY + " WHERE d.id = ?", id);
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

    private List<Map<String, Object>> queryList(String sql) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        }
        return list;
    }

    private Map<String, Object> mapRow(ResultSet rs) throws SQLException {
        int mgr = rs.getInt("manager_user_id");
        return JsonUtil.mapOf(
                "id", rs.getInt("id"), "name", rs.getString("name"), "code", rs.getString("code"),
                "description", rs.getString("description"), "managerUserId", rs.wasNull() ? null : mgr,
                "managerName", rs.getString("manager_name"), "userCount", rs.getInt("user_count"),
                "assetCount", rs.getInt("asset_count"), "ticketCount", rs.getInt("ticket_count"),
                "createdAt", rs.getTimestamp("created_at")
        );
    }
}
