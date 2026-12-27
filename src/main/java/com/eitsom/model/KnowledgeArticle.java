package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class KnowledgeArticle {
    private int id;
    private String articleCode;
    private String title;
    private String category;
    private String summary;
    private String content;
    private String tags;
    private int authorId;
    private String authorName;
    private String status;
    private int viewsCount;
    private int helpfulCount;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getArticleCode() { return articleCode; }
    public void setArticleCode(String articleCode) { this.articleCode = articleCode; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getSummary() { return summary; }
    public void setSummary(String summary) { this.summary = summary; }

    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }

    public String getTags() { return tags; }
    public void setTags(String tags) { this.tags = tags; }

    public int getAuthorId() { return authorId; }
    public void setAuthorId(int authorId) { this.authorId = authorId; }

    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getViewsCount() { return viewsCount; }
    public void setViewsCount(int viewsCount) { this.viewsCount = viewsCount; }

    public int getHelpfulCount() { return helpfulCount; }
    public void setHelpfulCount(int helpfulCount) { this.helpfulCount = helpfulCount; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "id", id,
                "articleCode", articleCode,
                "title", title,
                "category", category,
                "summary", summary,
                "content", content,
                "tags", tags,
                "authorId", authorId,
                "authorName", authorName,
                "status", status,
                "viewsCount", viewsCount,
                "helpfulCount", helpfulCount,
                "createdAt", createdAt,
                "updatedAt", updatedAt
        );
    }
}
