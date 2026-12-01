package com.tallertech.backend;

import com.tallertech.backend.exception.ConflictException;
import com.tallertech.backend.repository.DocumentStore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * DocumentStore en memoria solo para pruebas (perfil "test"). Imita lo que el código usa de Firestore:
 * crear sin sobrescribir, transacciones serializables (un bloqueo global) y escrituras que se
 * descartan si el bloque lanza una excepción.
 */
public class InMemoryDocumentStore implements DocumentStore {
    private final Map<String, Map<String, Map<String, Object>>> collections = new HashMap<>();
    private final ReentrantLock lock = new ReentrantLock();
    private final ThreadLocal<List<Runnable>> pendingWrites = new ThreadLocal<>();
    private final ThreadLocal<List<Runnable>> afterCommit = new ThreadLocal<>();

    @Configuration
    @Profile("test")
    static class Config {
        @Bean InMemoryDocumentStore documentStore() { return new InMemoryDocumentStore(); }
    }

    public void clear() { locked(() -> { collections.clear(); return null; }); }

    /** Solo pruebas: simula un documento eliminado fuera de la API. */
    public void remove(String collection, String id) { locked(() -> collection(collection).remove(id)); }

    @Override public Map<String, Object> get(String collection, String id) {
        return locked(() -> copy(collection(collection).get(id)));
    }

    @Override public List<Map<String, Object>> list(String collection) {
        return locked(() -> collection(collection).values().stream().map(InMemoryDocumentStore::copy).toList());
    }

    @Override public List<Map<String, Object>> whereEqual(String collection, String field, Object value) {
        return locked(() -> collection(collection).values().stream()
                .filter(d -> Objects.equals(d.get(field), value)).map(InMemoryDocumentStore::copy).toList());
    }

    @Override public List<Map<String, Object>> whereGreaterThan(String collection, String field, long value) {
        return locked(() -> collection(collection).values().stream()
                .filter(d -> d.get(field) instanceof Number n && n.longValue() > value).map(InMemoryDocumentStore::copy).toList());
    }

    @Override public void create(String collection, String id, Map<String, Object> data) {
        Map<String, Object> doc = copy(data);
        write(() -> {
            if (collection(collection).containsKey(id)) throw new ConflictException("ID ya existe");
            collection(collection).put(id, doc);
        });
    }

    @Override public void set(String collection, String id, Map<String, Object> data) {
        Map<String, Object> doc = copy(data);
        write(() -> collection(collection).put(id, doc));
    }

    @Override public <T> T transaction(Supplier<T> work) {
        if (pendingWrites.get() != null) return work.get();
        List<Runnable> writes = new ArrayList<>(), after = new ArrayList<>();
        lock.lock();
        try {
            pendingWrites.set(writes);
            afterCommit.set(after);
            T result = work.get();
            // Como en Firestore, las escrituras se aplican al confirmar; create falla si el ID ya existe.
            pendingWrites.remove();
            writes.forEach(Runnable::run);
            after.forEach(Runnable::run);
            return result;
        } finally {
            pendingWrites.remove();
            afterCommit.remove();
            lock.unlock();
        }
    }

    @Override public void afterCommit(Runnable action) {
        List<Runnable> after = afterCommit.get();
        if (after == null) action.run();
        else after.add(action);
    }

    private void write(Runnable action) {
        List<Runnable> writes = pendingWrites.get();
        if (writes != null) writes.add(action);
        else locked(() -> { action.run(); return null; });
    }

    private Map<String, Map<String, Object>> collection(String name) {
        return collections.computeIfAbsent(name, n -> new LinkedHashMap<>());
    }

    private <T> T locked(Supplier<T> work) {
        lock.lock();
        try { return work.get(); } finally { lock.unlock(); }
    }

    private static Map<String, Object> copy(Map<String, Object> doc) { return doc == null ? null : new HashMap<>(doc); }
}
