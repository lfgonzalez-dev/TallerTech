package com.tallertech.backend.service.impl;

import com.tallertech.backend.dto.*;
import com.tallertech.backend.entity.ServiceOrder;
import com.tallertech.backend.repository.*;
import com.tallertech.backend.service.*;
import com.tallertech.backend.exception.*;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class ServiceOrderServiceImpl implements ServiceOrderService {
    private final ServiceOrderRepository serviceOrderRepository;
    private final ClientRepository clientRepository;
    private final EquipmentRepository equipmentRepository;
    private final ChangeEvents events;

    private final DocumentStore store;

    public ServiceOrderServiceImpl(DocumentStore store, ServiceOrderRepository serviceOrderRepository, ClientRepository clientRepository,
                                   EquipmentRepository equipmentRepository, ChangeEvents events) {
        this.store = store;
        this.serviceOrderRepository = serviceOrderRepository;
        this.clientRepository = clientRepository;
        this.equipmentRepository = equipmentRepository;
        this.events = events;
    }

    @Override
    public List<ServiceOrderResponse> getAll(Long since) {
        var list = since == null ? serviceOrderRepository.findAll() : serviceOrderRepository.findByServerUpdatedAtGreaterThan(since);
        return list.stream().map(ServiceOrderResponse::from).toList();
    }

    @Override
    public ServiceOrderResponse getById(String id) {
        return ServiceOrderResponse.from(require(id));
    }

    @Override
    public ServiceOrderResponse create(ServiceOrderRequest request) {
        return store.transaction(() -> {
            String id = Ids.forCreate(request.id());
            if (serviceOrderRepository.existsById(id)) throw new ConflictException("ID ya existe");
            var entity = new ServiceOrder();
            entity.setId(id);
            apply(entity, request);
            entity.setUpdatedAt(request.updatedAt() == null ? System.currentTimeMillis() : request.updatedAt());
            return save(entity);
        });
    }

    @Override
    public ServiceOrderResponse update(String id, ServiceOrderRequest request) {
        return store.transaction(() -> {
            Ids.checkUpdate(id, request.id());
            var entity = serviceOrderRepository.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Registro no encontrado"));
            SoftDeletes.requireAdminToDeleteOrRestore(entity, request.deletedAt(), request.restore(),
                    "Solo un administrador puede eliminar órdenes");
            if (!LastWriteWins.accepts(request.updatedAt(), entity.getUpdatedAt())) return ServiceOrderResponse.from(entity);
            apply(entity, request);
            entity.setUpdatedAt(LastWriteWins.timestamp(request.updatedAt(), entity.getUpdatedAt()));
            return save(entity);
        });
    }

    private ServiceOrderResponse save(ServiceOrder entity) {
        var saved = serviceOrderRepository.save(entity);
        events.changed("orders");
        return ServiceOrderResponse.from(saved);
    }

    private ServiceOrder require(String id) {
        Ids.validate(id);
        return serviceOrderRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("ServiceOrder no encontrado"));
    }

    private void apply(ServiceOrder entity, ServiceOrderRequest request) {
        var client = clientRepository.findById(request.clientId())
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado"));
        var equipment = equipmentRepository.findLockedById(request.equipmentId())
                .orElseThrow(() -> new ResourceNotFoundException("Equipo no encontrado"));
        if (!equipment.getClientId().equals(request.clientId())) {
            throw new ConflictException("El equipo no pertenece al cliente indicado");
        }
        var change = SoftDeletes.change(entity, request.deletedAt(), request.restore());
        SoftDeletes.checkRestore(change);
        if (change == SoftDeletes.Change.DELETE) Permissions.requireAdmin("Solo un administrador puede eliminar órdenes");
        if (SoftDeletes.activeAfter(entity, change) && (client.isDeleted() || equipment.isDeleted()))
            throw new ConflictException("El cliente o el equipo de la orden está eliminado");
        // El código sigue reservado aunque la orden esté eliminada.
        if (request.code() != null && serviceOrderRepository.existsByCodeAndIdNot(request.code(), entity.getId())) {
            throw new ConflictException("code ya existe (puede pertenecer a una orden eliminada)");
        }
        entity.setCode(request.code());
        entity.setClientId(request.clientId());
        entity.setEquipmentId(request.equipmentId());
        entity.setIssue(request.issue());
        entity.setEntryDate(request.entryDate());
        entity.setTechnician(request.technician());
        entity.setStatus(request.status());
        SoftDeletes.apply(entity, change, request.deletedAt());
    }

    @Override
    public List<ServiceOrderResponse> byClient(String clientId) {
        Ids.validate(clientId);
        if (!clientRepository.existsById(clientId)) throw new ResourceNotFoundException("Cliente no encontrado");
        return serviceOrderRepository.findByClientId(clientId).stream().map(ServiceOrderResponse::from).toList();
    }

    @Override
    public List<ServiceOrderResponse> byEquipment(String equipmentId) {
        Ids.validate(equipmentId);
        if (!equipmentRepository.existsById(equipmentId)) throw new ResourceNotFoundException("Equipo no encontrado");
        return serviceOrderRepository.findByEquipmentId(equipmentId).stream().map(ServiceOrderResponse::from).toList();
    }

}
