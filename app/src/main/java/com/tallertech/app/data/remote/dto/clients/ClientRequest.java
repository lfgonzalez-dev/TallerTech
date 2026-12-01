package com.tallertech.app.data.remote.dto.clients;
public final class ClientRequest {
    public String id;
    public String name;
    public String phone;
    public String email;
    public String address;
    public String notes;
    public Long updatedAt;
    public Long deletedAt;
    // Solo se envía (true) cuando el cambio es una restauración explícita.
    public Boolean restore;
}
