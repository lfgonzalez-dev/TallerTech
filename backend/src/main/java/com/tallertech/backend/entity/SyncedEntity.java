package com.tallertech.backend.entity;

/**
 * Registros de negocio sincronizables: marca de borrado lógico (nunca se borran físicamente)
 * y una marca de tiempo asignada por el servidor para la sincronización incremental.
 */
public abstract class SyncedEntity extends BaseEntity {
    private Long deletedAt;
    private String deletedBy;
    // updatedAt lo envía el cliente (LWW); esta marca la pone siempre el servidor al guardar.
    private long serverUpdatedAt;

    public void touchServerTime() { serverUpdatedAt = System.currentTimeMillis(); }

    /** Solo para el repositorio al leer el documento. */
    public void loadSyncFields(Long deletedAt, String deletedBy, long serverUpdatedAt) {
        this.deletedAt = deletedAt; this.deletedBy = deletedBy; this.serverUpdatedAt = serverUpdatedAt;
    }

    public Long getDeletedAt() { return deletedAt; }
    public void setDeletedAt(Long deletedAt) { this.deletedAt = deletedAt; }
    public String getDeletedBy() { return deletedBy; }
    public void setDeletedBy(String deletedBy) { this.deletedBy = deletedBy; }
    public long getServerUpdatedAt() { return serverUpdatedAt; }
    public boolean isDeleted() { return deletedAt != null; }
}
