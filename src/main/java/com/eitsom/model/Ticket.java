package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class Ticket {
    private int id;
    private String ticketNumber;
    private String title;
    private String description;
    private String type;
    private String category;
    private String priority;
    private String status;
    private int requesterId;
    private String requesterName;
    private String requesterEmail;
    private Integer assigneeId;
    private String assigneeName;
    private Integer departmentId;
    private String departmentName;
    private Integer assetId;
    private String assetTag;
    private String assetName;
    private String assetType;
    private String assetModel;
    private String assetSerialNumber;
    private Timestamp dueAt;
    private Timestamp resolvedAt;
    private Timestamp closedAt;
    private String resolutionSummary;
    private boolean slaBreached;
    private int commentCount;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getTicketNumber() { return ticketNumber; }
    public void setTicketNumber(String ticketNumber) { this.ticketNumber = ticketNumber; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public int getRequesterId() { return requesterId; }
    public void setRequesterId(int requesterId) { this.requesterId = requesterId; }

    public String getRequesterName() { return requesterName; }
    public void setRequesterName(String requesterName) { this.requesterName = requesterName; }

    public String getRequesterEmail() { return requesterEmail; }
    public void setRequesterEmail(String requesterEmail) { this.requesterEmail = requesterEmail; }

    public Integer getAssigneeId() { return assigneeId; }
    public void setAssigneeId(Integer assigneeId) { this.assigneeId = assigneeId; }

    public String getAssigneeName() { return assigneeName; }
    public void setAssigneeName(String assigneeName) { this.assigneeName = assigneeName; }

    public Integer getDepartmentId() { return departmentId; }
    public void setDepartmentId(Integer departmentId) { this.departmentId = departmentId; }

    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }

    public Integer getAssetId() { return assetId; }
    public void setAssetId(Integer assetId) { this.assetId = assetId; }

    public String getAssetTag() { return assetTag; }
    public void setAssetTag(String assetTag) { this.assetTag = assetTag; }

    public String getAssetName() { return assetName; }
    public void setAssetName(String assetName) { this.assetName = assetName; }

    public String getAssetType() { return assetType; }
    public void setAssetType(String assetType) { this.assetType = assetType; }

    public String getAssetModel() { return assetModel; }
    public void setAssetModel(String assetModel) { this.assetModel = assetModel; }

    public String getAssetSerialNumber() { return assetSerialNumber; }
    public void setAssetSerialNumber(String assetSerialNumber) { this.assetSerialNumber = assetSerialNumber; }

    public Timestamp getDueAt() { return dueAt; }
    public void setDueAt(Timestamp dueAt) { this.dueAt = dueAt; }

    public Timestamp getResolvedAt() { return resolvedAt; }
    public void setResolvedAt(Timestamp resolvedAt) { this.resolvedAt = resolvedAt; }

    public Timestamp getClosedAt() { return closedAt; }
    public void setClosedAt(Timestamp closedAt) { this.closedAt = closedAt; }

    public String getResolutionSummary() { return resolutionSummary; }
    public void setResolutionSummary(String resolutionSummary) { this.resolutionSummary = resolutionSummary; }

    public boolean isSlaBreached() { return slaBreached; }
    public void setSlaBreached(boolean slaBreached) { this.slaBreached = slaBreached; }

    public int getCommentCount() { return commentCount; }
    public void setCommentCount(int commentCount) { this.commentCount = commentCount; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "id", id,
                "ticketNumber", ticketNumber,
                "title", title,
                "description", description,
                "type", type,
                "category", category,
                "priority", priority,
                "status", status,
                "requesterId", requesterId,
                "requesterName", requesterName,
                "requesterEmail", requesterEmail,
                "assigneeId", assigneeId,
                "assigneeName", assigneeName,
                "departmentId", departmentId,
                "departmentName", departmentName,
                "assetId", assetId,
                "assetTag", assetTag,
                "assetName", assetName,
                "assetType", assetType,
                "assetModel", assetModel,
                "assetSerialNumber", assetSerialNumber,
                "dueAt", dueAt,
                "resolvedAt", resolvedAt,
                "closedAt", closedAt,
                "resolutionSummary", resolutionSummary,
                "slaBreached", slaBreached,
                "commentCount", commentCount,
                "createdAt", createdAt,
                "updatedAt", updatedAt
        );
    }
}
