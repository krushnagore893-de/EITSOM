package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.sql.SQLException;
import java.util.Map;

@WebServlet(name = "AuthInfoServlet", urlPatterns = {"/api/auth/me", "/api/auth/config"})
public class AuthInfoServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getServletPath();
        if ("/api/auth/config".equals(path)) {
            Map<String, String> cfg = DBConnection.getSettingsMap();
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

        HttpSession session = req.getSession(false);
        @SuppressWarnings("unchecked")
        Map<String, Object> user = session == null
                ? null
                : (Map<String, Object>) session.getAttribute(AuthFilter.SESSION_USER_KEY);
        if (user == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Not authenticated");
            return;
        }
        try {
            Map<String, Object> fresh = DBConnection.findSafeUserById(AuthFilter.getUserId(user));
            if (fresh == null || !Boolean.TRUE.equals(fresh.get("active"))) {
                session.invalidate();
                ResponseUtil.sendError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Account is inactive");
                return;
            }
            session.setAttribute(AuthFilter.SESSION_USER_KEY, fresh);
            ResponseUtil.sendOk(resp, fresh);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Database error while verifying session");
        }
    }
}
