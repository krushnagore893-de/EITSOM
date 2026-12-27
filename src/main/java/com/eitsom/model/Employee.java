package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Date;
import java.sql.Timestamp;
import java.util.Map;

public class Employee {
    private int id;
    private int userId;
    private String employeeCode;
    private String fullName;
    private String email;
    private String role;
    private Integer departmentId;
    private String departmentName;
    private String designation;
    private String phone;
    private String officeLocation;
    private Date hireDate;
    private String employmentStatus;
    private boolean userActive;
    private int assignedAssetCount;
    private int ticketCount;
    private Timestamp createdAt;
    private Timestamp updatedAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getEmployeeCode() { return employeeCode; }
    public void setEmployeeCode(String employeeCode) { this.employeeCode = employeeCode; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }

    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }

    public Integer getDepartmentId() { return departmentId; }
    public void setDepartmentId(Integer departmentId) { this.departmentId = departmentId; }

    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }

    public String getDesignation() { return designation; }
    public void setDesignation(String designation) { this.designation = designation; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getOfficeLocation() { return officeLocation; }
    public void setOfficeLocation(String officeLocation) { this.officeLocation = officeLocation; }

    public Date getHireDate() { return hireDate; }
    public void setHireDate(Date hireDate) { this.hireDate = hireDate; }

    public String getEmploymentStatus() { return employmentStatus; }
    public void setEmploymentStatus(String employmentStatus) { this.employmentStatus = employmentStatus; }

    public boolean isUserActive() { return userActive; }
    public void setUserActive(boolean userActive) { this.userActive = userActive; }

    public int getAssignedAssetCount() { return assignedAssetCount; }
    public void setAssignedAssetCount(int assignedAssetCount) { this.assignedAssetCount = assignedAssetCount; }

    public int getTicketCount() { return ticketCount; }
    public void setTicketCount(int ticketCount) { this.ticketCount = ticketCount; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "id", id,
                "userId", userId,
                "employeeCode", employeeCode,
                "fullName", fullName,
                "email", email,
                "role", role,
                "departmentId", departmentId,
                "departmentName", departmentName,
                "designation", designation,
                "phone", phone,
                "officeLocation", officeLocation,
                "hireDate", hireDate,
                "employmentStatus", employmentStatus,
                "userActive", userActive,
                "assignedAssetCount", assignedAssetCount,
                "ticketCount", ticketCount,
                "createdAt", createdAt,
                "updatedAt", updatedAt
        );
    }
}
