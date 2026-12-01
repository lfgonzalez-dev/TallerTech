package com.tallertech.app.data.remote.dto.equipment;
public final class EquipmentRequest {
    public String id;
    public String clientId;
    public String type;
    public String brand;
    public String model;
    public String serial;
    public String description;
    public Long updatedAt;
    public Long deletedAt;
    // Solo se envía (true) cuando el cambio es una restauración explícita.
    public Boolean restore;
}
