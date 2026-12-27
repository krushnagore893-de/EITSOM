package com.eitsom.servlet;

import com.eitsom.dao.DashboardDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.User;
import com.eitsom.util.ResponseUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

@WebServlet(name = "DashboardServlet", urlPatterns = "/api/dashboard")
public class DashboardServlet extends HttpServlet {

    private final DashboardDAO dashboardDAO = new DashboardDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User currentUser = AuthFilter.getCurrentUser(req);
        Integer requesterOnlyId = null;
        Integer assigneeOnlyId = null;

        if ("EMPLOYEE".equals(currentUser.getRole())) {
            requesterOnlyId = currentUser.getId();
        } else if (AuthFilter.isTechnician(currentUser)) {
            assigneeOnlyId = currentUser.getId();
        }

        try {
            Map<String, Object> summary = dashboardDAO.getSummary(requesterOnlyId, assigneeOnlyId);
            ResponseUtil.sendOk(resp, summary);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load dashboard metrics");
        }
    }
}
