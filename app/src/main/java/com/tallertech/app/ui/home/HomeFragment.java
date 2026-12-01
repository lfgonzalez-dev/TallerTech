package com.tallertech.app.ui.home;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.google.android.material.button.MaterialButton;
import com.tallertech.app.R;
import com.tallertech.app.ui.clients.RegisterClientFragment;
import com.tallertech.app.ui.common.ThemePreferences;
import com.tallertech.app.ui.orders.NewOrderFragment;
import com.tallertech.app.data.repository.StatisticsRepository;
import com.tallertech.app.data.repository.ResultCallback;
import android.widget.TextView;
import android.widget.Toast;


public class HomeFragment  extends Fragment{
    public HomeFragment(){
        super(R.layout.fragment_home);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);
        com.tallertech.app.data.local.LocalDataObserver.observe(this, this::reloadLocalData);

        MaterialToolbar toolbar = view.findViewById(R.id.homeToolbar);
        toolbar.setOnMenuItemClickListener(item -> {
            int id = item.getItemId();
            if (id == R.id.action_home_profile) {
                // Reutiliza la navegación inferior para que la pestaña Perfil quede marcada
                BottomNavigationView nav = requireActivity().findViewById(R.id.bottomNavigation);
                nav.setSelectedItemId(R.id.nav_profile);
                return true;
            } else if (id == R.id.action_home_sync) {
                sincronizarAhora();
                return true;
            } else if (id == R.id.action_home_theme) {
                ThemePreferences.showPicker(requireContext());
                return true;
            } else if (id == R.id.action_home_logout) {
                com.tallertech.app.ui.common.LogoutFlow.start(this, null);
                return true;
            }
            return false;
        });

        //Obtenemos los botones del layout del fragment
        MaterialButton btnNewOrder =
                view.findViewById(R.id.btnNewOrder);

        MaterialButton btnNewClient =
                view.findViewById(R.id.btnNewClient);

        //Abrir formuluario de nueva orden
        btnNewOrder.setOnClickListener(v ->
                abrirFragment(new NewOrderFragment())
        );

        //Abrir formulario de registro cliente (solo ADMIN)
        btnNewClient.setOnClickListener(v ->
                abrirFragment(new RegisterClientFragment())
        );
        btnNewClient.setVisibility(com.tallertech.app.data.repository.UserRepository.canManageClientsAndEquipment()
                ? View.VISIBLE : View.GONE);

        View syncStatus = view.findViewById(R.id.cardHomeSyncStatus);
        syncStatus.setOnClickListener(v -> abrirFragment(new com.tallertech.app.ui.sync.SyncFragment()));
    }

    /**
     * Indicador compacto con los conteos reales de Room. Se recarga con LocalDataObserver, que
     * detecta cualquier cambio en las tablas (incluido el syncStatus de cada registro).
     */
    private void cargarEstadoSincronizacion(View view) {
        new com.tallertech.app.data.sync.SyncRepository(requireContext()).load(
                new ResultCallback<com.tallertech.app.data.sync.SyncRepository.State>() {
            @Override public void onResult(com.tallertech.app.data.sync.SyncRepository.State state) {
                if (!isAdded() || getView() != view) return;
                TextView text = view.findViewById(R.id.tvHomeSyncStatus);
                android.widget.ImageView icon = view.findViewById(R.id.ivHomeSyncStatus);
                String label;
                if (state.pending == 0 && state.errors == 0) {
                    label = getString(R.string.sync_status_all_synced);
                } else {
                    StringBuilder parts = new StringBuilder();
                    if (state.pending > 0)
                        parts.append(getResources().getQuantityString(R.plurals.sync_status_pending, state.pending, state.pending));
                    if (state.errors > 0) {
                        if (parts.length() > 0) parts.append(" · ");
                        parts.append(getResources().getQuantityString(R.plurals.sync_status_errors, state.errors, state.errors));
                    }
                    if (state.pending > 0 && !state.connected) parts.append(" · sin conexión");
                    label = parts.toString();
                }
                text.setText(label);
                // Con errores se resalta; si todo está sincronizado queda discreto.
                int color = androidx.core.content.ContextCompat.getColor(requireContext(),
                        state.errors > 0 ? R.color.tt_danger : state.pending > 0 ? R.color.tt_text_primary : R.color.tt_text_secondary);
                text.setTextColor(color);
                icon.setImageTintList(android.content.res.ColorStateList.valueOf(color));
                view.findViewById(R.id.cardHomeSyncStatus).setContentDescription(
                        "Sincronización: " + label + ". " + getString(R.string.sync_status_open_hint));
            }
            @Override public void onError(Exception e) { }
        });
    }

    // Sincronización manual en un modal; la pantalla de Sincronización sigue disponible desde Perfil.
    private void sincronizarAhora() {
        // Un solo modal: un segundo toque no inicia otra sincronización.
        if (getChildFragmentManager().findFragmentByTag(SyncProgressDialog.TAG) != null) return;
        if (getChildFragmentManager().isStateSaved()) return;
        // showNow agrega el modal de inmediato, así dos toques seguidos no crean dos.
        new SyncProgressDialog().showNow(getChildFragmentManager(), SyncProgressDialog.TAG);
    }

    private void abrirFragment(Fragment fragment) {

        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(R.id.fragmentContainer, fragment)
                .addToBackStack(null)
                .commit();
    }

    private void reloadLocalData() {
        View view = getView();
        if (view == null) return;
        cargarEstadoSincronizacion(view);
        new StatisticsRepository(requireContext()).load(new ResultCallback<StatisticsRepository.Statistics>() {
            @Override public void onResult(StatisticsRepository.Statistics stats) {
                if (!isAdded() || getView() != view) return;
                ((TextView) view.findViewById(R.id.tvActiveOrders)).setText(String.valueOf(stats.activeOrders));
                ((TextView) view.findViewById(R.id.tvEquipmentCount)).setText(String.valueOf(stats.activeEquipment));
                ((TextView) view.findViewById(R.id.tvHomeRecentOrder)).setText(stats.latestOrder == null ? "Sin órdenes" : stats.latestOrder.order.getCode());
                ((TextView) view.findViewById(R.id.tvHomeRecentEquipment)).setText(stats.latestOrder == null ? "" :
                        stats.latestOrder.equipmentName + " · " + stats.latestOrder.order.getStatus());
            }
            @Override public void onError(Exception e) {
                if (!isAdded() || getView() != view) return;
                Toast.makeText(requireContext(), "Error al cargar estadísticas", Toast.LENGTH_SHORT).show();
            }
        });
    }

}
