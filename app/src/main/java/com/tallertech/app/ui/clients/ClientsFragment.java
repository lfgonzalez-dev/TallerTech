package com.tallertech.app.ui.clients;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.floatingactionbutton.FloatingActionButton;
import com.google.android.material.textfield.TextInputEditText;
import com.tallertech.app.R;
import com.tallertech.app.data.local.ClientListItem;
import com.tallertech.app.data.local.entity.ClientEntity;
import com.tallertech.app.ui.common.PagedListLoader;
import com.tallertech.app.data.repository.ClientRepository;

import java.util.ArrayList;
import java.util.List;
import android.widget.TextView;
import com.tallertech.app.data.repository.StatisticsRepository;
import com.tallertech.app.data.repository.ResultCallback;

public class ClientsFragment extends Fragment {

    private RecyclerView rvClients;
    private ClientAdapter clientAdapter;

    private ClientRepository clientRepository;
    private PagedListLoader<ClientListItem> pager;
    private String searchQuery = "";

    public ClientsFragment() {
        super(R.layout.fragments_clients);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);
        com.tallertech.app.data.local.LocalDataObserver.observe(this, this::reloadLocalData);

        rvClients =
                view.findViewById(R.id.rvClients);

        TextInputEditText etSearchClient =
                view.findViewById(R.id.etSearchClient);

        FloatingActionButton fabNewClient =
                view.findViewById(R.id.fabNewClient);

        // Acceso a Room mediante Repository.
        clientRepository =
                new ClientRepository(requireContext());

        configurarRecyclerView();

        // Buscar mientras el usuario escribe.
        etSearchClient.addTextChangedListener(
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

                        // La búsqueda abarca todos los clientes de Room y vuelve al primer bloque.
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

        fabNewClient.setOnClickListener(v ->
                abrirRegistroCliente()
        );
        // Registrar clientes: solo ADMIN.
        if (!com.tallertech.app.data.repository.UserRepository.canManageClientsAndEquipment()) fabNewClient.hide();
    }

    private void reloadLocalData() {

        pager.refresh();
        View view = getView();
        new StatisticsRepository(requireContext()).load(new ResultCallback<StatisticsRepository.Statistics>() {
            @Override public void onResult(StatisticsRepository.Statistics stats) {
                if (view == null || getView() != view) return;
                ((TextView) view.findViewById(R.id.tvClientCount)).setText(String.valueOf(stats.clients));
                ((TextView) view.findViewById(R.id.tvRecentClientCount)).setText(String.valueOf(stats.recentOrders));
            }
            @Override public void onError(Exception e) {
                if (!isAdded() || view == null || getView() != view) return;
                Toast.makeText(requireContext(), "Error al cargar contador de clientes", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void configurarRecyclerView() {

        rvClients.setLayoutManager(
                new LinearLayoutManager(
                        requireContext()
                )
        );

        // Inicialmente la lista está vacía.
        clientAdapter =
                new ClientAdapter(
                        new ArrayList<>(),
                        this::abrirDetalleCliente
                );

        rvClients.setAdapter(clientAdapter);

        View view = requireView();
        View progress = view.findViewById(R.id.progressClientsMore);
        pager = new PagedListLoader<>(item -> item.client.getId(),
                new PagedListLoader.Listener<ClientListItem>() {
                    @Override public void onReplaced(@NonNull List<ClientListItem> items, boolean restarted) {
                        if (getView() != view) return;
                        clientAdapter.setClients(convertir(items));
                        if (restarted) rvClients.scrollToPosition(0);
                    }
                    @Override public void onAppended(@NonNull List<ClientListItem> items) {
                        if (getView() == view) clientAdapter.addClients(convertir(items));
                    }
                    @Override public void onLoadingMore(boolean loading) {
                        if (getView() == view) progress.setVisibility(loading ? View.VISIBLE : View.GONE);
                    }
                    @Override public void onError(@NonNull Exception e) {
                        if (!isAdded() || getView() != view) return;
                        Toast.makeText(requireContext(), "Error al cargar clientes", Toast.LENGTH_SHORT).show();
                    }
                });
        pager.attach(rvClients);
        reiniciarLista();
    }

    private void reiniciarLista() {
        String query = searchQuery;
        pager.restart((offset, limit, callback) -> clientRepository.getPage(query, offset, limit, callback));
    }

    private List<ClientUiModel> convertir(List<ClientListItem> items) {
        List<ClientUiModel> uiClients = new ArrayList<>();
        for (ClientListItem item : items) uiClients.add(convertirAUiModel(item.client, item.equipmentCount));
        return uiClients;
    }

    private ClientUiModel convertirAUiModel(
            ClientEntity client, int count) {

        String initials =
                obtenerIniciales(
                        client.getName()
                );

        return new ClientUiModel(
                client.getId(),
                initials,
                client.getName(),
                client.getPhone(),
                client.getEmail(),
                client.getAddress(),
                client.getNotes(),
                count + (count == 1 ? " equipo" : " equipos")
        );
    }

    private String obtenerIniciales(
            String name) {

        if (name == null
                || name.trim().isEmpty()) {

            return "CL";
        }

        String[] parts =
                name.trim().split("\\s+");

        if (parts.length == 1) {

            return parts[0]
                    .substring(0, 1)
                    .toUpperCase();
        }

        return (
                parts[0].substring(0, 1)
                        + parts[1].substring(0, 1)
        ).toUpperCase();
    }

    private void abrirDetalleCliente(
            ClientUiModel client) {

        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        ClientDetailFragment
                                .newInstance(client)
                )
                .addToBackStack(null)
                .commit();
    }

    private void abrirRegistroCliente() {

        requireActivity()
                .getSupportFragmentManager()
                .beginTransaction()
                .replace(
                        R.id.fragmentContainer,
                        new RegisterClientFragment()
                )
                .addToBackStack(null)
                .commit();
    }
}
