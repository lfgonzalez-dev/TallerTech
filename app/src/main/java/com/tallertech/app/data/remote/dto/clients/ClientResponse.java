package com.tallertech.app.data.remote.dto.clients;
public final class ClientResponse {
    public String id;
    public String name;
    public String phone;
    public String email;
    public String address;
    public String notes;
    public long updatedAt;
    public Long deletedAt;
    // Usuario que eliminó el registro; solo lo asigna el servidor.
    public String deletedBy;
    // Hora del servidor (0 si el backend aún no tiene la migración V2).
    public long serverUpdatedAt;
}
