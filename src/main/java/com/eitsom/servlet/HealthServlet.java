package com.eitsom.servlet;

import com.eitsom.config.DBConnection;
import com.eitsom.util.JsonUtil;
import com.eitsom.util.ResponseUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;

@WebServlet(name = "HealthServlet", urlPatterns = "/api/health")
public class HealthServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        boolean dbConnected = DBConnection.testConnection();
        int status = dbConnected ? HttpServletResponse.SC_OK : HttpServletResponse.SC_SERVICE_UNAVAILABLE;
        ResponseUtil.sendJson(resp, status, JsonUtil.mapOf(
                "success", dbConnected,
                "service", "Enterprise IT Service Management System (EITSOM)",
                "runtime", "Apache Tomcat / Jakarta Servlet",
                "database", dbConnected ? "CONNECTED" : "UNAVAILABLE",
                "databaseUrl", DBConnection.getSafeUrlSummary(),
                "timestamp", Instant.now().toString()
        ));
    }
}
