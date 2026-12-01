package com.tallertech.backend.service.impl;

import com.tallertech.backend.dto.*;
import com.tallertech.backend.entity.Repair;
import com.tallertech.backend.repository.*;
import com.tallertech.backend.service.*;
import com.tallertech.backend.exception.*;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class RepairServiceImpl implements RepairService {
    private final RepairRepository repairRepository;
    private final ServiceOrderRepository serviceOrderRepository;
    private final ChangeEvents events;

    private final DocumentStore store;

    public RepairServiceImpl(DocumentStore store, RepairRepository repairRepository, ServiceOrderRepository serviceOrderRepository,
                             ChangeEvents events) {
        this.store = store;
        this.repairRepository = repairRepository;
        this.serviceOrderRepository = serviceOrderRepository;
        this.events = events;
    }

    @Override
    public List<RepairResponse> getAll(Long since) {
        var list = since == null ? repairRepository.findAll() : repairRepository.findByServerUpdatedAtGreaterThan(since);
        return list.stream().map(RepairResponse::from).toList();
    }

    @Override
    public RepairResponse getById(String id) {
        return RepairResponse.from(require(id));
    }

    @Override
    public RepairResponse create(RepairRequest request) {
        return store.transaction(() -> {
            String id = Ids.forCreate(request.id());
            if (repairRepository.existsById(id)) throw new ConflictException("ID ya existe");
            var entity = new Repair();
            entity.setId(id);
            apply(entity, request);
            entity.setUpdatedAt(request.updatedAt() == null ? System.currentTimeMillis() : request.updatedAt());
            return save(entity);
        });
    }

    @Override
    public RepairResponse update(String id, RepairRequest request) {
        return store.transaction(() -> {
            Ids.checkUpdate(id, request.id());
            var entity = repairRepository.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Registro no encontrado"));
            SoftDeletes.requireAdminToDeleteOrRestore(entity, request.deletedAt(), request.restore(),
                    "Solo un administrador puede eliminar reparaciones");
            if (!LastWriteWins.accepts(request.updatedAt(), entity.getUpdatedAt())) return RepairResponse.from(entity);
            apply(entity, request);
            entity.setUpdatedAt(LastWriteWins.timestamp(request.updatedAt(), entity.getUpdatedAt()));
            return save(entity);
        });
    }

    private RepairResponse save(Repair entity) {
        var saved = repairRepository.save(entity);
        events.changed("repairs");
        return RepairResponse.from(saved);
    }

    private Repair require(String id) {
        Ids.validate(id);
        return repairRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Repair no encontrado"));
    }

    private void apply(Repair entity, RepairRequest request) {
        var order = serviceOrderRepository.findById(request.orderId())
                .orElseThrow(() -> new ResourceNotFoundException("Orden no encontrada"));
        var change = SoftDeletes.change(entity, request.deletedAt(), request.restore());
        SoftDeletes.checkRestore(change);
        if (change == SoftDeletes.Change.DELETE) Permissions.requireAdmin("Solo un administrador puede eliminar reparaciones");
        if (SoftDeletes.activeAfter(entity, change) && order.isDeleted())
            throw new ConflictException("La orden está eliminada");
        if (request.orderId() != null && repairRepository.existsByOrderIdAndIdNot(request.orderId(), entity.getId())) {
            throw new ConflictException("orderId ya existe");
        }
        entity.setOrderId(request.orderId());
        entity.setRepair(request.repair());
        entity.setParts(request.parts());
        entity.setObservations(request.observations());
        SoftDeletes.apply(entity, change, request.deletedAt());
    }

    @Override
    public RepairResponse byOrder(String orderId) {
        Ids.validate(orderId);
        if (!serviceOrderRepository.existsById(orderId)) throw new ResourceNotFoundException("Orden no encontrada");
        return RepairResponse.from(repairRepository.findByOrderId(orderId)
                .orElseThrow(() -> new ResourceNotFoundException("Repair no encontrado")));
    }

}
