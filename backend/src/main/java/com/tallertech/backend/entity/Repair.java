package com.tallertech.backend.entity;

public class Repair extends SyncedEntity {
    private String orderId;

    private String repair;

    private String parts;

    private String observations;

    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getRepair() { return repair; }
    public void setRepair(String repair) { this.repair = repair; }
    public String getParts() { return parts; }
    public void setParts(String parts) { this.parts = parts; }
    public String getObservations() { return observations; }
    public void setObservations(String observations) { this.observations = observations; }
}

