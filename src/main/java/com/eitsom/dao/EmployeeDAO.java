package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.Employee;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class EmployeeDAO {

    private static final String SELECT_BASE = """
            SELECT e.id, e.user_id, e.employee_code, u.full_name, u.email, u.role,
                   e.department_id, d.name AS department_name, e.designation, e.phone,
                   e.office_location, e.hire_date, e.employment_status, u.is_active AS user_active,
                   (SELECT COUNT(*) FROM assets a WHERE a.assigned_to = u.id) AS assigned_asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.requester_id = u.id) AS ticket_count,
                   e.created_at, e.updated_at
            FROM employees e
            JOIN users u ON e.user_id = u.id
            LEFT JOIN departments d ON e.department_id = d.id
            """;

    // Fallback projection directly from users when v2 'employees' table has not been migrated yet
    private static final String SELECT_BASE_LEGACY = """
            SELECT u.id AS id, u.id AS user_id, CONCAT('EMP-', LPAD(u.id, 4, '0')) AS employee_code,
                   u.full_name, u.email, u.role,
                   u.department_id, d.name AS department_name, u.job_title AS designation, u.phone,
                   NULL AS office_location, DATE(u.created_at) AS hire_date,
                   IF(u.is_active = 1, 'ACTIVE', 'TERMINATED') AS employment_status,
                   u.is_active AS user_active,
                   (SELECT COUNT(*) FROM assets a WHERE a.assigned_to = u.id) AS assigned_asset_count,
                   (SELECT COUNT(*) FROM tickets t WHERE t.requester_id = u.id) AS ticket_count,
                   u.created_at, u.updated_at
            FROM users u
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    public List<Employee> findAll(String search, Integer departmentId, String status) throws SQLException {
        try {
            return queryFindAll(false, search, departmentId, status);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return queryFindAll(true, search, departmentId, status);
            }
            throw e;
        }
    }

    private List<Employee> queryFindAll(boolean legacy, String search, Integer departmentId, String status)
            throws SQLException {
        StringBuilder sql = new StringBuilder(legacy ? SELECT_BASE_LEGACY : SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (search != null && !search.trim().isEmpty()) {
            if (legacy) {
                sql.append(" AND (LOWER(CONCAT('EMP-', LPAD(u.id, 4, '0'))) LIKE ? OR LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(u.job_title,'')) LIKE ? OR LOWER(COALESCE(d.name,'')) LIKE ?) ");
            } else {
                sql.append(" AND (LOWER(e.employee_code) LIKE ? OR LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(e.designation,'')) LIKE ? OR LOWER(COALESCE(d.name,'')) LIKE ?) ");
            }
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 5; i++) params.add(like);
        }
        if (departmentId != null) {
            sql.append(legacy ? " AND u.department_id = ? " : " AND e.department_id = ? ");
            params.add(departmentId);
        }
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            String upper = status.trim().toUpperCase();
            if (legacy) {
                if ("ACTIVE".equals(upper)) {
                    sql.append(" AND u.is_active = 1 ");
                } else if ("TERMINATED".equals(upper)) {
                    sql.append(" AND u.is_active = 0 ");
                } else {
                    return new ArrayList<>();
                }
            } else {
                sql.append(" AND e.employment_status = ? ");
                params.add(upper);
            }
        }
        sql.append(" ORDER BY u.full_name ASC ");

        List<Employee> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRow(rs));
            }
        }
        return list;
    }

    public Employee findById(int id) throws SQLException {
        try {
            return queryOne(SELECT_BASE + " WHERE e.id = ?", id);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return queryOne(SELECT_BASE_LEGACY + " WHERE u.id = ?", id);
            }
            throw e;
        }
    }

    public Employee findByUserId(int userId) throws SQLException {
        try {
            return queryOne(SELECT_BASE + " WHERE e.user_id = ?", userId);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return queryOne(SELECT_BASE_LEGACY + " WHERE u.id = ?", userId);
            }
            throw e;
        }
    }

    private Employee queryOne(String sql, int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    /**
     * Atomically creates a user account, corresponding employee profile, and
     * (if role == TECHNICIAN) a technician profile in a single JDBC transaction.
     */
    public Employee createWithUser(Employee emp, String passwordHash) throws SQLException {
        String userSql = """
                INSERT INTO users (full_name, email, password_hash, role, department_id, job_title, phone, is_active)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String empSql = """
                INSERT INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String techSql = """
                INSERT INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets)
                VALUES (?, ?, 'GENERAL', 'L2', 'AVAILABLE', 15)
                """;

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int userId;
                try (PreparedStatement ps = conn.prepareStatement(userSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, emp.getFullName());
                    ps.setString(2, emp.getEmail().toLowerCase());
                    ps.setString(3, passwordHash);
                    ps.setString(4, emp.getRole());
                    if (emp.getDepartmentId() != null) ps.setInt(5, emp.getDepartmentId());
                    else ps.setNull(5, Types.INTEGER);
                    ps.setString(6, emp.getDesignation());
                    ps.setString(7, emp.getPhone());
                    ps.setBoolean(8, !"TERMINATED".equals(emp.getEmploymentStatus()));
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            conn.rollback();
                            return null;
                        }
                        userId = keys.getInt(1);
                    }
                }

                String code = (emp.getEmployeeCode() == null || emp.getEmployeeCode().isBlank())
                        ? String.format("EMP-%04d", userId)
                        : emp.getEmployeeCode().trim().toUpperCase();

                Integer empId = null;
                try (PreparedStatement ps = conn.prepareStatement(empSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, userId);
                    ps.setString(2, code);
                    if (emp.getDepartmentId() != null) ps.setInt(3, emp.getDepartmentId());
                    else ps.setNull(3, Types.INTEGER);
                    ps.setString(4, emp.getDesignation());
                    ps.setString(5, emp.getPhone());
                    ps.setString(6, emp.getOfficeLocation());
                    if (emp.getHireDate() != null) ps.setDate(7, emp.getHireDate());
                    else ps.setNull(7, Types.DATE);
                    ps.setString(8, emp.getEmploymentStatus());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            conn.rollback();
                            return null;
                        }
                        empId = keys.getInt(1);
                    }
                } catch (SQLException e) {
                    if (e.getErrorCode() != 1146) {
                        throw e;
                    }
                    // v1 schema: keep user row cleanly in users without failing
                }

                if (empId != null && "TECHNICIAN".equals(emp.getRole())) {
                    try (PreparedStatement ps = conn.prepareStatement(techSql)) {
                        ps.setInt(1, userId);
                        ps.setString(2, "TECH-" + String.format("%04d", userId));
                        ps.executeUpdate();
                    } catch (SQLException e) {
                        if (e.getErrorCode() != 1146) {
                            throw e;
                        }
                    }
                }

                conn.commit();
                return empId != null ? findById(empId) : findByUserId(userId);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    /**
     * Atomically updates both employees and users tables so profile data stays in sync.
     */
    public Employee update(Employee emp) throws SQLException {
        String empSql = """
                UPDATE employees
                SET employee_code = ?, department_id = ?, designation = ?, phone = ?,
                    office_location = ?, hire_date = ?, employment_status = ?
                WHERE id = ?
                """;
        String userSql = """
                UPDATE users
                SET full_name = ?, email = ?, role = ?, department_id = ?,
                    job_title = ?, phone = ?, is_active = ?
                WHERE id = ?
                """;
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                boolean hasEmployeesTable = true;
                try (PreparedStatement ps = conn.prepareStatement(empSql)) {
                    ps.setString(1, emp.getEmployeeCode().toUpperCase());
                    if (emp.getDepartmentId() != null) ps.setInt(2, emp.getDepartmentId());
                    else ps.setNull(2, Types.INTEGER);
                    ps.setString(3, emp.getDesignation());
                    ps.setString(4, emp.getPhone());
                    ps.setString(5, emp.getOfficeLocation());
                    if (emp.getHireDate() != null) ps.setDate(6, emp.getHireDate());
                    else ps.setNull(6, Types.DATE);
                    ps.setString(7, emp.getEmploymentStatus());
                    ps.setInt(8, emp.getId());
                    ps.executeUpdate();
                } catch (SQLException e) {
                    if (e.getErrorCode() == 1146) {
                        hasEmployeesTable = false;
                    } else {
                        throw e;
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(userSql)) {
                    ps.setString(1, emp.getFullName());
                    ps.setString(2, emp.getEmail().toLowerCase());
                    ps.setString(3, emp.getRole());
                    if (emp.getDepartmentId() != null) ps.setInt(4, emp.getDepartmentId());
                    else ps.setNull(4, Types.INTEGER);
                    ps.setString(5, emp.getDesignation());
                    ps.setString(6, emp.getPhone());
                    ps.setBoolean(7, emp.isUserActive() && !"TERMINATED".equals(emp.getEmploymentStatus()));
                    ps.setInt(8, emp.getUserId());
                    ps.executeUpdate();
                }

                if (hasEmployeesTable && "TECHNICIAN".equals(emp.getRole())) {
                    try (PreparedStatement ps = conn.prepareStatement(
                            "INSERT IGNORE INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets) VALUES (?, ?, 'GENERAL', 'L2', 'AVAILABLE', 15)")) {
                        ps.setInt(1, emp.getUserId());
                        ps.setString(2, "TECH-" + String.format("%04d", emp.getUserId()));
                        ps.executeUpdate();
                    } catch (SQLException e) {
                        if (e.getErrorCode() != 1146) {
                            throw e;
                        }
                    }
                }

                conn.commit();
                return hasEmployeesTable ? findById(emp.getId()) : findByUserId(emp.getUserId());
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public boolean ensureEmployeeProfile(int userId, Integer deptId, String designation, String phone)
            throws SQLException {
        String sql = """
                INSERT IGNORE INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status)
                VALUES (?, ?, ?, ?, ?, 'HQ - Main Campus', CURDATE(), 'ACTIVE')
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, String.format("EMP-%04d", userId));
            if (deptId != null) ps.setInt(3, deptId);
            else ps.setNull(3, Types.INTEGER);
            ps.setString(4, designation);
            ps.setString(5, phone);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean delete(int id) throws SQLException {
        Employee existing = findById(id);
        if (existing == null) return false;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setInt(1, existing.getUserId());
            return ps.executeUpdate() > 0;
        }
    }

    private Employee mapRow(ResultSet rs) throws SQLException {
        Employee e = new Employee();
        e.setId(rs.getInt("id"));
        e.setUserId(rs.getInt("user_id"));
        e.setEmployeeCode(rs.getString("employee_code"));
        e.setFullName(rs.getString("full_name"));
        e.setEmail(rs.getString("email"));
        e.setRole(rs.getString("role"));
        int deptId = rs.getInt("department_id");
        e.setDepartmentId(rs.wasNull() ? null : deptId);
        e.setDepartmentName(rs.getString("department_name"));
        e.setDesignation(rs.getString("designation"));
        e.setPhone(rs.getString("phone"));
        e.setOfficeLocation(rs.getString("office_location"));
        e.setHireDate(rs.getDate("hire_date"));
        e.setEmploymentStatus(rs.getString("employment_status"));
        e.setUserActive(rs.getBoolean("user_active"));
        e.setAssignedAssetCount(rs.getInt("assigned_asset_count"));
        e.setTicketCount(rs.getInt("ticket_count"));
        e.setCreatedAt(rs.getTimestamp("created_at"));
        e.setUpdatedAt(rs.getTimestamp("updated_at"));
        return e;
    }
}
