package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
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
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

@WebServlet(name = "UserServlet", urlPatterns = "/api/users/*")
public class UserServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        try {
            // Allow staff to list assignable agents for dropdowns
            if ("/agents".equals(pathInfo)) {
                if (!AuthFilter.isStaff(currentUser)) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                    return;
                }
                List<User> agents = userDAO.findAgentsAndAdmins();
                ResponseUtil.sendOk(resp, agents.stream().map(User::toSafeMap).toList());
                return;
            }

            if (!AuthFilter.isStaff(currentUser)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN, "Access denied");
                return;
            }

            if (pathInfo == null || pathInfo.equals("/")) {
                List<User> users = userDAO.findAll(req.getParameter("search"), req.getParameter("role"));
                ResponseUtil.sendOk(resp, users.stream().map(User::toSafeMap).toList());
                return;
            }

            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid user ID");
                return;
            }
            User found = userDAO.findById(id);
            if (found == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "User not found");
                return;
            }
            ResponseUtil.sendOk(resp, found.toSafeMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load users");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can create users");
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
        String role = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "role"),
                ValidationUtil.ROLES, "EMPLOYEE");

        if (ValidationUtil.isBlank(fullName) || !ValidationUtil.isValidEmail(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Full name and a valid email address (e.g., name@example.com) are required");
            return;
        }
        int minPwdLen = settingsDAO.getInt("security.min_password_length", 8, 6, 64);
        if (password == null || password.length() < minPwdLen) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Password must be at least " + minPwdLen + " characters");
            return;
        }
        if (role == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid role");
            return;
        }

        User u = new User();
        u.setFullName(fullName);
        u.setEmail(email);
        u.setPasswordHash(PasswordUtil.hashPassword(password));
        u.setRole(role);
        u.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
        u.setJobTitle(ValidationUtil.blankToNull(JsonUtil.getString(body, "jobTitle")));
        u.setPhone(ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")));
        Boolean active = JsonUtil.getBoolean(body, "active");
        u.setActive(active == null || active);

        try {
            User created = userDAO.create(u);
            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "USER_CREATED", "USER",
                    String.valueOf(created.getId()),
                    "Created user " + created.getEmail() + " (" + created.getRole() + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toSafeMap(), "User created successfully");
        } catch (SQLException e) {
            getServletContext().log("UserServlet POST error: " + e.getMessage(), e);
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT, "Email already registered");
                return;
            }
            if (e.getErrorCode() == 1265
                    || (e.getMessage() != null && e.getMessage().contains("Data truncated for column 'role'"))) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Role TECHNICIAN requires running database/upgrade_technicians.sql first.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to create user");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can update users");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid user ID");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        try {
            User existing = userDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "User not found");
                return;
            }

            String fullName = JsonUtil.getString(body, "fullName");
            if (!ValidationUtil.isBlank(fullName)) existing.setFullName(fullName);

            String email = ValidationUtil.sanitizeEmail(JsonUtil.getString(body, "email"));
            if (!ValidationUtil.isBlank(email)) {
                if (!ValidationUtil.isValidEmail(email)) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                            "Please enter a valid email address (e.g., name@example.com)");
                    return;
                }
                existing.setEmail(email);
            }

            String role = JsonUtil.getString(body, "role");
            if (!ValidationUtil.isBlank(role)) {
                String candidate = ValidationUtil.cleanWhitespace(role).toUpperCase();
                // Preserve existing legacy AGENT role on edits without exposing it to new registrations
                boolean isPreservedAgent = "AGENT".equals(candidate) && "AGENT".equalsIgnoreCase(existing.getRole());
                String norm = isPreservedAgent ? "AGENT"
                        : ValidationUtil.normalizeEnum(candidate, ValidationUtil.ROLES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid role");
                    return;
                }
                existing.setRole(norm);
            }

            if (body.containsKey("departmentId")) {
                existing.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
            }
            if (body.containsKey("jobTitle")) {
                existing.setJobTitle(ValidationUtil.blankToNull(JsonUtil.getString(body, "jobTitle")));
            }
            if (body.containsKey("phone")) {
                existing.setPhone(ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")));
            }
            if (body.containsKey("active")) {
                Boolean active = JsonUtil.getBoolean(body, "active");
                if (active != null) {
                    if (existing.getId() == currentUser.getId() && !active) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                                "You cannot deactivate your own account");
                        return;
                    }
                    existing.setActive(active);
                }
            }

            // Validate password BEFORE updating the user record to avoid partial updates
            String newPassword = JsonUtil.getStringRaw(body, "password");
            int minPwdLen = settingsDAO.getInt("security.min_password_length", 8, 6, 64);
            if (newPassword != null && !newPassword.isEmpty() && newPassword.length() < minPwdLen) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "New password must be at least " + minPwdLen + " characters");
                return;
            }

            User updated = userDAO.update(existing);

            if (newPassword != null && !newPassword.isEmpty()) {
                userDAO.updatePassword(id, PasswordUtil.hashPassword(newPassword));
            }

            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "USER_UPDATED", "USER",
                    String.valueOf(updated.getId()),
                    "Updated user " + updated.getEmail() + " (role=" + updated.getRole()
                            + ", active=" + updated.isActive() + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toSafeMap());
        } catch (SQLException e) {
            getServletContext().log("UserServlet PUT error: " + e.getMessage(), e);
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT, "Email already in use");
                return;
            }
            if (e.getErrorCode() == 1265
                    || (e.getMessage() != null && e.getMessage().contains("Data truncated for column 'role'"))) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Role TECHNICIAN requires running database/upgrade_technicians.sql first.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update user");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete users");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid user ID");
            return;
        }
        if (id == currentUser.getId()) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "You cannot delete your own account");
            return;
        }
        try {
            User existing = userDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "User not found");
                return;
            }
            userDAO.delete(id);
            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "USER_DELETED", "USER",
                    String.valueOf(id), "Deleted user " + existing.getEmail(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "User deleted");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1451) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Cannot delete user with existing tickets/comments. Deactivate the account instead.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete user");
        }
    }
}
