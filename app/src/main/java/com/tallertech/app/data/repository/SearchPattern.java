package com.tallertech.app.data.repository;

/**
 * Patrón LIKE "contiene" para las búsquedas de las listas; los comodines escritos se buscan literalmente.
 * Se pliega igual que el texto en SQL (SearchSql): sin tildes y en minúsculas.
 */
final class SearchPattern {
    private SearchPattern() {}

    /** Cadena vacía significa "sin filtro" en las consultas paginadas (ESCAPE '!'). */
    static String contains(String query) {
        String text = query == null ? "" : java.text.Normalizer.normalize(query.trim(), java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(java.util.Locale.ROOT);
        if (text.isEmpty()) return "";
        return "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
    }
}
