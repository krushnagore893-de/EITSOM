package com.eitsom.dao;

import com.eitsom.config.DBConnection;
import com.eitsom.model.KnowledgeArticle;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public class KnowledgeDAO {

    private static final String SELECT_BASE = """
            SELECT k.id, k.article_code, k.title, k.category, k.summary, k.content, k.tags,
                   k.author_id, u.full_name AS author_name, k.status,
                   k.views_count, k.helpful_count, k.created_at, k.updated_at
            FROM knowledge_articles k
            JOIN users u ON k.author_id = u.id
            """;

    public List<KnowledgeArticle> findAll(String search, String category, String status, boolean publishedOnly)
            throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE).append(" WHERE 1=1 ");
        List<Object> params = new ArrayList<>();

        if (publishedOnly) {
            sql.append(" AND k.status = 'PUBLISHED' ");
        } else if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            sql.append(" AND k.status = ? ");
            params.add(status.trim().toUpperCase());
        }
        if (search != null && !search.trim().isEmpty()) {
            sql.append(" AND (LOWER(k.article_code) LIKE ? OR LOWER(k.title) LIKE ? OR LOWER(COALESCE(k.summary,'')) LIKE ? OR LOWER(k.content) LIKE ? OR LOWER(COALESCE(k.tags,'')) LIKE ?) ");
            String like = "%" + search.trim().toLowerCase() + "%";
            for (int i = 0; i < 5; i++) params.add(like);
        }
        if (category != null && !category.isBlank() && !category.equalsIgnoreCase("ALL")) {
            sql.append(" AND k.category = ? ");
            params.add(category.trim().toUpperCase());
        }
        sql.append(" ORDER BY k.helpful_count DESC, k.updated_at DESC ");

        List<KnowledgeArticle> list = new ArrayList<>();
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public void incrementViews(int id) throws SQLException {
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement upd = conn.prepareStatement(
                     "UPDATE knowledge_articles SET views_count = views_count + 1 WHERE id = ?")) {
            upd.setInt(1, id);
            upd.executeUpdate();
        }
    }

    public KnowledgeArticle findById(int id, boolean incrementViews) throws SQLException {
        if (incrementViews) {
            incrementViews(id);
        }
        String sql = SELECT_BASE + " WHERE k.id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public KnowledgeArticle create(KnowledgeArticle k) throws SQLException {
        String tempCode = "KB-" + System.currentTimeMillis();
        String sql = """
                INSERT INTO knowledge_articles (article_code, title, category, summary, content, tags, author_id, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
                ps.setString(1, tempCode);
                ps.setString(2, k.getTitle());
                ps.setString(3, k.getCategory());
                ps.setString(4, k.getSummary());
                ps.setString(5, k.getContent());
                ps.setString(6, k.getTags());
                ps.setInt(7, k.getAuthorId());
                ps.setString(8, k.getStatus());
                ps.executeUpdate();

                int newId;
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        conn.rollback();
                        return null;
                    }
                    newId = keys.getInt(1);
                }
                String finalCode = String.format("KB-%04d", newId);
                try (PreparedStatement upd = conn.prepareStatement(
                        "UPDATE knowledge_articles SET article_code = ? WHERE id = ?")) {
                    upd.setString(1, finalCode);
                    upd.setInt(2, newId);
                    upd.executeUpdate();
                }
                conn.commit();
                return findById(newId, false);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public KnowledgeArticle update(KnowledgeArticle k) throws SQLException {
        String sql = """
                UPDATE knowledge_articles
                SET title = ?, category = ?, summary = ?, content = ?, tags = ?, status = ?
                WHERE id = ?
                """;
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, k.getTitle());
            ps.setString(2, k.getCategory());
            ps.setString(3, k.getSummary());
            ps.setString(4, k.getContent());
            ps.setString(5, k.getTags());
            ps.setString(6, k.getStatus());
            ps.setInt(7, k.getId());
            int rows = ps.executeUpdate();
            return rows > 0 ? findById(k.getId(), false) : null;
        }
    }

    public KnowledgeArticle markHelpful(int id) throws SQLException {
        String sql = "UPDATE knowledge_articles SET helpful_count = helpful_count + 1 WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            if (ps.executeUpdate() > 0) {
                return findById(id, false);
            }
        }
        return null;
    }

    public boolean delete(int id) throws SQLException {
        String sql = "DELETE FROM knowledge_articles WHERE id = ?";
        try (Connection conn = DBConnection.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private KnowledgeArticle mapRow(ResultSet rs) throws SQLException {
        KnowledgeArticle k = new KnowledgeArticle();
        k.setId(rs.getInt("id"));
        k.setArticleCode(rs.getString("article_code"));
        k.setTitle(rs.getString("title"));
        k.setCategory(rs.getString("category"));
        k.setSummary(rs.getString("summary"));
        k.setContent(rs.getString("content"));
        k.setTags(rs.getString("tags"));
        k.setAuthorId(rs.getInt("author_id"));
        k.setAuthorName(rs.getString("author_name"));
        k.setStatus(rs.getString("status"));
        k.setViewsCount(rs.getInt("views_count"));
        k.setHelpfulCount(rs.getInt("helpful_count"));
        k.setCreatedAt(rs.getTimestamp("created_at"));
        k.setUpdatedAt(rs.getTimestamp("updated_at"));
        return k;
    }
}
