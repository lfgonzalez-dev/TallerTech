package com.tallertech.app.data.sync;

import android.content.Context;
import android.net.*;
import com.tallertech.app.data.local.TallerTechDatabase;
import com.tallertech.app.data.repository.*;

public final class SyncRepository {
    public static final class State {
        public int pending, errors;
        public long lastSuccess;
        public boolean connected;
        public String problem;
    }
    private final Context context;
    private final TallerTechDatabase db;
    public SyncRepository(Context context) {
        this.context = context.getApplicationContext();
        db = TallerTechDatabase.getInstance(context);
    }
    static int count(TallerTechDatabase db, String status) {
        return db.clientDao().countSyncStatus(status) + db.equipmentDao().countSyncStatus(status)
                + db.serviceOrderDao().countSyncStatus(status) + db.diagnosisDao().countSyncStatus(status)
                + db.repairDao().countSyncStatus(status);
    }
    public void load(ResultCallback<State> callback) {
        RepositoryExecutor.run(() -> {
            State state = new State();
            db.runInTransaction(() -> {
                state.pending = count(db, SyncStatus.PENDING);
                state.errors = count(db, SyncStatus.ERROR);
            });
            ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
            NetworkCapabilities capabilities = manager.getNetworkCapabilities(manager.getActiveNetwork());
            state.connected = capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
            state.lastSuccess = SyncManager.preferences(context).getLong("lastSuccess", 0);
            state.problem = SyncManager.preferences(context).getString("problem", null);
            return state;
        }, callback);
    }
    /**
     * Sincronización manual. Devuelve false si no hay red: en ese caso no se toca ningún registro
     * (los ERROR siguen en ERROR y los PENDING en PENDING) y el trabajo queda en cola de WorkManager,
     * que lo ejecuta solo al volver la conexión. Con red, los ERROR se reintentan como PENDING.
     */
    public void synchronizeNow(ResultCallback<Boolean> callback) {
        RepositoryExecutor.run(() -> {
            boolean online = hasInternet();
            if (online) {
                db.runInTransaction(() -> {
                    db.clientDao().retryErrors(); db.equipmentDao().retryErrors(); db.serviceOrderDao().retryErrors();
                    db.diagnosisDao().retryErrors(); db.repairDao().retryErrors();
                });
            }
            // No duplica: reutiliza el trabajo en cola o reinicia uno en espera de reintento.
            SyncManager.resume(context);
            return online;
        }, callback);
    }

    // Mismo criterio que la restricción CONNECTED de WorkManager (red con acceso a Internet).
    private boolean hasInternet() {
        ConnectivityManager manager = context.getSystemService(ConnectivityManager.class);
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null && capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
}
