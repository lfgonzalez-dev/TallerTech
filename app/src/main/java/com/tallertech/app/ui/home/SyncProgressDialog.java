package com.tallertech.app.ui.home;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.DialogFragment;
import androidx.work.WorkInfo;
import androidx.work.WorkManager;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tallertech.app.R;
import com.tallertech.app.data.repository.ResultCallback;
import com.tallertech.app.data.sync.SyncManager;
import com.tallertech.app.data.sync.SyncRepository;

import java.util.ArrayList;
import java.util.List;

/**
 * Sincronización manual desde Inicio. Usa el flujo existente (SyncRepository.synchronizeNow →
 * SyncManager → SyncWorker) y observa el trabajo único real en WorkManager. Si ya hay una
 * sincronización en ejecución, se conecta a ella en lugar de iniciar otra. Al ser DialogFragment,
 * conserva su estado al rotar; cerrarlo no detiene la sincronización.
 */
public final class SyncProgressDialog extends DialogFragment {

    public static final String TAG = "sync_progress";

    private static final int RUNNING = 0, SUCCESS = 1, FAILED = 2;

    private int phase = RUNNING;
    private String message;
    // Primera lectura del trabajo ya hecha y, si correspondía, sincronización solicitada.
    private boolean started;
    // Se vio trabajo activo después de abrir el modal.
    private boolean sawActive;
    // Trabajos que ya existían al abrir el modal y los que se vieron en ejecución.
    private ArrayList<String> baseline = new ArrayList<>();
    private ArrayList<String> seenRunning = new ArrayList<>();

    private TextView title, detail;
    private View progress;
    private MaterialButton action;

