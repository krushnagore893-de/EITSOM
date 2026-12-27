package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.AuditLog;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class AuditLogDAO {

    public void log(Integer userId, String userEmail, String action, String entityType,
                    String entityId, String details, String ipAddress) {
        String sql = """
                INSERT INTO audit_logs (user_id, user_email, action, entity_type, entity_id, details, ip_address)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (userId != null) {
                ps.setInt(1, userId);
            } else {
                ps.setNull(1, Types.INTEGER);
            }
            ps.setString(2, userEmail);
            ps.setString(3, action);
            ps.setString(4, entityType);
            ps.setString(5, entityId);
            String safeDetails = details != null && details.length() > 495
                    ? details.substring(0, 495) + "..." : details;
            ps.setString(6, safeDetails);
            ps.setString(7, ipAddress);
            ps.executeUpdate();
        } catch (SQLException ignored) {
            // Audit logging must not crash primary business transactions
        }
    }

    public List<AuditLog> findRecent(String search, String entityType, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT a.id, a.user_id, a.user_email, u.full_name AS user_name,
                       a.action, a.entity_type, a.entity_id, a.details, a.ip_address, a.created_at
                FROM audit_logs a
                LEFT JOIN users u ON a.user_id = u.id
                WHERE 1=1
                """);
        List<Object> params = new ArrayList<>();

        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(COALESCE(a.user_email,'')) LIKE ? OR LOWER(a.action) LIKE ? OR LOWER(COALESCE(a.details,'')) LIKE ? OR LOWER(COALESCE(a.entity_id,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (entityType != null && !entityType.trim().isEmpty() && !entityType.equalsIgnoreCase("ALL")) {
            sql.append(" AND a.entity_type = ? ");
            params.add(entityType.trim().toUpperCase());
        }

        int safeLimit = Math.max(1, Math.min(limit, 500));
        sql.append(" ORDER BY a.created_at DESC, a.id DESC LIMIT ? ");
        params.add(safeLimit);

        List<AuditLog> logs = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    AuditLog log = new AuditLog();
                    log.setId(rs.getLong("id"));
                    int uid = rs.getInt("user_id");
                    log.setUserId(rs.wasNull() ? null : uid);
                    log.setUserEmail(rs.getString("user_email"));
                    log.setUserName(rs.getString("user_name"));
                    log.setAction(rs.getString("action"));
                    log.setEntityType(rs.getString("entity_type"));
                    log.setEntityId(rs.getString("entity_id"));
                    log.setDetails(rs.getString("details"));
                    log.setIpAddress(rs.getString("ip_address"));
                    log.setCreatedAt(rs.getTimestamp("created_at"));
                    logs.add(log);
                }
            }
        }
        return logs;
    }

    public List<AuditLog> findByEntity(String entityType, String entityId, int limit) throws SQLException {
        String sql = """
                SELECT a.id, a.user_id, a.user_email, u.full_name AS user_name,
                       a.action, a.entity_type, a.entity_id, a.details, a.ip_address, a.created_at
                FROM audit_logs a
                LEFT JOIN users u ON a.user_id = u.id
                WHERE a.entity_type = ? AND a.entity_id = ?
                ORDER BY a.created_at DESC, a.id DESC
                LIMIT ?
                """;
        int safeLimit = Math.max(1, Math.min(limit, 100));
        List<AuditLog> logs = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, entityType);
            ps.setString(2, entityId);
            ps.setInt(3, safeLimit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    AuditLog log = new AuditLog();
                    log.setId(rs.getLong("id"));
                    int uid = rs.getInt("user_id");
                    log.setUserId(rs.wasNull() ? null : uid);
                    log.setUserEmail(rs.getString("user_email"));
                    log.setUserName(rs.getString("user_name"));
                    log.setAction(rs.getString("action"));
                    log.setEntityType(rs.getString("entity_type"));
                    log.setEntityId(rs.getString("entity_id"));
                    log.setDetails(rs.getString("details"));
                    log.setIpAddress(rs.getString("ip_address"));
                    log.setCreatedAt(rs.getTimestamp("created_at"));
                    logs.add(log);
                }
            }
        }
        return logs;
    }
}
