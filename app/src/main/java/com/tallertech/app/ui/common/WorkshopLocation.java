package com.tallertech.app.ui.common;

/**
 * Ubicación de referencia del taller, mostrada en Perfil › Ubicación del taller.
 * Es fija: no usa GPS, ubicación actual, rutas ni Places.
 */
public final class WorkshopLocation {
    public static final double LATITUDE = 13.96607;
    public static final double LONGITUDE = -89.56472;
    public static final float ZOOM = 16f;
    public static final String TITLE = "TallerTech — ubicación de referencia";
    public static final String DESCRIPTION = "Zona Walmart Santa Ana, avenida Independencia, Santa Ana, El Salvador";

    private WorkshopLocation() {}

    /** Subtítulo de la opción en Perfil. */
    public static String label() {
        return "Ubicación de referencia: Zona Walmart Santa Ana";
    }
}
