package com.tallertech.backend.service.impl;

import com.tallertech.backend.dto.*;
import com.tallertech.backend.entity.Client;
import com.tallertech.backend.repository.*;
import com.tallertech.backend.service.*;
import com.tallertech.backend.exception.*;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class ClientServiceImpl implements ClientService {
    private final ClientRepository clientRepository;
    private final EquipmentRepository equipmentRepository;
    private final ServiceOrderRepository serviceOrderRepository;
    private final ChangeEvents events;

    private final DocumentStore store;

    public ClientServiceImpl(DocumentStore store, ClientRepository clientRepository, EquipmentRepository equipmentRepository,
                             ServiceOrderRepository serviceOrderRepository, ChangeEvents events) {
        this.store = store;
        this.clientRepository = clientRepository;
        this.equipmentRepository = equipmentRepository;
        this.serviceOrderRepository = serviceOrderRepository;
        this.events = events;
    }

    // TECNICO solo consulta; crear, editar y eliminar (deletedAt en el mismo PUT) exige ADMIN.
    // Se valida antes de LWW para que una escritura obsoleta tampoco responda 200.
    private static void requireAdmin() {
        Permissions.requireAdmin("Solo un administrador puede crear, editar o eliminar clientes");
    }

    @Override
    public List<ClientResponse> getAll(Long since) {
        var list = since == null ? clientRepository.findAll() : clientRepository.findByServerUpdatedAtGreaterThan(since);
        return list.stream().map(ClientResponse::from).toList();
    }

    @Override
    public ClientResponse getById(String id) {
        return ClientResponse.from(require(id));
    }

    @Override
    public ClientResponse create(ClientRequest request) {
        requireAdmin();
        return store.transaction(() -> {
            String id = Ids.forCreate(request.id());
            if (clientRepository.existsById(id)) throw new ConflictException("ID ya existe");
            var entity = new Client();
            entity.setId(id);
            apply(entity, request);
            entity.setUpdatedAt(request.updatedAt() == null ? System.currentTimeMillis() : request.updatedAt());
            return save(entity);
        });
    }

    @Override
    public ClientResponse update(String id, ClientRequest request) {
        requireAdmin();
        return store.transaction(() -> {
            Ids.checkUpdate(id, request.id());
            var entity = clientRepository.findLockedById(id).orElseThrow(() -> new ResourceNotFoundException("Registro no encontrado"));
            if (!LastWriteWins.accepts(request.updatedAt(), entity.getUpdatedAt())) return ClientResponse.from(entity);
            apply(entity, request);
            entity.setUpdatedAt(LastWriteWins.timestamp(request.updatedAt(), entity.getUpdatedAt()));
            return save(entity);
        });
    }

    private ClientResponse save(Client entity) {
        var saved = clientRepository.save(entity);
        events.changed("clients");
        return ClientResponse.from(saved);
    }

    private Client require(String id) {
        Ids.validate(id);
        return clientRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("Client no encontrado"));
    }

    private void apply(Client entity, ClientRequest request) {
        var change = SoftDeletes.change(entity, request.deletedAt(), request.restore());
        SoftDeletes.checkRestore(change);
        // Sin cascada: un cliente con equipos u órdenes activos no se elimina.
        if (change == SoftDeletes.Change.DELETE && entity.getId() != null
                && (equipmentRepository.existsByClientIdAndDeletedAtIsNull(entity.getId())
                    || serviceOrderRepository.existsByClientIdAndDeletedAtIsNull(entity.getId()))) {
            throw new ConflictException("No se puede eliminar: el cliente tiene equipos u órdenes activos");
        }
        entity.setName(request.name());
        entity.setPhone(request.phone());
        entity.setEmail(request.email());
        entity.setAddress(request.address());
        entity.setNotes(request.notes());
        SoftDeletes.apply(entity, change, request.deletedAt());
    }

}
