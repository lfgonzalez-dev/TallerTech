package com.tallertech.backend.repository;

import com.tallertech.backend.entity.BaseEntity;
import com.tallertech.backend.entity.SyncedEntity;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Base de los repositorios: convierte entidades en documentos de una colección y viceversa. */
public abstract class DocumentRepository<T extends BaseEntity> {
    protected final DocumentStore store;
    private final String collection;

    protected DocumentRepository(DocumentStore store, String collection) {
        this.store = store; this.collection = collection;
    }

    protected abstract T newEntity();
    protected abstract void write(T entity, Map<String, Object> doc);
    protected abstract void read(Map<String, Object> doc, T entity);

    public Optional<T> findById(String id) {
        return Optional.ofNullable(store.get(collection, id)).map(this::toEntity);
    }

    /** Dentro de una transacción, Firestore protege el documento leído hasta confirmar. */
    public Optional<T> findLockedById(String id) { return findById(id); }

    public boolean existsById(String id) { return store.get(collection, id) != null; }

    public List<T> findAll() { return store.list(collection).stream().map(this::toEntity).toList(); }

    /** Sincronización incremental: incluye los borrados lógicos. */
    public List<T> findByServerUpdatedAtGreaterThan(long since) {
        return store.whereGreaterThan(collection, "serverUpdatedAt", since).stream().map(this::toEntity).toList();
    }

    protected List<T> findBy(String field, Object value) {
        return store.whereEqual(collection, field, value).stream().map(this::toEntity).toList();
    }

    /** Una entidad nueva se crea sin sobrescribir; una leída se reemplaza. */
    public T save(T entity) {
        Map<String, Object> doc = new HashMap<>();
        doc.put("id", entity.getId());
        doc.put("updatedAt", entity.getUpdatedAt());
        if (entity instanceof SyncedEntity synced) {
            synced.touchServerTime();
            doc.put("deletedAt", synced.getDeletedAt());
            doc.put("deletedBy", synced.getDeletedBy());
            doc.put("serverUpdatedAt", synced.getServerUpdatedAt());
        }
        write(entity, doc);
        if (entity.isNew()) store.create(collection, entity.getId(), doc);
        else store.set(collection, entity.getId(), doc);
        entity.markPersisted();
        return entity;
    }

    private T toEntity(Map<String, Object> doc) {
        T entity = newEntity();
        entity.setId(text(doc, "id"));
        entity.setUpdatedAt(number(doc, "updatedAt", 0));
        if (entity instanceof SyncedEntity synced)
            synced.loadSyncFields(optionalNumber(doc, "deletedAt"), text(doc, "deletedBy"), number(doc, "serverUpdatedAt", 0));
        read(doc, entity);
        entity.markPersisted();
        return entity;
    }

    protected static String text(Map<String, Object> doc, String field) {
        Object value = doc.get(field);
        return value == null ? null : value.toString();
    }

    protected static Long optionalNumber(Map<String, Object> doc, String field) {
        return doc.get(field) instanceof Number n ? n.longValue() : null;
    }

    protected static long number(Map<String, Object> doc, String field, long fallback) {
        Long value = optionalNumber(doc, field);
        return value == null ? fallback : value;
    }
}
