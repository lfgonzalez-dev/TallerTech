package com.tallertech.app.data.local.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.tallertech.app.data.local.entity.ServiceOrderEntity;

import java.util.List;

@Dao
public interface ServiceOrderDao {
    // Historial filtrado en Room sobre todas las órdenes no eliminadas: estados (todos o la lista),
    // rango de fechas de ingreso y texto en código, cliente, equipo, técnico, diagnóstico y reparación.
    String HISTORY_FROM = "FROM service_orders o " +
            "JOIN clients c ON c.id = o.clientId JOIN equipment e ON e.id = o.equipmentId " +
            "LEFT JOIN diagnoses d ON d.orderId = o.id AND d.deletedAt IS NULL LEFT JOIN repairs r ON r.orderId = o.id AND r.deletedAt IS NULL " +
            "WHERE o.deletedAt IS NULL AND (:allStatuses OR o.status IN (:statuses)) " +
            "AND o.entryDate BETWEEN :from AND :to AND (:pattern = '' OR " + com.tallertech.app.data.local.SearchSql.FOLD_OPEN +
            "IFNULL(o.code, '') || ' ' || IFNULL(c.name, '') || ' ' || IFNULL(e.brand, '') || ' ' || IFNULL(e.model, '') || ' ' || " +
            "IFNULL(o.technician, '') || ' ' || IFNULL(d.diagnosis, '') || ' ' || IFNULL(r.repair, '')" +
            com.tallertech.app.data.local.SearchSql.FOLD_CLOSE + " LIKE :pattern ESCAPE '!') ";

    @Query("SELECT o.id AS orderId, o.code, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName, " +
            "o.entryDate, o.status, o.technician, d.diagnosis, r.repair " + HISTORY_FROM +
            "ORDER BY o.entryDate DESC, o.id LIMIT :limit OFFSET :offset")
    java.util.List<com.tallertech.app.data.local.HistoryEntry> getHistoryPage(boolean allStatuses, java.util.List<String> statuses,
            long from, long to, String pattern, int limit, int offset);

    @Query("SELECT COUNT(DISTINCT o.id) " + HISTORY_FROM)
    int countHistory(boolean allStatuses, java.util.List<String> statuses, long from, long to, String pattern);

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(ServiceOrderEntity order);

    @Update
    void update(ServiceOrderEntity order);

    @Delete
    void delete(ServiceOrderEntity order);

    @Query("SELECT * FROM service_orders WHERE deletedAt IS NULL ORDER BY entryDate DESC")
    List<ServiceOrderEntity> getAll();

    @Query("SELECT * FROM service_orders WHERE id = :id LIMIT 1")
    ServiceOrderEntity getById(String id);

    @Query("SELECT * FROM service_orders WHERE code = :code LIMIT 1")
    ServiceOrderEntity getByCode(String code);

    @Query("SELECT * FROM service_orders " +
            "WHERE status = :status AND deletedAt IS NULL " +
            "ORDER BY entryDate DESC")
    List<ServiceOrderEntity> getByStatus(String status);

    @Query("SELECT * FROM service_orders " +
            "WHERE clientId = :clientId AND deletedAt IS NULL " +
            "ORDER BY entryDate DESC")
    List<ServiceOrderEntity> getByClient(String clientId);

    @Query("SELECT * FROM service_orders " +
            "WHERE equipmentId = :equipmentId AND deletedAt IS NULL " +
            "ORDER BY entryDate DESC")
    List<ServiceOrderEntity> getByEquipment(String equipmentId);

    @Query("UPDATE service_orders " +
            "SET status = :status, " +
            "updatedAt = :updatedAt, " +
            "syncStatus = 'PENDING' " +
            "WHERE id = :orderId")
    void updateStatus(
            String orderId,
            String status,
            long updatedAt
    );

    @Query("SELECT COUNT(*) FROM service_orders WHERE deletedAt IS NULL")
    int count();

    @Query("SELECT COUNT(*) FROM service_orders WHERE entryDate >= :since AND deletedAt IS NULL")
    int countRecent(long since);

    @Query("SELECT o.*, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName " +
            "FROM service_orders o JOIN clients c ON c.id = o.clientId " +
            "JOIN equipment e ON e.id = o.equipmentId WHERE o.deletedAt IS NULL ORDER BY o.entryDate DESC, o.rowid DESC")
    List<com.tallertech.app.data.local.OrderDetails> getAllDetails();

    // Bloque de la lista de órdenes: estado (vacío = todas) y búsqueda en SQL, orden estable.
    @Query("SELECT o.*, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName " +
            "FROM service_orders o JOIN clients c ON c.id = o.clientId " +
            "JOIN equipment e ON e.id = o.equipmentId WHERE o.deletedAt IS NULL " +
            "AND (:status = '' OR o.status = :status) AND (:pattern = '' OR " + com.tallertech.app.data.local.SearchSql.FOLD_OPEN + "IFNULL(o.code, '') || ' ' || " +
            "IFNULL(c.name, '') || ' ' || IFNULL(e.brand, '') || ' ' || IFNULL(e.model, '') || ' ' || " +
            "IFNULL(o.issue, '') || ' ' || IFNULL(o.technician, '')" + com.tallertech.app.data.local.SearchSql.FOLD_CLOSE + " LIKE :pattern ESCAPE '!') " +
            "ORDER BY o.entryDate DESC, o.rowid DESC LIMIT :limit OFFSET :offset")
    List<com.tallertech.app.data.local.OrderDetails> getDetailsPage(String status, String pattern, int limit, int offset);

