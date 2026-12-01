package com.tallertech.app.data.remote.dto.diagnoses;
public final class DiagnosisRequest {
    public String id;
    public String orderId;
    public String diagnosis;
    public String observations;
    public String recommendations;
    public Long updatedAt;
    public Long deletedAt;
    // Solo se envía (true) cuando el cambio es una restauración explícita.
    public Boolean restore;
}
