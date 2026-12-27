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
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@WebServlet(name = "KnowledgeServlet", urlPatterns = "/api/kb/*")
public class KnowledgeServlet extends HttpServlet {

    private static final String SELECT_BASE = """
            SELECT k.id, k.article_code, k.title, k.category, k.summary, k.content, k.tags,
                   k.author_id, u.full_name AS author_name, k.status,
                   k.views_count, k.helpful_count, k.created_at, k.updated_at
            FROM knowledge_articles k
            JOIN users u ON k.author_id = u.id
            """;

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        boolean publishedOnly = !AuthFilter.isStaff(user);
        String pathInfo = req.getPathInfo();
        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                ResponseUtil.sendOk(resp, findAll(req.getParameter("search"), req.getParameter("category"),
                        req.getParameter("status"), publishedOnly));
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid article ID"); return; }
            Map<String, Object> article = findById(id);
            if (article == null || (publishedOnly && !"PUBLISHED".equals(article.get("status")))) {
                ResponseUtil.sendError(resp, 404, "Article not found");
                return;
            }
            if (!"true".equalsIgnoreCase(req.getParameter("noView"))) {
                try (Connection conn = DBConnection.getConnection();
                     PreparedStatement upd = conn.prepareStatement(
                             "UPDATE knowledge_articles SET views_count = views_count + 1 WHERE id = ?")) {
                    upd.setInt(1, id);
                    upd.executeUpdate();
                }
                Map<String, Object> copy = new LinkedHashMap<>(article);
                copy.put("viewsCount", ((Integer) article.get("viewsCount")) + 1);
                article = copy;
            }
            ResponseUtil.sendOk(resp, article);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to load knowledge base");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();
        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id != null && "helpful".equals(ResponseUtil.parseSubResource(pathInfo))) {
                try {
                    try (Connection conn = DBConnection.getConnection();
                         PreparedStatement ps = conn.prepareStatement(
                                 "UPDATE knowledge_articles SET helpful_count = helpful_count + 1 WHERE id = ?")) {
                        ps.setInt(1, id);
                        if (ps.executeUpdate() == 0) { ResponseUtil.sendError(resp, 404, "Article not found"); return; }
                    }
                    ResponseUtil.sendOk(resp, findById(id));
                } catch (SQLException e) {
                    ResponseUtil.sendError(resp, 500, "Failed to record feedback");
                }
                return;
            }
            ResponseUtil.sendError(resp, 404, "Endpoint not found");
            return;
        }
        if (!AuthFilter.isStaff(user)) { ResponseUtil.sendError(resp, 403, "Only IT staff can publish knowledge articles"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        String title = JsonUtil.getString(body, "title");
        String content = JsonUtil.getString(body, "content");
        if (ValidationUtil.isBlank(title) || ValidationUtil.isBlank(content)) {
            ResponseUtil.sendError(resp, 400, "Title and content are required"); return;
        }
        String category = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "category"), ValidationUtil.KB_CATEGORIES, "SOFTWARE");
        String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"), ValidationUtil.KB_STATUSES, "PUBLISHED");
        if (category == null || status == null) { ResponseUtil.sendError(resp, 400, "Invalid category or status"); return; }

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                int newId;
                try (PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO knowledge_articles (article_code, title, category, summary, content, tags, author_id, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, "KB-" + System.currentTimeMillis());
                    ps.setString(2, title);
                    ps.setString(3, category);
                    ps.setString(4, ValidationUtil.blankToNull(JsonUtil.getString(body, "summary")));
                    ps.setString(5, content);
                    ps.setString(6, ValidationUtil.blankToNull(JsonUtil.getString(body, "tags")));
                    ps.setInt(7, AuthFilter.getUserId(user));
                    ps.setString(8, status);
                    ps.executeUpdate();
                    try (ResultSet keys = ps.getGeneratedKeys()) {
                        if (!keys.next()) { conn.rollback(); ResponseUtil.sendError(resp, 500, "Failed to create article"); return; }
                        newId = keys.getInt(1);
                    }
                }
                try (PreparedStatement upd = conn.prepareStatement("UPDATE knowledge_articles SET article_code=? WHERE id=?")) {
                    upd.setString(1, String.format("KB-%04d", newId));
                    upd.setInt(2, newId);
                    upd.executeUpdate();
                }
                conn.commit();
                Map<String, Object> created = findById(newId);
                String code = String.valueOf(created.get("articleCode"));
                DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "KB_CREATED",
                        "KNOWLEDGE", code, "Published KB: " + title, ResponseUtil.getClientIp(req));
                ResponseUtil.sendCreated(resp, created, "Article " + code + " created");
            } catch (SQLException e) { conn.rollback(); throw e; }
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to create article");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) { ResponseUtil.sendError(resp, 403, "Only IT staff can edit knowledge articles"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid article ID"); return; }
        Map<String, Object> body;
        try { body = ResponseUtil.readJsonBody(req); }
        catch (IllegalArgumentException e) { ResponseUtil.sendError(resp, 400, "Invalid JSON payload"); return; }

        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Article not found"); return; }
            String title = JsonUtil.getString(body, "title");
            String content = JsonUtil.getString(body, "content");
            if (ValidationUtil.isBlank(title) || ValidationUtil.isBlank(content)) {
                ResponseUtil.sendError(resp, 400, "Title and content are required"); return;
            }
            String category = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "category"),
                    ValidationUtil.KB_CATEGORIES, String.valueOf(ex.get("category")));
            String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"),
                    ValidationUtil.KB_STATUSES, String.valueOf(ex.get("status")));
            if (category == null || status == null) { ResponseUtil.sendError(resp, 400, "Invalid category or status"); return; }

            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE knowledge_articles SET title=?, category=?, summary=?, content=?, tags=?, status=? WHERE id=?")) {
                ps.setString(1, title);
                ps.setString(2, category);
                ps.setString(3, ValidationUtil.blankToNull(JsonUtil.getString(body, "summary")));
                ps.setString(4, content);
                ps.setString(5, ValidationUtil.blankToNull(JsonUtil.getString(body, "tags")));
                ps.setString(6, status);
                ps.setInt(7, id);
                ps.executeUpdate();
            }
            Map<String, Object> updated = findById(id);
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "KB_UPDATED",
                    "KNOWLEDGE", String.valueOf(updated.get("articleCode")),
                    "Updated KB: " + title, ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated);
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to update article");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        Map<String, Object> user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) { ResponseUtil.sendError(resp, 403, "Only administrators can delete knowledge articles"); return; }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) { ResponseUtil.sendError(resp, 400, "Invalid article ID"); return; }
        try {
            Map<String, Object> ex = findById(id);
            if (ex == null) { ResponseUtil.sendError(resp, 404, "Article not found"); return; }
            try (Connection conn = DBConnection.getConnection();
                 PreparedStatement ps = conn.prepareStatement("DELETE FROM knowledge_articles WHERE id=?")) {
                ps.setInt(1, id);
                ps.executeUpdate();
            }
            DBConnection.logAudit(AuthFilter.getUserId(user), AuthFilter.getUserEmail(user), "KB_DELETED",
                    "KNOWLEDGE", String.valueOf(ex.get("articleCode")),
                    "Deleted KB: " + ex.get("title"), ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, 200, "Article deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, 500, "Failed to delete article");
        }
    }

    private List<Map<String, Object>> findAll(String search, String category, String status, boolean publishedOnly)
            throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();
        if (publishedOnly) sql.append(" AND k.status = 'PUBLISHED' ");
        else if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append(" AND k.status = ? "); params.add(status.trim().toUpperCase());
        }
        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(k.article_code) LIKE ? OR LOWER(k.title) LIKE ? OR LOWER(COALESCE(k.summary,'')) LIKE ? OR LOWER(k.content) LIKE ? OR LOWER(COALESCE(k.tags,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 5; i++) params.add(like);
        }
        if (category != null && !category.isBlank() && !"ALL".equalsIgnoreCase(category)) {
            sql.append(" AND k.category = ? "); params.add(category.trim().toUpperCase());
        }
        sql.append(" ORDER BY k.helpful_count DESC, k.updated_at DESC ");
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
            try (ResultSet rs = ps.executeQuery()) { while (rs.next()) list.add(mapRow(rs)); }
        }
        return list;
    }

    private Map<String, Object> findById(int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(SELECT_BASE + " WHERE k.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) { return rs.next() ? mapRow(rs) : null; }
        }
    }

    private Map<String, Object> mapRow(ResultSet rs) throws SQLException {
        return JsonUtil.mapOf(
                "id", rs.getInt("id"), "articleCode", rs.getString("article_code"),
                "title", rs.getString("title"), "category", rs.getString("category"),
                "summary", rs.getString("summary"), "content", rs.getString("content"),
                "tags", rs.getString("tags"), "authorId", rs.getInt("author_id"),
                "authorName", rs.getString("author_name"), "status", rs.getString("status"),
                "viewsCount", rs.getInt("views_count"), "helpfulCount", rs.getInt("helpful_count"),
                "createdAt", rs.getTimestamp("created_at"), "updatedAt", rs.getTimestamp("updated_at")
        );
    }
}
