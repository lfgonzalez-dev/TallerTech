package com.tallertech.app.data.remote.dto.diagnoses;
public final class DiagnosisResponse {
    public String id;
    public String orderId;
    public String diagnosis;
    public String observations;
    public String recommendations;
    public long updatedAt;
    public Long deletedAt;
    // Usuario que eliminó el registro; solo lo asigna el servidor.
    public String deletedBy;
    // Hora del servidor (0 si el backend aún no tiene la migración V2).
    public long serverUpdatedAt;
}
