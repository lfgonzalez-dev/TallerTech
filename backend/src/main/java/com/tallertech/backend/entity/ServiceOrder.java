package com.tallertech.backend.entity;

public class ServiceOrder extends SyncedEntity {
    private String code;

    private String clientId;

    private String equipmentId;

    private String issue;

    private Long entryDate;

    private String technician;

    private String status;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }
    public String getEquipmentId() { return equipmentId; }
    public void setEquipmentId(String equipmentId) { this.equipmentId = equipmentId; }
    public String getIssue() { return issue; }
    public void setIssue(String issue) { this.issue = issue; }
    public Long getEntryDate() { return entryDate; }
    public void setEntryDate(Long entryDate) { this.entryDate = entryDate; }
    public String getTechnician() { return technician; }
    public void setTechnician(String technician) { this.technician = technician; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}

