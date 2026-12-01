package com.tallertech.app.data.remote.dto.repairs;
public final class RepairRequest {
    public String id;
    public String orderId;
    public String repair;
    public String parts;
    public String observations;
    public Long updatedAt;
    public Long deletedAt;
    // Solo se envía (true) cuando el cambio es una restauración explícita.
    public Boolean restore;
}
