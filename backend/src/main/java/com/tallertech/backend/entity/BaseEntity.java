package com.tallertech.backend.entity;

/** Campos comunes de los documentos: ID UUID asignado por el cliente y marca de tiempo LWW. */
public abstract class BaseEntity {
    private String id;
    private long updatedAt;

    // Nueva = aún no leída ni guardada: se crea sin sobrescribir un documento existente.
    private boolean newEntity = true;

    public boolean isNew() { return newEntity; }
    public void markPersisted() { newEntity = false; }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    public long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }
}
