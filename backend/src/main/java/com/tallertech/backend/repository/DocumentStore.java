package com.tallertech.backend.repository;

import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Almacenamiento remoto de documentos (Firestore en producción). Los repositorios lo usan
 * para leer y escribir; las escrituras de los servicios se agrupan en transacciones.
 */
public interface DocumentStore {
    /** Documento por ID, o null si no existe. */
    Map<String, Object> get(String collection, String id);
    List<Map<String, Object>> list(String collection);
    List<Map<String, Object>> whereEqual(String collection, String field, Object value);
    List<Map<String, Object>> whereGreaterThan(String collection, String field, long value);
    /** Crea el documento; si el ID ya existe lanza ConflictException (nunca sobrescribe). */
    void create(String collection, String id, Map<String, Object> data);
    /** Reemplaza el documento completo. No hay borrado físico: los borrados son lógicos. */
    void set(String collection, String id, Map<String, Object> data);
    /**
     * Ejecuta lecturas y escrituras de forma atómica y serializable. Dentro del bloque, todas las
     * lecturas van antes de las escrituras. El bloque puede repetirse si hay contención.
     */
    <T> T transaction(Supplier<T> work);
    /** Ejecuta la acción cuando la transacción actual confirma (o de inmediato si no hay transacción). */
    void afterCommit(Runnable action);
}
