package com.tallertech.app.data.sync;

import android.content.Context;
import androidx.annotation.NonNull;
import androidx.work.*;
import java.io.IOException;

public final class SyncWorker extends Worker {
    public SyncWorker(@NonNull Context context, @NonNull WorkerParameters parameters) { super(context, parameters); }
    @NonNull @Override public Result doWork() {
        Context context = getApplicationContext();
        SyncManager.preferences(context).edit().remove("problem").apply();
        try {
            // No se envían registros sin propietario confirmado (p. ej. sesión restaurada sin conexión).
            if (new com.tallertech.app.data.remote.session.SessionOwner(context).get() == null) {
                int[] counts = new UnsyncedRecords(com.tallertech.app.data.local.TallerTechDatabase.getInstance(context)).counts();
                if (counts[0] + counts[1] > 0) {
                    SyncManager.problem(context, "Hay registros sin propietario confirmado. Inicia sesión con conexión para confirmarlos.");
                    return permanentFailure(0);
                }
            }
            boolean complete = new SyncCoordinator(context, this::isStopped).synchronize();
            var db = com.tallertech.app.data.local.TallerTechDatabase.getInstance(context);
            if (complete && SyncRepository.count(db, SyncStatus.PENDING) == 0 && SyncRepository.count(db, SyncStatus.ERROR) == 0)
                SyncManager.preferences(context).edit().putLong("lastSuccess", System.currentTimeMillis()).apply();
            return Result.success();
        } catch (SyncHttp.Failure ex) {
            if (ex.code == 401) {
                com.tallertech.app.data.repository.AuthRepository.invalidateSession();
                SyncManager.problem(context, "Sesión expirada. Inicia sesión para sincronizar.");
                return permanentFailure(ex.code);
            }
            if (ex.retryable()) {
                SyncManager.problem(context, "Servidor no disponible (HTTP " + ex.code + "). Se reintentará automáticamente.");
                return Result.retry();
            }
            SyncManager.problem(context, ex.code == 403 ? "Sin permiso para sincronizar (403)" : "Servidor: HTTP " + ex.code);
            return permanentFailure(ex.code);
        } catch (IOException ex) {
            // Transitorio: WorkManager reintenta con backoff exponencial (máx. 5 h) y solo con conexión.
            SyncManager.problem(context, "No se pudo conectar. Los cambios permanecen guardados y se reintentará.");
            return Result.retry();
        } catch (RuntimeException ex) {
            SyncManager.problem(context, "No se pudo completar el merge local. Revisa los datos.");
            return permanentFailure(0);
        }
    }

    /** Sin reintento automático: una nueva escritura, abrir la app o "Sincronizar ahora" vuelven a encolar. */
    private Result permanentFailure(int code) {
        // Solo el código; sin datos del taller ni token.
        android.util.Log.w("TallerTechSync", "Sincronización detenida, código " + code);
        return Result.failure();
    }
}
