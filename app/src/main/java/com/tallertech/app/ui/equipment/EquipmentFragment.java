package com.tallertech.app.ui.equipment;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;
import com.tallertech.app.data.repository.EquipmentRepository;
import com.tallertech.app.data.local.entity.EquipmentEntity;
import com.tallertech.app.data.local.EquipmentDetails;
import com.tallertech.app.ui.common.PagedListLoader;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.tallertech.app.R;

import java.util.ArrayList;
import java.util.List;
import android.widget.TextView;
import com.tallertech.app.data.repository.StatisticsRepository;
import com.tallertech.app.data.repository.ResultCallback;

public class EquipmentFragment extends Fragment {

    private RecyclerView rvEquipment;
    private EquipmentAdapter equipmentAdapter;
    private String searchQuery = "";
    private EquipmentRepository equipmentRepository;
    private PagedListLoader<EquipmentDetails> pager;
    private FloatingActionButton fabNewEquipment;
    private TextInputEditText etSearchEquipment;

    public EquipmentFragment() {
        super(R.layout.fragment_equipment);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);
        com.tallertech.app.data.local.LocalDataObserver.observe(this, this::reloadLocalData);

        // Referencias a los componentes de la pantalla.
        rvEquipment =
                view.findViewById(R.id.rvEquipment);

        etSearchEquipment =
                view.findViewById(R.id.etSearchEquipment);

        fabNewEquipment =
                view.findViewById(R.id.fabNewEquipment);

        equipmentRepository = new EquipmentRepository(requireContext());

        // Configurar la lista de equipos.
        configurarRecyclerView();

        // Filtrar equipos mientras el usuario escribe.
        etSearchEquipment.addTextChangedListener(
                new TextWatcher() {

                    @Override
                    public void beforeTextChanged(
                            CharSequence s,
                            int start,
                            int count,
                            int after) {
                    }

                    @Override
                    public void onTextChanged(
                            CharSequence s,
                            int start,
                            int before,
                            int count) {

                        // La búsqueda abarca todos los equipos de Room y vuelve al primer bloque.
                        // Al restaurar la vista se repone el mismo texto: no es una búsqueda nueva.
                        if (s.toString().equals(searchQuery)) return;
                        searchQuery = s.toString();
                        reiniciarLista();
                    }

                    @Override
                    public void afterTextChanged(
                            Editable s) {
                    }
                }
        );

        // Abrir formulario para registrar un equipo.
        fabNewEquipment.setOnClickListener(v ->
                abrirRegistroEquipo()
        );
        if (!canManage()) fabNewEquipment.hide();

