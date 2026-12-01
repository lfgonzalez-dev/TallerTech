package com.tallertech.app.data.sync;

import android.content.Context;
import com.tallertech.app.data.local.TallerTechDatabase;
import com.tallertech.app.data.remote.RetrofitClient;
import com.tallertech.app.data.remote.session.TokenManager;
import java.io.IOException;
import java.util.function.BooleanSupplier;

public final class SyncCoordinator {
    private final TallerTechDatabase db;
    private final Context context;
    private static final long CURSOR_OVERLAP_MS = 5 * 60 * 1000L;
    private final BooleanSupplier stopped;
    public SyncCoordinator(Context context, BooleanSupplier stopped) {
        this.context = context.getApplicationContext();
        this.db = TallerTechDatabase.getInstance(context);
        this.stopped = stopped;
    }
    // Subir este número fuerza una descarga completa (p. ej. al agregar columnas que vienen del servidor).
    private static final int CURSOR_SCHEMA = 3;

    public boolean synchronize() throws IOException {
        resetCursorsIfSchemaChanged();
        return new SyncEngine(SyncResources.ordered(db, RetrofitClient.getApi(context)),
                db::runInTransaction, this::checkSession, message -> {
                    android.util.Log.w("TallerTechSync", message);
                    SyncManager.problem(context, message.replaceAll(" [0-9a-fA-F-]{36}", ""));
                }, new SyncEngine.Cursors() {
                    // Solapamiento de 5 min: cubre transacciones confirmadas con una marca anterior a otra ya vista.
                    @Override public Long since(String resource) {
                        long saved = SyncManager.preferences(context).getLong("cursor_" + resource, 0);
                        return saved <= 0 ? null : Math.max(0, saved - CURSOR_OVERLAP_MS);
                    }
                    @Override public void save(String resource, long serverTime) {
                        SyncManager.preferences(context).edit().putLong("cursor_" + resource, serverTime).apply();
                    }
                }).synchronize();
    }
    private void resetCursorsIfSchemaChanged() {
        var prefs = SyncManager.preferences(context);
        if (prefs.getInt("cursor_schema", 0) >= CURSOR_SCHEMA) return;
        var editor = prefs.edit();
        for (String key : prefs.getAll().keySet()) if (key.startsWith("cursor_")) editor.remove(key);
        editor.putInt("cursor_schema", CURSOR_SCHEMA).apply();
    }

    private void checkSession() throws IOException {
        if (stopped.getAsBoolean()) throw new IOException("Trabajo interrumpido");
        if (!new TokenManager(context).hasToken()) throw new SyncHttp.Failure(401);
    }
}
