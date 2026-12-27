package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.Ticket;
import com.eitsom.model.TicketComment;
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
import java.util.List;

public class TicketDAO {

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

    public List<Ticket> findAll(String search, String status, String priority, String category,
                                String type, Integer requesterOnlyId, Integer assigneeOnlyId,
                                String assigneeFilter, String sortBy, String sortDir)
            throws SQLException {
        StringBuilder whereClause = new StringBuilder(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (requesterOnlyId != null) {
            whereClause.append(" AND t.requester_id = ? ");
            params.add(requesterOnlyId);
        }
        if (assigneeOnlyId != null) {
            whereClause.append(" AND t.assignee_id = ? ");
            params.add(assigneeOnlyId);
        }
        if (assigneeFilter != null && !assigneeFilter.isBlank() && !assigneeFilter.equalsIgnoreCase("ALL")) {
            if ("UNASSIGNED".equalsIgnoreCase(assigneeFilter.trim())) {
                whereClause.append(" AND t.assignee_id IS NULL ");
            } else {
                try {
                    whereClause.append(" AND t.assignee_id = ? ");
                    params.add(Integer.parseInt(assigneeFilter.trim()));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        if (search != null && !search.trim().isEmpty()) {
            whereClause.append(" AND (LOWER(t.ticket_number) LIKE ? OR LOWER(t.title) LIKE ? OR LOWER(t.description) LIKE ? OR LOWER(req.full_name) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            whereClause.append(" AND t.status = ? ");
            params.add(status.trim().toUpperCase());
        }
        if (priority != null && !priority.isBlank() && !priority.equalsIgnoreCase("ALL")) {
            whereClause.append(" AND t.priority = ? ");
            params.add(priority.trim().toUpperCase());
        }
        if (category != null && !category.isBlank() && !category.equalsIgnoreCase("ALL")) {
            whereClause.append(" AND t.category = ? ");
            params.add(category.trim().toUpperCase());
        }
        if (type != null && !type.isBlank() && !type.equalsIgnoreCase("ALL")) {
            whereClause.append(" AND t.type = ? ");
            params.add(type.trim().toUpperCase());
        }

        // Strict allow-list for ORDER BY to eliminate SQL injection risk
        String orderCol = switch (sortBy == null ? "" : sortBy.toLowerCase()) {
            case "priority" -> "FIELD(t.priority,'CRITICAL','HIGH','MEDIUM','LOW')";
            case "status" -> "FIELD(t.status,'OPEN','IN_PROGRESS','PENDING','RESOLVED','CLOSED')";
            case "due" -> "t.due_at";
            case "title" -> "t.title";
            case "updated" -> "t.updated_at";
            default -> "t.created_at";
        };
        String dir = "asc".equalsIgnoreCase(sortDir) ? "ASC" : "DESC";
        String suffix = whereClause + " ORDER BY " + orderCol + " " + dir + ", t.id DESC ";

        try {
            return queryTickets(SELECT_BASE + suffix, params);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                return queryTickets(SELECT_BASE_LEGACY + suffix, params);
            }
            throw e;
        }
    }

    private List<Ticket> queryTickets(String sql, List<Object> params) throws SQLException {
        List<Ticket> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapTicket(rs));
                }
            }
        }
        return list;
    }

