package com.tallertech.backend.controller;

import com.tallertech.backend.dto.UserResponse;
import com.tallertech.backend.exception.ForbiddenException;
import com.tallertech.backend.repository.UserRepository;
import com.tallertech.backend.security.JwtService;
import com.tallertech.backend.service.AccountService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    public record LoginRequest(@NotBlank @Email @Size(max=255) String email, @NotBlank @Size(max=256) String password) {
        @Override public String toString() { return "LoginRequest[REDACTED]"; }
    }
    public record LoginResponse(String token, String tokenType, long expiresIn, UserResponse user) {
        @Override public String toString() { return "LoginResponse[token=REDACTED]"; }
    }
    public record RegisterRequest(@NotBlank @Size(max = 255) String name, @NotBlank @Email @Size(max = 255) String email,
                                  @NotBlank @Size(max = 256) String password) {
        @Override public String toString() { return "RegisterRequest[REDACTED]"; }
    }
    public record ProfileRequest(@NotBlank @Size(max = 255) String name) {}
    public record PasswordChangeRequest(@NotBlank @Size(max = 256) String currentPassword, @NotBlank @Size(max = 256) String newPassword) {
        @Override public String toString() { return "PasswordChangeRequest[REDACTED]"; }
    }
    public record ResetRequest(@NotBlank @Email @Size(max = 255) String email) {}
    public record ResetConfirmRequest(@NotBlank @Email @Size(max = 255) String email, @NotBlank @Size(max = 32) String code,
                                      @NotBlank @Size(max = 256) String newPassword) {
        @Override public String toString() { return "ResetConfirmRequest[REDACTED]"; }
    }

    private static final String REGISTER_MESSAGE =
            "Solicitud recibida. Si los datos son válidos, un administrador debe aprobar la cuenta antes de iniciar sesión.";
    private static final String RESET_MESSAGE =
            "Solicitud recibida. Si el correo corresponde a una cuenta activa, un administrador podrá generarte un código.";

    private final UserRepository users;
    private final JwtService jwt;
    private final AccountService accounts;
    private final org.springframework.security.authentication.AuthenticationManager authenticationManager;
    public AuthController(UserRepository users, JwtService jwt, AccountService accounts,
            org.springframework.security.authentication.AuthenticationManager authenticationManager) {
        this.users = users; this.jwt = jwt; this.accounts = accounts;
        this.authenticationManager = authenticationManager;
    }
    /** {@code remember} (parámetro de consulta, ignorado por versiones anteriores): sesión larga de "Recordarme". */
    @PostMapping("/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginRequest request,
                                   @RequestParam(name = "remember", defaultValue = "false") boolean remember) {
        try {
            if (request.password().getBytes(StandardCharsets.UTF_8).length > 72)
                throw new org.springframework.security.authentication.BadCredentialsException("Credenciales inválidas");
            authenticationManager.authenticate(org.springframework.security.authentication.UsernamePasswordAuthenticationToken
                    .unauthenticated(request.email().trim(), request.password()));
        } catch (org.springframework.security.core.AuthenticationException ex) {
            return ResponseEntity.status(401).body(Map.of("status", 401, "message", "Credenciales inválidas"));
        }
        // El estado solo se comunica después de validar la contraseña.
        var user = accounts.requireActiveForLogin(request.email().trim());
        return ResponseEntity.ok(new LoginResponse(jwt.issue(user, remember), "Bearer", jwt.getExpiration(remember), UserResponse.from(user)));
    }
    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(Principal principal) {
        return users.findById(principal.getName()).map(u -> ResponseEntity.ok(UserResponse.from(u)))
                .orElseGet(() -> ResponseEntity.status(401).build());
    }
    @PutMapping("/me")
    public UserResponse updateProfile(Principal principal, @Valid @RequestBody ProfileRequest request) {
        return UserResponse.from(accounts.updateName(principal.getName(), request.name()));
    }
    /** Devuelve un token nuevo; los emitidos antes (otros dispositivos) dejan de ser válidos. */
    @PutMapping("/me/password")
    public LoginResponse changePassword(Principal principal, @Valid @RequestBody PasswordChangeRequest request,
                                       @RequestParam(name = "remember", defaultValue = "false") boolean remember) {
        var user = accounts.changePassword(principal.getName(), request.currentPassword(), request.newPassword());
        return new LoginResponse(jwt.issue(user, remember), "Bearer", jwt.getExpiration(remember), UserResponse.from(user));
    }
    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@Valid @RequestBody RegisterRequest request) {
        accounts.register(request.name(), request.email(), request.password());
        return ResponseEntity.accepted().body(Map.of("status", 202, "message", REGISTER_MESSAGE));
    }
    @PostMapping("/password-reset/request")
    public ResponseEntity<Map<String, Object>> requestReset(@Valid @RequestBody ResetRequest request) {
        accounts.requestReset(request.email());
        return ResponseEntity.accepted().body(Map.of("status", 202, "message", RESET_MESSAGE));
    }
    @PostMapping("/password-reset/confirm")
    public Map<String, Object> confirmReset(@Valid @RequestBody ResetConfirmRequest request) {
        accounts.confirmReset(request.email(), request.code(), request.newPassword());
        return Map.of("status", 200, "message", "Contraseña actualizada. Inicia sesión con la nueva contraseña.");
    }
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, Object>> forbidden(ForbiddenException ex) {
        return ResponseEntity.status(403).body(Map.of("status", 403, "message", ex.getMessage()));
    }
}
