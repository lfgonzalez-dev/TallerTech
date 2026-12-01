package com.tallertech.app.data.local;

/**
 * Plegado de texto para las búsquedas de las listas. SQLite solo ignora mayúsculas en ASCII, así que
 * el texto se envuelve en FOLD_OPEN ... FOLD_CLOSE: quita tildes/diéresis del español (también en
 * mayúsculas: Ó → o) y pasa a minúsculas. El patrón buscado se pliega igual en SearchPattern.
 */
public final class SearchSql {
    private SearchSql() {}

    public static final String FOLD_OPEN = "lower(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(replace(";
    public static final String FOLD_CLOSE = ", 'á', 'a'), 'Á', 'a'), 'é', 'e'), 'É', 'e'), 'í', 'i'), 'Í', 'i'), 'ó', 'o'), 'Ó', 'o'), 'ú', 'u'), 'Ú', 'u'), 'ü', 'u'), 'Ü', 'u'), 'ñ', 'n'), 'Ñ', 'n'))";
}
