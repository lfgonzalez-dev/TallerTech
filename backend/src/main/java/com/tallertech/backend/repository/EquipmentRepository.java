package com.tallertech.backend.repository;

import com.tallertech.backend.entity.Equipment;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Colección Firestore "equipment". El serial es único aunque el equipo esté eliminado. */
@Repository
public class EquipmentRepository extends DocumentRepository<Equipment> {
    public EquipmentRepository(DocumentStore store) { super(store, "equipment"); }

    @Override protected Equipment newEntity() { return new Equipment(); }

    @Override protected void write(Equipment e, Map<String, Object> doc) {
        doc.put("clientId", e.getClientId());
        doc.put("type", e.getType());
        doc.put("brand", e.getBrand());
        doc.put("model", e.getModel());
        doc.put("serial", e.getSerial());
        doc.put("description", e.getDescription());
    }

    @Override protected void read(Map<String, Object> doc, Equipment e) {
        e.setClientId(text(doc, "clientId"));
        e.setType(text(doc, "type"));
        e.setBrand(text(doc, "brand"));
        e.setModel(text(doc, "model"));
        e.setSerial(text(doc, "serial"));
        e.setDescription(text(doc, "description"));
    }

    public boolean existsBySerialAndIdNot(String serial, String id) {
        return findBy("serial", serial).stream().anyMatch(e -> !e.getId().equals(id));
    }

    public boolean existsByClientIdAndDeletedAtIsNull(String clientId) {
        return findByClientId(clientId).stream().anyMatch(e -> !e.isDeleted());
    }

    public List<Equipment> findByClientId(String clientId) { return findBy("clientId", clientId); }
}
