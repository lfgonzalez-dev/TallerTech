package com.tallertech.app.data.local.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.tallertech.app.data.local.entity.EquipmentEntity;

import java.util.List;

@Dao
public interface EquipmentDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(EquipmentEntity equipment);

    @Update
    void update(EquipmentEntity equipment);

    @Delete
    void delete(EquipmentEntity equipment);

    @Query("SELECT * FROM equipment WHERE deletedAt IS NULL ORDER BY brand ASC, model ASC")
    List<EquipmentEntity> getAll();

    @Query("SELECT * FROM equipment WHERE id = :id LIMIT 1")
    EquipmentEntity getById(String id);

    @Query("SELECT * FROM equipment " +
            "WHERE clientId = :clientId AND deletedAt IS NULL " +
            "ORDER BY brand ASC, model ASC")
    List<EquipmentEntity> getByClient(String clientId);

    @Query("SELECT * FROM equipment WHERE serial = :serial LIMIT 1")
    EquipmentEntity getBySerial(String serial);

    @Query("SELECT COUNT(*) FROM equipment WHERE clientId = :clientId AND deletedAt IS NULL")
    int countByClientId(String clientId);

    @Query("SELECT COUNT(*) FROM equipment WHERE deletedAt IS NULL")
    int count();

    @Query("SELECT e.*, c.name AS clientName, COALESCE((SELECT o.status FROM service_orders o " +
            "WHERE o.equipmentId = e.id AND o.deletedAt IS NULL ORDER BY CASE WHEN o.status != 'Completado' THEN 0 ELSE 1 END, " +
            "o.entryDate DESC, o.rowid DESC LIMIT 1), 'Registrado') AS orderStatus " +
            "FROM equipment e JOIN clients c ON c.id = e.clientId WHERE e.deletedAt IS NULL ORDER BY e.brand ASC, e.model ASC")
    List<com.tallertech.app.data.local.EquipmentDetails> getAllDetails();

    // Bloque de la lista de equipos: misma consulta de detalle, filtrada en SQL y con orden estable.
    @Query("SELECT * FROM (SELECT e.*, c.name AS clientName, COALESCE((SELECT o.status FROM service_orders o " +
            "WHERE o.equipmentId = e.id AND o.deletedAt IS NULL ORDER BY CASE WHEN o.status != 'Completado' THEN 0 ELSE 1 END, " +
            "o.entryDate DESC, o.rowid DESC LIMIT 1), 'Registrado') AS orderStatus " +
            "FROM equipment e JOIN clients c ON c.id = e.clientId WHERE e.deletedAt IS NULL) " +
            "WHERE :pattern = '' OR " + com.tallertech.app.data.local.SearchSql.FOLD_OPEN + "IFNULL(type, '') || ' ' || IFNULL(brand, '') || ' ' || IFNULL(model, '') || ' ' || " +
            "IFNULL(serial, '') || ' ' || IFNULL(clientName, '') || ' ' || orderStatus" + com.tallertech.app.data.local.SearchSql.FOLD_CLOSE + " LIKE :pattern ESCAPE '!' " +
            "ORDER BY brand ASC, model ASC, id ASC LIMIT :limit OFFSET :offset")
    List<com.tallertech.app.data.local.EquipmentDetails> getDetailsPage(String pattern, int limit, int offset);
    @Query("SELECT * FROM equipment WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    List<EquipmentEntity> getDeleted();

    @Query("SELECT * FROM equipment WHERE syncStatus = 'PENDING'")
    java.util.List<EquipmentEntity> getPending();

    @Query("SELECT COUNT(*) FROM equipment WHERE syncStatus = :status")
    int countSyncStatus(String status);

    @Query("UPDATE equipment SET syncStatus = :status WHERE id = :id AND updatedAt = :version")
    void setSyncStatus(String id, long version, String status);

    @Query("UPDATE equipment SET syncStatus = 'PENDING' WHERE syncStatus = 'ERROR'")
    void retryErrors();

    // Registros sin resolver (PENDING o ERROR), usados al exportar/descartar en el login.
    @Query("SELECT * FROM equipment WHERE syncStatus IN ('PENDING', 'ERROR')")
    List<EquipmentEntity> getUnsynced();

    // Solo borra si la fila sigue en la misma versión y sin sincronizar.
    @Query("DELETE FROM equipment WHERE id = :id AND updatedAt = :version AND syncStatus IN ('PENDING', 'ERROR')")
    int deleteUnsynced(String id, long version);

    // SYNCED que el CASCADE borraría si se descarta su cliente sin sincronizar.
    @Query("SELECT COUNT(*) FROM equipment WHERE syncStatus = 'SYNCED' AND clientId IN " +
            "(SELECT id FROM clients WHERE syncStatus IN ('PENDING', 'ERROR'))")
    int countSyncedWithUnsyncedParent();
}
