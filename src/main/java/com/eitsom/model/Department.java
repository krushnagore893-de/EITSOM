package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class Department {
    private int id;
    private String name;
    private String code;
    private String description;
    private Integer managerUserId;
    private String managerName;
    private int userCount;
    private int assetCount;
    private int ticketCount;
    private Timestamp createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public Integer getManagerUserId() { return managerUserId; }
    public void setManagerUserId(Integer managerUserId) { this.managerUserId = managerUserId; }

    public String getManagerName() { return managerName; }
    public void setManagerName(String managerName) { this.managerName = managerName; }

    public int getUserCount() { return userCount; }
    public void setUserCount(int userCount) { this.userCount = userCount; }

    public int getAssetCount() { return assetCount; }
    public void setAssetCount(int assetCount) { this.assetCount = assetCount; }

    public int getTicketCount() { return ticketCount; }
    public void setTicketCount(int ticketCount) { this.ticketCount = ticketCount; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "id", id,
                "name", name,
                "code", code,
                "description", description,
                "managerUserId", managerUserId,
                "managerName", managerName,
                "userCount", userCount,
                "assetCount", assetCount,
                "ticketCount", ticketCount,
                "createdAt", createdAt
        );
    }
}
