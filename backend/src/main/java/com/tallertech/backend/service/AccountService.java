package com.tallertech.backend.service;

import com.tallertech.backend.entity.User;
import com.tallertech.backend.exception.ForbiddenException;
import com.tallertech.backend.exception.ResourceNotFoundException;
import com.tallertech.backend.repository.DocumentStore;
import com.tallertech.backend.repository.UserRepository;
import java.security.SecureRandom;
import java.util.UUID;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/** Operaciones de la propia cuenta y flujos públicos (registro y recuperación de contraseña). */
@Service
public class AccountService {
    public record ResetCode(String code, long expiresAt) {}
    private static final long RESET_TTL_MS = 30 * 60 * 1000L;
    private static final int RESET_MAX_ATTEMPTS = 5;
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private final DocumentStore store;
    private final UserRepository users;
    private final BCryptPasswordEncoder encoder;
    private final SecureRandom random = new SecureRandom();
    // Hash fijo para igualar tiempos cuando el correo no existe.
    private final String dummyHash;

    public AccountService(DocumentStore store, UserRepository users, BCryptPasswordEncoder encoder) {
        this.store = store; this.users = users; this.encoder = encoder;
        dummyHash = encoder.encode(UUID.randomUUID().toString());
    }

    /** Tras validar la contraseña: solo las cuentas activas reciben token. */
    public User requireActiveForLogin(String email) {
        User user = users.findByEmail(email).orElseThrow();
        if (User.PENDING.equals(user.getStatus())) throw new ForbiddenException("Tu cuenta está pendiente de aprobación por un administrador");
        if (!user.isActive()) throw new ForbiddenException("Tu cuenta está desactivada. Contacta a un administrador");
        return user;
    }

    /**
     * Registro de técnicos: siempre queda PENDING con rol TECNICO. Si el correo ya existe no se
     * modifica nada y la respuesta es idéntica, para no revelar qué correos están registrados.
     * La transacción serializable evita dos cuentas con el mismo correo en registros simultáneos.
     */
    public void register(String name, String email, String password) {
        Passwords.validate(password);
        String hash = encoder.encode(password);
        String normalized = email.trim();
        store.transaction(() -> {
            if (users.findByEmail(normalized).isPresent()) return null;
            User user = new User();
            user.setId(UUID.randomUUID().toString());
            user.setName(name.trim()); user.setEmail(normalized); user.setRole("TECNICO");
            user.setStatus(User.PENDING); user.setPasswordHash(hash);
            user.setUpdatedAt(System.currentTimeMillis());
            return users.save(user);
        });
    }

    public User updateName(String userId, String name) {
        return store.transaction(() -> {
            User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
            user.setName(name.trim());
            user.setUpdatedAt(Math.max(System.currentTimeMillis(), user.getUpdatedAt() + 1));
            return users.save(user);
        });
    }

    /** Cambia la contraseña e invalida todos los tokens anteriores; el llamador emite uno nuevo. */
    public User changePassword(String userId, String currentPassword, String newPassword) {
        Passwords.validate(newPassword);
        String newHash = encoder.encode(newPassword);
        return store.transaction(() -> {
            User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
            if (currentPassword == null || !encoder.matches(currentPassword, user.getPasswordHash()))
                throw new IllegalArgumentException("La contraseña actual no es correcta");
            if (encoder.matches(newPassword, user.getPasswordHash()))
                throw new IllegalArgumentException("La nueva contraseña debe ser distinta de la actual");
            setPasswordHash(user, newHash);
            return users.save(user);
        });
    }

    /** Solicitud pública: no revela si el correo existe ni su estado. */
    public void requestReset(String email) {
        store.transaction(() -> users.findByEmail(email.trim()).filter(User::isActive).map(user -> {
            user.setResetRequestedAt(System.currentTimeMillis());
            return users.save(user);
        }).orElse(null));
    }

    /** Solo administradores (UserController). El código se muestra una sola vez. */
    public ResetCode issueResetCode(String userId) {
        StringBuilder code = new StringBuilder();
        for (int i = 0; i < 8; i++) code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
        String codeHash = encoder.encode(code.toString());
        long expiresAt = System.currentTimeMillis() + RESET_TTL_MS;
        store.transaction(() -> {
            User user = users.findById(userId).orElseThrow(() -> new ResourceNotFoundException("Usuario no encontrado"));
            if (!user.isActive()) throw new IllegalArgumentException("Solo las cuentas activas pueden restablecer la contraseña");
            user.setResetCode(codeHash, expiresAt);
            return users.save(user);
        });
        return new ResetCode(code.toString(), expiresAt);
    }

    /**
     * Los intentos fallidos se guardan aunque se responda con error: la transacción confirma el
     * contador y el error se lanza después (lanzado dentro, Firestore descartaría la escritura).
     */
    public void confirmReset(String email, String code, String newPassword) {
        Passwords.validate(newPassword);
        String newHash = encoder.encode(newPassword);
        String normalized = code == null ? "" : code.trim().toUpperCase(java.util.Locale.ROOT);
        boolean accepted = store.transaction(() -> {
            User user = users.findByEmail(email.trim()).orElse(null);
            boolean usable = user != null && user.isActive() && user.getResetCodeHash() != null
                    && user.getResetExpiresAt() != null && user.getResetExpiresAt() > System.currentTimeMillis()
                    && user.getResetAttempts() < RESET_MAX_ATTEMPTS;
            boolean matches = encoder.matches(normalized, usable ? user.getResetCodeHash() : dummyHash);
            if (!usable) return false;
            if (!matches) {
                user.setResetAttempts(user.getResetAttempts() + 1);
                users.save(user);
                return false;
            }
            setPasswordHash(user, newHash);
            users.save(user);
            return true;
        });
        if (!accepted) throw new IllegalArgumentException("Código inválido o expirado");
    }

    private void setPasswordHash(User user, String hash) {
        user.setPasswordHash(hash);
        user.revokeTokens();
        user.clearReset();
        user.setUpdatedAt(Math.max(System.currentTimeMillis(), user.getUpdatedAt() + 1));
    }
}
