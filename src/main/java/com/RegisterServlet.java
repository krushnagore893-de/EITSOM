package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

@WebServlet(name = "RegisterServlet", urlPatterns = "/api/auth/register")
public class RegisterServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!DBConnection.getSettingBool("security.allow_self_registration", true)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Self-registration is currently disabled by your administrator.");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        String fullName = ValidationUtil.cleanWhitespace(JsonUtil.getString(body, "fullName"));
        String email = ValidationUtil.sanitizeEmail(JsonUtil.getString(body, "email"));
        String password = JsonUtil.getStringRaw(body, "password");
        String jobTitle = ValidationUtil.blankToNull(JsonUtil.getString(body, "jobTitle"));
        String phone = ValidationUtil.blankToNull(JsonUtil.getString(body, "phone"));

        int minPwdLen = DBConnection.getSettingInt("security.min_password_length", 8, 6, 64);
        if (ValidationUtil.isBlank(fullName) || fullName.length() < 2) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Full name must be at least 2 characters");
            return;
        }
        if (ValidationUtil.isBlank(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Email address is required");
            return;
        }
        if (!ValidationUtil.isValidEmail(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Please enter a valid email address (e.g., name@example.com)");
            return;
        }
        if (password == null || password.length() < minPwdLen) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Password must be at least " + minPwdLen + " characters long");
            return;
        }

        try (Connection conn = DBConnection.getConnection()) {
            try (PreparedStatement check = conn.prepareStatement(
                    "SELECT id FROM users WHERE LOWER(email) = LOWER(?)")) {
                check.setString(1, email);
                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next()) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                                "An account with this email already exists");
                        return;
                    }
                }
            }

            int userId;
            String insertUser = """
                    INSERT INTO users (full_name, email, password_hash, role, job_title, phone, is_active)
                    VALUES (?, ?, ?, 'EMPLOYEE', ?, ?, 1)
                    """;
            try (PreparedStatement ps = conn.prepareStatement(insertUser, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, fullName);
                ps.setString(2, email);
                ps.setString(3, PasswordUtil.hashPassword(password));
                ps.setString(4, jobTitle != null ? jobTitle : "Employee");
                ps.setString(5, phone);
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                                "Failed to create account");
                        return;
                    }
                    userId = keys.getInt(1);
                }
            }

            // Ensure employee directory profile exists when v2 employees table is available
            try (PreparedStatement emp = conn.prepareStatement("""
                    INSERT IGNORE INTO employees (user_id, employee_code, designation, phone, office_location, hire_date, employment_status)
                    VALUES (?, ?, ?, ?, 'HQ - Main Campus', CURDATE(), 'ACTIVE')
                    """)) {
                emp.setInt(1, userId);
                emp.setString(2, String.format("EMP-%04d", userId));
                emp.setString(3, jobTitle != null ? jobTitle : "Employee");
                emp.setString(4, phone);
                emp.executeUpdate();
            } catch (SQLException ignored) {
            }

            Map<String, Object> created = DBConnection.findSafeUserById(userId);
            HttpSession session = req.getSession(true);
            int timeoutMin = DBConnection.getSettingInt("security.session_timeout_min", 60, 5, 1440);
            session.setMaxInactiveInterval(timeoutMin * 60);
            session.setAttribute(AuthFilter.SESSION_USER_KEY, created);

            DBConnection.logAudit(userId, email, "USER_REGISTER", "USER",
                    String.valueOf(userId), "Self-service account created", ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created, "Account created successfully");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database error while creating account");
        }
    }
}
