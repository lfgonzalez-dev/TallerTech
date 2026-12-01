package com.tallertech.backend.controller;

import com.tallertech.backend.dto.*;
import com.tallertech.backend.service.AccountService;
import com.tallertech.backend.service.Permissions;
import com.tallertech.backend.service.UserService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.List;

/** Solo ADMIN: SecurityConfig lo exige por ruta y cada endpoint lo vuelve a validar (defensa en profundidad). */
@RestController
@RequestMapping("/api/users")
public class UserController {
    public record StatusRequest(@NotBlank @Pattern(regexp = "ACTIVE|DISABLED") String status) {}
    private final UserService service;
    private final AccountService accounts;

    public UserController(UserService service, AccountService accounts) { this.service = service; this.accounts = accounts; }

    private static void requireAdmin() { Permissions.requireAdmin("Solo un administrador puede gestionar usuarios"); }

    @GetMapping
    public List<UserResponse> getAll() { requireAdmin(); return service.getAll(); }

    @GetMapping("/{id}")
    public UserResponse getById(@PathVariable String id) { requireAdmin(); return service.getById(id); }

    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserRequest request) {
        requireAdmin();
        var result = service.create(request);
        return ResponseEntity.created(URI.create("/api/users/" + result.id())).body(result);
    }

    @PutMapping("/{id}")
    public UserResponse update(@PathVariable String id, @Valid @RequestBody UserRequest request) {
        requireAdmin();
        return service.update(id, request);
    }

    /** Aprobar (PENDING → ACTIVE), desactivar o reactivar. */
    @PutMapping("/{id}/status")
    public UserResponse setStatus(@PathVariable String id, @Valid @RequestBody StatusRequest request) {
        requireAdmin();
        return service.setStatus(id, request.status());
    }

    /** Código de un solo uso para "¿Olvidaste tu contraseña?"; se muestra una sola vez al administrador. */
    @PostMapping("/{id}/reset-code")
    public AccountService.ResetCode resetCode(@PathVariable String id) {
        requireAdmin();
        com.tallertech.backend.service.Ids.validate(id);
        return accounts.issueResetCode(id);
    }

}
