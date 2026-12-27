package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.AssetAssignment;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class AssetAssignmentDAO {

    private static final String SELECT_BASE = """
            SELECT aa.id, aa.asset_id, a.asset_tag, a.name AS asset_name,
                   aa.employee_id, e.employee_code, e.user_id AS employee_user_id,
                   eu.full_name AS employee_name,
                   aa.assigned_by, ab.full_name AS assigned_by_name,
                   aa.assigned_at, aa.unassigned_at, aa.status,
                   aa.condition_on_assign, aa.condition_on_return, aa.notes
            FROM asset_assignments aa
            JOIN assets a ON aa.asset_id = a.id
            JOIN employees e ON aa.employee_id = e.id
            JOIN users eu ON e.user_id = eu.id
            LEFT JOIN users ab ON aa.assigned_by = ab.id
            """;

    public List<AssetAssignment> findByAssetId(int assetId) throws SQLException {
        String sql = SELECT_BASE + " WHERE aa.asset_id = ? ORDER BY aa.assigned_at DESC, aa.id DESC";
        List<AssetAssignment> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, assetId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return list;
            }
            throw e;
        }
        return list;
    }

    /**
     * Atomically closes any previous active assignment for the asset, creates a new
     * active assignment row, and updates assets.assigned_to + status='ASSIGNED'.
     */
    public AssetAssignment assignAsset(int assetId, int employeeId, int employeeUserId,
                                       Integer employeeDeptId, int assignedByUserId,
                                       String condition, String notes) throws SQLException {
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                // Close any currently active assignment for this asset (gracefully skip if v1 schema)
                boolean hasAssignmentsTable = true;
                try (PreparedStatement close = conn.prepareStatement("""
                        UPDATE asset_assignments
                        SET status = 'RETURNED', unassigned_at = CURRENT_TIMESTAMP,
                            condition_on_return = COALESCE(condition_on_return, 'Reassigned')
                        WHERE asset_id = ? AND status = 'ACTIVE'
                        """)) {
                    close.setInt(1, assetId);
                    close.executeUpdate();
                } catch (SQLException e) {
                    if (e.getErrorCode() == 1146) {
                        hasAssignmentsTable = false;
                    } else {
                        throw e;
                    }
                }

                // Insert new active assignment record when v2 table exists
                Integer assignmentId = null;
                if (hasAssignmentsTable) {
                    try (PreparedStatement ins = conn.prepareStatement("""
                            INSERT INTO asset_assignments (
                                asset_id, employee_id, assigned_by, status, condition_on_assign, notes
                            ) VALUES (?, ?, ?, 'ACTIVE', ?, ?)
                            """, Statement.RETURN_GENERATED_KEYS)) {
                        ins.setInt(1, assetId);
                        ins.setInt(2, employeeId);
                        ins.setInt(3, assignedByUserId);
                        ins.setString(4, condition != null && !condition.isBlank() ? condition : "Good");
                        ins.setString(5, notes);
                        ins.executeUpdate();
                        try (ResultSet keys = ins.getGeneratedKeys()) {
                            if (!keys.next()) {
                                conn.rollback();
                                return null;
                            }
                            assignmentId = keys.getInt(1);
                        }
                    }
                }

                // Sync assets table
                try (PreparedStatement upd = conn.prepareStatement("""
                        UPDATE assets
                        SET assigned_to = ?, department_id = COALESCE(?, department_id), status = 'ASSIGNED'
                        WHERE id = ?
                        """)) {
                    upd.setInt(1, employeeUserId);
                    if (employeeDeptId != null) upd.setInt(2, employeeDeptId);
                    else upd.setNull(2, Types.INTEGER);
                    upd.setInt(3, assetId);
                    upd.executeUpdate();
                }

                conn.commit();
                return assignmentId != null ? findById(assignmentId) : null;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /**
     * Atomically marks active assignment RETURNED and clears assets.assigned_to + sets status.
     */
    public boolean unassignAsset(int assetId, String conditionOnReturn, String newAssetStatus, String notes)
            throws SQLException {
        String safeStatus = ("MAINTENANCE".equals(newAssetStatus) || "RETIRED".equals(newAssetStatus))
                ? newAssetStatus : "IN_STOCK";
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement close = conn.prepareStatement("""
                        UPDATE asset_assignments
                        SET status = 'RETURNED', unassigned_at = CURRENT_TIMESTAMP,
                            condition_on_return = ?, notes = COALESCE(?, notes)
                        WHERE asset_id = ? AND status = 'ACTIVE'
                        """)) {
                    close.setString(1, conditionOnReturn != null && !conditionOnReturn.isBlank() ? conditionOnReturn : "Good");
                    close.setString(2, notes);
                    close.setInt(3, assetId);
                    close.executeUpdate();
                } catch (SQLException e) {
                    if (e.getErrorCode() != 1146) {
                        throw e;
                    }
                }

                int rows;
                try (PreparedStatement upd = conn.prepareStatement("""
                        UPDATE assets
                        SET assigned_to = NULL, status = ?
                        WHERE id = ?
                        """)) {
                    upd.setString(1, safeStatus);
                    upd.setInt(2, assetId);
                    rows = upd.executeUpdate();
                }

                conn.commit();
                return rows > 0;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public AssetAssignment findById(int id) throws SQLException {
        String sql = SELECT_BASE + " WHERE aa.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    private AssetAssignment mapRow(ResultSet rs) throws SQLException {
        AssetAssignment aa = new AssetAssignment();
        aa.setId(rs.getInt("id"));
        aa.setAssetId(rs.getInt("asset_id"));
        aa.setAssetTag(rs.getString("asset_tag"));
        aa.setAssetName(rs.getString("asset_name"));
        aa.setEmployeeId(rs.getInt("employee_id"));
        aa.setEmployeeCode(rs.getString("employee_code"));
        aa.setEmployeeUserId(rs.getInt("employee_user_id"));
        aa.setEmployeeName(rs.getString("employee_name"));
        int byId = rs.getInt("assigned_by");
        aa.setAssignedBy(rs.wasNull() ? null : byId);
        aa.setAssignedByName(rs.getString("assigned_by_name"));
        aa.setAssignedAt(rs.getTimestamp("assigned_at"));
        aa.setUnassignedAt(rs.getTimestamp("unassigned_at"));
        aa.setStatus(rs.getString("status"));
        aa.setConditionOnAssign(rs.getString("condition_on_assign"));
        aa.setConditionOnReturn(rs.getString("condition_on_return"));
        aa.setNotes(rs.getString("notes"));
        return aa;
    }
}
