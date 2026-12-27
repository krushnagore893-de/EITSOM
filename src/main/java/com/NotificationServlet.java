package com;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@WebServlet(name = "NotificationServlet", urlPatterns = "/api/notifications/*")
public class NotificationServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int userId = AuthFilter.getUserId(AuthFilter.getCurrentUser(req));
        boolean unreadOnly = "true".equalsIgnoreCase(req.getParameter("unreadOnly"));
        int limit = Math.max(1, Math.min(ResponseUtil.parseIntParam(req, "limit", 50), 200));

        String sql = "SELECT n.id, n.user_id, n.ticket_id, t.ticket_number, n.type, n.title, n.message, n.is_read, n.created_at "
                + "FROM notifications n LEFT JOIN tickets t ON n.ticket_id = t.id WHERE n.user_id = ?"
                + (unreadOnly ? " AND n.is_read = 0" : "")
                + " ORDER BY n.created_at DESC, n.id DESC LIMIT ?";
        try (Connection conn = DBConnection.getConnection()) {
            List<Map<String, Object>> items = new ArrayList<>();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setInt(1, userId);
                ps.setInt(2, limit);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int tid = rs.getInt("ticket_id");
                        items.add(JsonUtil.mapOf(
                                "id", rs.getLong("id"), "userId", rs.getInt("user_id"),
                                "ticketId", rs.wasNull() ? null : tid, "ticketNumber", rs.getString("ticket_number"),
                                "type", rs.getString("type"), "title", rs.getString("title"),
                                "message", rs.getString("message"), "read", rs.getBoolean("is_read"),
                                "createdAt", rs.getTimestamp("created_at")
                        ));
                    }
                }
            }
            ResponseUtil.sendOk(resp, JsonUtil.mapOf("items", items, "unreadCount", countUnread(conn, userId)));
        } catch (SQLException e) {
            if (e.getErrorCode() == 1146) {
                ResponseUtil.sendOk(resp, JsonUtil.mapOf("items", List.of(), "unreadCount", 0));
                return;
            }
            ResponseUtil.sendError(resp, 500, "Failed to load notifications");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        int userId = AuthFilter.getUserId(AuthFilter.getCurrentUser(req));
        String pathInfo = req.getPathInfo();
        try (Connection conn = DBConnection.getConnection()) {
            if ("/read-all".equals(pathInfo)) {
                int updated;
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE notifications SET is_read = 1 WHERE user_id = ? AND is_read = 0")) {
                    ps.setInt(1, userId);
                    updated = ps.executeUpdate();
                }
                ResponseUtil.sendOk(resp, JsonUtil.mapOf("updated", updated, "unreadCount", 0));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id != null && "read".equals(ResponseUtil.parseSubResource(pathInfo))) {
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE notifications SET is_read = 1 WHERE id = ? AND user_id = ?")) {
                    ps.setLong(1, id);
                    ps.setInt(2, userId);
                    ps.executeUpdate();
                }
                ResponseUtil.sendOk(resp, JsonUtil.mapOf("unreadCount", countUnread(conn, userId)));
                return;
            }
            ResponseUtil.sendError(resp, 404, "Endpoint not found");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to update notifications");
        }
    }

    private int countUnread(Connection conn, int userId) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM notifications WHERE user_id = ? AND is_read = 0")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : 0; }
        }
    }
}
