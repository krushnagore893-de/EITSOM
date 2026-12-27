package com.eitsom.servlet;

import com.eitsom.dao.NotificationDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.Notification;
import com.eitsom.model.User;
import com.eitsom.util.JsonUtil;
import com.eitsom.util.ResponseUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

@WebServlet(name = "NotificationServlet", urlPatterns = "/api/notifications/*")
public class NotificationServlet extends HttpServlet {

    private final NotificationDAO notificationDAO = new NotificationDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        boolean unreadOnly = "true".equalsIgnoreCase(req.getParameter("unreadOnly"));
        int limit = ResponseUtil.parseIntParam(req, "limit", 50);

        try {
            List<Notification> items = notificationDAO.findByUser(user.getId(), unreadOnly, limit);
            int unreadCount = notificationDAO.countUnread(user.getId());
            ResponseUtil.sendOk(resp, JsonUtil.mapOf(
                    "items", items.stream().map(Notification::toMap).toList(),
                    "unreadCount", unreadCount
            ));
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                // Gracefully return empty list if upgrade_v2.sql hasn't been executed yet
                ResponseUtil.sendOk(resp, JsonUtil.mapOf("items", List.of(), "unreadCount", 0));
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load notifications");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        try {
            if ("/read-all".equals(pathInfo)) {
                int updated = notificationDAO.markAllRead(user.getId());
                ResponseUtil.sendOk(resp, JsonUtil.mapOf("updated", updated, "unreadCount", 0));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if (id != null && "read".equals(sub)) {
                notificationDAO.markRead(id, user.getId());
                int unread = notificationDAO.countUnread(user.getId());
                ResponseUtil.sendOk(resp, JsonUtil.mapOf("unreadCount", unread));
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update notifications");
        }
    }
}
