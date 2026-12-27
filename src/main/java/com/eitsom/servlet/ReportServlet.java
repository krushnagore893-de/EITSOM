package com.eitsom.servlet;

import com.eitsom.dao.ReportDAO;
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

@WebServlet(name = "ReportServlet", urlPatterns = "/api/reports/*")
public class ReportServlet extends HttpServlet {

    private final ReportDAO reportDAO = new ReportDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Reports & Analytics are restricted to Admin and Technician staff");
            return;
        }
        try {
            Map<String, Object> report = reportDAO.buildFullReport();
            ResponseUtil.sendOk(resp, report);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to generate analytics report");
        }
    }
}
