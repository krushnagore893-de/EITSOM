package com.eitsom.model;

import com.eitsom.util.JsonUtil;
import java.sql.Timestamp;
import java.util.Map;

public class SystemSetting {
    private String settingKey;
    private String settingValue;
    private String category;
    private String label;
    private String description;
    private String valueType;
    private Integer updatedBy;
    private String updatedByName;
    private Timestamp updatedAt;

    public SystemSetting() {
    }

    public SystemSetting(String settingKey, String settingValue, String category,
                         String label, String description, String valueType) {
        this.settingKey = settingKey;
        this.settingValue = settingValue;
        this.category = category;
        this.label = label;
        this.description = description;
        this.valueType = valueType;
    }

    public String getSettingKey() { return settingKey; }
    public void setSettingKey(String settingKey) { this.settingKey = settingKey; }

    public String getSettingValue() { return settingValue; }
    public void setSettingValue(String settingValue) { this.settingValue = settingValue; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getLabel() { return label; }
    public void setLabel(String label) { this.label = label; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getValueType() { return valueType; }
    public void setValueType(String valueType) { this.valueType = valueType; }

    public Integer getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(Integer updatedBy) { this.updatedBy = updatedBy; }

    public String getUpdatedByName() { return updatedByName; }
    public void setUpdatedByName(String updatedByName) { this.updatedByName = updatedByName; }

    public Timestamp getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Timestamp updatedAt) { this.updatedAt = updatedAt; }

    public Map<String, Object> toMap() {
        return JsonUtil.mapOf(
                "settingKey", settingKey,
                "settingValue", settingValue,
                "category", category,
                "label", label,
                "description", description,
                "valueType", valueType,
                "updatedBy", updatedBy,
                "updatedByName", updatedByName,
                "updatedAt", updatedAt
        );
    }
}
