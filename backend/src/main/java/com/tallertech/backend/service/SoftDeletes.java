package com.tallertech.backend.service;

import com.tallertech.backend.entity.SyncedEntity;

/**
 * Borrado lógico sincronizado: el cliente envía deletedAt en el mismo upsert (LWW).
 * Nunca hay borrado físico ni restauración automática: restaurar exige restore = true
 * explícito y rol de administrador. Una edición que no lo pide deja la lápida intacta.
 */
public final class SoftDeletes {
    public enum Change { NONE, DELETE, RESTORE }
    private SoftDeletes() {}

    public static Change change(SyncedEntity entity, Long requestedDeletedAt, Boolean restore) {
        boolean deleted = entity.getDeletedAt() != null;
        if (!deleted && requestedDeletedAt != null) return Change.DELETE;
        if (deleted && requestedDeletedAt == null && Boolean.TRUE.equals(restore)) return Change.RESTORE;
        return Change.NONE;
    }

    /** Si el registro quedará activo tras aplicar el cambio (para validar padres activos). */
    public static boolean activeAfter(SyncedEntity entity, Change change) {
        return change == Change.RESTORE || (change == Change.NONE && entity.getDeletedAt() == null);
    }

    /** Restaurar siempre exige administrador. */
    public static void checkRestore(Change change) {
        if (change == Change.RESTORE) Permissions.requireAdmin("Solo un administrador puede restaurar registros eliminados");
    }

    /**
     * Eliminar o restaurar exige administrador. Se llama antes de LWW: una petición prohibida
     * responde 403 aunque sea obsoleta y LWW la fuera a descartar.
     */
    public static void requireAdminToDeleteOrRestore(SyncedEntity entity, Long requestedDeletedAt, Boolean restore,
                                                     String deleteMessage) {
        Change change = change(entity, requestedDeletedAt, restore);
        checkRestore(change);
        if (change == Change.DELETE) Permissions.requireAdmin(deleteMessage);
    }

    public static void apply(SyncedEntity entity, Change change, Long requestedDeletedAt) {
        if (change == Change.DELETE) {
            entity.setDeletedAt(requestedDeletedAt);
            entity.setDeletedBy(Permissions.currentUserId());
        } else if (change == Change.RESTORE) {
            entity.setDeletedAt(null);
            entity.setDeletedBy(null);
        }
    }
}
