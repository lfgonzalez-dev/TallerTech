package com.tallertech.backend.repository;

import com.google.api.core.ApiFuture;
import com.google.api.gax.rpc.ApiException;
import com.google.api.gax.rpc.StatusCode;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.QuerySnapshot;
import com.google.cloud.firestore.Transaction;
import com.tallertech.backend.exception.ConflictException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.function.Supplier;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/** DocumentStore sobre Firestore mediante el Firebase Admin SDK (solo en el backend). */
public class FirestoreDocumentStore implements DocumentStore {
    // El SDK ejecuta el bloque de la transacción en otro hilo: la transacción viaja en un ThreadLocal de ese hilo.
    private static final ThreadLocal<Transaction> CURRENT = new ThreadLocal<>();
    private static final ThreadLocal<List<Runnable>> AFTER_COMMIT = new ThreadLocal<>();
    private final Firestore db;

    public FirestoreDocumentStore(Firestore db) { this.db = db; }

    @Override
    public Map<String, Object> get(String collection, String id) {
        DocumentReference ref = db.collection(collection).document(id);
        Transaction tx = CURRENT.get();
        DocumentSnapshot snapshot = await(tx != null ? tx.get(ref) : ref.get());
        return snapshot.exists() ? snapshot.getData() : null;
    }

    @Override
    public List<Map<String, Object>> list(String collection) { return query(db.collection(collection)); }

    @Override
    public List<Map<String, Object>> whereEqual(String collection, String field, Object value) {
        return query(db.collection(collection).whereEqualTo(field, value));
    }

    @Override
    public List<Map<String, Object>> whereGreaterThan(String collection, String field, long value) {
        return query(db.collection(collection).whereGreaterThan(field, value));
    }

    @Override
    public void create(String collection, String id, Map<String, Object> data) {
        DocumentReference ref = db.collection(collection).document(id);
        Transaction tx = CURRENT.get();
        if (tx != null) tx.create(ref, data);
        else await(ref.create(data));
    }

    @Override
    public void set(String collection, String id, Map<String, Object> data) {
        DocumentReference ref = db.collection(collection).document(id);
        Transaction tx = CURRENT.get();
        if (tx != null) tx.set(ref, data);
        else await(ref.set(data));
    }

    @Override
    public <T> T transaction(Supplier<T> work) {
        if (CURRENT.get() != null) return work.get();
        Thread caller = Thread.currentThread();
        SecurityContext security = SecurityContextHolder.getContext();
        List<Runnable> afterCommit = new ArrayList<>();
        T result = await(db.runTransaction(tx -> {
            boolean otherThread = Thread.currentThread() != caller;
            // Permissions lee el usuario autenticado; se copia al hilo de la transacción.
            if (otherThread) SecurityContextHolder.setContext(security);
            afterCommit.clear(); // un reintento descarta los avisos del intento anterior
            CURRENT.set(tx);
            AFTER_COMMIT.set(afterCommit);
            try {
                return work.get();
            } finally {
                CURRENT.remove();
                AFTER_COMMIT.remove();
                if (otherThread) SecurityContextHolder.clearContext();
            }
        }));
        afterCommit.forEach(Runnable::run);
        return result;
    }

    @Override
    public void afterCommit(Runnable action) {
        List<Runnable> pending = AFTER_COMMIT.get();
        if (pending == null) action.run();
        else pending.add(action);
    }

    private List<Map<String, Object>> query(Query query) {
        Transaction tx = CURRENT.get();
        QuerySnapshot snapshot = await(tx != null ? tx.get(query) : query.get());
        List<Map<String, Object>> result = new ArrayList<>();
        for (QueryDocumentSnapshot doc : snapshot.getDocuments()) result.add(doc.getData());
        return result;
    }

    // Espera el resultado y devuelve sin envolver las excepciones de negocio (404, 409, 403, 400).
    private static <T> T await(ApiFuture<T> future) {
        try {
            return future.get();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Operación de Firestore interrumpida", ex);
        } catch (ExecutionException ex) {
            for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
                if (cause instanceof ApiException api && api.getStatusCode().getCode() == StatusCode.Code.ALREADY_EXISTS)
                    throw new ConflictException("ID ya existe");
                if (cause instanceof io.grpc.StatusRuntimeException grpc && grpc.getStatus().getCode() == io.grpc.Status.Code.ALREADY_EXISTS)
                    throw new ConflictException("ID ya existe");
                if (cause instanceof RuntimeException runtime && runtime.getClass().getName().startsWith("com.tallertech."))
                    throw runtime;
                if (cause instanceof IllegalArgumentException illegal) throw illegal;
            }
            throw new IllegalStateException("Error de Firestore", ex.getCause());
        }
    }
}