    public Ticket findById(int id) throws SQLException {
        try {
            return queryTicketById(SELECT_BASE + " WHERE t.id = ?", id);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                return queryTicketById(SELECT_BASE_LEGACY + " WHERE t.id = ?", id);
            }
            throw e;
        }
    }

    private Ticket queryTicketById(String sql, int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapTicket(rs) : null;
            }
        }
    }

    public Ticket create(Ticket ticket) throws SQLException {
        int slaHours = lookupResolutionHours(ticket.getPriority());
        Timestamp dueAt = Timestamp.from(Instant.now().plus(slaHours, ChronoUnit.HOURS));
        String prefix = switch (ticket.getType()) {
            case "SERVICE_REQUEST" -> "SRQ";
            case "PROBLEM" -> "PRB";
            default -> "INC";
        };
        String tempNumber = prefix + "-" + System.currentTimeMillis();

        String sql = """
                INSERT INTO tickets (
                    ticket_number, title, description, type, category, priority, status,
                    requester_id, assignee_id, department_id, asset_id, due_at
                ) VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?, ?)
                """;
        String legacySql = """
                INSERT INTO tickets (
                    ticket_number, title, description, type, category, priority, status,
                    requester_id, assignee_id, department_id, due_at
                ) VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?)
                """;
        try {
            return insertTicket(sql, true, tempNumber, prefix, ticket, dueAt);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                if (ticket.getAssetId() != null) {
                    throw new SQLException(
                            "Column tickets.asset_id does not exist yet. Run database/add_ticket_asset_id.sql in MySQL Workbench.",
                            e.getSQLState(), e.getErrorCode(), e);
                }
                return insertTicket(legacySql, false, tempNumber, prefix, ticket, dueAt);
            }
            throw e;
        }
    }

    private Ticket insertTicket(String sql, boolean includeAsset, String tempNumber, String prefix,
                                Ticket ticket, Timestamp dueAt) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, tempNumber);
                ps.setString(2, ticket.getTitle());
                ps.setString(3, ticket.getDescription());
                ps.setString(4, ticket.getType());
                ps.setString(5, ticket.getCategory());
                ps.setString(6, ticket.getPriority());
                ps.setInt(7, ticket.getRequesterId());
                if (ticket.getAssigneeId() != null) {
                    ps.setInt(8, ticket.getAssigneeId());
                } else {
                    ps.setNull(8, Types.INTEGER);
                }
                if (ticket.getDepartmentId() != null) {
                    ps.setInt(9, ticket.getDepartmentId());
                } else {
                    ps.setNull(9, Types.INTEGER);
                }
                if (includeAsset) {
                    if (ticket.getAssetId() != null) {
                        ps.setInt(10, ticket.getAssetId());
                    } else {
                        ps.setNull(10, Types.INTEGER);
                    }
                    ps.setTimestamp(11, dueAt);
                } else {
                    ps.setTimestamp(10, dueAt);
                }
                ps.executeUpdate();

                int newId;
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        conn.rollback();
                        return null;
                    }
                    newId = keys.getInt(1);
                }

                String finalNumber = String.format("%s-%05d", prefix, newId);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE tickets SET ticket_number = ? WHERE id = ?")) {
                    upd.setString(1, finalNumber);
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

    public Ticket update(Ticket ticket, boolean statusChangedToResolved, boolean statusChangedToClosed,
                         boolean reopened) throws SQLException {
        String sql = """
                UPDATE tickets
                SET title = ?, description = ?, type = ?, category = ?, priority = ?,
                    status = ?, assignee_id = ?, department_id = ?, asset_id = ?, resolution_summary = ?,
                    resolved_at = CASE
                        WHEN ? THEN COALESCE(resolved_at, CURRENT_TIMESTAMP)
                        WHEN ? THEN NULL
                        ELSE resolved_at END,
                    closed_at = CASE
                        WHEN ? THEN COALESCE(closed_at, CURRENT_TIMESTAMP)
                        WHEN ? THEN NULL
                        ELSE closed_at END
                WHERE id = ?
                """;
        String legacySql = """
                UPDATE tickets
                SET title = ?, description = ?, type = ?, category = ?, priority = ?,
                    status = ?, assignee_id = ?, department_id = ?, resolution_summary = ?,
                    resolved_at = CASE
                        WHEN ? THEN COALESCE(resolved_at, CURRENT_TIMESTAMP)
                        WHEN ? THEN NULL
                        ELSE resolved_at END,
                    closed_at = CASE
                        WHEN ? THEN COALESCE(closed_at, CURRENT_TIMESTAMP)
                        WHEN ? THEN NULL
                        ELSE closed_at END
                WHERE id = ?
                """;
        try {
            return runUpdate(sql, true, ticket, statusChangedToResolved, statusChangedToClosed, reopened);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                return runUpdate(legacySql, false, ticket, statusChangedToResolved, statusChangedToClosed, reopened);
            }
            throw e;
        }
    }

    private Ticket runUpdate(String sql, boolean includeAsset, Ticket ticket,
                             boolean statusChangedToResolved, boolean statusChangedToClosed,
                             boolean reopened) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            int idx = 1;
            ps.setString(idx++, ticket.getTitle());
            ps.setString(idx++, ticket.getDescription());
            ps.setString(idx++, ticket.getType());
            ps.setString(idx++, ticket.getCategory());
            ps.setString(idx++, ticket.getPriority());
            ps.setString(idx++, ticket.getStatus());
            if (ticket.getAssigneeId() != null) {
                ps.setInt(idx++, ticket.getAssigneeId());
            } else {
                ps.setNull(idx++, Types.INTEGER);
            }
            if (ticket.getDepartmentId() != null) {
                ps.setInt(idx++, ticket.getDepartmentId());
            } else {
                ps.setNull(idx++, Types.INTEGER);
            }
            if (includeAsset) {
                if (ticket.getAssetId() != null) {
                    ps.setInt(idx++, ticket.getAssetId());
                } else {
                    ps.setNull(idx++, Types.INTEGER);
                }
            }
            ps.setString(idx++, ticket.getResolutionSummary());
            ps.setBoolean(idx++, statusChangedToResolved);
            ps.setBoolean(idx++, reopened);
            ps.setBoolean(idx++, statusChangedToClosed);
            ps.setBoolean(idx++, reopened);
            ps.setInt(idx, ticket.getId());
            int rows = ps.executeUpdate();
            return rows > 0 ? findById(ticket.getId()) : null;
        }
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM tickets WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    public List<TicketComment> findComments(int ticketId, boolean includeInternal) throws SQLException {
        String sql = """
                SELECT c.id, c.ticket_id, c.author_id, u.full_name AS author_name,
                       u.role AS author_role, c.body, c.is_internal, c.created_at
                FROM ticket_comments c
                JOIN users u ON c.author_id = u.id
                WHERE c.ticket_id = ?
                """ + (includeInternal ? "" : " AND c.is_internal = 0 ") + """
                ORDER BY c.created_at ASC, c.id ASC
                """;
        List<TicketComment> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, ticketId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    TicketComment c = new TicketComment();
                    c.setId(rs.getInt("id"));
                    c.setTicketId(rs.getInt("ticket_id"));
                    c.setAuthorId(rs.getInt("author_id"));
                    c.setAuthorName(rs.getString("author_name"));
                    c.setAuthorRole(rs.getString("author_role"));
                    c.setBody(rs.getString("body"));
                    c.setInternal(rs.getBoolean("is_internal"));
                    c.setCreatedAt(rs.getTimestamp("created_at"));
                    list.add(c);
                }
            }
        }
        return list;
    }

    public TicketComment addComment(int ticketId, int authorId, String body, boolean isInternal)
            throws SQLException {
        String sql = "INSERT INTO ticket_comments (ticket_id, author_id, body, is_internal) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, ticketId);
            ps.setInt(2, authorId);
            ps.setString(3, body);
            ps.setBoolean(4, isInternal);
            ps.executeUpdate();
            int commentId;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) return null;
                commentId = keys.getInt(1);
            }
            // Touch parent ticket updated_at
            try (PreparedStatement upd = conn.prepareStatement(
                    "UPDATE tickets SET updated_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                upd.setInt(1, ticketId);
                upd.executeUpdate();
            }
            String fetchSql = """
                    SELECT c.id, c.ticket_id, c.author_id, u.full_name AS author_name,
                           u.role AS author_role, c.body, c.is_internal, c.created_at
                    FROM ticket_comments c
                    JOIN users u ON c.author_id = u.id
                    WHERE c.id = ?
                    """;
            try (PreparedStatement fetch = conn.prepareStatement(fetchSql)) {
                fetch.setInt(1, commentId);
                try (ResultSet rs = fetch.executeQuery()) {
                    if (rs.next()) {
                        TicketComment c = new TicketComment();
                        c.setId(rs.getInt("id"));
                        c.setTicketId(rs.getInt("ticket_id"));
                        c.setAuthorId(rs.getInt("author_id"));
                        c.setAuthorName(rs.getString("author_name"));
                        c.setAuthorRole(rs.getString("author_role"));
                        c.setBody(rs.getString("body"));
                        c.setInternal(rs.getBoolean("is_internal"));
                        c.setCreatedAt(rs.getTimestamp("created_at"));
                        return c;
                    }
                }
            }
        }
        return null;
    }

    private int lookupResolutionHours(String priority) {
        String sql = "SELECT resolution_hours FROM sla_policies WHERE priority = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, priority);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return rs.getInt(1);
            }
        } catch (SQLException ignored) {
        }
        return switch (priority) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 12;
            case "LOW" -> 72;
            default -> 24;
        };
    }

    private Ticket mapTicket(ResultSet rs) throws SQLException {
        Ticket t = new Ticket();
        t.setId(rs.getInt("id"));
        t.setTicketNumber(rs.getString("ticket_number"));
        t.setTitle(rs.getString("title"));
        t.setDescription(rs.getString("description"));
        t.setType(rs.getString("type"));
        t.setCategory(rs.getString("category"));
        t.setPriority(rs.getString("priority"));
        t.setStatus(rs.getString("status"));
        t.setRequesterId(rs.getInt("requester_id"));
        t.setRequesterName(rs.getString("requester_name"));
        t.setRequesterEmail(rs.getString("requester_email"));
        int asgId = rs.getInt("assignee_id");
        t.setAssigneeId(rs.wasNull() ? null : asgId);
        t.setAssigneeName(rs.getString("assignee_name"));
        int deptId = rs.getInt("department_id");
        t.setDepartmentId(rs.wasNull() ? null : deptId);
        t.setDepartmentName(rs.getString("department_name"));
        int assetId = rs.getInt("asset_id");
        t.setAssetId(rs.wasNull() ? null : assetId);
        t.setAssetTag(rs.getString("asset_tag"));
        t.setAssetName(rs.getString("asset_name"));
        t.setAssetType(rs.getString("asset_type"));
        t.setAssetModel(rs.getString("asset_model"));
        t.setAssetSerialNumber(rs.getString("asset_serial_number"));
        t.setDueAt(rs.getTimestamp("due_at"));
        t.setResolvedAt(rs.getTimestamp("resolved_at"));
        t.setClosedAt(rs.getTimestamp("closed_at"));
        t.setResolutionSummary(rs.getString("resolution_summary"));
        t.setCommentCount(rs.getInt("comment_count"));
        t.setCreatedAt(rs.getTimestamp("created_at"));
        t.setUpdatedAt(rs.getTimestamp("updated_at"));

        // Calculate SLA breach accurately
        if (t.getDueAt() != null) {
            if (t.getResolvedAt() != null) {
                t.setSlaBreached(t.getResolvedAt().after(t.getDueAt()));
            } else if (!"CLOSED".equals(t.getStatus()) && !"RESOLVED".equals(t.getStatus())) {
                t.setSlaBreached(t.getDueAt().before(Timestamp.from(Instant.now())));
            }
        }
        return t;
    }
}
