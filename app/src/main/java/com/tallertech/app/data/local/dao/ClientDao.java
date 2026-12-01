package com.tallertech.app.data.local.dao;

import androidx.room.Dao;
import androidx.room.Delete;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;

import com.tallertech.app.data.local.entity.ClientEntity;

import java.util.List;

@Dao
public interface ClientDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    void insert(ClientEntity client);

    @Update
    void update(ClientEntity client);

    @Delete
    void delete(ClientEntity client);

    @Query("SELECT * FROM clients WHERE deletedAt IS NULL ORDER BY name ASC")
    List<ClientEntity> getAll();

    @Query("SELECT * FROM clients WHERE id = :id LIMIT 1")
    ClientEntity getById(String id);

    @Query("SELECT * FROM clients " +
            "WHERE deletedAt IS NULL AND (name LIKE '%' || :query || '%' " +
            "OR phone LIKE '%' || :query || '%' " +
            "OR email LIKE '%' || :query || '%') " +
            "ORDER BY name ASC")
    List<ClientEntity> search(String query);

    @Query("SELECT COUNT(*) FROM clients WHERE deletedAt IS NULL")
    int count();

    // Bloque de la lista de clientes: búsqueda sobre todos los registros y orden estable (nombre + id).
    @Query("SELECT c.*, (SELECT COUNT(*) FROM equipment e WHERE e.clientId = c.id AND e.deletedAt IS NULL) AS equipmentCount " +
            "FROM clients c WHERE c.deletedAt IS NULL AND (:pattern = '' OR " +
            "" + com.tallertech.app.data.local.SearchSql.FOLD_OPEN + "IFNULL(c.name, '') || ' ' || IFNULL(c.phone, '') || ' · ' || IFNULL(c.email, '')" + com.tallertech.app.data.local.SearchSql.FOLD_CLOSE + " LIKE :pattern ESCAPE '!') " +
            "ORDER BY c.name ASC, c.id ASC LIMIT :limit OFFSET :offset")
    List<com.tallertech.app.data.local.ClientListItem> getPage(String pattern, int limit, int offset);
    // Registros eliminados lógicamente (vista "Eliminados").
    @Query("SELECT * FROM clients WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC")
    List<ClientEntity> getDeleted();

    @Query("SELECT * FROM clients WHERE syncStatus = 'PENDING'")
    java.util.List<ClientEntity> getPending();

    @Query("SELECT COUNT(*) FROM clients WHERE syncStatus = :status")
    int countSyncStatus(String status);

    @Query("UPDATE clients SET syncStatus = :status WHERE id = :id AND updatedAt = :version")
    void setSyncStatus(String id, long version, String status);

    @Query("UPDATE clients SET syncStatus = 'PENDING' WHERE syncStatus = 'ERROR'")
    void retryErrors();

    // Registros sin resolver (PENDING o ERROR), usados al exportar/descartar en el login.
    @Query("SELECT * FROM clients WHERE syncStatus IN ('PENDING', 'ERROR')")
    List<ClientEntity> getUnsynced();

    // Solo borra si la fila sigue en la misma versión y sin sincronizar.
    @Query("DELETE FROM clients WHERE id = :id AND updatedAt = :version AND syncStatus IN ('PENDING', 'ERROR')")
    int deleteUnsynced(String id, long version);
}
