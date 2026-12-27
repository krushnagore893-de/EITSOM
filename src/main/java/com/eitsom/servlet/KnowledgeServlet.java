package com.eitsom.servlet;

import com.eitsom.dao.AuditLogDAO;
import com.eitsom.dao.KnowledgeDAO;
import com.eitsom.filter.AuthFilter;
import com.eitsom.model.KnowledgeArticle;
import com.eitsom.model.User;
import com.eitsom.util.JsonUtil;
import com.eitsom.util.ResponseUtil;
import com.eitsom.util.ValidationUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;

@WebServlet(name = "KnowledgeServlet", urlPatterns = "/api/kb/*")
public class KnowledgeServlet extends HttpServlet {

    private final KnowledgeDAO kbDAO = new KnowledgeDAO();
    private final AuditLogDAO auditDAO = new AuditLogDAO();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        boolean publishedOnly = !AuthFilter.isStaff(user);
        String pathInfo = req.getPathInfo();

        try {
            if (pathInfo == null || pathInfo.equals("/")) {
                List<KnowledgeArticle> articles = kbDAO.findAll(
                        req.getParameter("search"),
                        req.getParameter("category"),
                        req.getParameter("status"),
                        publishedOnly
                );
                ResponseUtil.sendOk(resp, articles.stream().map(KnowledgeArticle::toMap).toList());
                return;
            }
            Integer id = ResponseUtil.parsePathId(pathInfo);
            if (id == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid article ID");
                return;
            }
            KnowledgeArticle article = kbDAO.findById(id, false);
            if (article == null || (publishedOnly && !"PUBLISHED".equals(article.getStatus()))) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Article not found");
                return;
            }
            if (!"true".equalsIgnoreCase(req.getParameter("noView"))) {
                kbDAO.incrementViews(id);
                article.setViewsCount(article.getViewsCount() + 1);
            }
            ResponseUtil.sendOk(resp, article.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to load knowledge base");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        String pathInfo = req.getPathInfo();

        if (pathInfo != null && !pathInfo.equals("/")) {
            Integer id = ResponseUtil.parsePathId(pathInfo);
            String sub = ResponseUtil.parseSubResource(pathInfo);
            if (id != null && "helpful".equals(sub)) {
                try {
                    KnowledgeArticle updated = kbDAO.markHelpful(id);
                    if (updated == null) {
                        ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Article not found");
                        return;
                    }
                    ResponseUtil.sendOk(resp, updated.toMap());
                } catch (SQLException e) {
                    ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                            "Failed to record feedback");
                }
                return;
            }
            ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Endpoint not found");
            return;
        }

        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only IT staff can publish knowledge articles");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        KnowledgeArticle article = populate(new KnowledgeArticle(), body, resp);
        if (article == null) return;
        article.setAuthorId(user.getId());

        try {
            KnowledgeArticle created = kbDAO.create(article);
            auditDAO.log(user.getId(), user.getEmail(), "KB_CREATED", "KNOWLEDGE",
                    created.getArticleCode(), "Published KB: " + created.getTitle(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendCreated(resp, created.toMap(),
                    "Article " + created.getArticleCode() + " created");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to create article");
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isStaff(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only IT staff can edit knowledge articles");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid article ID");
            return;
        }
        Map<String, Object> body;
        try {
            body = ResponseUtil.readJsonBody(req);
        } catch (IllegalArgumentException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid JSON payload");
            return;
        }
        try {
            KnowledgeArticle existing = kbDAO.findById(id, false);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Article not found");
                return;
            }
            KnowledgeArticle updatedModel = populate(existing, body, resp);
            if (updatedModel == null) return;

            KnowledgeArticle updated = kbDAO.update(updatedModel);
            auditDAO.log(user.getId(), user.getEmail(), "KB_UPDATED", "KNOWLEDGE",
                    updated.getArticleCode(), "Updated KB: " + updated.getTitle(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendOk(resp, updated.toMap());
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to update article");
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User user = AuthFilter.getCurrentUser(req);
        if (!AuthFilter.isAdmin(user)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_FORBIDDEN,
                    "Only administrators can delete knowledge articles");
            return;
        }
        Integer id = ResponseUtil.parsePathId(req.getPathInfo());
        if (id == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST, "Invalid article ID");
            return;
        }
        try {
            KnowledgeArticle existing = kbDAO.findById(id, false);
            if (existing == null) {
                ResponseUtil.sendError(resp, HttpServletResponse.SC_NOT_FOUND, "Article not found");
                return;
            }
            kbDAO.delete(id);
            auditDAO.log(user.getId(), user.getEmail(), "KB_DELETED", "KNOWLEDGE",
                    existing.getArticleCode(), "Deleted KB: " + existing.getTitle(),
                    ResponseUtil.getClientIp(req));
            ResponseUtil.sendMessage(resp, HttpServletResponse.SC_OK, "Article deleted");
        } catch (SQLException e) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Failed to delete article");
        }
    }

    private KnowledgeArticle populate(KnowledgeArticle k, Map<String, Object> body, HttpServletResponse resp)
            throws IOException {
        String title = JsonUtil.getString(body, "title");
        String content = JsonUtil.getString(body, "content");
        if (ValidationUtil.isBlank(title) || ValidationUtil.isBlank(content)) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Title and content are required");
            return null;
        }
        String category = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "category"),
                ValidationUtil.KB_CATEGORIES, k.getCategory() != null ? k.getCategory() : "SOFTWARE");
        String status = ValidationUtil.normalizeEnum(JsonUtil.getString(body, "status"),
                ValidationUtil.KB_STATUSES, k.getStatus() != null ? k.getStatus() : "PUBLISHED");
        if (category == null || status == null) {
            ResponseUtil.sendError(resp, HttpServletResponse.SC_BAD_REQUEST,
                    "Invalid category or status");
            return null;
        }
        k.setTitle(title);
        k.setCategory(category);
        k.setSummary(ValidationUtil.blankToNull(JsonUtil.getString(body, "summary")));
        k.setContent(content);
        k.setTags(ValidationUtil.blankToNull(JsonUtil.getString(body, "tags")));
        k.setStatus(status);
        return k;
    }
}
