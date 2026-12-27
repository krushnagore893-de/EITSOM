package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.EmployeeDAO;
import com.eitsom.dao.SystemSettingDAO;
import com.eitsom.dao.UserDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.Employee;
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
import java.util.LinkedHashMap;
import java.util.Map;

@WebServlet(name = "ProfileServlet", urlPatterns = "/api/profile/*")
public class ProfileServlet extends HttpServlet {

    private final UserDAO userDAO = new UserDAO();
    private final EmployeeDAO employeeDAO = new EmployeeDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        try {
            User fresh = userDAO.findById(currentUser.getId());
            if (fresh == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "User not found");
                return;
            }
            Map<String, Object> profile = new LinkedHashMap<>(fresh.toSafeMap());
            try {
                Employee emp = employeeDAO.findByUserId(fresh.getId());
                if (emp != null) {
                    profile.put("employeeCode", emp.getEmployeeCode());
                    profile.put("officeLocation", emp.getOfficeLocation());
                    profile.put("hireDate", emp.getHireDate());
                    profile.put("employmentStatus", emp.getEmploymentStatus());
                    profile.put("assignedAssetCount", emp.getAssignedAssetCount());
                    profile.put("ticketCount", emp.getTicketCount());
                }
            } catch (SQLException ignored) {
                // Gracefully degrade if upgrade_v2.sql hasn't been executed yet
            }
            ResponseUtil.sendOk(resp, profile);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load user profile");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        String fullName = JsonUtil.getString(body, "fullName");
        String phone = ValidationUtil.blankToNull(JsonUtil.getString(body, "phone"));
        String jobTitle = ValidationUtil.blankToNull(JsonUtil.getString(body, "jobTitle"));
        String officeLocation = ValidationUtil.blankToNull(JsonUtil.getString(body, "officeLocation"));

        if (ValidationUtil.isBlank(fullName) || fullName.length() < 2) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Full name is required");
            return;
        }

        try {
            User updated = userDAO.updateProfile(currentUser.getId(), fullName, phone, jobTitle);
            try {
                Employee emp = employeeDAO.findByUserId(currentUser.getId());
                if (emp != null) {
                    emp.setFullName(fullName);
                    emp.setPhone(phone);
                    emp.setDesignation(jobTitle);
                    if (officeLocation != null) emp.setOfficeLocation(officeLocation);
                    employeeDAO.update(emp);
                }
            } catch (SQLException ignored) {
            }

            req.getSession().setAttribute(AuthFilter.SESSION_USER_KEY, updated);
            auditDAO.log(updated.getId(), updated.getEmail(), "PROFILE_UPDATED", "USER",
                    String.valueOf(updated.getId()), "User updated personal profile",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toSafeMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update profile");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String pathInfo = req.getPathInfo();
        if (!"/password".equals(pathInfo)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
            return;
        }
        User currentUser = AuthFilter.getCurrentUser(req);
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }

        String currentPassword = JsonUtil.getStringRaw(body, "currentPassword");
        String newPassword = JsonUtil.getStringRaw(body, "newPassword");
        int minPwdLen = settingsDAO.getInt("security.min_password_length", 8, 6, 64);
        if (ValidationUtil.isBlank(currentPassword) || newPassword == null || newPassword.length() < minPwdLen) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Current password and a new password (min " + minPwdLen + " chars) are required");
            return;
        }

        try {
            User fresh = userDAO.findById(currentUser.getId());
            if (fresh == null || !PasswordUtil.verifyPassword(currentPassword, fresh.getPasswordHash())) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED,
                        "Current password is incorrect");
                return;
            }
            userDAO.updatePassword(fresh.getId(), PasswordUtil.hashPassword(newPassword));
            auditDAO.log(fresh.getId(), fresh.getEmail(), "PASSWORD_CHANGED", "AUTH",
                    String.valueOf(fresh.getId()), "User changed password",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Password updated successfully");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update password");
        }
    }
}
