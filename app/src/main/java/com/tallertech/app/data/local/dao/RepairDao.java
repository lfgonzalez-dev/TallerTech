package com.tallertech.app.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.tallertech.app.data.local.entity.RepairEntity;

@Dao
public interface RepairDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(RepairEntity repair);

    @Update
    void update(RepairEntity repair);

    @Query("SELECT * FROM repairs WHERE id = :id LIMIT 1")
    RepairEntity getById(String id);

    @Query("SELECT * FROM repairs WHERE orderId = :orderId LIMIT 1")
    RepairEntity getByOrder(String orderId);

    @Query("DELETE FROM repairs WHERE id = :id")
    void deleteById(String id);
    @Query("SELECT * FROM repairs WHERE syncStatus = 'PENDING'")
    java.util.List<RepairEntity> getPending();

    @Query("SELECT COUNT(*) FROM repairs WHERE syncStatus = :status")
    int countSyncStatus(String status);

    @Query("UPDATE repairs SET syncStatus = :status WHERE id = :id AND updatedAt = :version")
    void setSyncStatus(String id, long version, String status);

    @Query("UPDATE repairs SET syncStatus = 'PENDING' WHERE syncStatus = 'ERROR'")
    void retryErrors();

    // Registros sin resolver (PENDING o ERROR), usados al exportar/descartar en el login.
    @Query("SELECT * FROM repairs WHERE syncStatus IN ('PENDING', 'ERROR')")
    java.util.List<RepairEntity> getUnsynced();

    // Solo borra si la fila sigue en la misma versión y sin sincronizar.
    @Query("DELETE FROM repairs WHERE id = :id AND updatedAt = :version AND syncStatus IN ('PENDING', 'ERROR')")
    int deleteUnsynced(String id, long version);

    // SYNCED que el CASCADE borraría si se descarta su orden sin sincronizar.
    @Query("SELECT COUNT(*) FROM repairs WHERE syncStatus = 'SYNCED' AND orderId IN " +
            "(SELECT id FROM service_orders WHERE syncStatus IN ('PENDING', 'ERROR'))")
    int countSyncedWithUnsyncedParent();
}
