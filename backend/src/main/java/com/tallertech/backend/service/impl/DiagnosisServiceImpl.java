package com.tallertech.backend.service.impl;

import com.tallertech.backend.dto.*;
import com.tallertech.backend.entity.Diagnosis;
import com.tallertech.backend.repository.*;
import com.tallertech.backend.service.*;
import com.tallertech.backend.exception.*;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class DiagnosisServiceImpl implements DiagnosisService {
    private final DiagnosisRepository diagnosisRepository;
    private final ServiceOrderRepository serviceOrderRepository;
    private final ChangeEvents events;

    private final DocumentStore store;

    public DiagnosisServiceImpl(DocumentStore store, DiagnosisRepository diagnosisRepository, ServiceOrderRepository serviceOrderRepository,
                                ChangeEvents events) {
        this.store = store;
        this.diagnosisRepository = diagnosisRepository;
        this.serviceOrderRepository = serviceOrderRepository;
        this.events = events;
    }

    @Override
    public List<DiagnosisResponse> getAll(Long since) {
        var list = since == null ? diagnosisRepository.findAll() : diagnosisRepository.findByServerUpdatedAtGreaterThan(since);
        return list.stream().map(DiagnosisResponse::from).toList();
    }

    @Override
    public DiagnosisResponse getById(String id) {
        return DiagnosisResponse.from(require(id));
    }

    @Override
    public DiagnosisResponse create(DiagnosisRequest request) {
        return store.transaction(() -> {
            String id = Ids.forCreate(request.id());
            if (diagnosisRepository.existsById(id)) throw new ConflictException("ID ya existe");
            var entity = new Diagnosis();
            entity.setId(id);
            apply(entity, request);
            entity.setUpdatedAt(request.updatedAt() == null ? System.currentTimeMillis() : request.updatedAt());
            return save(entity);
        });
    }

    @Override
    public DiagnosisResponse update(String id, DiagnosisRequest request) {
        return store.transaction(() -> {
            Ids.checkUpdate(id, request.id());
            var entity = diagnosisRepository.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Registro no encontrado"));
            SoftDeletes.requireAdminToDeleteOrRestore(entity, request.deletedAt(), request.restore(),
                    "Solo un administrador puede eliminar diagnósticos");
            if (!LastWriteWins.accepts(request.updatedAt(), entity.getUpdatedAt())) return DiagnosisResponse.from(entity);
            apply(entity, request);
            entity.setUpdatedAt(LastWriteWins.timestamp(request.updatedAt(), entity.getUpdatedAt()));
            return save(entity);
        });
    }

    private DiagnosisResponse save(Diagnosis entity) {
        var saved = diagnosisRepository.save(entity);
        events.changed("diagnoses");
        return DiagnosisResponse.from(saved);
    }

    private Diagnosis require(String id) {
        Ids.validate(id);
        return diagnosisRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Diagnosis no encontrado"));
    }

    private void apply(Diagnosis entity, DiagnosisRequest request) {
        var order = serviceOrderRepository.findById(request.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada"));
        var change = SoftDeletes.change(entity, request.deletedAt(), request.restore());
        SoftDeletes.checkRestore(change);
        if (change == SoftDeletes.Change.DELETE) Permissions.requireAdmin("Solo un administrador puede eliminar diagnósticos");
        if (SoftDeletes.activeAfter(entity, change) && order.isDeleted())
            throw new ConflictException("La orden está eliminada");
        if (request.orderId() != null && diagnosisRepository.existsByOrderIdAndIdNot(request.orderId(), entity.getId())) {
            throw new ConflictException("orderId ya existe");
        }
        entity.setOrderId(request.orderId());
        entity.setDiagnosis(request.diagnosis());
        entity.setObservations(request.observations());
        entity.setRecommendations(request.recommendations());
        SoftDeletes.apply(entity, change, request.deletedAt());
    }

    @Override
    public DiagnosisResponse byOrder(String orderId) {
        Ids.validate(orderId);
        if (!serviceOrderRepository.existsById(orderId)) throw new ResourceNotFoundException("Orden no encontrada");
        return DiagnosisResponse.from(diagnosisRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Diagnosis no encontrado")));
    }

}
