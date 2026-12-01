package com.tallertech.app.data.remote.dto.equipment;
public final class EquipmentResponse {
    public String id;
    public String clientId;
    public String type;
    public String brand;
    public String model;
    public String serial;
    public String description;
    public long updatedAt;
    public Long deletedAt;
    // Usuario que eliminó el registro; solo lo asigna el servidor.
    public String deletedBy;
    // Hora del servidor (0 si el backend aún no tiene la migración V2).
    public long serverUpdatedAt;
}
