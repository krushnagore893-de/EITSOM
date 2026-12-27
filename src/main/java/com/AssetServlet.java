package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.math.BigDecimal;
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

@WebServlet(name = "AssetServlet", urlPatterns = "/api/assets/*")
public class AssetServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT a.id, a.asset_tag, a.name, a.asset_type, a.manufacturer, a.model,
                   a.serial_number, a.status, a.assigned_to, u.full_name AS assigned_to_name,
                   a.department_id, d.name AS department_name, a.location,
                   a.purchase_date, a.warranty_expiry, a.cost, a.notes, a.created_at, a.updated_at
            FROM assets a
            LEFT JOIN users u ON a.assigned_to = u.id
            LEFT JOIN departments d ON a.department_id = d.id
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                boolean mineOnly = "true".equalsIgnoreCase(req.getParameter("mine"));
                Integer assignedOnly = (mineOnly || !AuthFilter.isStaff(user)) ? AuthFilter.getUserId(user) : null;
                ResponseUtil.sendOk(resp, findAll(req.getParameter("search"), req.getParameter("type"),
                        req.getParameter("status"), assignedOnly));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid asset ID"); return; }
            Map<String, Object> asset = findById(id);
            if (asset == null) { ResponseUtil.sendError(resp, 404, "Asset not found"); return; }
            if (!AuthFilter.isStaff(user) && !Integer.valueOf(AuthFilter.getUserId(user)).equals(asset.get("assignedTo"))) {
                ResponseUtil.sendError(resp, 403, "Access denied");
                return;
            }
            if ("assignments".equals(ResponseUtil.parseSubResource(pathInfo))) {
                ResponseUtil.sendOk(resp, findAssignments(id));
                return;
            }
            ResponseUtil.sendOk(resp, asset);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to load IT assets");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, 403, "Only IT staff can register or assign assets");
            return;
        }
        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if (id != null && "assign".equals(sub)) { handleAssign(req, resp, user, id); return; }
            if (id != null && "unassign".equals(sub)) { handleUnassign(req, resp, user, id); return; }
            ResponseUtil.sendError(resp, 404, "Endpoint not found");
            return;
        }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String tag = JsonUtil.getString(body, "assetTag");
        String name = JsonUtil.getString(body, "name");
        if (ValidationUtil.isBlank(tag) || ValidationUtil.isBlank(name)) {
            ResponseUtil.sendError(resp, 400, "Asset tag and name are required");
            return;
        }
        String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "assetType"), ValidationUtil.ASSET_TYPES, "LAPTOP");
        String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"), ValidationUtil.ASSET_STATUSES, "IN_STOCK");
        if (type == null || status == null) { ResponseUtil.sendError(resp, 400, "Invalid asset type or status"); return; }

        try {
            Map<String, Object> created = insertAsset(tag, name, type, status, body);
            Integer assignedTo = (Integer) created.get("assignedTo");
            if (assignedTo != null) {
                syncHistoryAndNotify(created, AuthFilter.getUserId(user), "Initial assignment");
            }
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "ASSET_CREATED",
                    "ASSET", String.valueOf(created.get("assetTag")), "Registered asset: " + name,
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created, "Asset " + created.get("assetTag") + " registered");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, 409, "Asset tag or serial number already exists");
                return;
            }
            ResponseUtil.sendError(resp, 500, "Failed to register asset");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) { ResponseUtil.sendError(resp, 403, "Only IT staff can update assets"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid asset ID"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        try {
            Map<String, Object> existing = findById(id);
            if (existing == null) { ResponseUtil.sendError(resp, 404, "Asset not found"); return; }
            String tag = JsonUtil.getString(body, "assetTag");
            String name = JsonUtil.getString(body, "name");
            if (ValidationUtil.isBlank(tag) || ValidationUtil.isBlank(name)) {
                ResponseUtil.sendError(resp, 400, "Asset tag and name are required");
                return;
            }
            String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "assetType"),
                    ValidationUtil.ASSET_TYPES, String.valueOf(existing.get("assetType")));
            String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"),
                    ValidationUtil.ASSET_STATUSES, String.valueOf(existing.get("status")));
            if (type == null || status == null) { ResponseUtil.sendError(resp, 400, "Invalid asset type or status"); return; }

            Integer prevAsg = (Integer) existing.get("assignedTo");
            Map<String, Object> updated = updateAsset(id, tag, name, type, status, body);
            Integer newAsg = (Integer) updated.get("assignedTo");
            if (newAsg != null && !newAsg.equals(prevAsg)) {
                syncHistoryAndNotify(updated, AuthFilter.getUserId(user), "Updated via Asset Edit");
            } else if (newAsg == null && prevAsg != null) {
                unassignTx(id, "Returned", status, "Cleared via Asset Edit");
            }
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "ASSET_UPDATED",
                    "ASSET", String.valueOf(updated.get("assetTag")), "Updated asset status to " + status,
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, 409, "Asset tag or serial number already exists");
                return;
            }
            ResponseUtil.sendError(resp, 500, "Failed to update asset");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can delete assets"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid asset ID"); return; }
        try {
            Map<String, Object> existing = findById(id);
            if (existing == null) { ResponseUtil.sendError(resp, 404, "Asset not found"); return; }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM assets WHERE id = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            String tag = String.valueOf(existing.get("assetTag"));
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "ASSET_DELETED",
                    "ASSET", tag, "Deleted asset: " + existing.get("name"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, 200, "Asset " + tag + " deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to delete asset");
        }
    }

    private void handleAssign(HttpServletRequest req, HttpServletResponse resp, Map<String, Object> actor, int assetId)
            throws IOException {
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        Integer employeeId = JsonUtil.getInt(body, "employeeId");
        Integer userIdParam = JsonUtil.getInt(body, "userId");
        String condition = ValidationUtil.blankToNull(JsonUtil.getString(body, "condition"));
        String notes = ValidationUtil.blankToNull(JsonUtil.getString(body, "notes"));

        try {
            Map<String, Object> asset = findById(assetId);
            if (asset == null) { ResponseUtil.sendError(resp, 404, "Asset not found"); return; }
            Map<String, Object> emp = employeeId != null ? findEmpTarget("e.id = ?", employeeId)
                    : (userIdParam != null ? findEmpTarget("e.user_id = ?", userIdParam) : null);
            if (emp == null) {
                ResponseUtil.sendError(resp, 400, "Please select a valid employee to assign this asset");
                return;
            }
            int empUserId = (Integer) emp.get("userId");
            Map<String, Object> record = assignTx(assetId, (Integer) emp.get("id"), empUserId,
                    (Integer) emp.get("departmentId"), AuthFilter.getUserId(actor), condition, notes);
            Map<String, Object> updated = findById(assetId);
            DBConnection.notifyUser(empUserId, null, "ASSET_ASSIGNED",
                    "Asset Assigned: " + updated.get("assetTag"),
                    updated.get("name") + " (" + updated.get("assetType") + ") has been assigned to you.");
            DBConnection.logAudit(AuthFilter.getUserId(actor), AuthFilter.getUserEmail(actor), "ASSET_ASSIGNED",
                    "ASSET", String.valueOf(updated.get("assetTag")),
                    "Assigned " + updated.get("assetTag") + " to " + emp.get("fullName"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, JsonUtil.mapOf("asset", updated, "assignment", record));
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to assign asset");
        }
    }

    private void handleUnassign(HttpServletRequest req, HttpServletResponse resp, Map<String, Object> actor, int assetId)
            throws IOException {
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String condition = ValidationUtil.blankToNull(JsonUtil.getString(body, "conditionOnReturn"));
        String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "newStatus"),
                ValidationUtil.ASSET_STATUSES, "IN_STOCK");
        String notes = ValidationUtil.blankToNull(JsonUtil.getString(body, "notes"));

        try {
            if (findById(assetId) == null) { ResponseUtil.sendError(resp, 404, "Asset not found"); return; }
            unassignTx(assetId, condition, status, notes);
            Map<String, Object> updated = findById(assetId);
            DBConnection.logAudit(AuthFilter.getUserId(actor), AuthFilter.getUserEmail(actor), "ASSET_UNASSIGNED",
                    "ASSET", String.valueOf(updated.get("assetTag")),
                    "Unassigned " + updated.get("assetTag") + " (status -> " + updated.get("status") + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to unassign asset");
        }
    }

    private List<Map<String, Object>> findAll(String search, String type, String status, Integer assignedOnly)
            throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (assignedOnly != null) { sql.append(" AND a.assigned_to = ? "); params.add(assignedOnly); }
        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(a.asset_tag) LIKE ? OR LOWER(a.name) LIKE ? OR LOWER(COALESCE(a.serial_number,'')) LIKE ? OR LOWER(COALESCE(a.manufacturer,'')) LIKE ? OR LOWER(COALESCE(a.model,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 5; i++) params.add(like);
        }
        if (type != null && !type.isBlank() && !"ALL".equalsIgnoreCase(type)) {
            sql.append(" AND a.asset_type = ? "); params.add(type.trim().toUpperCase());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append(" AND a.status = ? "); params.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY a.created_at DESC, a.id DESC ");
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(mapAsset(rs)); }
        }
        return list;
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_BASE + " WHERE a.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? mapAsset(rs) : null; }
        }
    }

    private Map<String, Object> insertAsset(String tag, String name, String type, String status,
                                            Map<String, Object> body) throws SQLException {
        String sql = "INSERT INTO assets (asset_tag, name, asset_type, manufacturer, model, serial_number, status, assigned_to, department_id, location, purchase_date, warranty_expiry, cost, notes) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindAsset(ps, tag, name, type, status, body);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? findById(keys.getInt(1)) : null;
            }
        }
    }

    private Map<String, Object> updateAsset(int id, String tag, String name, String type, String status,
                                            Map<String, Object> body) throws SQLException {
        String sql = "UPDATE assets SET asset_tag=?, name=?, asset_type=?, manufacturer=?, model=?, serial_number=?, status=?, assigned_to=?, department_id=?, location=?, purchase_date=?, warranty_expiry=?, cost=?, notes=? WHERE id=?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            bindAsset(ps, tag, name, type, status, body);
            ps.setInt(15, id);
            ps.executeUpdate();
            return findById(id);
        }
    }

    private void bindAsset(PreparedStatement ps, String tag, String name, String type, String status,
                           Map<String, Object> body) throws SQLException {
        ps.setString(1, tag.toUpperCase());
        ps.setString(2, name);
        ps.setString(3, type);
        ps.setString(4, ValidationUtil.blankToNull(JsonUtil.getString(body, "manufacturer")));
        ps.setString(5, ValidationUtil.blankToNull(JsonUtil.getString(body, "model")));
        ps.setString(6, ValidationUtil.blankToNull(JsonUtil.getString(body, "serialNumber")));
        ps.setString(7, status);
        Integer assignedTo = JsonUtil.getInt(body, "assignedTo");
        if (assignedTo != null) ps.setInt(8, assignedTo); else ps.setNull(8, Types.INTEGER);
        Integer deptId = JsonUtil.getInt(body, "departmentId");
        if (deptId != null) ps.setInt(9, deptId); else ps.setNull(9, Types.INTEGER);
        ps.setString(10, ValidationUtil.blankToNull(JsonUtil.getString(body, "location")));
        Date pd = ValidationUtil.parseSqlDate(JsonUtil.getString(body, "purchaseDate"));
        if (pd != null) ps.setDate(11, pd); else ps.setNull(11, Types.DATE);
        Date we = ValidationUtil.parseSqlDate(JsonUtil.getString(body, "warrantyExpiry"));
        if (we != null) ps.setDate(12, we); else ps.setNull(12, Types.DATE);
        BigDecimal cost = JsonUtil.getDecimal(body, "cost");
        ps.setBigDecimal(13, cost != null && cost.compareTo(BigDecimal.ZERO) >= 0 ? cost : BigDecimal.ZERO);
        ps.setString(14, ValidationUtil.blankToNull(JsonUtil.getString(body, "notes")));
    }

    private Map<String, Object> findEmpTarget(String where, int id) throws SQLException {
        String sql = "SELECT e.id, e.user_id, e.department_id, u.full_name FROM employees e JOIN users u ON e.user_id = u.id WHERE " + where;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                int did = rs.getInt("department_id");
                return JsonUtil.mapOf("id", rs.getInt("id"), "userId", rs.getInt("user_id"),
                        "departmentId", rs.wasNull() ? null : did, "fullName", rs.getString("full_name"));
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                try (Connection conn = DBConnection.getConnection();
                     PreparedStatement ps = conn.prepareStatement(
                             "SELECT id, department_id, full_name FROM users WHERE id = ?")) {
                    ps.setInt(1, id);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) return null;
                        int did = rs.getInt("department_id");
                        return JsonUtil.mapOf("id", rs.getInt("id"), "userId", rs.getInt("id"),
                                "departmentId", rs.wasNull() ? null : did, "fullName", rs.getString("full_name"));
                    }
                }
            }
            throw e;
        }
    }

    private List<Map<String, Object>> findAssignments(int assetId) throws SQLException {
        String sql = """
                SELECT aa.id, aa.asset_id, a.asset_tag, a.name AS asset_name,
                       aa.employee_id, e.employee_code, e.user_id AS employee_user_id,
                       eu.full_name AS employee_name, aa.assigned_by, ab.full_name AS assigned_by_name,
                       aa.assigned_at, aa.unassigned_at, aa.status,
                       aa.condition_on_assign, aa.condition_on_return, aa.notes
                FROM asset_assignments aa
                JOIN assets a ON aa.asset_id = a.id
                JOIN employees e ON aa.employee_id = e.id
                JOIN users eu ON e.user_id = eu.id
                LEFT JOIN users ab ON aa.assigned_by = ab.id
                WHERE aa.asset_id = ?
                ORDER BY aa.assigned_at DESC, aa.id DESC
                """;
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, assetId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int byId = rs.getInt("assigned_by");
                    list.add(JsonUtil.mapOf(
                            "id", rs.getInt("id"), "assetId", rs.getInt("asset_id"),
                            "assetTag", rs.getString("asset_tag"), "assetName", rs.getString("asset_name"),
                            "employeeId", rs.getInt("employee_id"), "employeeCode", rs.getString("employee_code"),
                            "employeeUserId", rs.getInt("employee_user_id"), "employeeName", rs.getString("employee_name"),
                            "assignedBy", rs.wasNull() ? null : byId, "assignedByName", rs.getString("assigned_by_name"),
                            "assignedAt", rs.getTimestamp("assigned_at"), "unassignedAt", rs.getTimestamp("unassigned_at"),
                            "status", rs.getString("status"), "conditionOnAssign", rs.getString("condition_on_assign"),
                            "conditionOnReturn", rs.getString("condition_on_return"), "notes", rs.getString("notes")
                    ));
                }
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) return list;
            throw e;
        }
        return list;
    }

    private Map<String, Object> assignTx(int assetId, int employeeId, int empUserId, Integer deptId,
                                         int actorId, String condition, String notes) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean hasTable = true;
                try (PreparedStatement close = conn.prepareStatement(
                        "UPDATE asset_assignments SET status='RETURNED', unassigned_at=CURRENT_TIMESTAMP, condition_on_return=COALESCE(condition_on_return,'Reassigned') WHERE asset_id=? AND status='ACTIVE'")) {
                    close.setInt(1, assetId);
                    close.executeUpdate();
                } catch (SQLException e) {
                    if (e.getErrorCode() == 1146) hasTable = false; else throw e;
                }
                Integer assignmentId = null;
                if (hasTable) {
                    try (PreparedStatement ins = conn.prepareStatement(
                            "INSERT INTO asset_assignments (asset_id, employee_id, assigned_by, status, condition_on_assign, notes) VALUES (?, ?, ?, 'ACTIVE', ?, ?)",
                            Statement.RETURN_GENERATED_KEYS)) {
                        ins.setInt(1, assetId);
                        ins.setInt(2, employeeId);
                        ins.setInt(3, actorId);
                        ins.setString(4, condition != null && !condition.isBlank() ? condition : "Good");
                        ins.setString(5, notes);
                        ins.executeUpdate();
                        try (ResultSet keys = ins.getGeneratedKeys()) {
                            if (keys.next()) assignmentId = keys.getInt(1);
                        }
                    }
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE assets SET assigned_to=?, department_id=COALESCE(?, department_id), status='ASSIGNED' WHERE id=?")) {
                    upd.setInt(1, empUserId);
                    if (deptId != null) upd.setInt(2, deptId); else upd.setNull(2, Types.INTEGER);
                    upd.setInt(3, assetId);
                    upd.executeUpdate();
                }
                conn.commit();
                if (assignmentId != null) {
                    for (Map<String, Object> row : findAssignments(assetId)) {
                        if (assignmentId.equals(row.get("id"))) return row;
                    }
                }
                return null;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void unassignTx(int assetId, String conditionOnReturn, String newStatus, String notes) throws SQLException {
        String safeStatus = ("MAINTENANCE".equals(newStatus) || "RETIRED".equals(newStatus)) ? newStatus : "IN_STOCK";
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement close = conn.prepareStatement(
                        "UPDATE asset_assignments SET status='RETURNED', unassigned_at=CURRENT_TIMESTAMP, condition_on_return=?, notes=COALESCE(?, notes) WHERE asset_id=? AND status='ACTIVE'")) {
                    close.setString(1, conditionOnReturn != null && !conditionOnReturn.isBlank() ? conditionOnReturn : "Good");
                    close.setString(2, notes);
                    close.setInt(3, assetId);
                    close.executeUpdate();
                } catch (SQLException e) {
                    if (e.getErrorCode() != 1146) throw e;
                }
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE assets SET assigned_to=NULL, status=? WHERE id=?")) {
                    upd.setString(1, safeStatus);
                    upd.setInt(2, assetId);
                    upd.executeUpdate();
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private void syncHistoryAndNotify(Map<String, Object> asset, int actorId, String notes) {
        try {
            int asgUserId = (Integer) asset.get("assignedTo");
            Map<String, Object> emp = findEmpTarget("e.user_id = ?", asgUserId);
            if (emp != null) {
                assignTx((Integer) asset.get("id"), (Integer) emp.get("id"), asgUserId,
                        (Integer) emp.get("departmentId"), actorId, "Good", notes);
            }
            DBConnection.notifyUser(asgUserId, null, "ASSET_ASSIGNED",
                    "Asset Assigned: " + asset.get("assetTag"),
                    asset.get("name") + " (" + asset.get("assetType") + ") has been assigned to you.");
        } catch (SQLException ignored) {
        }
    }

    private Map<String, Object> mapAsset(ResultSet rs) throws SQLException {
        int asg = rs.getInt("assigned_to");
        Integer asgObj = rs.wasNull() ? null : asg;
        int did = rs.getInt("department_id");
        Integer deptObj = rs.wasNull() ? null : did;
        return JsonUtil.mapOf(
                "id", rs.getInt("id"), "assetTag", rs.getString("asset_tag"),
                "name", rs.getString("name"), "assetType", rs.getString("asset_type"),
                "manufacturer", rs.getString("manufacturer"), "model", rs.getString("model"),
                "serialNumber", rs.getString("serial_number"), "status", rs.getString("status"),
                "assignedTo", asgObj, "assignedToName", rs.getString("assigned_to_name"),
                "departmentId", deptObj, "departmentName", rs.getString("department_name"),
                "location", rs.getString("location"), "purchaseDate", rs.getDate("purchase_date"),
                "warrantyExpiry", rs.getDate("warranty_expiry"), "cost", rs.getBigDecimal("cost"),
                "notes", rs.getString("notes"), "createdAt", rs.getTimestamp("created_at"),
                "updatedAt", rs.getTimestamp("updated_at")
        );
    }
}
