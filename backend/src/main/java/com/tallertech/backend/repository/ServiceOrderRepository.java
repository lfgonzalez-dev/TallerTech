package com.tallertech.backend.repository;

import com.tallertech.backend.entity.ServiceOrder;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Colección Firestore "service_orders". El código es único aunque la orden esté eliminada. */
@Repository
public class ServiceOrderRepository extends DocumentRepository<ServiceOrder> {
    public ServiceOrderRepository(DocumentStore store) { super(store, "service_orders"); }

    @Override protected ServiceOrder newEntity() { return new ServiceOrder(); }

    @Override protected void write(ServiceOrder e, Map<String, Object> doc) {
        doc.put("code", e.getCode());
        doc.put("clientId", e.getClientId());
        doc.put("equipmentId", e.getEquipmentId());
        doc.put("issue", e.getIssue());
        doc.put("entryDate", e.getEntryDate());
        doc.put("technician", e.getTechnician());
        doc.put("status", e.getStatus());
    }

    @Override protected void read(Map<String, Object> doc, ServiceOrder e) {
        e.setCode(text(doc, "code"));
        e.setClientId(text(doc, "clientId"));
        e.setEquipmentId(text(doc, "equipmentId"));
        e.setIssue(text(doc, "issue"));
        e.setEntryDate(optionalNumber(doc, "entryDate"));
        e.setTechnician(text(doc, "technician"));
        e.setStatus(text(doc, "status"));
    }

    public boolean existsByCodeAndIdNot(String code, String id) {
        return findBy("code", code).stream().anyMatch(o -> !o.getId().equals(id));
    }

    public Optional<ServiceOrder> findByCode(String code) { return findBy("code", code).stream().findFirst(); }

    public List<ServiceOrder> findByClientId(String clientId) { return findBy("clientId", clientId); }

    public List<ServiceOrder> findByEquipmentId(String equipmentId) { return findBy("equipmentId", equipmentId); }

    public boolean existsByEquipmentId(String equipmentId) { return !findByEquipmentId(equipmentId).isEmpty(); }

    public boolean existsByEquipmentIdAndDeletedAtIsNull(String equipmentId) {
        return findByEquipmentId(equipmentId).stream().anyMatch(o -> !o.isDeleted());
    }

    public boolean existsByClientIdAndDeletedAtIsNull(String clientId) {
        return findByClientId(clientId).stream().anyMatch(o -> !o.isDeleted());
    }
}
