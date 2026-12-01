package com.tallertech.app.ui.orders;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.Chip;
import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.tallertech.app.R;
import com.tallertech.app.data.local.OrderDetails;
import com.tallertech.app.data.repository.ServiceOrderRepository;
import com.tallertech.app.data.repository.ResultCallback;
import com.tallertech.app.ui.common.PagedListLoader;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

public class OrdersFragment extends Fragment {

    private RecyclerView rvOrders;
    private OrderAdapter orderAdapter;
    private ServiceOrderRepository orderRepository;
    private PagedListLoader<OrderDetails> pager;
    private String searchQuery = "";

    public OrdersFragment() {
        super(R.layout.fragment_orders);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);
        com.tallertech.app.data.local.LocalDataObserver.observe(this, this::reloadLocalData);

        // Referencias a la interfaz.
        rvOrders =
                view.findViewById(R.id.rvOrders);

        TextInputEditText etSearchOrder =
                view.findViewById(R.id.etSearchOrder);

        Chip chipAll =
                view.findViewById(R.id.chipAllOrders);

        Chip chipPending =
                view.findViewById(R.id.chipPendingOrders);

        Chip chipDiagnosis =
                view.findViewById(R.id.chipDiagnosisOrders);

        Chip chipRepair =
                view.findViewById(R.id.chipRepairOrders);

        FloatingActionButton fabNewOrder =
                view.findViewById(R.id.fabNewOrder);

        orderRepository = new ServiceOrderRepository(requireContext());
        configurarRecyclerView();

        // Buscar mientras el usuario escribe.
        etSearchOrder.addTextChangedListener(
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

                        // Búsqueda y estado se aplican en Room a todas las órdenes; vuelve al primer bloque.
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

        // Filtros por estado.
        // Cambiar de estado vuelve al primer bloque.
        chipAll.setOnClickListener(v -> reiniciarLista());
        chipPending.setOnClickListener(v -> reiniciarLista());
        chipDiagnosis.setOnClickListener(v -> reiniciarLista());
        chipRepair.setOnClickListener(v -> reiniciarLista());

        // Abrir el formulario de nueva orden.
        fabNewOrder.setOnClickListener(v ->
                abrirNuevaOrden()
        );
    }

    private void configurarRecyclerView() {

        List<OrderUiModel> orders =
                new ArrayList<>();

        rvOrders.setLayoutManager(
                new LinearLayoutManager(
                        requireContext()
                )
        );

        orderAdapter =
                new OrderAdapter(
                        orders,
                        this::abrirDetalleOrden
                );

        rvOrders.setAdapter(
                orderAdapter
        );

        View view = requireView();
        View progress = view.findViewById(R.id.progressOrdersMore);
        pager = new PagedListLoader<>(details -> details.order.getId(),
                new PagedListLoader.Listener<OrderDetails>() {
                    @Override public void onReplaced(@NonNull List<OrderDetails> items, boolean restarted) {
                        if (getView() != view) return;
                        orderAdapter.setOrders(convertir(items));
                        if (restarted) rvOrders.scrollToPosition(0);
                    }
                    @Override public void onAppended(@NonNull List<OrderDetails> items) {
                        if (getView() == view) orderAdapter.addOrders(convertir(items));
                    }
                    @Override public void onLoadingMore(boolean loading) {
                        if (getView() == view) progress.setVisibility(loading ? View.VISIBLE : View.GONE);
                    }
                    @Override public void onError(@NonNull Exception e) {
                        if (!isAdded() || getView() != view) return;
                        Toast.makeText(requireContext(), "Error al cargar órdenes", Toast.LENGTH_SHORT).show();
                    }
                });
        pager.attach(rvOrders);
        reiniciarLista();
    }

    // Estado y búsqueda se leen al cargar cada bloque (la carga ocurre tras restaurar los chips);
    // cualquier cambio de ellos reinicia la lista, así todos los bloques usan la misma consulta.
    private void reiniciarLista() {
        pager.restart((offset, limit, callback) ->
                orderRepository.getPage(estadoSeleccionado(), searchQuery, offset, limit, callback));
    }

    private String estadoSeleccionado() {
        View view = getView();
        if (view == null) return "";
        int selected = ((com.google.android.material.chip.ChipGroup) view.findViewById(R.id.chipGroupOrders)).getCheckedChipId();
        return selected == R.id.chipPendingOrders ? "Pendiente" :
                selected == R.id.chipDiagnosisOrders ? "Diagnóstico" :
                selected == R.id.chipRepairOrders ? "En reparación" : "";
    }

    private List<OrderUiModel> convertir(List<OrderDetails> orders) {
        List<OrderUiModel> items = new ArrayList<>();
        for (OrderDetails order : orders) items.add(OrderUiModel.fromDetails(order));
        return items;
    }

    private void reloadLocalData() {
        pager.refresh();
    }

    private void abrirNuevaOrden() {

        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        new NewOrderFragment()
                )
                .addToBackStack(null)
                .commit();
    }
    private void abrirDetalleOrden(
            OrderUiModel order) {

        // Abrir la orden seleccionada.
        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        OrderDetailFragment
                                .newInstance(order)
                )
                .addToBackStack(null)
                .commit();
    }
}