    @Override public void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            phase = state.getInt("phase", RUNNING);
            message = state.getString("message");
            started = state.getBoolean("started");
            sawActive = state.getBoolean("sawActive");
            ArrayList<String> saved = state.getStringArrayList("baseline");
            if (saved != null) baseline = saved;
            saved = state.getStringArrayList("seenRunning");
            if (saved != null) seenRunning = saved;
        }
    }

    @NonNull @Override public Dialog onCreateDialog(@Nullable Bundle state) {
        View view = LayoutInflater.from(requireContext()).inflate(R.layout.dialog_sync_progress, null, false);
        title = view.findViewById(R.id.tvSyncDialogTitle);
        detail = view.findViewById(R.id.tvSyncDialogMessage);
        progress = view.findViewById(R.id.progressSyncDialog);
        action = view.findViewById(R.id.btnSyncDialogAction);
        // "Seguir en segundo plano" o "Listo": cerrar nunca cancela el trabajo.
        action.setOnClickListener(v -> dismiss());

        Dialog dialog = new MaterialAlertDialogBuilder(requireContext()).setView(view).create();
        // Atrás cierra el modal (no bloquea la navegación); un toque fuera no lo cierra por accidente.
        dialog.setCanceledOnTouchOutside(false);
        render();

        if (phase == RUNNING) {
            WorkManager.getInstance(requireContext())
                    .getWorkInfosForUniqueWorkLiveData(SyncManager.WORK_NAME)
                    .observe(this, this::onWork);
        }
        return dialog;
    }

    private void onWork(List<WorkInfo> infos) {
        if (phase != RUNNING) return;
        if (!started) {
            started = true;
            boolean running = false;
            for (WorkInfo info : infos) {
                baseline.add(info.getId().toString());
                running |= info.getState() == WorkInfo.State.RUNNING;
            }
            if (running) {
                sawActive = true;
            } else {
                solicitarSincronizacion();
                return;
            }
        }

        boolean active = false, retrying = false, failed = false, newFinished = false;
        for (WorkInfo info : infos) {
            String id = info.getId().toString();
            WorkInfo.State state = info.getState();
            boolean ours = !baseline.contains(id) || seenRunning.contains(id);
            if (state == WorkInfo.State.RUNNING) {
                active = true;
                if (!seenRunning.contains(id)) seenRunning.add(id);
            } else if (state == WorkInfo.State.ENQUEUED || state == WorkInfo.State.BLOCKED) {
                // Un trabajo nuestro que vuelve a la cola tras ejecutarse es un reintento por error.
                if (state == WorkInfo.State.ENQUEUED && info.getRunAttemptCount() > 0 && ours) retrying = true;
                else active = true;
            } else if (ours) {
                newFinished = true;
                failed |= state == WorkInfo.State.FAILED || state == WorkInfo.State.CANCELLED;
            }
        }

        if (retrying) {
            terminar(false, null);
        } else if (active) {
            sawActive = true;
        } else if (sawActive || newFinished) {
            terminar(!failed, null);
        }
        // Si no hay nada activo ni terminado, el encolado todavía no se registró: se sigue esperando.
    }

    private void solicitarSincronizacion() {
        new SyncRepository(requireContext()).synchronizeNow(new ResultCallback<Boolean>() {
            @Override public void onResult(Boolean online) {
                // Sin conexión el trabajo queda en espera (sin tocar registros): se informa ya;
                // WorkManager lo ejecutará al volver la red.
                if (isAdded() && phase == RUNNING && !Boolean.TRUE.equals(online)) {
                    terminar(false, getString(R.string.sync_dialog_offline));
                }
            }
            @Override public void onError(Exception e) {
                if (isAdded() && phase == RUNNING) terminar(false, getString(R.string.sync_dialog_failed_generic) + " " + getString(R.string.sync_dialog_saved_locally));
            }
        });
    }

    /** Fija el resultado; si no se da un mensaje, se usa el estado real guardado por SyncWorker. */
    private void terminar(boolean success, @Nullable String fixedMessage) {
        if (phase != RUNNING) return;
        if (fixedMessage != null) {
            mostrar(FAILED, fixedMessage);
            return;
        }
        new SyncRepository(requireContext()).load(new ResultCallback<SyncRepository.State>() {
            @Override public void onResult(SyncRepository.State state) {
                if (!isAdded() || phase != RUNNING) return;
                if (success && state.problem == null && state.errors == 0) {
                    mostrar(SUCCESS, getString(R.string.sync_dialog_success_detail));
                } else if (success && state.problem == null) {
                    mostrar(FAILED, getResources().getQuantityString(
                            R.plurals.sync_dialog_record_errors, state.errors, state.errors));
                } else if (!state.connected) {
                    mostrar(FAILED, getString(R.string.sync_dialog_offline));
                } else {
                    // Mensaje real de SyncWorker (p. ej. servidor no disponible o sesión expirada).
                    String reason = state.problem != null ? state.problem : getString(R.string.sync_dialog_failed_generic);
                    mostrar(FAILED, reason + " " + getString(R.string.sync_dialog_saved_locally));
                }
            }
            @Override public void onError(Exception e) {
                if (isAdded() && phase == RUNNING) mostrar(FAILED, getString(R.string.sync_dialog_failed_generic) + " " + getString(R.string.sync_dialog_saved_locally));
            }
        });
    }

    private void mostrar(int newPhase, String text) {
        phase = newPhase;
        message = text;
        render();
    }

    private void render() {
        if (title == null) return;
        boolean running = phase == RUNNING;
        title.setText(running ? R.string.sync_dialog_running
                : phase == SUCCESS ? R.string.sync_dialog_success : R.string.sync_dialog_failed);
        detail.setText(running ? getString(R.string.sync_dialog_running_detail) : message);
        progress.setVisibility(running ? View.VISIBLE : View.GONE);
        action.setText(running ? R.string.sync_dialog_background : R.string.sync_dialog_done);
    }

    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("phase", phase);
        out.putString("message", message);
        out.putBoolean("started", started);
        out.putBoolean("sawActive", sawActive);
        out.putStringArrayList("baseline", baseline);
        out.putStringArrayList("seenRunning", seenRunning);
    }
}
