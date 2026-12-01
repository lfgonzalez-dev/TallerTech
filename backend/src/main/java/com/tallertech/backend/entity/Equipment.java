package com.tallertech.backend.entity;

public class Equipment extends SyncedEntity {
    private String clientId;

    private String type;

    private String brand;

    private String model;

    private String serial;

    private String description;

    public String getClientId() { return clientId; }
    public void setClientId(String clientId) { this.clientId = clientId; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getModel() { return model; }
    public void setModel(String model) { this.model = model; }
    public String getSerial() { return serial; }
    public void setSerial(String serial) { this.serial = serial; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
}

