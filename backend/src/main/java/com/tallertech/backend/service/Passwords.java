package com.tallertech.backend.service;

import java.nio.charset.StandardCharsets;

/** Reglas de contraseña compartidas: 12 caracteres mínimo y 72 bytes UTF-8 máximo (límite de BCrypt). */
public final class Passwords {
    private Passwords() {}
    public static void validate(String password) {
        if (password == null || password.length() < 12)
            throw new IllegalArgumentException("La contraseña debe tener al menos 12 caracteres");
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new IllegalArgumentException("La contraseña excede 72 bytes UTF-8");
    }
}
