package com.tallertech.app.data.sync;

import com.tallertech.app.data.local.TallerTechDatabase;
import com.tallertech.app.data.local.entity.*;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Registros locales PENDING/ERROR de la cuenta anterior: conteo, exportación a JSON y descarte.
 * Solo se usa desde el login cuando esa cuenta no puede volver a autenticarse.
 */
public final class UnsyncedRecords {
    /** Los registros tienen dependencias SYNCED; el CASCADE de Room las borraría. */
    public static final class UnsafeDiscardException extends IllegalStateException {
        UnsafeDiscardException() { super("Registros sincronizados dependen de los pendientes"); }
    }
    /** Los registros cambiaron entre la exportación y el descarte. */
    public static final class ChangedException extends IllegalStateException {
        ChangedException() { super("Los registros cambiaron desde la exportación"); }
    }

    /** Copia exacta de lo exportado; el descarte solo borra estas versiones. */
    public static final class Snapshot {
        final List<ClientEntity> clients;
        final List<EquipmentEntity> equipment;
        final List<ServiceOrderEntity> orders;
        final List<DiagnosisEntity> diagnoses;
        final List<RepairEntity> repairs;
        Snapshot(TallerTechDatabase db) {
            clients = db.clientDao().getUnsynced();
            equipment = db.equipmentDao().getUnsynced();
            orders = db.serviceOrderDao().getUnsynced();
            diagnoses = db.diagnosisDao().getUnsynced();
            repairs = db.repairDao().getUnsynced();
        }
        public int size() {
            return clients.size() + equipment.size() + orders.size() + diagnoses.size() + repairs.size();
        }
        private Set<String> keys() {
            Set<String> keys = new HashSet<>();
            for (ClientEntity e : clients) keys.add(key("Client", e.getId(), e.getUpdatedAt(), e.getSyncStatus()));
            for (EquipmentEntity e : equipment) keys.add(key("Equipment", e.getId(), e.getUpdatedAt(), e.getSyncStatus()));
            for (ServiceOrderEntity e : orders) keys.add(key("ServiceOrder", e.getId(), e.getUpdatedAt(), e.getSyncStatus()));
            for (DiagnosisEntity e : diagnoses) keys.add(key("Diagnosis", e.getId(), e.getUpdatedAt(), e.getSyncStatus()));
            for (RepairEntity e : repairs) keys.add(key("Repair", e.getId(), e.getUpdatedAt(), e.getSyncStatus()));
            return keys;
        }
        private static String key(String resource, String id, long version, String status) {
            return resource + "|" + id + "|" + version + "|" + status;
        }
    }

    private final TallerTechDatabase db;
    public UnsyncedRecords(TallerTechDatabase db) { this.db = db; }

    /** {pendientes, errores} de los cinco recursos sincronizables. */
    public int[] counts() {
        int[] counts = new int[2];
        db.runInTransaction(() -> {
            counts[0] = SyncRepository.count(db, SyncStatus.PENDING);
            counts[1] = SyncRepository.count(db, SyncStatus.ERROR);
        });
        return counts;
    }

