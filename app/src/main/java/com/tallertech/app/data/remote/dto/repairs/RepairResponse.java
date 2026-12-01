package com.tallertech.app.data.remote.dto.repairs;
public final class RepairResponse {
    public String id;
    public String orderId;
    public String repair;
    public String parts;
    public String observations;
    public long updatedAt;
    public Long deletedAt;
    // Usuario que eliminó el registro; solo lo asigna el servidor.
    public String deletedBy;
    // Hora del servidor (0 si el backend aún no tiene la migración V2).
    public long serverUpdatedAt;
}
