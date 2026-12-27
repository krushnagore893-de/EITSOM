package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.util.Map;

@WebServlet(name = "LogoutServlet", urlPatterns = "/api/auth/logout")
public class LogoutServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) {
            @SuppressWarnings("unchecked")
            Map<String, Object> user = (Map<String, Object>) session.getAttribute(AuthFilter.SESSION_USER_KEY);
            if (user != null) {
                int userId = AuthFilter.getUserId(user);
                DBConnection.logAudit(userId, AuthFilter.getUserEmail(user), "LOGOUT", "AUTH",
                        String.valueOf(userId), "User signed out", ResponseUtil.getClientIp(req));
            }
            session.invalidate();
        }
        ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Signed out successfully");
    }
}