    /** Escribe el JSON completo y devuelve la copia exportada. Si falla, no devuelve nada. */
    public Snapshot export(OutputStream out, String ownerUserId) throws IOException {
        Snapshot snapshot = db.runInTransaction(() -> new Snapshot(db));
        try {
            JSONArray records = new JSONArray();
            for (ClientEntity e : snapshot.clients) records.put(record("Client", "clients", e.getId(), e.getUpdatedAt(), e.getSyncStatus(), new JSONObject()
                    .put("name", e.getName()).put("phone", e.getPhone()).put("email", e.getEmail())
                    .put("address", e.getAddress()).put("notes", e.getNotes())));
            for (EquipmentEntity e : snapshot.equipment) records.put(record("Equipment", "equipment", e.getId(), e.getUpdatedAt(), e.getSyncStatus(), new JSONObject()
                    .put("clientId", e.getClientId()).put("type", e.getType()).put("brand", e.getBrand())
                    .put("model", e.getModel()).put("serial", e.getSerial()).put("description", e.getDescription())));
            for (ServiceOrderEntity e : snapshot.orders) records.put(record("ServiceOrder", "service_orders", e.getId(), e.getUpdatedAt(), e.getSyncStatus(), new JSONObject()
                    .put("code", e.getCode()).put("clientId", e.getClientId()).put("equipmentId", e.getEquipmentId())
                    .put("issue", e.getIssue()).put("entryDate", e.getEntryDate())
                    .put("technician", e.getTechnician()).put("status", e.getStatus())));
            for (DiagnosisEntity e : snapshot.diagnoses) records.put(record("Diagnosis", "diagnoses", e.getId(), e.getUpdatedAt(), e.getSyncStatus(), new JSONObject()
                    .put("orderId", e.getOrderId()).put("diagnosis", e.getDiagnosis())
                    .put("observations", e.getObservations()).put("recommendations", e.getRecommendations())));
            for (RepairEntity e : snapshot.repairs) records.put(record("Repair", "repairs", e.getId(), e.getUpdatedAt(), e.getSyncStatus(), new JSONObject()
                    .put("orderId", e.getOrderId()).put("repair", e.getRepair())
                    .put("parts", e.getParts()).put("observations", e.getObservations())));
            JSONObject root = new JSONObject()
                    .put("format", "tallertech-unsynced-export")
                    .put("formatVersion", 1)
                    .put("exportedAt", System.currentTimeMillis())
                    .put("ownerUserId", ownerUserId == null ? JSONObject.NULL : ownerUserId)
                    // Room no distingue creación de edición y no existen borrados pendientes:
                    // cada fila completa se recupera reinsertándola como PENDING.
                    .put("operationModel", "UPSERT: fila completa; el servidor decide creación o edición por id. Sin borrados pendientes.")
                    .put("recordCount", snapshot.size())
                    .put("records", records);
            out.write(root.toString(2).getBytes(StandardCharsets.UTF_8));
            out.flush();
        } catch (JSONException ex) {
            throw new IOException("No se pudo generar el JSON", ex);
        }
        return snapshot;
    }

    private static JSONObject record(String resource, String table, String id, long updatedAt, String status, JSONObject data) throws JSONException {
        return new JSONObject().put("resource", resource).put("table", table).put("operation", "UPSERT")
                .put("id", id).put("updatedAt", updatedAt).put("syncStatus", status).put("data", data);
    }

    /**
     * Borra exactamente lo exportado, en una transacción. Si algo cambió, si un registro SYNCED
     * depende de uno descartado o si no se borra todo lo esperado, se revierte y lanza excepción.
     */
    public int discard(Snapshot exported) {
        return db.runInTransaction(() -> {
            if (!new Snapshot(db).keys().equals(exported.keys())) throw new ChangedException();
            if (db.equipmentDao().countSyncedWithUnsyncedParent() + db.serviceOrderDao().countSyncedWithUnsyncedParent()
                    + db.diagnosisDao().countSyncedWithUnsyncedParent() + db.repairDao().countSyncedWithUnsyncedParent() > 0)
                throw new UnsafeDiscardException();
            // De hijos a padres, para que el CASCADE no intervenga.
            int deleted = 0;
            for (RepairEntity e : exported.repairs) deleted += db.repairDao().deleteUnsynced(e.getId(), e.getUpdatedAt());
            for (DiagnosisEntity e : exported.diagnoses) deleted += db.diagnosisDao().deleteUnsynced(e.getId(), e.getUpdatedAt());
            for (ServiceOrderEntity e : exported.orders) deleted += db.serviceOrderDao().deleteUnsynced(e.getId(), e.getUpdatedAt());
            for (EquipmentEntity e : exported.equipment) deleted += db.equipmentDao().deleteUnsynced(e.getId(), e.getUpdatedAt());
            for (ClientEntity e : exported.clients) deleted += db.clientDao().deleteUnsynced(e.getId(), e.getUpdatedAt());
            if (deleted != exported.size()) throw new ChangedException();
            return deleted;
        });
    }
}
