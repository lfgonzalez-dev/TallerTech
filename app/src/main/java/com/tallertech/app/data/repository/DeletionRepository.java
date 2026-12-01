package com.tallertech.app.data.repository;

import android.content.Context;
import com.tallertech.app.data.local.OrderDetails;
import com.tallertech.app.data.local.TallerTechDatabase;
import com.tallertech.app.data.local.entity.ClientEntity;
import com.tallertech.app.data.local.entity.EquipmentEntity;
import com.tallertech.app.data.local.entity.ServiceOrderEntity;
import com.tallertech.app.data.sync.LastWriteWins;
import com.tallertech.app.data.sync.SyncManager;
import com.tallertech.app.data.sync.SyncStatus;
import java.util.List;

/**
 * Eliminación lógica y restauración. Nunca borra filas: marca deletedAt y la sincroniza como un
 * cambio PENDING más. El servidor vuelve a validar permisos y dependencias.
 */
public final class DeletionRepository {
    public static final class Deleted {
        public List<ClientEntity> clients;
        public List<EquipmentEntity> equipment;
        public List<OrderDetails> orders;
    }

    private final Context syncContext;
    private final TallerTechDatabase db;

    public DeletionRepository(Context context) {
        syncContext = context.getApplicationContext();
        db = TallerTechDatabase.getInstance(context);
    }

    public static boolean canRestore() { return UserRepository.isAdmin(AuthRepository.getCurrentUser()); }
    public static boolean canDeleteOrders() { return UserRepository.isAdmin(AuthRepository.getCurrentUser()); }

    public void loadDeleted(ResultCallback<Deleted> callback) {
        RepositoryExecutor.run(() -> {
            Deleted deleted = new Deleted();
            db.runInTransaction(() -> {
                deleted.clients = db.clientDao().getDeleted();
                deleted.equipment = db.equipmentDao().getDeleted();
                deleted.orders = db.serviceOrderDao().getDeletedDetails();
            });
            return deleted;
        }, callback);
    }

    public void deleteClient(String id, ResultCallback<Void> callback) {
        write(() -> {
            UserRepository.requireClientsAndEquipmentPermission();
            ClientEntity client = active(db.clientDao().getById(id), "El cliente");
            if (db.equipmentDao().countByClientId(id) > 0 || !db.serviceOrderDao().getByClient(id).isEmpty())
                throw new IllegalStateException("No se puede eliminar: el cliente tiene equipos u órdenes activos");
            long time = LastWriteWins.nextLocalTimestamp(client.getUpdatedAt());
            client.setDeletedAt(time); client.setDeletedBy(currentUserId()); client.setRestoreRequested(false);
            client.setUpdatedAt(time); client.setSyncStatus(SyncStatus.PENDING);
            db.clientDao().update(client);
        }, callback);
    }

    public void deleteEquipment(String id, ResultCallback<Void> callback) {
        write(() -> {
            UserRepository.requireClientsAndEquipmentPermission();
            EquipmentEntity equipment = active(db.equipmentDao().getById(id), "El equipo");
            if (!db.serviceOrderDao().getByEquipment(id).isEmpty())
                throw new IllegalStateException("No se puede eliminar: el equipo tiene órdenes activas");
            long time = LastWriteWins.nextLocalTimestamp(equipment.getUpdatedAt());
            equipment.setDeletedAt(time); equipment.setDeletedBy(currentUserId()); equipment.setRestoreRequested(false);
            equipment.setUpdatedAt(time); equipment.setSyncStatus(SyncStatus.PENDING);
            db.equipmentDao().update(equipment);
        }, callback);
    }

