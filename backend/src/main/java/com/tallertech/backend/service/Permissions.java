package com.tallertech.backend.service;

import com.tallertech.backend.exception.ForbiddenException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** Lectura del usuario autenticado por JwtAuthenticationFilter (principal = id de usuario). */
public final class Permissions {
    private Permissions() {}

    public static String currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }

    public static boolean isAdmin() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    public static void requireAdmin(String message) {
        if (!isAdmin()) throw new ForbiddenException(message);
    }
}
