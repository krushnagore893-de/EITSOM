package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.util.JsonUtil;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ReportDAO {

    public Map<String, Object> buildFullReport() throws SQLException {
        Map<String, Object> report = new LinkedHashMap<>();
        try (Connection conn = DBConnection.getConnection()) {
            report.put("ticketSummary", queryTicketSummary(conn));
            report.put("departmentReports", queryDepartmentReports(conn));
            report.put("assetSummary", queryAssetSummary(conn));
            report.put("assetsByType", queryGroup(conn,
                    "SELECT asset_type AS label, COUNT(*) AS count, COALESCE(SUM(cost),0) AS value FROM assets GROUP BY asset_type ORDER BY count DESC"));
            report.put("assetsByStatus", queryGroup(conn,
                    "SELECT status AS label, COUNT(*) AS count, COALESCE(SUM(cost),0) AS value FROM assets GROUP BY status ORDER BY count DESC"));
            report.put("expiringWarranties", queryExpiringWarranties(conn));
            report.put("technicianPerformance", queryTechnicianPerformance(conn));
        }
        return report;
    }

    private Map<String, Object> queryTicketSummary(Connection conn) throws SQLException {
        String sql = """
                SELECT
                    COUNT(*) AS total,
                    SUM(CASE WHEN status = 'OPEN' THEN 1 ELSE 0 END) AS open_count,
                    SUM(CASE WHEN status = 'IN_PROGRESS' THEN 1 ELSE 0 END) AS in_progress,
                    SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END) AS pending,
                    SUM(CASE WHEN status = 'RESOLVED' THEN 1 ELSE 0 END) AS resolved,
                    SUM(CASE WHEN status = 'CLOSED' THEN 1 ELSE 0 END) AS closed,
                    SUM(CASE WHEN assignee_id IS NULL AND status NOT IN ('RESOLVED','CLOSED') THEN 1 ELSE 0 END) AS unassigned,
                    SUM(CASE WHEN due_at IS NOT NULL AND (
                        (resolved_at IS NOT NULL AND resolved_at > due_at) OR
                        (resolved_at IS NULL AND status NOT IN ('RESOLVED','CLOSED') AND due_at < NOW())
                    ) THEN 1 ELSE 0 END) AS sla_breached,
                    ROUND(AVG(CASE WHEN resolved_at IS NOT NULL
                        THEN TIMESTAMPDIFF(MINUTE, created_at, resolved_at) / 60.0 END), 1) AS avg_resolution_hours
                FROM tickets
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                int total = rs.getInt("total");
                int breached = rs.getInt("sla_breached");
                double compliance = total == 0 ? 100.0
                        : Math.round(((total - breached) * 1000.0) / total) / 10.0;
                return JsonUtil.mapOf(
                        "total", total,
                        "open", rs.getInt("open_count"),
                        "inProgress", rs.getInt("in_progress"),
                        "pending", rs.getInt("pending"),
                        "resolved", rs.getInt("resolved"),
                        "closed", rs.getInt("closed"),
                        "unassigned", rs.getInt("unassigned"),
                        "slaBreached", breached,
                        "slaCompliance", compliance,
                        "avgResolutionHours", rs.getDouble("avg_resolution_hours")
                );
            }
        }
        return Map.of();
    }

    private List<Map<String, Object>> queryDepartmentReports(Connection conn) throws SQLException {
        String sql = """
                SELECT d.id, d.name, d.code,
                       (SELECT COUNT(*) FROM employees e WHERE e.department_id = d.id) AS employees,
                       (SELECT COUNT(*) FROM assets a WHERE a.department_id = d.id) AS assets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id) AS total_tickets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id AND t.status IN ('OPEN','IN_PROGRESS','PENDING')) AS pending_tickets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id AND t.status IN ('RESOLVED','CLOSED')) AS resolved_tickets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id AND t.due_at IS NOT NULL AND (
                            (t.resolved_at IS NOT NULL AND t.resolved_at > t.due_at) OR
                            (t.resolved_at IS NULL AND t.status NOT IN ('RESOLVED','CLOSED') AND t.due_at < NOW())
                       )) AS breached_tickets
                FROM departments d
                ORDER BY total_tickets DESC, d.name ASC
                """;
        String legacySql = """
                SELECT d.id, d.name, d.code,
                       (SELECT COUNT(*) FROM users u WHERE u.department_id = d.id) AS employees,
                       (SELECT COUNT(*) FROM assets a WHERE a.department_id = d.id) AS assets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id) AS total_tickets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id AND t.status IN ('OPEN','IN_PROGRESS','PENDING')) AS pending_tickets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id AND t.status IN ('RESOLVED','CLOSED')) AS resolved_tickets,
                       (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id AND t.due_at IS NOT NULL AND (
                            (t.resolved_at IS NOT NULL AND t.resolved_at > t.due_at) OR
                            (t.resolved_at IS NULL AND t.status NOT IN ('RESOLVED','CLOSED') AND t.due_at < NOW())
                       )) AS breached_tickets
                FROM departments d
                ORDER BY total_tickets DESC, d.name ASC
                """;
        try {
            return runDepartmentQuery(conn, sql);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return runDepartmentQuery(conn, legacySql);
            }
            throw e;
        }
    }

    private List<Map<String, Object>> runDepartmentQuery(Connection conn, String sql) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int total = rs.getInt("total_tickets");
                int breached = rs.getInt("breached_tickets");
                double sla = total == 0 ? 100.0 : Math.round(((total - breached) * 1000.0) / total) / 10.0;
                list.add(JsonUtil.mapOf(
                        "id", rs.getInt("id"),
                        "name", rs.getString("name"),
                        "code", rs.getString("code"),
                        "employees", rs.getInt("employees"),
                        "assets", rs.getInt("assets"),
                        "totalTickets", total,
                        "pendingTickets", rs.getInt("pending_tickets"),
                        "resolvedTickets", rs.getInt("resolved_tickets"),
                        "breachedTickets", breached,
                        "slaCompliance", sla
                ));
            }
        }
        return list;
    }

    private Map<String, Object> queryAssetSummary(Connection conn) throws SQLException {
        String sql = """
                SELECT
                    COUNT(*) AS total,
                    SUM(CASE WHEN status = 'ASSIGNED' THEN 1 ELSE 0 END) AS assigned,
                    SUM(CASE WHEN status = 'IN_STOCK' THEN 1 ELSE 0 END) AS in_stock,
                    SUM(CASE WHEN status = 'MAINTENANCE' THEN 1 ELSE 0 END) AS maintenance,
                    SUM(CASE WHEN status = 'RETIRED' THEN 1 ELSE 0 END) AS retired,
                    COALESCE(SUM(cost), 0) AS total_value
                FROM assets
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return JsonUtil.mapOf(
                        "total", rs.getInt("total"),
                        "assigned", rs.getInt("assigned"),
                        "inStock", rs.getInt("in_stock"),
                        "maintenance", rs.getInt("maintenance"),
                        "retired", rs.getInt("retired"),
                        "totalValue", rs.getBigDecimal("total_value")
                );
            }
        }
        return Map.of();
    }

    private List<Map<String, Object>> queryGroup(Connection conn, String sql) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(JsonUtil.mapOf(
                        "label", rs.getString("label"),
                        "count", rs.getInt("count"),
                        "value", rs.getBigDecimal("value")
                ));
            }
        }
        return list;
    }

    private List<Map<String, Object>> queryExpiringWarranties(Connection conn) throws SQLException {
        String sql = """
                SELECT a.id, a.asset_tag, a.name, a.asset_type, a.warranty_expiry,
                       u.full_name AS assigned_to_name
                FROM assets a
                LEFT JOIN users u ON a.assigned_to = u.id
                WHERE a.warranty_expiry IS NOT NULL
                  AND a.status <> 'RETIRED'
                  AND a.warranty_expiry <= DATE_ADD(CURDATE(), INTERVAL 180 DAY)
                ORDER BY a.warranty_expiry ASC
                LIMIT 10
                """;
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(JsonUtil.mapOf(
                        "id", rs.getInt("id"),
                        "assetTag", rs.getString("asset_tag"),
                        "name", rs.getString("name"),
                        "assetType", rs.getString("asset_type"),
                        "warrantyExpiry", rs.getDate("warranty_expiry"),
                        "assignedToName", rs.getString("assigned_to_name")
                ));
            }
        }
        return list;
    }

    private List<Map<String, Object>> queryTechnicianPerformance(Connection conn) throws SQLException {
        String sql = """
                SELECT u.id AS user_id, u.full_name, u.email,
                       COALESCE(tech.specialization, 'GENERAL') AS specialization,
                       COALESCE(tech.availability, 'AVAILABLE') AS availability,
                       COALESCE(tech.max_active_tickets, 15) AS max_active_tickets,
                       COUNT(t.id) AS total_assigned,
                       SUM(CASE WHEN t.status IN ('OPEN','IN_PROGRESS','PENDING') THEN 1 ELSE 0 END) AS active_tickets,
                       SUM(CASE WHEN t.status IN ('RESOLVED','CLOSED') THEN 1 ELSE 0 END) AS resolved_tickets,
                       SUM(CASE WHEN t.due_at IS NOT NULL AND (
                            (t.resolved_at IS NOT NULL AND t.resolved_at > t.due_at) OR
                            (t.resolved_at IS NULL AND t.status NOT IN ('RESOLVED','CLOSED') AND t.due_at < NOW())
                       ) THEN 1 ELSE 0 END) AS sla_breached,
                       ROUND(AVG(CASE WHEN t.resolved_at IS NOT NULL
                            THEN TIMESTAMPDIFF(MINUTE, t.created_at, t.resolved_at) / 60.0 END), 1) AS avg_hours
                FROM users u
                LEFT JOIN technicians tech ON tech.user_id = u.id
                LEFT JOIN tickets t ON t.assignee_id = u.id
                WHERE u.role IN ('TECHNICIAN', 'ADMIN')
                GROUP BY u.id, u.full_name, u.email, tech.specialization, tech.availability, tech.max_active_tickets
                ORDER BY resolved_tickets DESC, active_tickets DESC
                """;
        String legacySql = """
                SELECT u.id AS user_id, u.full_name, u.email,
                       'GENERAL' AS specialization,
                       IF(u.is_active = 1, 'AVAILABLE', 'OFFLINE') AS availability,
                       15 AS max_active_tickets,
                       COUNT(t.id) AS total_assigned,
                       SUM(CASE WHEN t.status IN ('OPEN','IN_PROGRESS','PENDING') THEN 1 ELSE 0 END) AS active_tickets,
                       SUM(CASE WHEN t.status IN ('RESOLVED','CLOSED') THEN 1 ELSE 0 END) AS resolved_tickets,
                       SUM(CASE WHEN t.due_at IS NOT NULL AND (
                            (t.resolved_at IS NOT NULL AND t.resolved_at > t.due_at) OR
                            (t.resolved_at IS NULL AND t.status NOT IN ('RESOLVED','CLOSED') AND t.due_at < NOW())
                       ) THEN 1 ELSE 0 END) AS sla_breached,
                       ROUND(AVG(CASE WHEN t.resolved_at IS NOT NULL
                            THEN TIMESTAMPDIFF(MINUTE, t.created_at, t.resolved_at) / 60.0 END), 1) AS avg_hours
                FROM users u
                LEFT JOIN tickets t ON t.assignee_id = u.id
                WHERE u.role IN ('TECHNICIAN', 'AGENT', 'ADMIN')
                GROUP BY u.id, u.full_name, u.email, u.is_active
                ORDER BY resolved_tickets DESC, active_tickets DESC
                """;
        try {
            return runTechQuery(conn, sql);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return runTechQuery(conn, legacySql);
            }
            throw e;
        }
    }

    private List<Map<String, Object>> runTechQuery(Connection conn, String sql) throws SQLException {
        List<Map<String, Object>> list = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int total = rs.getInt("total_assigned");
                int breached = rs.getInt("sla_breached");
                double sla = total == 0 ? 100.0 : Math.round(((total - breached) * 1000.0) / total) / 10.0;
                list.add(JsonUtil.mapOf(
                        "userId", rs.getInt("user_id"),
                        "fullName", rs.getString("full_name"),
                        "email", rs.getString("email"),
                        "specialization", rs.getString("specialization"),
                        "availability", rs.getString("availability"),
                        "maxActiveTickets", rs.getInt("max_active_tickets"),
                        "totalAssigned", total,
                        "activeTickets", rs.getInt("active_tickets"),
                        "resolvedTickets", rs.getInt("resolved_tickets"),
                        "slaBreached", breached,
                        "slaCompliance", sla,
                        "avgResolutionHours", rs.getDouble("avg_hours")
                ));
            }
        }
        return list;
    }
}
