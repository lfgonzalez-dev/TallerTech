package com.tallertech.app.data.repository;

import android.content.Context;
import com.tallertech.app.data.local.*;
import java.util.Collections;
import java.util.List;

/** Historial desde Room: búsqueda, estados y fechas se aplican en SQL a todas las órdenes locales. */
public final class HistoryRepository {
    private final TallerTechDatabase db;
    public HistoryRepository(Context context) { db = TallerTechDatabase.getInstance(context); }

    /** Bloque del historial. {@code statuses} vacío = todos los estados; fechas inclusivas en milisegundos. */
    public void getPage(List<String> statuses, long from, long to, String query, int offset, int limit,
                        ResultCallback<List<HistoryEntry>> callback) {
        RepositoryExecutor.run(() -> db.serviceOrderDao().getHistoryPage(statuses.isEmpty(), inClause(statuses),
                from, to, SearchPattern.contains(query), limit, offset), callback);
    }

    /** Total de órdenes que cumplen la misma búsqueda y filtros. */
    public void count(List<String> statuses, long from, long to, String query, ResultCallback<Integer> callback) {
        RepositoryExecutor.run(() -> db.serviceOrderDao().countHistory(statuses.isEmpty(), inClause(statuses),
                from, to, SearchPattern.contains(query)), callback);
    }

    // IN () vacío no se usa: con "todos los estados" la condición ya es verdadera.
    private static List<String> inClause(List<String> statuses) {
        return statuses.isEmpty() ? Collections.singletonList("") : statuses;
    }
}
