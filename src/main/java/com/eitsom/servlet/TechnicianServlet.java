package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.SystemSettingDAO;
import com.eitsom.dao.TechnicianDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.Technician;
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

@WebServlet(name = "TechnicianServlet", urlPatterns = "/api/technicians/*")
public class TechnicianServlet extends HttpServlet {

    private final TechnicianDAO technicianDAO = new TechnicianDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Technician roster is restricted to IT staff");
            return;
        }
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                List<Technician> list = technicianDAO.findAll(
                        req.getParameter("search"),
                        req.getParameter("specialization"),
                        req.getParameter("availability")
                );
                ResponseUtil.sendOk(resp, list.stream().map(Technician::toMap).toList());
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid technician ID");
                return;
            }
            Technician tech = technicianDAO.findById(id);
            if (tech == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Technician not found");
                return;
            }
            ResponseUtil.sendOk(resp, tech.toMap());
        } catch (SQLException e) {
            getServletContext().log("TechnicianServlet GET error: " + e.getMessage(), e);
            String msg = e.getErrorCode() == 1146
                    ? "Technicians table is missing. Please run database/upgrade_technicians.sql in MySQL Workbench."
                    : "Failed to load technicians";
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, msg);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can add technicians");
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
        if (ValidationUtil.isBlank(fullName) || fullName.length() < 2) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Full name must be at least 2 characters");
            return;
        }
        if (!ValidationUtil.isValidEmail(email)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Please enter a valid email address (e.g., name@example.com)");
            return;
        }
        int minPwdLen = settingsDAO.getInt("security.min_password_length", 8, 6, 64);
        if (password == null || password.length() < minPwdLen) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Initial password must be at least " + minPwdLen + " characters");
            return;
        }

        String spec = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "specialization"),
                ValidationUtil.TECH_SPECIALIZATIONS, "GENERAL");
        String level = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "skillLevel"),
                ValidationUtil.TECH_SKILL_LEVELS, "L2");
        String avail = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "availability"),
                ValidationUtil.TECH_AVAILABILITIES, "AVAILABLE");
        if (spec == null || level == null || avail == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid specialization, skill level, or availability");
            return;
        }

        Technician t = new Technician();
        t.setEmployeeCode(ValidationUtil.blankToNull(JsonUtil.getString(body, "employeeCode")));
        t.setFullName(fullName);
        t.setEmail(email);
        t.setPhone(ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")));
        t.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
        t.setSpecialization(spec);
        t.setSkillLevel(level);
        t.setAvailability(avail);
        Integer max = JsonUtil.getInt(body, "maxActiveTickets");
        int defaultMax = settingsDAO.getInt("sla.default_max_tickets", 15, 1, 200);
        t.setMaxActiveTickets(max != null && max > 0 ? max : defaultMax);

        try {
            Technician created = technicianDAO.createWithUser(t, PasswordUtil.hashPassword(password));
            auditDAO.log(user.getId(), user.getEmail(), "TECHNICIAN_CREATED", "TECHNICIAN",
                    created.getEmployeeCode(), "Added technician " + created.getFullName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(),
                    "Technician " + created.getFullName() + " added");
        } catch (SQLException e) {
            getServletContext().log("TechnicianServlet POST error: " + e.getMessage(), e);
            if (e.getErrorCode() == 1062) {
                String detail = e.getMessage() != null && e.getMessage().toLowerCase().contains("employee_code")
                        ? "A technician with this technician code already exists"
                        : "An account with this email already exists (" + email + ")";
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT, detail);
                return;
            }
            if (e.getErrorCode() == 1146 || e.getErrorCode() == 1265
                    || (e.getMessage() != null && e.getMessage().contains("Data truncated for column 'role'"))) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Please run database/upgrade_technicians.sql in MySQL Workbench before adding technicians.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to create technician");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can update technicians");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid technician ID");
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
            Technician existing = technicianDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Technician not found");
                return;
            }
            String fullName = JsonUtil.getString(body, "fullName");
            if (!ValidationUtil.isBlank(fullName)) existing.setFullName(fullName);
            if (body.containsKey("phone")) existing.setPhone(ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")));
            if (body.containsKey("departmentId")) existing.setDepartmentId(JsonUtil.getInt(body, "departmentId"));

            String spec = JsonUtil.getString(body, "specialization");
            if (!ValidationUtil.isBlank(spec)) {
                String norm = ValidationUtil.normalizeEnum(spec, ValidationUtil.TECH_SPECIALIZATIONS, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid specialization");
                    return;
                }
                existing.setSpecialization(norm);
            }
            String level = JsonUtil.getString(body, "skillLevel");
            if (!ValidationUtil.isBlank(level)) {
                String norm = ValidationUtil.normalizeEnum(level, ValidationUtil.TECH_SKILL_LEVELS, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid skill level");
                    return;
                }
                existing.setSkillLevel(norm);
            }
            String avail = JsonUtil.getString(body, "availability");
            if (!ValidationUtil.isBlank(avail)) {
                String norm = ValidationUtil.normalizeEnum(avail, ValidationUtil.TECH_AVAILABILITIES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid availability");
                    return;
                }
                existing.setAvailability(norm);
            }
            Integer max = JsonUtil.getInt(body, "maxActiveTickets");
            if (max != null && max > 0) existing.setMaxActiveTickets(max);
            Boolean active = JsonUtil.getBoolean(body, "userActive");
            if (active != null) existing.setUserActive(active);

            Technician updated = technicianDAO.update(existing);
            auditDAO.log(user.getId(), user.getEmail(), "TECHNICIAN_UPDATED", "TECHNICIAN",
                    updated.getEmployeeCode(), "Updated technician availability to " + updated.getAvailability(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            getServletContext().log("TechnicianServlet PUT error: " + e.getMessage(), e);
            String msg = e.getErrorCode() == 1146
                    ? "Please run database/upgrade_technicians.sql in MySQL Workbench before editing technician profiles."
                    : "Failed to update technician";
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, msg);
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can remove technicians");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid technician ID");
            return;
        }
        try {
            Technician existing = technicianDAO.findById(id);
            if (existing == null || !technicianDAO.delete(id)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Technician not found");
                return;
            }
            auditDAO.log(user.getId(), user.getEmail(), "TECHNICIAN_DELETED", "TECHNICIAN",
                    existing.getEmployeeCode(), "Removed technician " + existing.getFullName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Technician removed from roster");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to remove technician");
        }
    }
}
