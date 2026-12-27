package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.Technician;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class TechnicianDAO {

    private static final String SELECT_BASE = """
            SELECT tech.id, tech.user_id, tech.employee_code, u.full_name, u.email, u.phone,
                   u.department_id, d.name AS department_name,
                   tech.specialization, tech.skill_level, tech.availability,
                   tech.max_active_tickets, u.is_active AS user_active,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status = 'OPEN') AS open_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('IN_PROGRESS','PENDING')) AS in_progress_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('RESOLVED','CLOSED')) AS resolved_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id) AS total_assigned,
                   tech.created_at, tech.updated_at
            FROM technicians tech
            JOIN users u ON tech.user_id = u.id
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    // Safe read-only fallback when v1 database has not yet executed database/upgrade_technicians.sql
    private static final String SELECT_BASE_LEGACY = """
            SELECT u.id AS id, u.id AS user_id, CONCAT('TECH-', LPAD(u.id, 4, '0')) AS employee_code,
                   u.full_name, u.email, u.phone,
                   u.department_id, d.name AS department_name,
                   CASE
                       WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%security%' OR LOWER(COALESCE(u.job_title, '')) LIKE '%iam%' THEN 'SECURITY'
                       WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%network%' THEN 'NETWORK'
                       WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%cloud%' THEN 'CLOUD'
                       WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%software%' OR LOWER(COALESCE(u.job_title, '')) LIKE '%dev%' THEN 'SOFTWARE'
                       WHEN LOWER(COALESCE(u.job_title, '')) LIKE '%system%' OR LOWER(COALESCE(u.job_title, '')) LIKE '%hardware%' THEN 'HARDWARE'
                       ELSE 'GENERAL'
                   END AS specialization,
                   'L2' AS skill_level,
                   IF(u.is_active = 1, 'AVAILABLE', 'OFFLINE') AS availability,
                   15 AS max_active_tickets,
                   u.is_active AS user_active,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status = 'OPEN') AS open_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('IN_PROGRESS','PENDING')) AS in_progress_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('RESOLVED','CLOSED')) AS resolved_tickets,
                   (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id) AS total_assigned,
                   u.created_at, u.updated_at
            FROM users u
            LEFT JOIN departments d ON u.department_id = d.id
            """;

    private static final String ACTIVE_LOAD_ORDER =
            " ORDER BY (SELECT COUNT(*) FROM tickets t WHERE t.assignee_id = u.id AND t.status IN ('OPEN','IN_PROGRESS','PENDING')) ASC, u.full_name ASC ";

    public List<Technician> findAll(String search, String specialization, String availability)
            throws SQLException {
        try {
            return queryFindAll(false, search, specialization, availability);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return queryFindAll(true, search, specialization, availability);
            }
            throw e;
        }
    }

    private List<Technician> queryFindAll(boolean legacy, String search, String specialization, String availability)
            throws SQLException {
        StringBuilder sql = new StringBuilder(legacy ? SELECT_BASE_LEGACY : SELECT_BASE);
        sql.append(legacy ? " WHERE u.role IN ('TECHNICIAN','AGENT') " : " WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (search != null && !search.trim().isEmpty()) {
            if (legacy) {
                sql.append(" AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(CONCAT('TECH-', LPAD(u.id, 4, '0'))) LIKE ?) ");
            } else {
                sql.append(" AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(tech.employee_code,'')) LIKE ?) ");
            }
            String like = "%" + search.trim().toLowerCase() + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (!legacy && specialization != null && !specialization.isBlank() && !specialization.equalsIgnoreCase("ALL")) {
            sql.append(" AND tech.specialization = ? ");
            params.add(specialization.trim().toUpperCase());
        }
        if (!legacy && availability != null && !availability.isBlank() && !availability.equalsIgnoreCase("ALL")) {
            sql.append(" AND tech.availability = ? ");
            params.add(availability.trim().toUpperCase());
        }
        sql.append(ACTIVE_LOAD_ORDER);

        List<Technician> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Technician t = mapRow(rs);
                    if (legacy) {
                        if (specialization != null && !specialization.isBlank()
                                && !"ALL".equalsIgnoreCase(specialization)
                                && !specialization.trim().equalsIgnoreCase(t.getSpecialization())) {
                            continue;
                        }
                        if (availability != null && !availability.isBlank()
                                && !"ALL".equalsIgnoreCase(availability)
                                && !availability.trim().equalsIgnoreCase(t.getAvailability())) {
                            continue;
                        }
                    }
                    list.add(t);
                }
            }
        }
        return list;
    }

    public Technician findById(int id) throws SQLException {
        try {
            return queryOne(SELECT_BASE + " WHERE tech.id = ?", id);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return queryOne(SELECT_BASE_LEGACY + " WHERE u.id = ? AND u.role IN ('TECHNICIAN','AGENT')", id);
            }
            throw e;
        }
    }

    public Technician findByUserId(int userId) throws SQLException {
        try {
            return queryOne(SELECT_BASE + " WHERE tech.user_id = ?", userId);
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                return queryOne(SELECT_BASE_LEGACY + " WHERE u.id = ? AND u.role IN ('TECHNICIAN','AGENT')", userId);
            }
            throw e;
        }
    }

    private Technician queryOne(String sql, int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Technician createWithUser(Technician tech, String passwordHash) throws SQLException {
        String userSql = """
                INSERT INTO users (full_name, email, password_hash, role, department_id, job_title, phone, is_active)
                VALUES (?, ?, ?, 'TECHNICIAN', ?, ?, ?, 1)
                """;
        String empSql = """
                INSERT IGNORE INTO employees (user_id, employee_code, department_id, designation, phone, office_location, hire_date, employment_status)
                VALUES (?, ?, ?, ?, ?, 'HQ - IT Support Center', CURDATE(), 'ACTIVE')
                """;
        String techSql = """
                INSERT INTO technicians (user_id, employee_code, specialization, skill_level, availability, max_active_tickets)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int userId;
                try (PreparedStatement ps = conn.prepareStatement(userSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, tech.getFullName());
                    ps.setString(2, tech.getEmail().toLowerCase());
                    ps.setString(3, passwordHash);
                    if (tech.getDepartmentId() != null) ps.setInt(4, tech.getDepartmentId());
                    else ps.setNull(4, Types.INTEGER);
                    ps.setString(5, tech.getSkillLevel() + " " + tech.getSpecialization() + " Technician");
                    ps.setString(6, tech.getPhone());
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            conn.rollback();
                            return null;
                        }
                        userId = keys.getInt(1);
                    }
                }

                // Sync employees profile if v2 employees table exists; do not roll back if missing
                try (PreparedStatement ps = conn.prepareStatement(empSql)) {
                    ps.setInt(1, userId);
                    ps.setString(2, String.format("EMP-%04d", userId));
                    if (tech.getDepartmentId() != null) ps.setInt(3, tech.getDepartmentId());
                    else ps.setNull(3, Types.INTEGER);
                    ps.setString(4, tech.getSkillLevel() + " " + tech.getSpecialization() + " Technician");
                    ps.setString(5, tech.getPhone());
                    ps.executeUpdate();
                } catch (SQLException e) {
                    if (e.getErrorCode() != 1146) {
                        throw e;
                    }
                }

                String code = (tech.getEmployeeCode() == null || tech.getEmployeeCode().isBlank())
                        ? String.format("TECH-%04d", userId)
                        : tech.getEmployeeCode().trim().toUpperCase();

                int techId;
                try (PreparedStatement ps = conn.prepareStatement(techSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, userId);
                    ps.setString(2, code);
                    ps.setString(3, tech.getSpecialization());
                    ps.setString(4, tech.getSkillLevel());
                    ps.setString(5, tech.getAvailability());
                    ps.setInt(6, tech.getMaxActiveTickets() > 0 ? tech.getMaxActiveTickets() : 15);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) {
                            conn.rollback();
                            return null;
                        }
                        techId = keys.getInt(1);
                    }
                }

                conn.commit();
                return findById(techId);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public Technician update(Technician tech) throws SQLException {
        String techSql = """
                UPDATE technicians
                SET specialization = ?, skill_level = ?, availability = ?, max_active_tickets = ?
                WHERE id = ?
                """;
        String userSql = """
                UPDATE users
                SET full_name = ?, phone = ?, department_id = ?, is_active = ?
                WHERE id = ?
                """;
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(techSql)) {
                    ps.setString(1, tech.getSpecialization());
                    ps.setString(2, tech.getSkillLevel());
                    ps.setString(3, tech.getAvailability());
                    ps.setInt(4, tech.getMaxActiveTickets() > 0 ? tech.getMaxActiveTickets() : 15);
                    ps.setInt(5, tech.getId());
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(userSql)) {
                    ps.setString(1, tech.getFullName());
                    ps.setString(2, tech.getPhone());
                    if (tech.getDepartmentId() != null) ps.setInt(3, tech.getDepartmentId());
                    else ps.setNull(3, Types.INTEGER);
                    ps.setBoolean(4, tech.isUserActive());
                    ps.setInt(5, tech.getUserId());
                    ps.executeUpdate();
                }
                conn.commit();
                return findById(tech.getId());
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM technicians WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private Technician mapRow(ResultSet rs) throws SQLException {
        Technician t = new Technician();
        t.setId(rs.getInt("id"));
        t.setUserId(rs.getInt("user_id"));
        t.setEmployeeCode(rs.getString("employee_code"));
        t.setFullName(rs.getString("full_name"));
        t.setEmail(rs.getString("email"));
        t.setPhone(rs.getString("phone"));
        int deptId = rs.getInt("department_id");
        t.setDepartmentId(rs.wasNull() ? null : deptId);
        t.setDepartmentName(rs.getString("department_name"));
        t.setSpecialization(rs.getString("specialization"));
        t.setSkillLevel(rs.getString("skill_level"));
        t.setAvailability(rs.getString("availability"));
        t.setMaxActiveTickets(rs.getInt("max_active_tickets"));
        t.setUserActive(rs.getBoolean("user_active"));
        t.setOpenTickets(rs.getInt("open_tickets"));
        t.setInProgressTickets(rs.getInt("in_progress_tickets"));
        t.setResolvedTickets(rs.getInt("resolved_tickets"));
        t.setTotalAssignedTickets(rs.getInt("total_assigned"));
        t.setCreatedAt(rs.getTimestamp("created_at"));
        t.setUpdatedAt(rs.getTimestamp("updated_at"));
        return t;
    }
}
