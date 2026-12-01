package com.tallertech.app.data.repository;

import android.content.Context;
import com.tallertech.app.data.local.TallerTechDatabase;
import com.tallertech.app.data.local.entity.RepairEntity;
import java.util.UUID;

public class RepairRepository {
    private final Context syncContext;
    private final TallerTechDatabase database;

    public RepairRepository(Context context) {
        syncContext = context.getApplicationContext();
        database = TallerTechDatabase.getInstance(context);
    }

    public void getByOrder(String orderId, ResultCallback<RepairEntity> callback) {
        RepositoryExecutor.run(() -> {
            if (database.serviceOrderDao().getById(orderId) == null) {
                throw new IllegalArgumentException("La orden no existe");
            }
            return database.repairDao().getByOrder(orderId);
        }, callback);
    }

    public void save(String orderId, String repair, String parts, String observations,
                     ResultCallback<Void> callback) {
        RepositoryExecutor.run(() -> {
            database.runInTransaction(() -> {
                RepairEntity existing = database.repairDao().getByOrder(orderId);
                RepairEntity entity = new RepairEntity(existing == null
                        ? UUID.randomUUID().toString() : existing.getId(), orderId,
                        repair, parts, observations, com.tallertech.app.data.sync.LastWriteWins.nextLocalTimestamp(existing == null ? 0 : existing.getUpdatedAt()), "PENDING");
                // Conserva la marca de borrado lógico si existía.
                if (existing != null) { entity.setDeletedAt(existing.getDeletedAt()); entity.setDeletedBy(existing.getDeletedBy()); }
                if (existing == null) database.repairDao().insert(entity);
                else database.repairDao().update(entity);
            });
            com.tallertech.app.data.sync.SyncManager.request(syncContext);
            return null;
        }, callback);
    }
}
