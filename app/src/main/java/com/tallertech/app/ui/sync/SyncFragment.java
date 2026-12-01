package com.tallertech.app.ui.sync;

import android.content.*;
import android.net.*;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.work.*;
import com.tallertech.app.R;
import com.tallertech.app.data.sync.*;
import com.tallertech.app.data.local.LocalDataObserver;
import com.tallertech.app.data.repository.ResultCallback;
import java.text.DateFormat;
import java.util.Date;

public final class SyncFragment extends Fragment {
    private boolean running, requesting, queued;
    // Se pidió sincronizar sin red: se muestra el aviso hasta que vuelva la conexión.
    private boolean offlineNotice;
    private ConnectivityManager connectivity;
    private final ConnectivityManager.NetworkCallback network = new ConnectivityManager.NetworkCallback() {
        @Override public void onCapabilitiesChanged(@NonNull Network network, @NonNull NetworkCapabilities caps) { refreshOnMain(); }
        @Override public void onLost(@NonNull Network network) { refreshOnMain(); }
    };
    public SyncFragment() { super(R.layout.fragment_sync); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        view.findViewById(R.id.btnBackSync).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        view.findViewById(R.id.btnSyncNow).setOnClickListener(v -> {
            requesting = true; v.setEnabled(false);
            new SyncRepository(requireContext()).synchronizeNow(new ResultCallback<Boolean>() {
                @Override public void onResult(Boolean online) {
                    requesting = false;
                    offlineNotice = !Boolean.TRUE.equals(online);
                    if (offlineNotice && isAdded())
                        Toast.makeText(requireContext(), R.string.sync_dialog_offline, Toast.LENGTH_LONG).show();
                    refresh();
                }
                @Override public void onError(Exception error) {
                    requesting = false;
                    if (isAdded()) Toast.makeText(requireContext(),
                            getString(R.string.sync_dialog_failed_generic) + " " + getString(R.string.sync_dialog_saved_locally),
                            Toast.LENGTH_LONG).show();
                    refresh();
                }
            });
        });
        LocalDataObserver.observe(this, this::refresh);
        WorkManager.getInstance(requireContext()).getWorkInfosForUniqueWorkLiveData(SyncManager.WORK_NAME)
                .observe(getViewLifecycleOwner(), infos -> {
                    running = false; queued = false;
                    for (WorkInfo info : infos) {
                        running |= info.getState() == WorkInfo.State.RUNNING;
                        queued |= info.getState() == WorkInfo.State.ENQUEUED || info.getState() == WorkInfo.State.BLOCKED;
                    }
                    refresh();
                });
    }
    @Override public void onStart() {
        super.onStart();
        connectivity = requireContext().getSystemService(ConnectivityManager.class);
        connectivity.registerDefaultNetworkCallback(network);
        refresh();
    }
    @Override public void onStop() { connectivity.unregisterNetworkCallback(network); super.onStop(); }
    private void refreshOnMain() { if (getActivity() != null) requireActivity().runOnUiThread(this::refresh); }
    private void refresh() {
        View view = getView();
        if (view == null || !isAdded()) return;
        new SyncRepository(requireContext()).load(new ResultCallback<SyncRepository.State>() {
            @Override public void onResult(SyncRepository.State state) {
                if (getView() != view) return;
                if (state.connected) offlineNotice = false;
                // Tras pedir sincronizar sin red nunca se muestra "Sincronizado".
                String status = running ? "Sincronizando" : offlineNotice ? "Sin conexión"
                        : state.errors > 0 || state.problem != null ? "Error"
                        : state.pending > 0 || queued ? "Pendiente" : state.lastSuccess > 0 ? "Sincronizado" : "Pendiente";
                ((TextView) view.findViewById(R.id.syncGeneral)).setText(status);
                ((TextView) view.findViewById(R.id.syncConnectivity)).setText(state.connected ? "Conexión disponible" : "Sin conexión a Internet");
                ((TextView) view.findViewById(R.id.syncCounts)).setText(String.valueOf(state.pending));
                ((TextView) view.findViewById(R.id.syncErrors)).setText(String.valueOf(state.errors));
                ((TextView) view.findViewById(R.id.syncLastSuccess)).setText(
                        (state.lastSuccess == 0 ? "Todavía no realizada" : DateFormat.getDateTimeInstance().format(new Date(state.lastSuccess))));
                // Aviso sin conexión, último problema registrado y errores que requieren atención.
                StringBuilder notice = new StringBuilder();
                if (offlineNotice) notice.append(getString(R.string.sync_dialog_offline));
                else if (state.problem != null) notice.append(state.problem);
                if (state.errors > 0) {
                    if (notice.length() > 0) notice.append('\n');
                    notice.append(getResources().getQuantityString(R.plurals.sync_errors_attention, state.errors, state.errors));
                }
                ((TextView) view.findViewById(R.id.syncProblem)).setText(notice);
                view.findViewById(R.id.syncProblem).setVisibility(notice.length() == 0 ? View.GONE : View.VISIBLE);
                view.findViewById(R.id.btnSyncNow).setEnabled(!running && !requesting);
            }
            @Override public void onError(Exception error) {
                if (getView() == view) ((TextView) view.findViewById(R.id.syncGeneral)).setText("Error al consultar el estado local");
            }
        });
    }
}
