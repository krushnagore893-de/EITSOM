package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.EmployeeDAO;
import com.eitsom.dao.SystemSettingDAO;
import com.eitsom.dao.UserDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.User;
import com.eitsom.util.JsonUtil;
import com.eitsom.util.PasswordUtil;
import com.eitsom.util.ResponseUtil;
import com.eitsom.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

@WebServlet(name = "AuthServlet", urlPatterns = "/api/auth/*")
public class AuthServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final EmployeeDAO employeeDAO = new EmployeeDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        if ("/config".equals(path)) {
            Map<String, String> cfg = settingsDAO.getValuesMap();
            int minPwdLen = 8;
            try {
                minPwdLen = Math.max(6, Math.min(64,
                        Integer.parseInt(cfg.getOrDefault("security.min_password_length", "8"))));
            } catch (NumberFormatException ignored) {
            }
            ResponseUtil.sendOk(resp, JsonUtil.mapOf(
                    "orgName", cfg.getOrDefault("org.name", "EITSOM Enterprise"),
                    "portalTitle", cfg.getOrDefault("org.portal_title", "Enterprise IT Service & Operations Management"),
                    "allowSelfRegistration", !"false".equalsIgnoreCase(cfg.getOrDefault("security.allow_self_registration", "true")),
                    "minPasswordLength", minPwdLen,
                    "defaultPriority", cfg.getOrDefault("sla.default_priority", "MEDIUM"),
                    "requireAssetOnTicket", "true".equalsIgnoreCase(cfg.getOrDefault("ticket.require_asset", "false"))
            ));
            return;
        }
        if ("/me".equals(path)) {
            HttpSession session = req.getSession(false);
            User user = session == null ? null : (User) session.getAttribute(AuthFilter.SESSION_USER_KEY);
            if (user == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Not authenticated");
                return;
            }
            try {
                User fresh = userDAO.findById(user.getId());
                if (fresh == null || !fresh.isActive()) {
                    session.invalidate();
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Account is inactive");
                    return;
                }
                session.setAttribute(AuthFilter.SESSION_USER_KEY, fresh);
                ResponseUtil.sendOk(resp, fresh.toSafeMap());
            } catch (SQLException e) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                        "Database error while verifying session");
            }
            return;
        }
        ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        if (path == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
            return;
        }
        switch (path) {
            case "/login" -> handleLogin(req, resp);
            case "/register" -> handleRegister(req, resp);
            case "/logout" -> handleLogout(req, resp);
            default -> ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
        }
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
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
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Email address is required");
            return;
        }
        if (!ValidationUtil.isValidEmail(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Please enter a valid email address (e.g., name@example.com)");
            return;
        }
        if (ValidationUtil.isBlank(password)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Password is required");
            return;
        }

        try {
            User user = userDAO.findByEmail(email);
            if (user == null || !PasswordUtil.verifyPassword(password, user.getPasswordHash())) {
                auditDAO.log(null, email, "LOGIN_FAILED", "AUTH", email,
                        "Invalid email or password", ResponseUtil.getClientIp(req));
                ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED,
                        "Invalid email or password");
                return;
            }
            if (!user.isActive()) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                        "This account has been deactivated. Contact your IT administrator.");
                return;
            }

            // Prevent session fixation
            HttpSession oldSession = req.getSession(false);
            if (oldSession != null) {
                oldSession.invalidate();
            }
            HttpSession session = req.getSession(true);
            int timeoutMin = settingsDAO.getInt("security.session_timeout_min", 60, 5, 1440);
            session.setMaxInactiveInterval(timeoutMin * 60);
            session.setAttribute(AuthFilter.SESSION_USER_KEY, user);

            userDAO.updateLastLogin(user.getId());
            auditDAO.log(user.getId(), user.getEmail(), "LOGIN_SUCCESS", "AUTH",
                    String.valueOf(user.getId()), "User signed in", ResponseUtil.getClientIp(req));

            ResponseUtil.sendOk(resp, user.toSafeMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database unavailable. Ensure MySQL is running and eitsom_db is initialized.");
        }
    }

    private void handleRegister(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if (!settingsDAO.getBoolean("security.allow_self_registration", true)) {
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

        int minPwdLen = settingsDAO.getInt("security.min_password_length", 8, 6, 64);
        if (ValidationUtil.isBlank(fullName) || fullName.length() < 2) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Full name must be at least 2 characters");
            return;
        }
        if (ValidationUtil.isBlank(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Email address is required");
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

        try {
            if (userDAO.findByEmail(email) != null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "An account with this email already exists");
                return;
            }

            User user = new User();
            user.setFullName(fullName);
            user.setEmail(email);
            user.setPasswordHash(PasswordUtil.hashPassword(password));
            user.setRole("EMPLOYEE"); // Self-registration always receives least privilege
            user.setJobTitle(jobTitle != null ? jobTitle : "Employee");
            user.setPhone(phone);
            user.setActive(true);

            User created = userDAO.create(user);
            try {
                employeeDAO.ensureEmployeeProfile(
                        created.getId(), created.getDepartmentId(),
                        created.getJobTitle(), created.getPhone());
            } catch (SQLException ignored) {
                // Safe if upgrade_v2.sql not yet run
            }
            HttpSession session = req.getSession(true);
            int timeoutMin = settingsDAO.getInt("security.session_timeout_min", 60, 5, 1440);
            session.setMaxInactiveInterval(timeoutMin * 60);
            session.setAttribute(AuthFilter.SESSION_USER_KEY, created);

            auditDAO.log(created.getId(), created.getEmail(), "USER_REGISTER", "USER",
                    String.valueOf(created.getId()), "Self-service account created",
                    ResponseUtil.getClientIp(req));

            ResponseUtil.sendCreated(resp, created.toSafeMap(), "Account created successfully");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database error while creating account");
        }
    }

    private void handleLogout(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            User user = (User) session.getAttribute(AuthFilter.SESSION_USER_KEY);
            if (user != null) {
                auditDAO.log(user.getId(), user.getEmail(), "LOGOUT", "AUTH",
                        String.valueOf(user.getId()), "User signed out",
                        ResponseUtil.getClientIp(req));
            }
            session.invalidate();
        }
        ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Signed out successfully");
    }
}
