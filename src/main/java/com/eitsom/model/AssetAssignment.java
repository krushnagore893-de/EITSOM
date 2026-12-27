package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class AssetAssignment {
    private int id;
    private int assetId;
    private String assetTag;
    private String assetName;
    private int employeeId;
    private String employeeCode;
    private int employeeUserId;
    private String employeeName;
    private Integer assignedBy;
    private String assignedByName;
    private Timestamp assignedAt;
    private Timestamp unassignedAt;
    private String status;
    private String conditionOnAssign;
    private String conditionOnReturn;
    private String notes;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getAssetId() { return assetId; }
    public void setAssetId(int assetId) { this.assetId = assetId; }

    public String getAssetTag() { return assetTag; }
    public void setAssetTag(String assetTag) { this.assetTag = assetTag; }

    public String getAssetName() { return assetName; }
    public void setAssetName(String assetName) { this.assetName = assetName; }

    public int getEmployeeId() { return employeeId; }
    public void setEmployeeId(int employeeId) { this.employeeId = employeeId; }

    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }

    public int getEmployeeUserId() { return employeeUserId; }
    public void setEmployeeUserId(int employeeUserId) { this.employeeUserId = employeeUserId; }

    public String getEmployeeName() { return employeeName; }
    public void setEmployeeName(String employeeName) { this.employeeName = employeeName; }

    public Integer getAssignedBy() { return assignedBy; }
    public void setAssignedBy(Integer assignedBy) { this.assignedBy = assignedBy; }

    public String getAssignedByName() { return assignedByName; }
    public void setAssignedByName(String assignedByName) { this.assignedByName = assignedByName; }

    public Timestamp getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Timestamp assignedAt) { this.assignedAt = assignedAt; }

    public Timestamp getUnassignedAt() { return unassignedAt; }
    public void setUnassignedAt(Timestamp unassignedAt) { this.unassignedAt = unassignedAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getConditionOnAssign() { return conditionOnAssign; }
    public void setConditionOnAssign(String conditionOnAssign) { this.conditionOnAssign = conditionOnAssign; }

    public String getConditionOnReturn() { return conditionOnReturn; }
    public void setConditionOnReturn(String conditionOnReturn) { this.conditionOnReturn = conditionOnReturn; }

    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "id", id,
                "assetId", assetId,
                "assetTag", assetTag,
                "assetName", assetName,
                "employeeId", employeeId,
                "employeeCode", employeeCode,
                "employeeUserId", employeeUserId,
                "employeeName", employeeName,
                "assignedBy", assignedBy,
                "assignedByName", assignedByName,
                "assignedAt", assignedAt,
                "unassignedAt", unassignedAt,
                "status", status,
                "conditionOnAssign", conditionOnAssign,
                "conditionOnReturn", conditionOnReturn,
                "notes", notes
        );
    }
}
