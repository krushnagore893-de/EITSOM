
package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.User;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class UserDAO {

    private static final String SELECT_BASE = """
            SELECT u.id, u.full_name, u.email, u.password_hash, u.role,
                   u.department_id, d.name AS department_name,
                   u.job_title, u.phone, u.is_active, u.last_login_at, u.created_at
            FROM users u
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    public User findByEmail(String email) throws SQLException {
        String sql = SELECT_BASE + " WHERE LOWER(u.email) = LOWER(?)";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, email);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public User findById(int id) throws SQLException {
        String sql = SELECT_BASE + " WHERE u.id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public List<User> findAll(String search, String roleFilter)
            throws SQLException {

        StringBuilder sql = new StringBuilder(SELECT_BASE)
                .append(" WHERE 1=1 ");

        List<Object> params = new ArrayList<>();

        if (search != null && !search.trim().isEmpty()) {
            sql.append("""
                     AND (
                         LOWER(u.full_name) LIKE ?
                         OR LOWER(u.email) LIKE ?
                         OR LOWER(COALESCE(u.job_title,'')) LIKE ?
                     )
                    """);

            String like = "%" + search.trim().toLowerCase() + "%";

            params.add(like);
            params.add(like);
            params.add(like);
        }

        if (roleFilter != null
                && !roleFilter.trim().isEmpty()
                && !roleFilter.equalsIgnoreCase("ALL")) {

            sql.append(" AND u.role = ? ");
            params.add(roleFilter.trim().toUpperCase());
        }

        sql.append(" ORDER BY u.full_name ASC ");

        List<User> users = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    users.add(mapRow(rs));
                }
            }
        }

        return users;
    }

    // Fetch active Admins, Agents and Technicians for ticket assignment.
    public List<User> findAgentsAndAdmins() throws SQLException {

        String sql = SELECT_BASE
                + " WHERE u.role IN ('ADMIN','AGENT','TECHNICIAN')"
                + " AND u.is_active = 1"
                + " ORDER BY u.full_name ASC";

        List<User> list = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }

        return list;
    }

    public List<User> findAdmins() throws SQLException {

        String sql = SELECT_BASE
                + " WHERE u.role = 'ADMIN'"
                + " AND u.is_active = 1"
                + " ORDER BY u.id ASC";

        List<User> list = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                list.add(mapRow(rs));
            }
        }

        return list;
    }

    public User updateProfile(
            int userId,
            String fullName,
            String phone,
            String jobTitle) throws SQLException {

        String sql = """
                UPDATE users
                SET full_name = ?, phone = ?, job_title = ?
                WHERE id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, fullName);
            ps.setString(2, phone);
            ps.setString(3, jobTitle);
            ps.setInt(4, userId);

            ps.executeUpdate();
        }

        return findById(userId);
    }

    public User create(User user) throws SQLException {

        String sql = """
                INSERT INTO users
                (full_name, email, password_hash, role,
                 department_id, job_title, phone, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail().toLowerCase());
            ps.setString(3, user.getPasswordHash());
            ps.setString(4, user.getRole());

            if (user.getDepartmentId() != null) {
                ps.setInt(5, user.getDepartmentId());
            } else {
                ps.setNull(5, Types.INTEGER);
            }

            ps.setString(6, user.getJobTitle());
            ps.setString(7, user.getPhone());
            ps.setBoolean(8, user.isActive());

            ps.executeUpdate();

            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return findById(keys.getInt(1));
                }
            }
        }

        return null;
    }

    public User update(User user) throws SQLException {

        String sql = """
                UPDATE users
                SET full_name = ?, email = ?, role = ?,
                    department_id = ?, job_title = ?,
                    phone = ?, is_active = ?
                WHERE id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, user.getFullName());
            ps.setString(2, user.getEmail().toLowerCase());
            ps.setString(3, user.getRole());

            if (user.getDepartmentId() != null) {
                ps.setInt(4, user.getDepartmentId());
            } else {
                ps.setNull(4, Types.INTEGER);
            }

            ps.setString(5, user.getJobTitle());
            ps.setString(6, user.getPhone());
            ps.setBoolean(7, user.isActive());
            ps.setInt(8, user.getId());

            int rows = ps.executeUpdate();

            return rows > 0 ? findById(user.getId()) : null;
        }
    }

    public boolean updatePassword(int userId, String passwordHash)
            throws SQLException {

        String sql = "UPDATE users SET password_hash = ? WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, passwordHash);
            ps.setInt(2, userId);

            return ps.executeUpdate() > 0;
        }
    }

    public void updateLastLogin(int userId) throws SQLException {

        String sql = """
                UPDATE users
                SET last_login_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    public boolean delete(int id) throws SQLException {

        String sql = "DELETE FROM users WHERE id = ?";

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);

            return ps.executeUpdate() > 0;
        }
    }

    private User mapRow(ResultSet rs) throws SQLException {

        User u = new User();

        u.setId(rs.getInt("id"));
        u.setFullName(rs.getString("full_name"));
        u.setEmail(rs.getString("email"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setRole(rs.getString("role"));

        int deptId = rs.getInt("department_id");
        u.setDepartmentId(rs.wasNull() ? null : deptId);

        u.setDepartmentName(rs.getString("department_name"));
        u.setJobTitle(rs.getString("job_title"));
        u.setPhone(rs.getString("phone"));
        u.setActive(rs.getBoolean("is_active"));
        u.setLastLoginAt(rs.getTimestamp("last_login_at"));
        u.setCreatedAt(rs.getTimestamp("created_at"));

        return u;
    }
}
