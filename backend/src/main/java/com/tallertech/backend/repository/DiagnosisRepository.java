package com.tallertech.backend.repository;

import com.tallertech.backend.entity.Diagnosis;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Repository;

/** Colección Firestore "diagnoses". Un diagnóstico por orden. */
@Repository
public class DiagnosisRepository extends DocumentRepository<Diagnosis> {
    public DiagnosisRepository(DocumentStore store) { super(store, "diagnoses"); }

    @Override protected Diagnosis newEntity() { return new Diagnosis(); }

    @Override protected void write(Diagnosis e, Map<String, Object> doc) {
        doc.put("orderId", e.getOrderId());
        doc.put("diagnosis", e.getDiagnosis());
        doc.put("observations", e.getObservations());
        doc.put("recommendations", e.getRecommendations());
    }

    @Override protected void read(Map<String, Object> doc, Diagnosis e) {
        e.setOrderId(text(doc, "orderId"));
        e.setDiagnosis(text(doc, "diagnosis"));
        e.setObservations(text(doc, "observations"));
        e.setRecommendations(text(doc, "recommendations"));
    }

    public boolean existsByOrderIdAndIdNot(String orderId, String id) {
        return findBy("orderId", orderId).stream().anyMatch(d -> !d.getId().equals(id));
    }

    public Optional<Diagnosis> findByOrderId(String orderId) { return findBy("orderId", orderId).stream().findFirst(); }
}
