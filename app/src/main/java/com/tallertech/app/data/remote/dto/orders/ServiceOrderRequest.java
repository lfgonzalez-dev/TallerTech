package com.tallertech.app.data.remote.dto.orders;
public final class ServiceOrderRequest {
    public String id;
    public String code;
    public String clientId;
    public String equipmentId;
    public String issue;
    public Long entryDate;
    public String technician;
    public String status;
    public Long updatedAt;
    public Long deletedAt;
    // Solo se envía (true) cuando el cambio es una restauración explícita.
    public Boolean restore;
}