    /** Solo administradores. Diagnóstico y reparación se conservan y quedan ocultos con la orden. */
    public void deleteOrder(String id, ResultCallback<Void> callback) {
        write(() -> {
            if (!canDeleteOrders()) throw new SecurityException("Solo un administrador puede eliminar órdenes");
            ServiceOrderEntity order = active(db.serviceOrderDao().getById(id), "La orden");
            long time = LastWriteWins.nextLocalTimestamp(order.getUpdatedAt());
            order.setDeletedAt(time); order.setDeletedBy(currentUserId()); order.setRestoreRequested(false);
            order.setUpdatedAt(time); order.setSyncStatus(SyncStatus.PENDING);
            db.serviceOrderDao().update(order);
        }, callback);
    }

    public void restoreClient(String id, ResultCallback<Void> callback) {
        write(() -> {
            requireRestorePermission();
            ClientEntity client = deleted(db.clientDao().getById(id));
            long time = LastWriteWins.nextLocalTimestamp(client.getUpdatedAt());
            client.setDeletedAt(null); client.setDeletedBy(null); client.setRestoreRequested(true);
            client.setUpdatedAt(time); client.setSyncStatus(SyncStatus.PENDING);
            db.clientDao().update(client);
        }, callback);
    }

    public void restoreEquipment(String id, ResultCallback<Void> callback) {
        write(() -> {
            requireRestorePermission();
            EquipmentEntity equipment = deleted(db.equipmentDao().getById(id));
            ClientEntity client = db.clientDao().getById(equipment.getClientId());
            if (client == null || client.getDeletedAt() != null)
                throw new IllegalStateException("Restaura primero el cliente de este equipo");
            long time = LastWriteWins.nextLocalTimestamp(equipment.getUpdatedAt());
            equipment.setDeletedAt(null); equipment.setDeletedBy(null); equipment.setRestoreRequested(true);
            equipment.setUpdatedAt(time); equipment.setSyncStatus(SyncStatus.PENDING);
            db.equipmentDao().update(equipment);
        }, callback);
    }

    public void restoreOrder(String id, ResultCallback<Void> callback) {
        write(() -> {
            requireRestorePermission();
            ServiceOrderEntity order = deleted(db.serviceOrderDao().getById(id));
            ClientEntity client = db.clientDao().getById(order.getClientId());
            EquipmentEntity equipment = db.equipmentDao().getById(order.getEquipmentId());
            if (client == null || client.getDeletedAt() != null || equipment == null || equipment.getDeletedAt() != null)
                throw new IllegalStateException("Restaura primero el cliente y el equipo de esta orden");
            long time = LastWriteWins.nextLocalTimestamp(order.getUpdatedAt());
            order.setDeletedAt(null); order.setDeletedBy(null); order.setRestoreRequested(true);
            order.setUpdatedAt(time); order.setSyncStatus(SyncStatus.PENDING);
            db.serviceOrderDao().update(order);
        }, callback);
    }

    private void write(Runnable change, ResultCallback<Void> callback) {
        RepositoryExecutor.run(() -> {
            db.runInTransaction(change);
            SyncManager.request(syncContext);
            return null;
        }, callback);
    }

    // Provisional hasta la confirmación del servidor, que guarda el mismo ID desde el token.
    private static String currentUserId() {
        var user = AuthRepository.getCurrentUser();
        return user == null ? null : user.id;
    }

    private static void requireRestorePermission() {
        if (!canRestore()) throw new SecurityException("Solo un administrador puede restaurar registros");
    }

    private static <T> T active(T entity, String label) {
        if (entity == null) throw new IllegalArgumentException(label + " no existe");
        Long deletedAt = entity instanceof ClientEntity ? ((ClientEntity) entity).getDeletedAt()
                : entity instanceof EquipmentEntity ? ((EquipmentEntity) entity).getDeletedAt()
                : ((ServiceOrderEntity) entity).getDeletedAt();
        if (deletedAt != null) throw new IllegalStateException(label + " ya está eliminado");
        return entity;
    }

    private static <T> T deleted(T entity) {
        if (entity == null) throw new IllegalArgumentException("El registro no existe");
        return entity;
    }
}
