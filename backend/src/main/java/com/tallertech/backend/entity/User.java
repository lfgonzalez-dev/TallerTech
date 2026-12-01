package com.tallertech.backend.entity;

public class User extends BaseEntity {
    public static final String ACTIVE = "ACTIVE", PENDING = "PENDING", DISABLED = "DISABLED";

    // Nullable for existing public user records; these cannot authenticate.
    @com.fasterxml.jackson.annotation.JsonIgnore
    private String passwordHash;

    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    private String name;

    private String email;

    private String role;

    // Solo ACTIVE puede autenticarse y sincronizar; PENDING espera aprobación de un administrador.
    private String status = ACTIVE;

    // Se incrementa al cambiar la contraseña o desactivar la cuenta: invalida los JWT anteriores.
    private int tokenVersion;

    // Recuperación de contraseña sin correo: el usuario la solicita y un administrador genera un código.
    private Long resetRequestedAt;

    @com.fasterxml.jackson.annotation.JsonIgnore
    private String resetCodeHash;

    private Long resetExpiresAt;

    private int resetAttempts;

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public boolean isActive() { return ACTIVE.equals(status); }
    public int getTokenVersion() { return tokenVersion; }
    public void revokeTokens() { tokenVersion++; }
    public Long getResetRequestedAt() { return resetRequestedAt; }
    public void setResetRequestedAt(Long resetRequestedAt) { this.resetRequestedAt = resetRequestedAt; }
    public String getResetCodeHash() { return resetCodeHash; }
    public Long getResetExpiresAt() { return resetExpiresAt; }
    public int getResetAttempts() { return resetAttempts; }
    public void setResetAttempts(int resetAttempts) { this.resetAttempts = resetAttempts; }
    public void setResetCode(String hash, Long expiresAt) {
        resetCodeHash = hash; resetExpiresAt = expiresAt; resetAttempts = 0;
    }
    /** Solo para el repositorio al leer el documento. */
    public void loadSecurityFields(int tokenVersion, String resetCodeHash, Long resetExpiresAt, int resetAttempts) {
        this.tokenVersion = tokenVersion; this.resetCodeHash = resetCodeHash;
        this.resetExpiresAt = resetExpiresAt; this.resetAttempts = resetAttempts;
    }
    public void clearReset() {
        resetRequestedAt = null; resetCodeHash = null; resetExpiresAt = null; resetAttempts = 0;
    }
}
