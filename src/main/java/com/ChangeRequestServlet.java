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
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@WebServlet(name = "ChangeRequestServlet", urlPatterns = "/api/changes/*")
public class ChangeRequestServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT cr.id, cr.change_number, cr.title, cr.description, cr.change_type,
                   cr.risk_level, cr.impact, cr.status,
                   cr.requested_by, req.full_name AS requested_by_name,
                   cr.approved_by, app.full_name AS approved_by_name,
                   cr.scheduled_start, cr.scheduled_end, cr.rollback_plan,
                   cr.approval_notes, cr.decided_at, cr.created_at, cr.updated_at
            FROM change_requests cr
            JOIN users req ON cr.requested_by = req.id
            LEFT JOIN users app ON cr.approved_by = app.id
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) { ResponseUtil.sendError(resp, 403, "Change Management is restricted to IT staff"); return; }
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                ResponseUtil.sendOk(resp, findAll(req.getParameter("search"),
                        req.getParameter("status"), req.getParameter("riskLevel")));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid change ID"); return; }
            Map<String, Object> cr = findById(id);
            if (cr == null) { ResponseUtil.sendError(resp, 404, "Change request not found"); return; }
            ResponseUtil.sendOk(resp, cr);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to load change requests");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id != null && "decision".equals(ResponseUtil.parseSubResource(pathInfo))) {
                handleDecision(req, resp, user, id);
                return;
            }
            ResponseUtil.sendError(resp, 404, "Endpoint not found");
            return;
        }
        if (!AuthFilter.isStaff(user)) { ResponseUtil.sendError(resp, 403, "Only IT staff can submit change requests"); return; }

        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String title = JsonUtil.getString(body, "title");
        String desc = JsonUtil.getString(body, "description");
        if (ValidationUtil.isBlank(title) || ValidationUtil.isBlank(desc)) {
            ResponseUtil.sendError(resp, 400, "Title and description are required"); return;
        }
        String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "changeType"), ValidationUtil.CHANGE_TYPES, "NORMAL");
        String risk = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "riskLevel"), ValidationUtil.RISK_LEVELS, "MEDIUM");
        String impact = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "impact"), ValidationUtil.RISK_LEVELS, "MEDIUM");
        if (type == null || risk == null || impact == null) {
            ResponseUtil.sendError(resp, 400, "Invalid change type, risk level, or impact"); return;
        }
        Timestamp start = ValidationUtil.parseSqlDateTime(JsonUtil.getString(body, "scheduledStart"));
        Timestamp end = ValidationUtil.parseSqlDateTime(JsonUtil.getString(body, "scheduledEnd"));
        String rollback = ValidationUtil.blankToNull(JsonUtil.getString(body, "rollbackPlan"));
        int userId = AuthFilter.getUserId(user);

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int newId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO change_requests (change_number, title, description, change_type, risk_level, impact, status, requested_by, scheduled_start, scheduled_end, rollback_plan) VALUES (?, ?, ?, ?, ?, ?, 'PENDING_APPROVAL', ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, "CHG-" + System.currentTimeMillis());
                    ps.setString(2, title);
                    ps.setString(3, desc);
                    ps.setString(4, type);
                    ps.setString(5, risk);
                    ps.setString(6, impact);
                    ps.setInt(7, userId);
                    if (start != null) ps.setTimestamp(8, start); else ps.setNull(8, Types.TIMESTAMP);
                    if (end != null) ps.setTimestamp(9, end); else ps.setNull(9, Types.TIMESTAMP);
                    ps.setString(10, rollback);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) { conn.rollback(); ResponseUtil.sendError(resp, 500, "Failed to create change request"); return; }
                        newId = keys.getInt(1);
                    }
                }
                try (PreparedStatement upd = conn.prepareStatement("UPDATE change_requests SET change_number=? WHERE id=?")) {
                    upd.setString(1, String.format("CHG-%05d", newId));
                    upd.setInt(2, newId);
                    upd.executeUpdate();
                }
                conn.commit();
                Map<String, Object> created = findById(newId);
                String num = String.valueOf(created.get("changeNumber"));
                for (int adminId : DBConnection.findActiveAdminIds()) {
                    if (adminId != userId) {
                        DBConnection.notifyUser(adminId, null, "SYSTEM", "CAB Approval Requested: " + num,
                                AuthFilter.getUserName(user) + " submitted \"" + title + "\" (" + risk + " risk).");
                    }
                }
                DBConnection.logAudit(userId, AuthFilter.getUserEmail(user), "CHANGE_CREATED",
                        "CHANGE", num, "Submitted RFC: " + title, ResponseUtil.getClientIp(req));
                ResponseUtil.sendCreated(resp, created, "Change request " + num + " submitted");
            } catch (SQLException e) { conn.rollback(); throw e; }
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to create change request");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) { ResponseUtil.sendError(resp, 403, "Only IT staff can update change requests"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid change ID"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Change request not found"); return; }
            String title = JsonUtil.getString(body, "title");
            String desc = JsonUtil.getString(body, "description");
            if (ValidationUtil.isBlank(title) || ValidationUtil.isBlank(desc)) {
                ResponseUtil.sendError(resp, 400, "Title and description are required"); return;
            }
            String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "changeType"),
                    ValidationUtil.CHANGE_TYPES, String.valueOf(ex.get("changeType")));
            String risk = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "riskLevel"),
                    ValidationUtil.RISK_LEVELS, String.valueOf(ex.get("riskLevel")));
            String impact = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "impact"),
                    ValidationUtil.RISK_LEVELS, String.valueOf(ex.get("impact")));
            String status = String.valueOf(ex.get("status"));
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "status"))) {
                status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"), ValidationUtil.CHANGE_STATUSES, null);
                if (status == null) { ResponseUtil.sendError(resp, 400, "Invalid status"); return; }
                if (("APPROVED".equals(status) || "REJECTED".equals(status)) && !AuthFilter.isAdmin(user)) {
                    ResponseUtil.sendError(resp, 403, "Only Change Advisory Board (Admin) can approve or reject RFCs"); return;
                }
            }
            if (type == null || risk == null || impact == null) {
                ResponseUtil.sendError(resp, 400, "Invalid change type, risk level, or impact"); return;
            }
            Timestamp start = ValidationUtil.parseSqlDateTime(JsonUtil.getString(body, "scheduledStart"));
            Timestamp end = ValidationUtil.parseSqlDateTime(JsonUtil.getString(body, "scheduledEnd"));
            String rollback = ValidationUtil.blankToNull(JsonUtil.getString(body, "rollbackPlan"));

            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE change_requests SET title=?, description=?, change_type=?, risk_level=?, impact=?, status=?, scheduled_start=?, scheduled_end=?, rollback_plan=? WHERE id=?")) {
                ps.setString(1, title);
                ps.setString(2, desc);
                ps.setString(3, type);
                ps.setString(4, risk);
                ps.setString(5, impact);
                ps.setString(6, status);
                if (start != null) ps.setTimestamp(7, start); else ps.setNull(7, Types.TIMESTAMP);
                if (end != null) ps.setTimestamp(8, end); else ps.setNull(8, Types.TIMESTAMP);
                ps.setString(9, rollback);
                ps.setInt(10, id);
                ps.executeUpdate();
            }
            Map<String, Object> updated = findById(id);
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "CHANGE_UPDATED",
                    "CHANGE", String.valueOf(updated.get("changeNumber")),
                    "Updated RFC status to " + status, ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to update change request");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can delete change requests"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid change ID"); return; }
        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Change request not found"); return; }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM change_requests WHERE id=?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            String num = String.valueOf(ex.get("changeNumber"));
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "CHANGE_DELETED",
                    "CHANGE", num, "Deleted RFC: " + ex.get("title"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, 200, "Change request " + num + " deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to delete change request");
        }
    }

    private void handleDecision(HttpServletRequest req, HttpServletResponse resp, Map<String, Object> user, int id)
            throws IOException {
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, 403, "Only administrators (CAB approvers) can approve or reject changes"); return;
        }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }
        String dec = JsonUtil.getString(body, "decision");
        String notes = ValidationUtil.blankToNull(JsonUtil.getString(body, "notes"));
        String newStatus;
        if ("APPROVE".equalsIgnoreCase(dec) || "APPROVED".equalsIgnoreCase(dec)) newStatus = "APPROVED";
        else if ("REJECT".equalsIgnoreCase(dec) || "REJECTED".equalsIgnoreCase(dec)) newStatus = "REJECTED";
        else if ("IMPLEMENTED".equalsIgnoreCase(dec)) newStatus = "IMPLEMENTED";
        else if ("ROLLED_BACK".equalsIgnoreCase(dec)) newStatus = "ROLLED_BACK";
        else { ResponseUtil.sendError(resp, 400, "Decision must be APPROVE, REJECT, IMPLEMENTED, or ROLLED_BACK"); return; }

        int actorId = AuthFilter.getUserId(user);
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE change_requests SET status=?, approved_by=?, approval_notes=?, decided_at=CURRENT_TIMESTAMP WHERE id=?")) {
            ps.setString(1, newStatus);
            ps.setInt(2, actorId);
            ps.setString(3, notes);
            ps.setInt(4, id);
            if (ps.executeUpdate() == 0) { ResponseUtil.sendError(resp, 404, "Change request not found"); return; }
            Map<String, Object> updated = findById(id);
            int reqBy = (Integer) updated.get("requestedBy");
            String num = String.valueOf(updated.get("changeNumber"));
            if (reqBy != actorId) {
                DBConnection.notifyUser(reqBy, null, "SYSTEM", "Change " + num + " " + newStatus,
                        "Your RFC \"" + updated.get("title") + "\" was updated to " + newStatus + " by CAB.");
            }
            DBConnection.logAudit(actorId, AuthFilter.getUserEmail(user), "CHANGE_" + newStatus,
                    "CHANGE", num, "CAB decision: " + newStatus, ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to record CAB decision");
        }
    }

    private List<Map<String, Object>> findAll(String search, String status, String risk) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(cr.change_number) LIKE ? OR LOWER(cr.title) LIKE ? OR LOWER(cr.description) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 3; i++) params.add(like);
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append(" AND cr.status = ? "); params.add(status.trim().toUpperCase());
        }
        if (risk != null && !risk.isBlank() && !"ALL".equalsIgnoreCase(risk)) {
            sql.append(" AND cr.risk_level = ? "); params.add(risk.trim().toUpperCase());
        }
        sql.append(" ORDER BY cr.created_at DESC, cr.id DESC ");
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(mapRow(rs)); }
        }
        return list;
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_BASE + " WHERE cr.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? mapRow(rs) : null; }
        }
    }

    private Map<String, Object> mapRow(ResultSet rs) throws SQLException {
        int app = rs.getInt("approved_by");
        return JsonUtil.mapOf(
                "id", rs.getInt("id"), "changeNumber", rs.getString("change_number"),
                "title", rs.getString("title"), "description", rs.getString("description"),
                "changeType", rs.getString("change_type"), "riskLevel", rs.getString("risk_level"),
                "impact", rs.getString("impact"), "status", rs.getString("status"),
                "requestedBy", rs.getInt("requested_by"), "requestedByName", rs.getString("requested_by_name"),
                "approvedBy", rs.wasNull() ? null : app, "approvedByName", rs.getString("approved_by_name"),
                "scheduledStart", rs.getTimestamp("scheduled_start"), "scheduledEnd", rs.getTimestamp("scheduled_end"),
                "rollbackPlan", rs.getString("rollback_plan"), "approvalNotes", rs.getString("approval_notes"),
                "decidedAt", rs.getTimestamp("decided_at"), "createdAt", rs.getTimestamp("created_at"),
                "updatedAt", rs.getTimestamp("updated_at")
        );
    }
}
