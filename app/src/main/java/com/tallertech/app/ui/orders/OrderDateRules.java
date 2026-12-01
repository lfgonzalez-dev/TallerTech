package com.tallertech.app.ui.orders;

import androidx.annotation.Nullable;
import java.util.Calendar;

/**
 * Fecha de una orden: puede ser pasada, de hoy o futura (órdenes programadas),
 * pero no posterior a un año desde hoy.
 */
public final class OrderDateRules {
    public static final String TOO_FAR = "La fecha no puede ser posterior a un año desde hoy";

    private OrderDateRules() {}

    /** Último instante permitido: el final del día, un año después de {@code now}. */
    public static long maxDate(Calendar now) {
        Calendar limit = (Calendar) now.clone();
        limit.add(Calendar.YEAR, 1);
        limit.set(Calendar.HOUR_OF_DAY, 23);
        limit.set(Calendar.MINUTE, 59);
        limit.set(Calendar.SECOND, 59);
        limit.set(Calendar.MILLISECOND, 999);
        return limit.getTimeInMillis();
    }

    @Nullable public static String error(long selected, Calendar now) {
        return selected > maxDate(now) ? TOO_FAR : null;
    }
}
