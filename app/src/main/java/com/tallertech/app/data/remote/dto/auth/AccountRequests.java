package com.tallertech.app.data.remote.dto.auth;

/** Cuerpos de los endpoints de cuenta. Las contraseñas solo viven lo necesario en memoria. */
public final class AccountRequests {
    private AccountRequests() {}
    public static final class Register {
        public String name, email, password;
        @Override public String toString() { return "Register[REDACTED]"; }
    }
    public static final class Profile { public String name; }
    public static final class PasswordChange {
        public String currentPassword, newPassword;
        @Override public String toString() { return "PasswordChange[REDACTED]"; }
    }
    public static final class ResetRequest { public String email; }
    public static final class ResetConfirm {
        public String email, code, newPassword;
        @Override public String toString() { return "ResetConfirm[REDACTED]"; }
    }
    public static final class Status { public String status; }
    /** Respuesta genérica {status, message}. */
    public static final class Message { public int status; public String message; }
    public static final class ResetCode {
        public String code; public long expiresAt;
        @Override public String toString() { return "ResetCode[REDACTED]"; }
    }
}
