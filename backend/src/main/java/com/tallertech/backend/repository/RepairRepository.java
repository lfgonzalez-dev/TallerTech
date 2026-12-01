package com.tallertech.backend.repository;

import com.tallertech.backend.entity.Repair;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Colección Firestore "repairs". Una reparación por orden. */
@Repository
public class RepairRepository extends DocumentRepository<Repair> {
    public RepairRepository(DocumentStore store) { super(store, "repairs"); }

    @Override protected Repair newEntity() { return new Repair(); }

    @Override protected void write(Repair e, Map<String, Object> doc) {
        doc.put("orderId", e.getOrderId());
        doc.put("repair", e.getRepair());
        doc.put("parts", e.getParts());
        doc.put("observations", e.getObservations());
    }

    @Override protected void read(Map<String, Object> doc, Repair e) {
        e.setOrderId(text(doc, "orderId"));
        e.setRepair(text(doc, "repair"));
        e.setParts(text(doc, "parts"));
        e.setObservations(text(doc, "observations"));
    }

    public boolean existsByOrderIdAndIdNot(String orderId, String id) {
        return findBy("orderId", orderId).stream().anyMatch(r -> !r.getId().equals(id));
    }

    public Optional<Repair> findByOrderId(String orderId) { return findBy("orderId", orderId).stream().findFirst(); }
}
