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
import java.util.Map;

@WebServlet(name = "LoginServlet", urlPatterns = "/api/auth/login")
public class LoginServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        String email = ValidationUtil.sanitizeEmail(JsonUtil.getString(body, "email"));
        String password = JsonUtil.getStringRaw(body, "password");

        if (ValidationUtil.isBlank(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Email address is required");
            return;
        }
        if (!ValidationUtil.isValidEmail(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Please enter a valid email address (e.g., name@example.com)");
            return;
        }
        if (ValidationUtil.isBlank(password)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Password is required");
            return;
        }

        String sql = """
                SELECT u.id, u.full_name, u.email, u.password_hash, u.role,
                       u.department_id, d.name AS department_name,
                       u.job_title, u.phone, u.is_active, u.last_login_at, u.created_at
                FROM users u
                LEFT JOIN departments d ON u.department_id = d.id
                WHERE LOWER(u.email) = LOWER(?)
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, email);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next() || !PasswordUtil.verifyPassword(password, rs.getString("password_hash"))) {
                    DBConnection.logAudit(null, email, "LOGIN_FAILED", "AUTH", email,
                            "Invalid email or password", ResponseUtil.getClientIp(req));
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED,
                            "Invalid email or password");
                    return;
                }
                if (!rs.getBoolean("is_active")) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                            "This account has been deactivated. Contact your IT administrator.");
                    return;
                }

                Map<String, Object> safeUser = DBConnection.mapSafeUser(rs);
                int userId = AuthFilter.getUserId(safeUser);

                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE users SET last_login_at = CURRENT_TIMESTAMP WHERE id = ?")) {
                    upd.setInt(1, userId);
                    upd.executeUpdate();
                }

                HttpSession oldSession = req.getSession(false);
                if (oldSession != null) {
                    oldSession.invalidate();
                }
                HttpSession session = req.getSession(true);
                int timeoutMin = DBConnection.getSettingInt("security.session_timeout_min", 60, 5, 1440);
                session.setMaxInactiveInterval(timeoutMin * 60);
                session.setAttribute(AuthFilter.SESSION_USER_KEY, safeUser);

                DBConnection.logAudit(userId, email, "LOGIN_SUCCESS", "AUTH",
                        String.valueOf(userId), "User signed in", ResponseUtil.getClientIp(req));
                ResponseUtil.sendOk(resp, safeUser);
            }
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database unavailable. Ensure MySQL is running and eitsom_db is initialized.");
        }
    }
}
