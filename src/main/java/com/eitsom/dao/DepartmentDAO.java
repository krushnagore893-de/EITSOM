package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.Department;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class DepartmentDAO {

    private static final String SELECT_BASE = """
            SELECT d.id, d.name, d.code, d.description, d.manager_user_id,
                   m.full_name AS manager_name, d.created_at,
                   (SELECT COUNT(*) FROM users u WHERE u.department_id = d.id) AS user_count,
                   (SELECT COUNT(*) FROM assets a WHERE a.department_id = d.id) AS asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id) AS ticket_count
            FROM departments d
            LEFT JOIN users m ON d.manager_user_id = m.id
            """;

    private static final String SELECT_BASE_LEGACY = """
            SELECT d.id, d.name, d.code, d.description, NULL AS manager_user_id,
                   NULL AS manager_name, d.created_at,
                   (SELECT COUNT(*) FROM users u WHERE u.department_id = d.id) AS user_count,
                   (SELECT COUNT(*) FROM assets a WHERE a.department_id = d.id) AS asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.department_id = d.id) AS ticket_count
            FROM departments d
            """;

    public List<Department> findAll() throws SQLException {
        try {
            return queryList(SELECT_BASE + " ORDER BY d.name ASC");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                return queryList(SELECT_BASE_LEGACY + " ORDER BY d.name ASC");
            }
            throw e;
        }
    }

    private List<Department> queryList(String sql) throws SQLException {
        List<Department> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Department findById(int id) throws SQLException {
        try {
            return queryOne(SELECT_BASE + " WHERE d.id = ?", id);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1054) {
                return queryOne(SELECT_BASE_LEGACY + " WHERE d.id = ?", id);
            }
            throw e;
        }
    }

    private Department queryOne(String sql, int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Department create(String name, String code, String description, Integer managerUserId)
            throws SQLException {
        String sql = "INSERT INTO departments (name, code, description, manager_user_id) VALUES (?, ?, ?, ?)";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, name);
            ps.setString(2, code.toUpperCase());
            ps.setString(3, description);
            if (managerUserId != null) ps.setInt(4, managerUserId);
            else ps.setNull(4, Types.INTEGER);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return findById(keys.getInt(1));
                }
            }
        }
        return null;
    }

    public Department update(int id, String name, String code, String description, Integer managerUserId)
            throws SQLException {
        String sql = "UPDATE departments SET name = ?, code = ?, description = ?, manager_user_id = ? WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, code.toUpperCase());
            ps.setString(3, description);
            if (managerUserId != null) ps.setInt(4, managerUserId);
            else ps.setNull(4, Types.INTEGER);
            ps.setInt(5, id);
            int rows = ps.executeUpdate();
            return rows > 0 ? findById(id) : null;
        }
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM departments WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private Department mapRow(ResultSet rs) throws SQLException {
        Department d = new Department();
        d.setId(rs.getInt("id"));
        d.setName(rs.getString("name"));
        d.setCode(rs.getString("code"));
        d.setDescription(rs.getString("description"));
        int mgrId = rs.getInt("manager_user_id");
        d.setManagerUserId(rs.wasNull() ? null : mgrId);
        d.setManagerName(rs.getString("manager_name"));
        d.setUserCount(rs.getInt("user_count"));
        d.setAssetCount(rs.getInt("asset_count"));
        d.setTicketCount(rs.getInt("ticket_count"));
        d.setCreatedAt(rs.getTimestamp("created_at"));
        return d;
    }
}
