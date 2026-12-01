package com.tallertech.app.data.remote.dto.auth;
public final class UserDto {
    public String id, name, email, role;
    public long updatedAt;
    // ACTIVE, PENDING (espera aprobación) o DISABLED; null con un backend sin la migración V2.
    public String status;
    // El usuario pidió restablecer la contraseña (solo visible para administradores).
    public boolean resetRequested;
}
