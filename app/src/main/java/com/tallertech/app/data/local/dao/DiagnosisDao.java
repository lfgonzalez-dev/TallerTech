package com.tallertech.app.data.local.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.tallertech.app.data.local.entity.DiagnosisEntity;

@Dao
public interface DiagnosisDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(DiagnosisEntity diagnosis);

    @Update
    void update(DiagnosisEntity diagnosis);

    @Query("SELECT * FROM diagnoses WHERE id = :id LIMIT 1")
    DiagnosisEntity getById(String id);

    @Query("SELECT * FROM diagnoses WHERE orderId = :orderId LIMIT 1")
    DiagnosisEntity getByOrder(String orderId);

    @Query("DELETE FROM diagnoses WHERE id = :id")
    void deleteById(String id);
    @Query("SELECT * FROM diagnoses WHERE syncStatus = 'PENDING'")
    java.util.List<DiagnosisEntity> getPending();

    @Query("SELECT COUNT(*) FROM diagnoses WHERE syncStatus = :status")
    int countSyncStatus(String status);

    @Query("UPDATE diagnoses SET syncStatus = :status WHERE id = :id AND updatedAt = :version")
    void setSyncStatus(String id, long version, String status);

    @Query("UPDATE diagnoses SET syncStatus = 'PENDING' WHERE syncStatus = 'ERROR'")
    void retryErrors();

    // Registros sin resolver (PENDING o ERROR), usados al exportar/descartar en el login.
    @Query("SELECT * FROM diagnoses WHERE syncStatus IN ('PENDING', 'ERROR')")
    java.util.List<DiagnosisEntity> getUnsynced();

    // Solo borra si la fila sigue en la misma versión y sin sincronizar.
    @Query("DELETE FROM diagnoses WHERE id = :id AND updatedAt = :version AND syncStatus IN ('PENDING', 'ERROR')")
    int deleteUnsynced(String id, long version);

    // SYNCED que el CASCADE borraría si se descarta su orden sin sincronizar.
    @Query("SELECT COUNT(*) FROM diagnoses WHERE syncStatus = 'SYNCED' AND orderId IN " +
            "(SELECT id FROM service_orders WHERE syncStatus IN ('PENDING', 'ERROR'))")
    int countSyncedWithUnsyncedParent();
}
