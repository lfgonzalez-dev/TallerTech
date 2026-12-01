package com.tallertech.app.data.remote.dto.orders;
public final class ServiceOrderResponse {
    public String id;
    public String code;
    public String clientId;
    public String equipmentId;
    public String issue;
    public Long entryDate;
    public String technician;
    public String status;
    public long updatedAt;
    public Long deletedAt;
    // Usuario que eliminó el registro; solo lo asigna el servidor.
    public String deletedBy;
    // Hora del servidor (0 si el backend aún no tiene la migración V2).
    public long serverUpdatedAt;
}
