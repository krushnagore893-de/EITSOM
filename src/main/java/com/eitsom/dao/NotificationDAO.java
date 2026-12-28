
package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.Notification;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public class NotificationDAO {

    public void create(int userId, Integer ticketId, String type, String title, String message) {
        String sql = """
                INSERT INTO notifications
                (user_id, related_ticket_id, type, title, message, is_read)
                VALUES (?, ?, ?, ?, ?, 0)
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, userId);

            if (ticketId != null) {
                ps.setInt(2, ticketId);
            } else {
                ps.setNull(2, Types.INTEGER);
            }

            ps.setString(3, type);
            ps.setString(4, title.length() > 150 ? title.substring(0, 147) + "..." : title);
            ps.setString(5, message);
            ps.executeUpdate();

        } catch (SQLException ignored) {
            // Notifications should never break core transactions
        }
    }

    public List<Notification> findByUser(int userId, boolean unreadOnly, int limit)
            throws SQLException {

        String sql = """
                SELECT n.id, n.user_id, n.related_ticket_id, t.ticket_number,
                       n.type, n.title, n.message, n.is_read, n.created_at
                FROM notifications n
                LEFT JOIN tickets t ON n.related_ticket_id = t.id
                WHERE n.user_id = ?
                """ + (unreadOnly ? " AND n.is_read = 0 " : "") + """
                ORDER BY n.created_at DESC, n.id DESC
                LIMIT ?
                """;

        int safeLimit = Math.max(1, Math.min(limit, 200));
        List<Notification> list = new ArrayList<>();

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, userId);
            ps.setInt(2, safeLimit);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Notification n = new Notification();

                    n.setId(rs.getLong("id"));
                    n.setUserId(rs.getInt("user_id"));

                    int tid = rs.getInt("related_ticket_id");
                    n.setTicketId(rs.wasNull() ? null : tid);

                    n.setTicketNumber(rs.getString("ticket_number"));
                    n.setType(rs.getString("type"));
                    n.setTitle(rs.getString("title"));
                    n.setMessage(rs.getString("message"));
                    n.setRead(rs.getBoolean("is_read"));
                    n.setCreatedAt(rs.getTimestamp("created_at"));

                    list.add(n);
                }
            }
        }

        return list;
    }

    public int countUnread(int userId) throws SQLException {
        String sql = """
                SELECT COUNT(*)
                FROM notifications
                WHERE user_id = ? AND is_read = 0
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, userId);

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public boolean markRead(long id, int userId) throws SQLException {
        String sql = """
                UPDATE notifications
                SET is_read = 1
                WHERE id = ? AND user_id = ?
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setLong(1, id);
            ps.setInt(2, userId);

            return ps.executeUpdate() > 0;
        }
    }

    public int markAllRead(int userId) throws SQLException {
        String sql = """
                UPDATE notifications
                SET is_read = 1
                WHERE user_id = ? AND is_read = 0
                """;

        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, userId);
            return ps.executeUpdate();
        }
    }
}