        // Estado vacío: misma acción que el botón flotante, o borrar una búsqueda sin resultados.
        view.findViewById(R.id.btnEmptyAddEquipment).setOnClickListener(v -> abrirRegistroEquipo());
        view.findViewById(R.id.btnClearEquipmentSearch).setOnClickListener(v -> etSearchEquipment.setText(""));
    }

    private void configurarRecyclerView() {

        List<EquipmentUiModel> equipment =
                new ArrayList<>();

        // Mostrar los equipos verticalmente.
        rvEquipment.setLayoutManager(
                new LinearLayoutManager(
                        requireContext()
                )
        );

        // El Adapter también recibe la acción al tocar un equipo.
        equipmentAdapter =
                new EquipmentAdapter(
                        equipment,
                        this::abrirDetalleEquipo
                );

        rvEquipment.setAdapter(
                equipmentAdapter
        );

        View view = requireView();
        View progress = view.findViewById(R.id.progressEquipmentMore);
        pager = new PagedListLoader<>(details -> details.equipment.getId(),
                new PagedListLoader.Listener<EquipmentDetails>() {
                    @Override public void onReplaced(@NonNull List<EquipmentDetails> items, boolean restarted) {
                        if (getView() != view) return;
                        equipmentAdapter.setEquipment(convertir(items));
                        if (restarted) rvEquipment.scrollToPosition(0);
                        actualizarEstadoVacio(view, items.isEmpty());
                    }
                    @Override public void onAppended(@NonNull List<EquipmentDetails> items) {
                        if (getView() == view) equipmentAdapter.addEquipment(convertir(items));
                    }
                    @Override public void onLoadingMore(boolean loading) {
                        if (getView() == view) progress.setVisibility(loading ? View.VISIBLE : View.GONE);
                    }
                    @Override public void onError(@NonNull Exception e) { mostrarErrorCarga(view); }
                });
        pager.attach(rvEquipment);
        reiniciarLista();
    }

    private void reiniciarLista() {
        String query = searchQuery;
        pager.restart((offset, limit, callback) -> equipmentRepository.getDetailsPage(query, offset, limit, callback));
    }

    private List<EquipmentUiModel> convertir(List<EquipmentDetails> equipment) {
        List<EquipmentUiModel> items = new ArrayList<>();
        for (EquipmentDetails details : equipment) {
            EquipmentEntity item = details.equipment;
            items.add(new EquipmentUiModel(item.getId(), item.getClientId(), item.getType(), item.getBrand(),
                    item.getModel(), item.getSerial(), item.getDescription(), details.clientName, details.orderStatus));
        }
        return items;
    }

    /**
     * Sin resultados: "Aún no hay equipos" solo si el taller no tiene ninguno; si hay equipos pero
     * la búsqueda no coincide, se ofrece borrarla. Con resultados se muestra la lista y el botón flotante.
     */
    private void actualizarEstadoVacio(View view, boolean empty) {
        View emptyState = view.findViewById(R.id.layoutEquipmentEmpty);
        if (!empty) {
            emptyState.setVisibility(View.GONE);
            rvEquipment.setVisibility(View.VISIBLE);
            if (canManage()) fabNewEquipment.show(); else fabNewEquipment.hide();
            return;
        }
        String query = searchQuery.trim();
        if (query.isEmpty()) {
            mostrarEstadoVacio(view, false, query);
            return;
        }
        equipmentRepository.count(new ResultCallback<Integer>() {
            @Override public void onResult(Integer total) {
                // Ignora respuestas de una búsqueda que ya cambió.
                if (getView() != view || !query.equals(searchQuery.trim())) return;
                mostrarEstadoVacio(view, total != null && total > 0, query);
            }
            @Override public void onError(Exception e) { mostrarErrorCarga(view); }
        });
    }

    private void mostrarEstadoVacio(View view, boolean noMatches, String query) {
        ((TextView) view.findViewById(R.id.tvEquipmentEmptyTitle)).setText(
                noMatches ? R.string.equipment_no_results_title : R.string.equipment_empty_title);
        ((TextView) view.findViewById(R.id.tvEquipmentEmptyMessage)).setText(noMatches
                ? getString(R.string.equipment_no_results_message, query)
                : getString(R.string.equipment_empty_message));
        view.findViewById(R.id.btnEmptyAddEquipment).setVisibility(noMatches || !canManage() ? View.GONE : View.VISIBLE);
        view.findViewById(R.id.btnClearEquipmentSearch).setVisibility(noMatches ? View.VISIBLE : View.GONE);
        view.findViewById(R.id.layoutEquipmentEmpty).setVisibility(View.VISIBLE);
        rvEquipment.setVisibility(View.GONE);
        // Evita dos acciones iguales mientras se muestra "Agregar equipo" en el estado vacío.
        if (noMatches && canManage()) fabNewEquipment.show(); else fabNewEquipment.hide();
    }

    private void reloadLocalData() {
        View currentView = getView();
        new StatisticsRepository(requireContext()).load(new ResultCallback<StatisticsRepository.Statistics>() {
            @Override public void onResult(StatisticsRepository.Statistics stats) {
                if (currentView == null || getView() != currentView) return;
                ((TextView) currentView.findViewById(R.id.tvTotalEquipment)).setText(String.valueOf(stats.equipment));
                ((TextView) currentView.findViewById(R.id.tvRepairEquipment)).setText(String.valueOf(stats.repairEquipment));
                ((TextView) currentView.findViewById(R.id.tvReadyEquipment)).setText(String.valueOf(stats.readyEquipment));
            }
            @Override public void onError(Exception e) { mostrarErrorCarga(currentView); }
        });
        pager.refresh();
    }

    private void mostrarErrorCarga(View currentView) {
        if (!isAdded() || getView() != currentView || currentView == null) return;
        Toast.makeText(requireContext(), "Error al cargar equipos", Toast.LENGTH_SHORT).show();
    }

    // Registrar equipos: solo ADMIN.
    private static boolean canManage() {
        return com.tallertech.app.data.repository.UserRepository.canManageClientsAndEquipment();
    }

    private void abrirRegistroEquipo() {

        // Abrir formulario de registro.
        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        new RegisterEquipmentFragment()
                )
                .addToBackStack(null)
                .commit();
    }

    private void abrirDetalleEquipo(
            EquipmentUiModel equipment) {

        // Mostrar la información del equipo seleccionado.
        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        EquipmentDetailFragment
                                .newInstance(equipment)
                )
                .addToBackStack(null)
                .commit();
    }
}
