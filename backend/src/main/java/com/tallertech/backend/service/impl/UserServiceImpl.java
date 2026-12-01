package com.tallertech.backend.service.impl;

import com.tallertech.backend.dto.*;
import com.tallertech.backend.entity.User;
import com.tallertech.backend.repository.*;
import com.tallertech.backend.service.*;
import com.tallertech.backend.exception.*;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
public class UserServiceImpl implements UserService {
    private final UserRepository userRepository;
    private final org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder;

    private final DocumentStore store;

    public UserServiceImpl(DocumentStore store, UserRepository userRepository, org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder encoder) {
        this.store = store;
        this.userRepository = userRepository;
        this.encoder = encoder;
    }

    @Override
    public List<UserResponse> getAll() {
        return userRepository.findAll().stream().map(UserResponse::from).toList();
    }

    @Override
    public UserResponse getById(String id) {
        return UserResponse.from(require(id));
    }

    @Override
    public UserResponse create(UserRequest request) {
        return store.transaction(() -> {
            if (request.password() == null) throw new IllegalArgumentException("La contraseña es obligatoria");
            String id = Ids.forCreate(request.id());
            if (userRepository.existsById(id)) throw new ConflictException("ID ya existe");
            var entity = new User();
            entity.setId(id);
            apply(entity, request);
            entity.setUpdatedAt(request.updatedAt() == null ? System.currentTimeMillis() : request.updatedAt());
            return UserResponse.from(userRepository.save(entity));
        });
    }

    @Override
    public UserResponse update(String id, UserRequest request) {
        return store.transaction(() -> {
            Ids.checkUpdate(id, request.id());
            var entity = require(id);
            apply(entity, request);
            entity.setUpdatedAt(Math.max(System.currentTimeMillis(), entity.getUpdatedAt() + 1));
            return UserResponse.from(userRepository.save(entity));
        });
    }

    @Override
    public UserResponse setStatus(String id, String status) {
        return store.transaction(() -> {
            var entity = require(id);
            if (id.equals(Permissions.currentUserId()))
                throw new IllegalArgumentException("No puedes cambiar el estado de tu propia cuenta");
            if (!User.ACTIVE.equals(status) && !User.DISABLED.equals(status)) throw new IllegalArgumentException("Estado inválido");
            if (User.ACTIVE.equals(status) && entity.getPasswordHash() == null)
                throw new IllegalArgumentException("La cuenta no tiene contraseña; asígnala antes de activarla");
            if (!status.equals(entity.getStatus())) {
                // Desactivar revoca los tokens en uso; la cuenta deja de autenticarse y sincronizar.
                if (User.DISABLED.equals(status)) entity.revokeTokens();
                entity.setStatus(status);
                entity.setUpdatedAt(Math.max(System.currentTimeMillis(), entity.getUpdatedAt() + 1));
            }
            return UserResponse.from(userRepository.save(entity));
        });
    }

    private User require(String id) {
        Ids.validate(id);
        return userRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("User no encontrado"));
    }

    private void apply(User entity, UserRequest request) {
        if (request.email() != null && userRepository.existsByEmailAndIdNot(request.email(), entity.getId())) {
            throw new ConflictException("email ya existe");
        }
        entity.setName(request.name());
        entity.setEmail(request.email());
        String role = Roles.normalize(request.role());
        if (!role.equals("ADMIN") && !role.equals("TECNICO")) throw new IllegalArgumentException("Rol inválido");
        entity.setRole(role);
        if (request.password() != null) {
            Passwords.validate(request.password());
            entity.setPasswordHash(encoder.encode(request.password()));
            // Contraseña asignada por un administrador: las sesiones anteriores dejan de valer.
            entity.revokeTokens();
        }
    }

}

