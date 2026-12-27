package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class Technician {
    private int id;
    private int userId;
    private String employeeCode;
    private String fullName;
    private String email;
    private String phone;
    private Integer departmentId;
    private String departmentName;
    private String specialization;
    private String skillLevel;
    private String availability;
    private int maxActiveTickets;
    private int openTickets;
    private int inProgressTickets;
    private int resolvedTickets;
    private int totalAssignedTickets;
    private boolean userActive;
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

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public Integer getDepartmentId() { return departmentId; }
    public void setDepartmentId(Integer departmentId) { this.departmentId = departmentId; }

    public String getDepartmentName() { return departmentName; }
    public void setDepartmentName(String departmentName) { this.departmentName = departmentName; }

    public String getSpecialization() { return specialization; }
    public void setSpecialization(String specialization) { this.specialization = specialization; }

    public String getSkillLevel() { return skillLevel; }
    public void setSkillLevel(String skillLevel) { this.skillLevel = skillLevel; }

    public String getAvailability() { return availability; }
    public void setAvailability(String availability) { this.availability = availability; }

    public int getMaxActiveTickets() { return maxActiveTickets; }
    public void setMaxActiveTickets(int maxActiveTickets) { this.maxActiveTickets = maxActiveTickets; }

    public int getOpenTickets() { return openTickets; }
    public void setOpenTickets(int openTickets) { this.openTickets = openTickets; }

    public int getInProgressTickets() { return inProgressTickets; }
    public void setInProgressTickets(int inProgressTickets) { this.inProgressTickets = inProgressTickets; }

    public int getResolvedTickets() { return resolvedTickets; }
    public void setResolvedTickets(int resolvedTickets) { this.resolvedTickets = resolvedTickets; }

    public int getTotalAssignedTickets() { return totalAssignedTickets; }
    public void setTotalAssignedTickets(int totalAssignedTickets) { this.totalAssignedTickets = totalAssignedTickets; }

    public boolean isUserActive() { return userActive; }
    public void setUserActive(boolean userActive) { this.userActive = userActive; }

    public Timestamp getCreatedAt() { return createdAt; }
    public void setCreatedAt(Timestamp createdAt) { this.createdAt = createdAt; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        int activeLoad = openTickets + inProgressTickets;
        return JsonUtil.mapOf(
                "id", id,
                "userId", userId,
                "employeeCode", employeeCode,
                "fullName", fullName,
                "email", email,
                "phone", phone,
                "departmentId", departmentId,
                "departmentName", departmentName,
                "specialization", specialization,
                "skillLevel", skillLevel,
                "availability", availability,
                "maxActiveTickets", maxActiveTickets,
                "openTickets", openTickets,
                "inProgressTickets", inProgressTickets,
                "activeTickets", activeLoad,
                "resolvedTickets", resolvedTickets,
                "totalAssignedTickets", totalAssignedTickets,
                "userActive", userActive,
                "createdAt", createdAt,
                "updatedAt", updatedAt
        );
    }
}
