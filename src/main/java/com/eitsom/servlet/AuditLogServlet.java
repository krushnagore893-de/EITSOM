package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.AuditLog;
import com.eitsom.model.User;
import com.eitsom.util.ResponseUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

@WebServlet(name = "AuditLogServlet", urlPatterns = "/api/audit-logs")
public class AuditLogServlet extends HttpServlet {

    private final AuditLogDAO auditDAO = new AuditLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Audit logs are restricted to administrators");
            return;
        }
        int limit = ResponseUtil.parseIntParam(req, "limit", 100);
        try {
            List<AuditLog> logs = auditDAO.findRecent(
                    req.getParameter("search"),
                    req.getParameter("entityType"),
                    limit
            );
            ResponseUtil.sendOk(resp, logs.stream().map(AuditLog::toMap).toList());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load audit logs");
        }
    }
}