    @Query("SELECT o.*, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName " +
            "FROM service_orders o JOIN clients c ON c.id = o.clientId " +
            "JOIN equipment e ON e.id = o.equipmentId WHERE o.id = :id")
    com.tallertech.app.data.local.OrderDetails getDetails(String id);

    @Query("SELECT o.*, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName " +
            "FROM service_orders o JOIN clients c ON c.id = o.clientId " +
            "JOIN equipment e ON e.id = o.equipmentId WHERE o.deletedAt IS NULL " +
            "ORDER BY o.entryDate DESC, o.rowid DESC LIMIT 1")
    com.tallertech.app.data.local.OrderDetails getLatestDetails();

    @Query("SELECT o.*, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName " +
            "FROM service_orders o JOIN clients c ON c.id = o.clientId " +
            "JOIN equipment e ON e.id = o.equipmentId WHERE o.clientId = :clientId AND o.deletedAt IS NULL " +
            "ORDER BY o.entryDate DESC, o.rowid DESC LIMIT 1")
    com.tallertech.app.data.local.OrderDetails getLatestByClient(String clientId);

    @Query("SELECT COUNT(*) FROM service_orders WHERE status != 'Completado' AND deletedAt IS NULL")
    int countActive();

    @Query("SELECT COUNT(DISTINCT equipmentId) FROM service_orders WHERE status != 'Completado' AND deletedAt IS NULL")
    int countActiveEquipment();

    @Query("SELECT COUNT(DISTINCT equipmentId) FROM service_orders WHERE status = 'En reparación' AND deletedAt IS NULL")
    int countRepairEquipment();

    // Un equipo está listo si tiene servicios completados y ninguno activo.
    @Query("SELECT COUNT(DISTINCT o.equipmentId) FROM service_orders o " +
            "WHERE o.status = 'Completado' AND o.deletedAt IS NULL AND NOT EXISTS " +
            "(SELECT 1 FROM service_orders a WHERE a.equipmentId = o.equipmentId AND a.status != 'Completado' AND a.deletedAt IS NULL)")
    int countReadyEquipment();

    @Query("SELECT status FROM service_orders WHERE equipmentId = :equipmentId AND deletedAt IS NULL " +
            "ORDER BY CASE WHEN status != 'Completado' THEN 0 ELSE 1 END, entryDate DESC, rowid DESC LIMIT 1")
    String getEquipmentStatus(String equipmentId);
    @Query("SELECT o.*, c.name AS clientName, e.brand || ' ' || e.model AS equipmentName " +
            "FROM service_orders o JOIN clients c ON c.id = o.clientId " +
            "JOIN equipment e ON e.id = o.equipmentId WHERE o.deletedAt IS NOT NULL ORDER BY o.deletedAt DESC")
    List<com.tallertech.app.data.local.OrderDetails> getDeletedDetails();

    @Query("SELECT * FROM service_orders WHERE syncStatus = 'PENDING'")
    java.util.List<ServiceOrderEntity> getPending();

    @Query("SELECT COUNT(*) FROM service_orders WHERE syncStatus = :status")
    int countSyncStatus(String status);

    @Query("UPDATE service_orders SET syncStatus = :status WHERE id = :id AND updatedAt = :version")
    void setSyncStatus(String id, long version, String status);

    @Query("UPDATE service_orders SET syncStatus = 'PENDING' WHERE syncStatus = 'ERROR'")
    void retryErrors();

    // Registros sin resolver (PENDING o ERROR), usados al exportar/descartar en el login.
    @Query("SELECT * FROM service_orders WHERE syncStatus IN ('PENDING', 'ERROR')")
    List<ServiceOrderEntity> getUnsynced();

    // Solo borra si la fila sigue en la misma versión y sin sincronizar.
    @Query("DELETE FROM service_orders WHERE id = :id AND updatedAt = :version AND syncStatus IN ('PENDING', 'ERROR')")
    int deleteUnsynced(String id, long version);

    // SYNCED que el CASCADE borraría si se descarta su cliente o equipo sin sincronizar.
    @Query("SELECT COUNT(*) FROM service_orders WHERE syncStatus = 'SYNCED' AND (" +
            "clientId IN (SELECT id FROM clients WHERE syncStatus IN ('PENDING', 'ERROR')) OR " +
            "equipmentId IN (SELECT id FROM equipment WHERE syncStatus IN ('PENDING', 'ERROR')))")
    int countSyncedWithUnsyncedParent();
}
