package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.EmployeeDAO;
import com.eitsom.dao.SystemSettingDAO;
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
import java.util.List;
import java.util.Map;

@WebServlet(name = "EmployeeServlet", urlPatterns = "/api/employees/*")
public class EmployeeServlet extends HttpServlet {

    private final EmployeeDAO employeeDAO = new EmployeeDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();
    private final SystemSettingDAO settingsDAO = new SystemSettingDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Employee directory is restricted to Admin and Technician staff");
            return;
        }
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                Integer deptId = null;
                String deptParam = req.getParameter("departmentId");
                if (deptParam != null && !deptParam.isBlank() && !"ALL".equalsIgnoreCase(deptParam)) {
                    try { deptId = Integer.parseInt(deptParam.trim()); } catch (NumberFormatException ignored) {}
                }
                List<Employee> list = employeeDAO.findAll(
                        req.getParameter("search"),
                        deptId,
                        req.getParameter("status")
                );
                ResponseUtil.sendOk(resp, list.stream().map(Employee::toMap).toList());
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid employee ID");
                return;
            }
            Employee emp = employeeDAO.findById(id);
            if (emp == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Employee not found");
                return;
            }
            ResponseUtil.sendOk(resp, emp.toMap());
        } catch (SQLException e) {
            getServletContext().log("EmployeeServlet GET error: " + e.getMessage(), e);
            String msg = e.getErrorCode() == 1146
                    ? "Employees table is missing. Please run database/upgrade_v2.sql in MySQL Workbench."
                    : "Failed to load employees";
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, msg);
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can add employees");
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

        String role = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "role"),
                ValidationUtil.ROLES, "EMPLOYEE");
        String empStatus = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "employmentStatus"),
                ValidationUtil.EMPLOYMENT_STATUSES, "ACTIVE");
        if (role == null || empStatus == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid role or employment status");
            return;
        }

        Employee emp = new Employee();
        emp.setEmployeeCode(ValidationUtil.blankToNull(JsonUtil.getString(body, "employeeCode")));
        emp.setFullName(fullName);
        emp.setEmail(email);
        emp.setRole(role);
        emp.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
        emp.setDesignation(ValidationUtil.blankToNull(JsonUtil.getString(body, "designation")));
        emp.setPhone(ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")));
        emp.setOfficeLocation(ValidationUtil.blankToNull(JsonUtil.getString(body, "officeLocation")));
        emp.setHireDate(ValidationUtil.parseSqlDate(JsonUtil.getString(body, "hireDate")));
        emp.setEmploymentStatus(empStatus);
        emp.setUserActive(!"TERMINATED".equals(empStatus));

        try {
            Employee created = employeeDAO.createWithUser(emp, PasswordUtil.hashPassword(password));
            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "EMPLOYEE_CREATED", "EMPLOYEE",
                    created.getEmployeeCode(),
                    "Added employee " + created.getFullName() + " (" + created.getRole() + ")",
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(),
                    "Employee " + created.getEmployeeCode() + " created");
        } catch (SQLException e) {
            getServletContext().log("EmployeeServlet POST error: " + e.getMessage(), e);
            if (e.getErrorCode() == 1062) {
                String detail = e.getMessage() != null && e.getMessage().toLowerCase().contains("employee_code")
                        ? "An employee with this employee code already exists"
                        : "An account with this email already exists (" + email + ")";
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT, detail);
                return;
            }
            if (e.getErrorCode() == 1265 || (e.getMessage() != null && e.getMessage().contains("Data truncated for column 'role'"))) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "Role TECHNICIAN requires running database/upgrade_v2.sql in MySQL Workbench first.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to create employee");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can edit employees");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid employee ID");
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
            Employee existing = employeeDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Employee not found");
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

            String empCode = JsonUtil.getString(body, "employeeCode");
            if (!ValidationUtil.isBlank(empCode)) existing.setEmployeeCode(empCode.toUpperCase());

            String role = JsonUtil.getString(body, "role");
            if (!ValidationUtil.isBlank(role)) {
                String norm = ValidationUtil.normalizeEnum(role, ValidationUtil.ROLES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid role");
                    return;
                }
                existing.setRole(norm);
            }

            String status = JsonUtil.getString(body, "employmentStatus");
            if (!ValidationUtil.isBlank(status)) {
                String norm = ValidationUtil.normalizeEnum(status, ValidationUtil.EMPLOYMENT_STATUSES, null);
                if (norm == null) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid status");
                    return;
                }
                existing.setEmploymentStatus(norm);
            }

            if (body.containsKey("departmentId")) existing.setDepartmentId(JsonUtil.getInt(body, "departmentId"));
            if (body.containsKey("designation")) existing.setDesignation(ValidationUtil.blankToNull(JsonUtil.getString(body, "designation")));
            if (body.containsKey("phone")) existing.setPhone(ValidationUtil.blankToNull(JsonUtil.getString(body, "phone")));
            if (body.containsKey("officeLocation")) existing.setOfficeLocation(ValidationUtil.blankToNull(JsonUtil.getString(body, "officeLocation")));
            if (body.containsKey("hireDate")) existing.setHireDate(ValidationUtil.parseSqlDate(JsonUtil.getString(body, "hireDate")));

            Employee updated = employeeDAO.update(existing);
            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "EMPLOYEE_UPDATED", "EMPLOYEE",
                    updated.getEmployeeCode(), "Updated employee " + updated.getFullName(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            if (e.getErrorCode() == 1062) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Email or employee code already in use");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update employee");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(currentUser)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete employees");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid employee ID");
            return;
        }
        try {
            Employee existing = employeeDAO.findById(id);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Employee not found");
                return;
            }
            if (existing.getUserId() == currentUser.getId()) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                        "You cannot delete your own employee record");
                return;
            }
            employeeDAO.delete(id);
            auditDAO.log(currentUser.getId(), currentUser.getEmail(), "EMPLOYEE_DELETED", "EMPLOYEE",
                    existing.getEmployeeCode(), "Deleted employee " + existing.getEmail(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK,
                    "Employee " + existing.getEmployeeCode() + " deleted");
        } catch (SQLException e) {
            if (e.getErrorCode() == 1451) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_CONFLICT,
                        "Cannot delete employee with linked tickets, comments, or asset history. Set status to TERMINATED instead.");
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete employee");
        }
    }
}
