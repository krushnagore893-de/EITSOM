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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@WebServlet(name = "DashboardServlet", urlPatterns = "/api/dashboard")
public class DashboardServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        Integer requesterOnlyId = null;
        Integer assigneeOnlyId = null;

        if ("EMPLOYEE".equals(AuthFilter.getUserRole(user))) {
            requesterOnlyId = AuthFilter.getUserId(user);
        } else if (AuthFilter.isTechnician(user)) {
            assigneeOnlyId = AuthFilter.getUserId(user);
        }

        Integer scopeParam = null;
        String scopeWhere = " ";
        String scopeAnd = " ";
        if (requesterOnlyId != null) {
            scopeWhere = " WHERE requester_id = ? ";
            scopeAnd = " AND requester_id = ? ";
            scopeParam = requesterOnlyId;
        } else if (assigneeOnlyId != null) {
            scopeWhere = " WHERE assignee_id = ? ";
            scopeAnd = " AND assignee_id = ? ";
            scopeParam = assigneeOnlyId;
        }

        try (Connection conn = DBConnection.getConnection()) {
            Map<String, Object> result = new LinkedHashMap<>();

            String kpiSql = """
                    SELECT
                        COUNT(*) AS total_tickets,
                        SUM(CASE WHEN status = 'OPEN' THEN 1 ELSE 0 END) AS open_tickets,
                        SUM(CASE WHEN status = 'IN_PROGRESS' THEN 1 ELSE 0 END) AS in_progress_tickets,
                        SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END) AS pending_tickets,
                        SUM(CASE WHEN status IN ('RESOLVED', 'CLOSED') THEN 1 ELSE 0 END) AS resolved_tickets,
                        SUM(CASE WHEN priority = 'CRITICAL' AND status NOT IN ('RESOLVED','CLOSED') THEN 1 ELSE 0 END) AS critical_open,
                        SUM(CASE WHEN due_at IS NOT NULL AND (
                                (resolved_at IS NOT NULL AND resolved_at > due_at) OR
                                (resolved_at IS NULL AND status NOT IN ('RESOLVED','CLOSED') AND due_at < NOW())
                            ) THEN 1 ELSE 0 END) AS sla_breached,
                        ROUND(AVG(CASE WHEN resolved_at IS NOT NULL
                            THEN TIMESTAMPDIFF(MINUTE, created_at, resolved_at) / 60.0 END), 1) AS avg_resolution_hours
                    FROM tickets
                    """ + scopeWhere;
            try (PreparedStatement ps = conn.prepareStatement(kpiSql)) {
                if (scopeParam != null) ps.setInt(1, scopeParam);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        int total = rs.getInt("total_tickets");
                        int breached = rs.getInt("sla_breached");
                        double compliance = total == 0 ? 100.0
                                : Math.round(((total - breached) * 1000.0) / total) / 10.0;
                        result.put("kpis", JsonUtil.mapOf(
                                "totalTickets", total,
                                "openTickets", rs.getInt("open_tickets"),
                                "inProgressTickets", rs.getInt("in_progress_tickets"),
                                "pendingTickets", rs.getInt("pending_tickets"),
                                "resolvedTickets", rs.getInt("resolved_tickets"),
                                "criticalOpen", rs.getInt("critical_open"),
                                "slaBreached", breached,
                                "slaCompliance", compliance,
                                "avgResolutionHours", rs.getDouble("avg_resolution_hours")
                        ));
                    }
                }
            }

            result.put("totalAssets", countQuery(conn,
                    requesterOnlyId != null
                            ? "SELECT COUNT(*) FROM assets WHERE assigned_to = ?"
                            : "SELECT COUNT(*) FROM assets", requesterOnlyId));
            result.put("pendingChanges", safeCountQuery(conn,
                    "SELECT COUNT(*) FROM change_requests WHERE status = 'PENDING_APPROVAL'", null));
            result.put("publishedArticles", safeCountQuery(conn,
                    "SELECT COUNT(*) FROM knowledge_articles WHERE status = 'PUBLISHED'", null));
            result.put("activeUsers", countQuery(conn, "SELECT COUNT(*) FROM users WHERE is_active = 1", null));
            result.put("totalUsers", countQuery(conn, "SELECT COUNT(*) FROM users", null));
            result.put("totalDepartments", safeCountQuery(conn, "SELECT COUNT(*) FROM departments", null));

            int empCount;
            try {
                empCount = countQuery(conn, "SELECT COUNT(*) FROM employees", null);
            } catch (SQLException e) {
                empCount = countQuery(conn, "SELECT COUNT(*) FROM users", null);
            }
            result.put("totalEmployees", empCount);

            int techCount;
            try {
                techCount = countQuery(conn, "SELECT COUNT(*) FROM technicians", null);
            } catch (SQLException e) {
                techCount = safeCountQuery(conn, "SELECT COUNT(*) FROM users WHERE role IN ('TECHNICIAN','AGENT')", null);
            }
            result.put("totalTechnicians", techCount);

            result.put("byStatus", groupCounts(conn,
                    "SELECT status AS label, COUNT(*) AS count FROM tickets " + scopeWhere + " GROUP BY status", scopeParam));
            result.put("byPriority", groupCounts(conn,
                    "SELECT priority AS label, COUNT(*) AS count FROM tickets " + scopeWhere +
                    " GROUP BY priority ORDER BY FIELD(priority,'CRITICAL','HIGH','MEDIUM','LOW')", scopeParam));
            result.put("byCategory", groupCounts(conn,
                    "SELECT category AS label, COUNT(*) AS count FROM tickets " + scopeWhere +
                    " GROUP BY category ORDER BY count DESC", scopeParam));

            String trendSql = """
                    SELECT DATE(created_at) AS day, COUNT(*) AS count
                    FROM tickets
                    WHERE created_at >= DATE_SUB(CURDATE(), INTERVAL 6 DAY)
                    """ + scopeAnd + """
                    GROUP BY DATE(created_at)
                    ORDER BY day ASC
                    """;
            List<Map<String, Object>> trend = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(trendSql)) {
                if (scopeParam != null) ps.setInt(1, scopeParam);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        trend.add(JsonUtil.mapOf("label", rs.getDate("day").toString(), "count", rs.getInt("count")));
                    }
                }
            }
            result.put("recentTrend", trend);

            String recentSql = """
                    SELECT t.id, t.ticket_number, t.title, t.priority, t.status, t.category,
                           t.created_at, req.full_name AS requester_name, asg.full_name AS assignee_name
                    FROM tickets t
                    JOIN users req ON t.requester_id = req.id
                    LEFT JOIN users asg ON t.assignee_id = asg.id
                    """ + scopeWhere + """
                    ORDER BY t.updated_at DESC, t.id DESC
                    LIMIT 6
                    """;
            List<Map<String, Object>> recent = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(recentSql)) {
                if (scopeParam != null) ps.setInt(1, scopeParam);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        recent.add(JsonUtil.mapOf(
                                "id", rs.getInt("id"),
                                "ticketNumber", rs.getString("ticket_number"),
                                "title", rs.getString("title"),
                                "priority", rs.getString("priority"),
                                "status", rs.getString("status"),
                                "category", rs.getString("category"),
                                "requesterName", rs.getString("requester_name"),
                                "assigneeName", rs.getString("assignee_name"),
                                "createdAt", rs.getTimestamp("created_at")
                        ));
                    }
                }
            }
            result.put("recentTickets", recent);
            ResponseUtil.sendOk(resp, result);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load dashboard metrics");
        }
    }

    private int countQuery(Connection conn, String sql, Integer param) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (param != null) ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    private int safeCountQuery(Connection conn, String sql, Integer param) {
        try { return countQuery(conn, sql, param); }
        catch (SQLException e) { return 0; }
    }

    private List<Map<String, Object>> groupCounts(Connection conn, String sql, Integer param) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (param != null) ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(JsonUtil.mapOf("label", rs.getString("label"), "count", rs.getInt("count")));
                }
            }
        }
        return list;
    }
}
