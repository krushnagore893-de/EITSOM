package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class TicketComment {
    private int id;
    private int ticketId;
    private int authorId;
    private String authorName;
    private String authorRole;
    private String body;
    private boolean internal;
    private Timestamp createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getTicketId() { return ticketId; }
    public void setTicketId(int ticketId) { this.ticketId = ticketId; }

    public int getAuthorId() { return authorId; }
    public void setAuthorId(int authorId) { this.authorId = authorId; }

    public String getAuthorName() { return authorName; }
    public void setAuthorName(String authorName) { this.authorName = authorName; }

    public String getAuthorRole() { return authorRole; }
    public void setAuthorRole(String authorRole) { this.authorRole = authorRole; }

    public String getBody() { return body; }
    public void setBody(String body) { this.body = body; }

    public boolean isInternal() { return internal; }
    public void setInternal(boolean internal) { this.internal = internal; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "id", id,
                "ticketId", ticketId,
                "authorId", authorId,
                "authorName", authorName,
                "authorRole", authorRole,
                "body", body,
                "internal", internal,
                "createdAt", createdAt
        );
    }
}
