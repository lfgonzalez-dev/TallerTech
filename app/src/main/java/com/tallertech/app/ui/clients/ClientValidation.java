package com.tallertech.app.ui.clients;

import androidx.annotation.Nullable;

/**
 * Reglas del formulario de clientes (registro y edición). Cada método devuelve el mensaje
 * que se muestra junto al campo, o null si el valor es válido.
 */
public final class ClientValidation {
    private ClientValidation() {}

    // Letras (con tildes), números, espacios y signos habituales en nombres de personas o negocios.
    private static final String NAME_CHARS = "[\\p{L}\\p{M}0-9 .,'’&-]+";
    // El Salvador: 8 dígitos, con prefijo +503 opcional (espacios y guiones ya eliminados).
    private static final String SV_PHONE = "(\\+503)?\\d{8}";

    /** {@code name} debe llegar recortado (trim), igual que se guarda. */
    @Nullable public static String nameError(String name) {
        if (name.isEmpty()) return "Ingresa el nombre del cliente";
        if (!name.matches(NAME_CHARS) || !name.matches(".*\\p{L}.*"))
            return "Ingresa un nombre válido: debe contener letras (se permiten tildes, espacios, guiones y apóstrofes)";
        return null;
    }

    /** Espacios y guiones son solo formato visual: se ignoran al validar. */
    @Nullable public static String phoneError(String phone) {
        if (phone.trim().isEmpty()) return "Ingresa el teléfono del cliente";
        if (!phone.replaceAll("[\\s-]", "").matches(SV_PHONE))
            return "Ingresa un teléfono de 8 dígitos (opcionalmente con +503), por ejemplo 7777-0000";
        return null;
    }

    @Nullable public static String addressError(String address) {
        return address.trim().isEmpty() ? "Ingresa la dirección del cliente" : null;
    }
}
