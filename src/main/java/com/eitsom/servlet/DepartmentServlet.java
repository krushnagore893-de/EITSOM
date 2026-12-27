package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.DepartmentDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.Department;
import com.eitsom.model.User;
import com.eitsom.util.JsonUtil;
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

@WebServlet(name = "DepartmentServlet", urlPatterns = "/api/departments/*")
public class DepartmentServlet extends HttpServlet {

    private final DepartmentDAO departmentDAO = new DepartmentDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            List<Department> list = departmentDAO.findAll();
            ResponseUtil.sendOk(resp, list.stream().map(Department::toMap).toList());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load departments");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can manage departments");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        String name = JsonUtil.getString(body, "name");
        String code = JsonUtil.getString(body, "code");
        String description = ValidationUtil.blankToNull(JsonUtil.getString(body, "description"));
        Integer managerUserId = JsonUtil.getInt(body, "managerUserId");
        if (ValidationUtil.isBlank(name) || ValidationUtil.isBlank(code)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Department name and code are required");
            return;
        }
        try {
            Department created = departmentDAO.create(name, code, description, managerUserId);
            auditDAO.log(user.getId(), user.getEmail(), "DEPARTMENT_CREATED", "DEPARTMENT",
                    created.getCode(), "Created department " + created.getName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(), "Department created");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Department name or code already exists");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to create department");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can manage departments");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid department ID");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        String name = JsonUtil.getString(body, "name");
        String code = JsonUtil.getString(body, "code");
        String description = ValidationUtil.blankToNull(JsonUtil.getString(body, "description"));
        Integer managerUserId = JsonUtil.getInt(body, "managerUserId");
        if (ValidationUtil.isBlank(name) || ValidationUtil.isBlank(code)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Department name and code are required");
            return;
        }
        try {
            Department updated = departmentDAO.update(id, name, code, description, managerUserId);
            if (updated == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Department not found");
                return;
            }
            auditDAO.log(user.getId(), user.getEmail(), "DEPARTMENT_UPDATED", "DEPARTMENT",
                    updated.getCode(), "Updated department " + updated.getName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Department name or code already exists");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update department");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete departments");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid department ID");
            return;
        }
        try {
            Department existing = departmentDAO.findById(id);
            if (existing == null || !departmentDAO.delete(id)) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Department not found");
                return;
            }
            auditDAO.log(user.getId(), user.getEmail(), "DEPARTMENT_DELETED", "DEPARTMENT",
                    existing.getCode(), "Deleted department " + existing.getName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Department deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete department");
        }
    }
}
