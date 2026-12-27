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
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@WebServlet(name = "TicketServlet", urlPatterns = "/api/tickets/*")
public class TicketServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT t.id, t.ticket_number, t.title, t.description, t.type, t.category,
                   t.priority, t.status, t.requester_id, req.full_name AS requester_name,
                   req.email AS requester_email, t.assignee_id, asg.full_name AS assignee_name,
                   t.department_id, d.name AS department_name,
                   t.asset_id, a.asset_tag, a.name AS asset_name, a.asset_type,
                   a.model AS asset_model, a.serial_number AS asset_serial_number,
                   t.due_at, t.resolved_at, t.closed_at, t.resolution_summary,
                   t.created_at, t.updated_at,
                   (SELECT COUNT(*) FROM ticket_comments c WHERE c.ticket_id = t.id) AS comment_count
            FROM tickets t
            JOIN users req ON t.requester_id = req.id
            LEFT JOIN users asg ON t.assignee_id = asg.id
            LEFT JOIN departments d ON t.department_id = d.id
            LEFT JOIN assets a ON t.asset_id = a.id
            """;

    private static final String SELECT_BASE_LEGACY = """
            SELECT t.id, t.ticket_number, t.title, t.description, t.type, t.category,
                   t.priority, t.status, t.requester_id, req.full_name AS requester_name,
                   req.email AS requester_email, t.assignee_id, asg.full_name AS assignee_name,
                   t.department_id, d.name AS department_name,
                   NULL AS asset_id, NULL AS asset_tag, NULL AS asset_name, NULL AS asset_type,
                   NULL AS asset_model, NULL AS asset_serial_number,
                   t.due_at, t.resolved_at, t.closed_at, t.resolution_summary,
                   t.created_at, t.updated_at,
                   (SELECT COUNT(*) FROM ticket_comments c WHERE c.ticket_id = t.id) AS comment_count
            FROM tickets t
            JOIN users req ON t.requester_id = req.id
            LEFT JOIN users asg ON t.assignee_id = asg.id
            LEFT JOIN departments d ON t.department_id = d.id
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                Integer reqOnly = "EMPLOYEE".equals(AuthFilter.getUserRole(user)) ? AuthFilter.getUserId(user) : null;
                Integer asgOnly = AuthFilter.isTechnician(user) ? AuthFilter.getUserId(user) : null;
                String asgFilter = AuthFilter.isAdmin(user) ? req.getParameter("assigneeId") : null;
                ResponseUtil.sendOk(resp, findAll(
                        req.getParameter("search"), req.getParameter("status"), req.getParameter("priority"),
                        req.getParameter("category"), req.getParameter("type"), reqOnly, asgOnly, asgFilter,
                        req.getParameter("sortBy"), req.getParameter("sortDir")));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket ID");
                return;
            }
            Map<String, Object> ticket = findById(id);
            if (ticket == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }
            if (!canAccess(user, ticket)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if ("comments".equals(sub)) {
                ResponseUtil.sendOk(resp, findComments(id, AuthFilter.isStaff(user)));
                return;
            }
            if ("history".equals(sub)) {
                ResponseUtil.sendOk(resp, findHistory(String.valueOf(ticket.get("ticketNumber")), 50));
                return;
            }
            Map<String, Object> payload = new LinkedHashMap<>(ticket);
            payload.put("comments", findComments(id, AuthFilter.isStaff(user)));
            payload.put("history", findHistory(String.valueOf(ticket.get("ticketNumber")), 30));
            ResponseUtil.sendOk(resp, payload);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database error while loading tickets");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id != null && "comments".equals(ResponseUtil.parseSubResource(pathInfo))) {
                handleAddComment(req, resp, user, id);
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
            return;
        }

        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        String title = JsonUtil.getString(body, "title");
        String description = JsonUtil.getString(body, "description");
        String type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "type"), ValidationUtil.TICKET_TYPES, "INCIDENT");
        String category = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "category"), ValidationUtil.TICKET_CATEGORIES, "OTHER");
        String defPrio = ValidationUtil.normalizeEnum(DBConnection.getSetting("sla.default_priority", "MEDIUM"),
                ValidationUtil.PRIORITIES, "MEDIUM");
        String priority = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "priority"),
                ValidationUtil.PRIORITIES, defPrio != null ? defPrio : "MEDIUM");

        if (ValidationUtil.isBlank(title) || title.length() < 4) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ticket title must be at least 4 characters");
            return;
        }
        if (ValidationUtil.isBlank(description)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ticket description is required");
            return;
        }
        if (type == null || category == null || priority == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid type, category, or priority value");
            return;
        }

        int userId = AuthFilter.getUserId(user);
        Integer deptId = JsonUtil.getInt(body, "departmentId");
        if (deptId == null) deptId = AuthFilter.getUserDeptId(user);
        Integer assigneeId = AuthFilter.isStaff(user) ? JsonUtil.getInt(body, "assigneeId") : null;
        Integer assetId = JsonUtil.getInt(body, "assetId");

        try {
            if (assetId != null) {
                Integer ownerId = findAssetOwnerId(assetId);
                if (ownerId == null && !assetExists(assetId)) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Selected asset was not found");
                    return;
                }
                if (!AuthFilter.isStaff(user) && !Integer.valueOf(userId).equals(ownerId)) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                            "You can only select an asset that is assigned to you");
                    return;
                }
            }
            if (assigneeId == null && DBConnection.getSettingBool("sla.auto_assign_enabled", false)) {
                assigneeId = findLeastLoadedAvailableTechUserId();
            }

            Map<String, Object> created = createTicket(title, description, type, category, priority,
                    userId, assigneeId, deptId, assetId);
            notifyTicketCreated(created);
            String ticketNo = String.valueOf(created.get("ticketNumber"));
            String assetTag = (String) created.get("assetTag");
            DBConnection.logAudit(userId, AuthFilter.getUserEmail(user), "TICKET_CREATED", "TICKET", ticketNo,
                    "Created " + priority + " " + type + ": " + title + (assetTag != null ? " (Asset: " + assetTag + ")" : ""),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created, "Ticket " + ticketNo + " created");
        } catch (SQLException e) {
            getServletContext().log("TicketServlet POST error: " + e.getMessage(), e);
            String msg = e.getErrorCode() == 1054
                    ? "Database schema upgrade needed (run database/add_ticket_asset_id.sql to link assets to tickets)."
                    : "Failed to create ticket";
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, msg);
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket ID");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        try {
            Map<String, Object> existing = findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }
            if (!canAccess(user, existing)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }

            String oldStatus = String.valueOf(existing.get("status"));
            Integer oldAssignee = (Integer) existing.get("assigneeId");

            String title = ValidationUtil.isBlank(JsonUtil.getString(body, "title"))
                    ? String.valueOf(existing.get("title")) : JsonUtil.getString(body, "title");
            String desc = ValidationUtil.isBlank(JsonUtil.getString(body, "description"))
                    ? String.valueOf(existing.get("description")) : JsonUtil.getString(body, "description");
            String type = String.valueOf(existing.get("type"));
            String cat = String.valueOf(existing.get("category"));
            String prio = String.valueOf(existing.get("priority"));
            String status = oldStatus;
            Integer assigneeId = oldAssignee;
            Integer deptId = (Integer) existing.get("departmentId");
            Integer assetId = (Integer) existing.get("assetId");
            String resSummary = (String) existing.get("resolutionSummary");

            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "type"))) {
                type = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "type"), ValidationUtil.TICKET_TYPES, null);
                if (type == null) { ResponseUtil.sendError(resp, 400, "Invalid ticket type"); return; }
            }
            if (!ValidationUtil.isBlank(JsonUtil.getString(body, "category"))) {
                cat = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "category"), ValidationUtil.TICKET_CATEGORIES, null);
                if (cat == null) { ResponseUtil.sendError(resp, 400, "Invalid category"); return; }
            }
            if (AuthFilter.isStaff(user)) {
                if (!ValidationUtil.isBlank(JsonUtil.getString(body, "priority"))) {
                    prio = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "priority"), ValidationUtil.PRIORITIES, null);
                    if (prio == null) { ResponseUtil.sendError(resp, 400, "Invalid priority"); return; }
                }
                if (!ValidationUtil.isBlank(JsonUtil.getString(body, "status"))) {
                    status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"), ValidationUtil.TICKET_STATUSES, null);
                    if (status == null) { ResponseUtil.sendError(resp, 400, "Invalid status"); return; }
                }
                if (body.containsKey("assigneeId")) assigneeId = JsonUtil.getInt(body, "assigneeId");
                if (body.containsKey("departmentId")) deptId = JsonUtil.getInt(body, "departmentId");
                if (body.containsKey("assetId")) {
                    Integer nextAssetId = JsonUtil.getInt(body, "assetId");
                    if (nextAssetId != null && !assetExists(nextAssetId)) {
                        ResponseUtil.sendError(resp, 400, "Selected asset was not found");
                        return;
                    }
                    assetId = nextAssetId;
                }
                if (body.containsKey("resolutionSummary")) {
                    resSummary = ValidationUtil.blankToNull(JsonUtil.getString(body, "resolutionSummary"));
                }
            }

            boolean toResolved = "RESOLVED".equals(status) || "CLOSED".equals(status);
            boolean toClosed = "CLOSED".equals(status);
            boolean reopened = ("RESOLVED".equals(oldStatus) || "CLOSED".equals(oldStatus))
                    && ("OPEN".equals(status) || "IN_PROGRESS".equals(status) || "PENDING".equals(status));

            Map<String, Object> updated = updateTicket(id, title, desc, type, cat, prio, status,
                    assigneeId, deptId, assetId, resSummary, toResolved, toClosed, reopened);
            int actorId = AuthFilter.getUserId(user);
            Integer newAsg = (Integer) updated.get("assigneeId");
            if (newAsg != null && !newAsg.equals(oldAssignee)) notifyTicketAssigned(updated, newAsg);
            if (!oldStatus.equals(updated.get("status"))) notifyTicketStatusUpdated(updated, oldStatus, actorId);

            DBConnection.logAudit(actorId, AuthFilter.getUserEmail(user), "TICKET_UPDATED", "TICKET",
                    String.valueOf(updated.get("ticketNumber")),
                    "Updated ticket (status: " + oldStatus + " -> " + updated.get("status") + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Failed to update ticket");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Only administrators can delete tickets");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid ticket ID");
            return;
        }
        try {
            Map<String, Object> existing = findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Ticket not found");
                return;
            }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM tickets WHERE id = ?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            String num = String.valueOf(existing.get("ticketNumber"));
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "TICKET_DELETED",
                    "TICKET", num, "Deleted ticket: " + existing.get("title"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Ticket " + num + " deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Failed to delete ticket");
        }
    }

    private void handleAddComment(HttpServletRequest req, HttpServletResponse resp,
                                  Map<String, Object> user, int ticketId) throws IOException {
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        String text = JsonUtil.getString(body, "body");
        if (ValidationUtil.isBlank(text)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Comment cannot be empty");
            return;
        }
        try {
            Map<String, Object> ticket = findById(ticketId);
            if (ticket == null) { ResponseUtil.sendError(resp, 404, "Ticket not found"); return; }
            if (!canAccess(user, ticket)) { ResponseUtil.sendError(resp, 403, "Access denied"); return; }

            boolean isInternal = AuthFilter.isStaff(user) && Boolean.TRUE.equals(JsonUtil.getBoolean(body, "internal"));
            int authorId = AuthFilter.getUserId(user);
            Map<String, Object> comment = insertComment(ticketId, authorId, text, isInternal);

            if (DBConnection.getSettingBool("notifications.enabled", true)) {
                String tNum = String.valueOf(ticket.get("ticketNumber"));
                String notifTitle = (isInternal ? "Internal Note on " : "New Reply on ") + tNum;
                String notifMsg = AuthFilter.getUserName(user) + " commented on \"" + ticket.get("title") + "\".";
                int reqId = (Integer) ticket.get("requesterId");
                Integer asgId = (Integer) ticket.get("assigneeId");
                if (!isInternal && reqId != authorId) {
                    DBConnection.insertNotification(reqId, ticketId, "TICKET_STATUS_UPDATED", notifTitle, notifMsg);
                }
                if (asgId != null && asgId != authorId) {
                    DBConnection.insertNotification(asgId, ticketId, "TICKET_STATUS_UPDATED", notifTitle, notifMsg);
                }
            }

            DBConnection.logAudit(authorId, AuthFilter.getUserEmail(user),
                    isInternal ? "TICKET_INTERNAL_NOTE" : "TICKET_COMMENT", "TICKET",
                    String.valueOf(ticket.get("ticketNumber")),
                    "Added " + (isInternal ? "internal note" : "comment"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, comment, "Comment added");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Failed to add comment");
        }
    }

    private List<Map<String, Object>> findAll(String search, String status, String priority, String category,
                                              String type, Integer reqOnly, Integer asgOnly, String asgFilter,
                                              String sortBy, String sortDir) throws SQLException {
        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (reqOnly != null) { where.append(" AND t.requester_id = ? "); params.add(reqOnly); }
        if (asgOnly != null) { where.append(" AND t.assignee_id = ? "); params.add(asgOnly); }
        if (asgFilter != null && !asgFilter.isBlank() && !"ALL".equalsIgnoreCase(asgFilter)) {
            if ("UNASSIGNED".equalsIgnoreCase(asgFilter.trim())) where.append(" AND t.assignee_id IS NULL ");
            else {
                try { where.append(" AND t.assignee_id = ? "); params.add(Integer.parseInt(asgFilter.trim())); }
                catch (NumberFormatException ignored) {}
            }
        }
        if (search != null && !search.trim().isEmpty()) {
            where.append(" AND (LOWER(t.ticket_number) LIKE ? OR LOWER(t.title) LIKE ? OR LOWER(t.description) LIKE ? OR LOWER(req.full_name) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 4; i++) params.add(like);
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            where.append(" AND t.status = ? "); params.add(status.trim().toUpperCase());
        }
        if (priority != null && !priority.isBlank() && !"ALL".equalsIgnoreCase(priority)) {
            where.append(" AND t.priority = ? "); params.add(priority.trim().toUpperCase());
        }
        if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category)) {
            where.append(" AND t.category = ? "); params.add(category.trim().toUpperCase());
        }
        if (type != null && !type.isBlank() && !"ALL".equalsIgnoreCase(type)) {
            where.append(" AND t.type = ? "); params.add(type.trim().toUpperCase());
        }
        String orderCol = switch (sortBy == null ? "" : sortBy.toLowerCase()) {
            case "priority" -> "FIELD(t.priority,'CRITICAL','HIGH','MEDIUM','LOW')";
            case "status" -> "FIELD(t.status,'OPEN','IN_PROGRESS','PENDING','RESOLVED','CLOSED')";
            case "due" -> "t.due_at";
            case "title" -> "t.title";
            case "updated" -> "t.updated_at";
            default -> "t.created_at";
        };
        String dir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";
        String suffix = where + " ORDER BY " + orderCol + " " + dir + ", t.id DESC ";
        try {
            return queryList(SELECT_BASE + suffix, params);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) return queryList(SELECT_BASE_LEGACY + suffix, params);
            throw e;
        }
    }

    private List<Map<String, Object>> queryList(String sql, List<Object> params) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapTicket(rs));
            }
        }
        return list;
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try { return queryOne(SELECT_BASE + " WHERE t.id = ?", id); }
        catch (SQLException e) {
            if (e.getErrorCode() == 1054) return queryOne(SELECT_BASE_LEGACY + " WHERE t.id = ?", id);
            throw e;
        }
    }

    private Map<String, Object> queryOne(String sql, int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapTicket(rs) : null;
            }
        }
    }

    private Map<String, Object> createTicket(String title, String desc, String type, String cat, String prio,
                                             int reqId, Integer asgId, Integer deptId, Integer assetId) throws SQLException {
        int slaHours = lookupResolutionHours(prio);
        Timestamp dueAt = Timestamp.from(Instant.now().plus(slaHours, ChronoUnit.HOURS));
        String prefix = switch (type) {
            case "SERVICE_REQUEST" -> "SRQ";
            case "PROBLEM" -> "PRB";
            default -> "INC";
        };
        String tempNum = prefix + "-" + System.currentTimeMillis();
        String sql = "INSERT INTO tickets (ticket_number, title, description, type, category, priority, status, requester_id, assignee_id, department_id, asset_id, due_at) VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?, ?)";
        String legacy = "INSERT INTO tickets (ticket_number, title, description, type, category, priority, status, requester_id, assignee_id, department_id, due_at) VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?)";
        try {
            return insertTicket(sql, true, tempNum, prefix, title, desc, type, cat, prio, reqId, asgId, deptId, assetId, dueAt);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054 && assetId == null) {
                return insertTicket(legacy, false, tempNum, prefix, title, desc, type, cat, prio, reqId, asgId, deptId, null, dueAt);
            }
            throw e;
        }
    }

    private Map<String, Object> insertTicket(String sql, boolean hasAsset, String tempNum, String prefix,
                                             String title, String desc, String type, String cat, String prio,
                                             int reqId, Integer asgId, Integer deptId, Integer assetId,
                                             Timestamp dueAt) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                int i = 1;
                ps.setString(i++, tempNum);
                ps.setString(i++, title);
                ps.setString(i++, desc);
                ps.setString(i++, type);
                ps.setString(i++, cat);
                ps.setString(i++, prio);
                ps.setInt(i++, reqId);
                if (asgId != null) ps.setInt(i++, asgId); else ps.setNull(i++, Types.INTEGER);
                if (deptId != null) ps.setInt(i++, deptId); else ps.setNull(i++, Types.INTEGER);
                if (hasAsset) {
                    if (assetId != null) ps.setInt(i++, assetId); else ps.setNull(i++, Types.INTEGER);
                }
                ps.setTimestamp(i, dueAt);
                ps.executeUpdate();
                int newId;
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) { conn.rollback(); return null; }
                    newId = keys.getInt(1);
                }
                try (PreparedStatement upd = conn.prepareStatement("UPDATE tickets SET ticket_number = ? WHERE id = ?")) {
                    upd.setString(1, String.format("%s-%05d", prefix, newId));
                    upd.setInt(2, newId);
                    upd.executeUpdate();
                }
                conn.commit();
                return findById(newId);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    private Map<String, Object> updateTicket(int id, String title, String desc, String type, String cat, String prio,
                                             String status, Integer asgId, Integer deptId, Integer assetId,
                                             String resSummary, boolean toResolved, boolean toClosed,
                                             boolean reopened) throws SQLException {
        String sql = """
                UPDATE tickets SET title=?, description=?, type=?, category=?, priority=?, status=?,
                    assignee_id=?, department_id=?, asset_id=?, resolution_summary=?,
                    resolved_at = CASE WHEN ? THEN COALESCE(resolved_at, CURRENT_TIMESTAMP) WHEN ? THEN NULL ELSE resolved_at END,
                    closed_at = CASE WHEN ? THEN COALESCE(closed_at, CURRENT_TIMESTAMP) WHEN ? THEN NULL ELSE closed_at END
                WHERE id = ?
                """;
        String legacy = """
                UPDATE tickets SET title=?, description=?, type=?, category=?, priority=?, status=?,
                    assignee_id=?, department_id=?, resolution_summary=?,
                    resolved_at = CASE WHEN ? THEN COALESCE(resolved_at, CURRENT_TIMESTAMP) WHEN ? THEN NULL ELSE resolved_at END,
                    closed_at = CASE WHEN ? THEN COALESCE(closed_at, CURRENT_TIMESTAMP) WHEN ? THEN NULL ELSE closed_at END
                WHERE id = ?
                """;
        try {
            return runUpdate(sql, true, id, title, desc, type, cat, prio, status, asgId, deptId, assetId, resSummary, toResolved, toClosed, reopened);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                return runUpdate(legacy, false, id, title, desc, type, cat, prio, status, asgId, deptId, null, resSummary, toResolved, toClosed, reopened);
            }
            throw e;
        }
    }

    private Map<String, Object> runUpdate(String sql, boolean hasAsset, int id, String title, String desc,
                                          String type, String cat, String prio, String status, Integer asgId,
                                          Integer deptId, Integer assetId, String resSummary,
                                          boolean toResolved, boolean toClosed, boolean reopened) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            ps.setString(i++, title);
            ps.setString(i++, desc);
            ps.setString(i++, type);
            ps.setString(i++, cat);
            ps.setString(i++, prio);
            ps.setString(i++, status);
            if (asgId != null) ps.setInt(i++, asgId); else ps.setNull(i++, Types.INTEGER);
            if (deptId != null) ps.setInt(i++, deptId); else ps.setNull(i++, Types.INTEGER);
            if (hasAsset) {
                if (assetId != null) ps.setInt(i++, assetId); else ps.setNull(i++, Types.INTEGER);
            }
            ps.setString(i++, resSummary);
            ps.setBoolean(i++, toResolved);
            ps.setBoolean(i++, reopened);
            ps.setBoolean(i++, toClosed);
            ps.setBoolean(i++, reopened);
            ps.setInt(i, id);
            ps.executeUpdate();
            return findById(id);
        }
    }

    private List<Map<String, Object>> findComments(int ticketId, boolean includeInternal) throws SQLException {
        String sql = "SELECT c.id, c.ticket_id, c.author_id, u.full_name AS author_name, u.role AS author_role, c.body, c.is_internal, c.created_at FROM ticket_comments c JOIN users u ON c.author_id = u.id WHERE c.ticket_id = ?"
                + (includeInternal ? "" : " AND c.is_internal = 0") + " ORDER BY c.created_at ASC, c.id ASC";
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, ticketId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapComment(rs));
            }
        }
        return list;
    }

    private Map<String, Object> insertComment(int ticketId, int authorId, String body, boolean isInternal) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "INSERT INTO ticket_comments (ticket_id, author_id, body, is_internal) VALUES (?, ?, ?, ?)",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, ticketId);
            ps.setInt(2, authorId);
            ps.setString(3, body);
            ps.setBoolean(4, isInternal);
            ps.executeUpdate();
            int cid;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) return null;
                cid = keys.getInt(1);
            }
            try (PreparedStatement upd = conn.prepareStatement("UPDATE tickets SET updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                upd.setInt(1, ticketId);
                upd.executeUpdate();
            }
            try (PreparedStatement fetch = conn.prepareStatement(
                    "SELECT c.id, c.ticket_id, c.author_id, u.full_name AS author_name, u.role AS author_role, c.body, c.is_internal, c.created_at FROM ticket_comments c JOIN users u ON c.author_id = u.id WHERE c.id = ?")) {
                fetch.setInt(1, cid);
                try (ResultSet rs = fetch.executeQuery()) {
                    return rs.next() ? mapComment(rs) : null;
                }
            }
        }
    }

    private List<Map<String, Object>> findHistory(String ticketNumber, int limit) {
        List<Map<String, Object>> list = new ArrayList<>();
        String sql = "SELECT a.id, a.user_id, a.user_email, u.full_name AS user_name, a.action, a.entity_type, a.entity_id, a.details, a.ip_address, a.created_at FROM audit_logs a LEFT JOIN users u ON a.user_id = u.id WHERE a.entity_type = 'TICKET' AND a.entity_id = ? ORDER BY a.created_at DESC, a.id DESC LIMIT ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, ticketNumber);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int uid = rs.getInt("user_id");
                    list.add(JsonUtil.mapOf(
                            "id", rs.getLong("id"),
                            "userId", rs.wasNull() ? null : uid,
                            "userEmail", rs.getString("user_email"),
                            "userName", rs.getString("user_name"),
                            "action", rs.getString("action"),
                            "entityType", rs.getString("entity_type"),
                            "entityId", rs.getString("entity_id"),
                            "details", rs.getString("details"),
                            "ipAddress", rs.getString("ip_address"),
                            "createdAt", rs.getTimestamp("created_at")
                    ));
                }
            }
        } catch (SQLException ignored) {
        }
        return list;
    }

    private boolean assetExists(int assetId) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT 1 FROM assets WHERE id = ?")) {
            ps.setInt(1, assetId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
        }
    }

    private Integer findAssetOwnerId(int assetId) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT assigned_to FROM assets WHERE id = ?")) {
            ps.setInt(1, assetId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                int owner = rs.getInt(1);
                return rs.wasNull() ? null : owner;
            }
        }
    }

    private Integer findLeastLoadedAvailableTechUserId() {
        String sql = """
                SELECT t.user_id, t.max_active_tickets,
                       (SELECT COUNT(*) FROM tickets tk WHERE tk.assignee_id = t.user_id AND tk.status IN ('OPEN','IN_PROGRESS','PENDING')) AS active_load
                FROM technicians t JOIN users u ON t.user_id = u.id
                WHERE t.availability = 'AVAILABLE' AND u.is_active = 1
                ORDER BY active_load ASC, u.full_name ASC
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                if (rs.getInt("active_load") < rs.getInt("max_active_tickets")) {
                    return rs.getInt("user_id");
                }
            }
        } catch (SQLException ignored) {
        }
        return null;
    }

    private int lookupResolutionHours(String priority) {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("SELECT resolution_hours FROM sla_policies WHERE priority = ?")) {
            ps.setString(1, priority);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ignored) {
        }
        return switch (priority) { case "CRITICAL" -> 4; case "HIGH" -> 12; case "LOW" -> 72; default -> 24; };
    }

    private void notifyTicketCreated(Map<String, Object> t) {
        if (!DBConnection.getSettingBool("notifications.enabled", true)
                || !DBConnection.getSettingBool("notifications.on_ticket_create", true)) return;
        int id = (Integer) t.get("id");
        int reqId = (Integer) t.get("requesterId");
        String num = String.valueOf(t.get("ticketNumber"));
        DBConnection.insertNotification(reqId, id, "TICKET_CREATED", "Ticket Created: " + num,
                "Your " + t.get("priority") + " request \"" + t.get("title") + "\" has been logged.");
        Integer asgId = (Integer) t.get("assigneeId");
        if (asgId != null && asgId != reqId) {
            notifyTicketAssigned(t, asgId);
        } else {
            for (int adminId : DBConnection.findActiveAdminIds()) {
                if (adminId != reqId) {
                    DBConnection.insertNotification(adminId, id, "TICKET_CREATED", "New Unassigned Ticket: " + num,
                            t.get("requesterName") + " submitted \"" + t.get("title") + "\" (" + t.get("priority") + ").");
                }
            }
        }
    }

    private void notifyTicketAssigned(Map<String, Object> t, int techUserId) {
        if (!DBConnection.getSettingBool("notifications.enabled", true)
                || !DBConnection.getSettingBool("notifications.on_ticket_assign", true)) return;
        int id = (Integer) t.get("id");
        int reqId = (Integer) t.get("requesterId");
        String num = String.valueOf(t.get("ticketNumber"));
        DBConnection.insertNotification(techUserId, id, "TICKET_ASSIGNED", "Assigned to You: " + num,
                "You have been assigned \"" + t.get("title") + "\" (" + t.get("priority") + ").");
        if (reqId != techUserId) {
            String techName = t.get("assigneeName") != null ? String.valueOf(t.get("assigneeName")) : "a technician";
            DBConnection.insertNotification(reqId, id, "TICKET_ASSIGNED", "Ticket Assigned: " + num,
                    "Your ticket is now assigned to " + techName + ".");
        }
    }

    private void notifyTicketStatusUpdated(Map<String, Object> t, String oldStatus, int actorId) {
        if (!DBConnection.getSettingBool("notifications.enabled", true)
                || !DBConnection.getSettingBool("notifications.on_status_change", true)) return;
        int id = (Integer) t.get("id");
        int reqId = (Integer) t.get("requesterId");
        Integer asgId = (Integer) t.get("assigneeId");
        String num = String.valueOf(t.get("ticketNumber"));
        String newStatus = String.valueOf(t.get("status"));
        boolean resolved = "RESOLVED".equals(newStatus) || "CLOSED".equals(newStatus);
        String type = resolved ? "TICKET_RESOLVED" : "TICKET_STATUS_UPDATED";
        String title = (resolved ? "Ticket Resolved: " : "Status Updated: ") + num;
        String msg = "Ticket \"" + t.get("title") + "\" moved from " + oldStatus + " to " + newStatus + ".";
        if (reqId != actorId) DBConnection.insertNotification(reqId, id, type, title, msg);
        if (asgId != null && asgId != actorId) DBConnection.insertNotification(asgId, id, type, title, msg);
        if (resolved) {
            for (int adminId : DBConnection.findActiveAdminIds()) {
                if (adminId != actorId && adminId != reqId) DBConnection.insertNotification(adminId, id, type, title, msg);
            }
        }
    }

    private boolean canAccess(Map<String, Object> user, Map<String, Object> ticket) {
        if (user == null || ticket == null) {
            return false;
        }

        if (AuthFilter.isAdmin(user)) {
            return true;
        }

        int userId = AuthFilter.getUserId(user);
        Object requesterValue = ticket.get("requesterId");
        Object assigneeValue = ticket.get("assigneeId");

        if (!(requesterValue instanceof Number)) {
            return false;
        }

        int requesterId = ((Number) requesterValue).intValue();
        boolean isRequester = userId == requesterId;

        String role = AuthFilter.getUserRole(user);
        boolean isAgentOrTechnician = "AGENT".equalsIgnoreCase(role)
                || "TECHNICIAN".equalsIgnoreCase(role);

        boolean isAssignedAgent = isAgentOrTechnician
                && assigneeValue instanceof Number
                && userId == ((Number) assigneeValue).intValue();

        return isRequester || isAssignedAgent;
    }

    private Map<String, Object> mapTicket(ResultSet rs) throws SQLException {
        int asgId = rs.getInt("assignee_id");
        Integer asgObj = rs.wasNull() ? null : asgId;
        int deptId = rs.getInt("department_id");
        Integer deptObj = rs.wasNull() ? null : deptId;
        int assetId = rs.getInt("asset_id");
        Integer assetObj = rs.wasNull() ? null : assetId;
        Timestamp dueAt = rs.getTimestamp("due_at");
        Timestamp resolvedAt = rs.getTimestamp("resolved_at");
        String status = rs.getString("status");
        boolean breached = false;
        if (dueAt != null) {
            if (resolvedAt != null) breached = resolvedAt.after(dueAt);
            else if (!"CLOSED".equals(status) && !"RESOLVED".equals(status)) breached = dueAt.before(Timestamp.from(Instant.now()));
        }
        return JsonUtil.mapOf(
                "id", rs.getInt("id"),
                "ticketNumber", rs.getString("ticket_number"),
                "title", rs.getString("title"),
                "description", rs.getString("description"),
                "type", rs.getString("type"),
                "category", rs.getString("category"),
                "priority", rs.getString("priority"),
                "status", status,
                "requesterId", rs.getInt("requester_id"),
                "requesterName", rs.getString("requester_name"),
                "requesterEmail", rs.getString("requester_email"),
                "assigneeId", asgObj,
                "assigneeName", rs.getString("assignee_name"),
                "departmentId", deptObj,
                "departmentName", rs.getString("department_name"),
                "assetId", assetObj,
                "assetTag", rs.getString("asset_tag"),
                "assetName", rs.getString("asset_name"),
                "assetType", rs.getString("asset_type"),
                "assetModel", rs.getString("asset_model"),
                "assetSerialNumber", rs.getString("asset_serial_number"),
                "dueAt", dueAt,
                "resolvedAt", resolvedAt,
                "closedAt", rs.getTimestamp("closed_at"),
                "resolutionSummary", rs.getString("resolution_summary"),
                "slaBreached", breached,
                "commentCount", rs.getInt("comment_count"),
                "createdAt", rs.getTimestamp("created_at"),
                "updatedAt", rs.getTimestamp("updated_at")
        );
    }

    private Map<String, Object> mapComment(ResultSet rs) throws SQLException {
        return JsonUtil.mapOf(
                "id", rs.getInt("id"),
                "ticketId", rs.getInt("ticket_id"),
                "authorId", rs.getInt("author_id"),
                "authorName", rs.getString("author_name"),
                "authorRole", rs.getString("author_role"),
                "body", rs.getString("body"),
                "internal", rs.getBoolean("is_internal"),
                "createdAt", rs.getTimestamp("created_at")
        );
    }
}
