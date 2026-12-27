package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.ChangeRequest;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class ChangeRequestDAO {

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

    public List<ChangeRequest> findAll(String search, String status, String riskLevel) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(cr.change_number) LIKE ? OR LOWER(cr.title) LIKE ? OR LOWER(cr.description) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            sql.append(" AND cr.status = ? ");
            params.add(status.trim().toUpperCase());
        }
        if (riskLevel != null && !riskLevel.isBlank() && !riskLevel.equalsIgnoreCase("ALL")) {
            sql.append(" AND cr.risk_level = ? ");
            params.add(riskLevel.trim().toUpperCase());
        }
        sql.append(" ORDER BY cr.created_at DESC, cr.id DESC ");

        List<ChangeRequest> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public ChangeRequest findById(int id) throws SQLException {
        String sql = SELECT_BASE + " WHERE cr.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public ChangeRequest create(ChangeRequest cr) throws SQLException {
        String tempNum = "CHG-" + System.currentTimeMillis();
        String sql = """
                INSERT INTO change_requests (
                    change_number, title, description, change_type, risk_level, impact,
                    status, requested_by, scheduled_start, scheduled_end, rollback_plan
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, tempNum);
                ps.setString(2, cr.getTitle());
                ps.setString(3, cr.getDescription());
                ps.setString(4, cr.getChangeType());
                ps.setString(5, cr.getRiskLevel());
                ps.setString(6, cr.getImpact());
                ps.setString(7, cr.getStatus());
                ps.setInt(8, cr.getRequestedBy());
                if (cr.getScheduledStart() != null) {
                    ps.setTimestamp(9, cr.getScheduledStart());
                } else {
                    ps.setNull(9, Types.TIMESTAMP);
                }
                if (cr.getScheduledEnd() != null) {
                    ps.setTimestamp(10, cr.getScheduledEnd());
                } else {
                    ps.setNull(10, Types.TIMESTAMP);
                }
                ps.setString(11, cr.getRollbackPlan());
                ps.executeUpdate();

                int newId;
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        conn.rollback();
                        return null;
                    }
                    newId = keys.getInt(1);
                }
                String finalNum = String.format("CHG-%05d", newId);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE change_requests SET change_number = ? WHERE id = ?")) {
                    upd.setString(1, finalNum);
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

    public ChangeRequest update(ChangeRequest cr) throws SQLException {
        String sql = """
                UPDATE change_requests
                SET title = ?, description = ?, change_type = ?, risk_level = ?, impact = ?,
                    status = ?, scheduled_start = ?, scheduled_end = ?, rollback_plan = ?
                WHERE id = ?
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, cr.getTitle());
            ps.setString(2, cr.getDescription());
            ps.setString(3, cr.getChangeType());
            ps.setString(4, cr.getRiskLevel());
            ps.setString(5, cr.getImpact());
            ps.setString(6, cr.getStatus());
            if (cr.getScheduledStart() != null) {
                ps.setTimestamp(7, cr.getScheduledStart());
            } else {
                ps.setNull(7, Types.TIMESTAMP);
            }
            if (cr.getScheduledEnd() != null) {
                ps.setTimestamp(8, cr.getScheduledEnd());
            } else {
                ps.setNull(8, Types.TIMESTAMP);
            }
            ps.setString(9, cr.getRollbackPlan());
            ps.setInt(10, cr.getId());
            int rows = ps.executeUpdate();
            return rows > 0 ? findById(cr.getId()) : null;
        }
    }

    public ChangeRequest recordDecision(int id, String newStatus, int approverId, String notes)
            throws SQLException {
        String sql = """
                UPDATE change_requests
                SET status = ?, approved_by = ?, approval_notes = ?, decided_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, newStatus);
            ps.setInt(2, approverId);
            ps.setString(3, notes);
            ps.setInt(4, id);
            int rows = ps.executeUpdate();
            return rows > 0 ? findById(id) : null;
        }
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM change_requests WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private ChangeRequest mapRow(ResultSet rs) throws SQLException {
        ChangeRequest cr = new ChangeRequest();
        cr.setId(rs.getInt("id"));
        cr.setChangeNumber(rs.getString("change_number"));
        cr.setTitle(rs.getString("title"));
        cr.setDescription(rs.getString("description"));
        cr.setChangeType(rs.getString("change_type"));
        cr.setRiskLevel(rs.getString("risk_level"));
        cr.setImpact(rs.getString("impact"));
        cr.setStatus(rs.getString("status"));
        cr.setRequestedBy(rs.getInt("requested_by"));
        cr.setRequestedByName(rs.getString("requested_by_name"));
        int appId = rs.getInt("approved_by");
        cr.setApprovedBy(rs.wasNull() ? null : appId);
        cr.setApprovedByName(rs.getString("approved_by_name"));
        cr.setScheduledStart(rs.getTimestamp("scheduled_start"));
        cr.setScheduledEnd(rs.getTimestamp("scheduled_end"));
        cr.setRollbackPlan(rs.getString("rollback_plan"));
        cr.setApprovalNotes(rs.getString("approval_notes"));
        cr.setDecidedAt(rs.getTimestamp("decided_at"));
        cr.setCreatedAt(rs.getTimestamp("created_at"));
        cr.setUpdatedAt(rs.getTimestamp("updated_at"));
        return cr;
    }
}
