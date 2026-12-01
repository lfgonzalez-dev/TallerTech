package com.tallertech.app.data.sync;

import android.content.Context;
import androidx.work.*;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

public final class SyncManager {
    public static final String WORK_NAME = "tallertech-sync";
    // Serializa las decisiones de encolado para no crear trabajos duplicados.
    private static final ExecutorService SCHEDULER = Executors.newSingleThreadExecutor();
    private SyncManager() {}

    /** Pide una sincronización tras una escritura local. Si ya hay una en cola, la reutiliza. */
    public static void request(Context context) { schedule(context.getApplicationContext(), false); }

    /**
     * Al abrir la app o al sincronizar manualmente: además de encolar, reinicia un trabajo
     * que esté esperando su backoff tras errores transitorios, para no esperar horas.
     */
    public static void resume(Context context) { schedule(context.getApplicationContext(), true); }

    private static void schedule(Context app, boolean restartBackoff) {
        SCHEDULER.execute(() -> {
            try {
                WorkManager manager = WorkManager.getInstance(app);
                List<WorkInfo> infos = manager.getWorkInfosForUniqueWork(WORK_NAME).get();
                boolean running = false, waiting = false, backingOff = false;
                for (WorkInfo info : infos) {
                    WorkInfo.State state = info.getState();
                    running |= state == WorkInfo.State.RUNNING;
                    if (state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.BLOCKED) {
                        waiting = true;
                        backingOff |= state == WorkInfo.State.ENQUEUED && info.getRunAttemptCount() > 0;
                    }
                }
                if (restartBackoff && backingOff && !running) {
                    // Solo se reemplaza trabajo en espera; nunca uno en ejecución.
                    manager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, newWork());
                } else if (!waiting) {
                    // Si hay uno en ejecución, se encadena detrás para incluir escrituras recientes;
                    // si el anterior falló o terminó, se reemplaza.
                    manager.enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, newWork());
                }
                // Si ya hay uno en cola, procesará todos los registros PENDING al ejecutarse.
            } catch (Exception ex) {
                if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
                problem(app, "No se pudo programar la sincronización");
            }
        });
    }

    private static OneTimeWorkRequest newWork() {
        return new OneTimeWorkRequest.Builder(SyncWorker.class)
                .setConstraints(new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build();
    }

    public static android.content.SharedPreferences preferences(Context context) {
        return context.getApplicationContext().getSharedPreferences("sync_state", Context.MODE_PRIVATE);
    }
    public static void problem(Context context, String message) {
        preferences(context).edit().putString("problem", message).apply();
    }
}
