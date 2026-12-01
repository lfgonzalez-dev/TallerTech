package com.tallertech.app.ui.history;

import android.os.Bundle;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/** Búsqueda y filtros del Historial. Sin Android salvo guardar/restaurar, para probarlo en JVM. */
final class HistoryFilter {
    static final int DATES_ALL = 0, DATES_LAST_7 = 1, DATES_LAST_30 = 2, DATES_CUSTOM = 3;

    String query = "";
    /** Estados elegidos; vacío = todos. */
    final List<String> statuses = new ArrayList<>();
    int dateMode = DATES_ALL;
    /** Rango personalizado: inicio del primer día y fin del último, en hora local. */
    long customFrom, customTo;

    /** Filtros del panel activos: cada estado elegido y el rango de fechas. La búsqueda se cuenta aparte. */
    int activeCount() {
        return statuses.size() + (dateMode == DATES_ALL ? 0 : 1);
    }

    boolean isEmpty() {
        return query.trim().isEmpty() && activeCount() == 0;
    }

    void clear() {
        query = "";
        statuses.clear();
        dateMode = DATES_ALL;
        customFrom = customTo = 0;
    }

    /** Inicio del rango (inclusivo). "Últimos 7 días" incluye hoy y los 6 anteriores. */
    long from(Calendar now) {
        switch (dateMode) {
            case DATES_LAST_7: return startOfDay(now, -6);
            case DATES_LAST_30: return startOfDay(now, -29);
            case DATES_CUSTOM: return customFrom;
            default: return Long.MIN_VALUE;
        }
    }

    /** Fin del rango (inclusivo): hasta el final de hoy; con "Todas" incluye fechas futuras. */
    long to(Calendar now) {
        switch (dateMode) {
            case DATES_LAST_7:
            case DATES_LAST_30: return startOfDay(now, 1) - 1;
            case DATES_CUSTOM: return customTo;
            default: return Long.MAX_VALUE;
        }
    }

    /** El selector de rango devuelve medianoches UTC: se convierten al día local equivalente. */
    void setCustomRange(long utcStartDay, long utcEndDay, TimeZone zone) {
        dateMode = DATES_CUSTOM;
        customFrom = localDay(utcStartDay, zone, 0);
        customTo = localDay(utcEndDay, zone, 1) - 1;
    }

    private static long startOfDay(Calendar now, int addDays) {
        Calendar day = (Calendar) now.clone();
        day.set(Calendar.HOUR_OF_DAY, 0); day.set(Calendar.MINUTE, 0);
        day.set(Calendar.SECOND, 0); day.set(Calendar.MILLISECOND, 0);
        day.add(Calendar.DAY_OF_MONTH, addDays);
        return day.getTimeInMillis();
    }

    private static long localDay(long utcDay, TimeZone zone, int addDays) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcDay);
        Calendar local = Calendar.getInstance(zone);
        local.clear();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH));
        local.add(Calendar.DAY_OF_MONTH, addDays);
        return local.getTimeInMillis();
    }

    void save(Bundle out) {
        out.putString("historyQuery", query);
        out.putStringArrayList("historyStatuses", new ArrayList<>(statuses));
        out.putInt("historyDateMode", dateMode);
        out.putLong("historyFrom", customFrom);
        out.putLong("historyTo", customTo);
    }

    void restore(Bundle state) {
        query = state.getString("historyQuery", "");
        statuses.clear();
        List<String> saved = state.getStringArrayList("historyStatuses");
        if (saved != null) statuses.addAll(saved);
        dateMode = state.getInt("historyDateMode", DATES_ALL);
        customFrom = state.getLong("historyFrom");
        customTo = state.getLong("historyTo");
    }
}
