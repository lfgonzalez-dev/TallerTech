package com.tallertech.app.ui.orders;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;
import android.widget.AutoCompleteTextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.tallertech.app.R;
import com.tallertech.app.data.local.entity.ClientEntity;
import com.tallertech.app.data.local.entity.EquipmentEntity;
import com.tallertech.app.data.remote.dto.auth.UserDto;
import com.tallertech.app.data.repository.ClientRepository;
import com.tallertech.app.data.repository.EquipmentRepository;
import com.tallertech.app.data.repository.ServiceOrderRepository;
import com.tallertech.app.data.repository.UserRepository;
import com.tallertech.app.data.repository.ResultCallback;
import com.tallertech.app.ui.common.SearchableSelector;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

public class NewOrderFragment extends Fragment {
    private AutoCompleteTextView etClient, etEquipment, etTechnician;
    private TextInputEditText etIssue, etDate;
    private TextInputLayout tilClient, tilEquipment, tilIssue, tilTechnician, tilDate;
    private MaterialButton btnCreate;
    private SearchableSelector<ClientEntity> clientSelector;
    private SearchableSelector<EquipmentEntity> equipmentSelector;
    private SearchableSelector<UserDto> technicianSelector;
    private boolean saving;
    private final Calendar selectedDate = Calendar.getInstance();

    public NewOrderFragment() { super(R.layout.fragment_new_order); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        tilClient = view.findViewById(R.id.tilOrderClient);
        tilEquipment = view.findViewById(R.id.tilOrderEquipment);
        tilIssue = view.findViewById(R.id.tilOrderIssue);
        tilTechnician = view.findViewById(R.id.tilOrderTechnician);
        tilDate = view.findViewById(R.id.tilOrderDate);
        etClient = view.findViewById(R.id.etOrderClient);
        etEquipment = view.findViewById(R.id.etOrderEquipment);
        etTechnician = view.findViewById(R.id.etOrderTechnician);
        etIssue = view.findViewById(R.id.etOrderIssue);
        etDate = view.findViewById(R.id.etOrderDate);
        btnCreate = view.findViewById(R.id.btnCreateOrder);
        saving = false;
        // Listas buscables sobre los datos de Room: cliente por nombre, teléfono o correo;
        // equipo por marca, modelo, serie o tipo.
        clientSelector = new SearchableSelector<>(etClient,
                client -> client.getName() + " · " + client.getPhone(),
                client -> new String[]{client.getName(), client.getPhone(), client.getEmail()});
        equipmentSelector = new SearchableSelector<>(etEquipment,
                item -> item.getBrand() + " " + item.getModel() + " · " + item.getSerial(),
                item -> new String[]{item.getBrand(), item.getModel(), item.getSerial(), item.getType()});
        // Técnico: solo usuarios registrados y activos elegidos de la lista; el texto escrito solo busca.
        technicianSelector = new SearchableSelector<>(etTechnician,
                user -> user.email == null || user.email.isEmpty() ? user.name : user.name + " · " + user.email,
                user -> new String[]{user.name, user.email});
        technicianSelector.setOnChange(user -> { if (user != null) tilTechnician.setError(null); });
        etClient.setEnabled(false);
        etEquipment.setEnabled(false);
        etTechnician.setEnabled(false);
        cargarTecnicos(view);
        actualizarFecha();
        // Fechas pasadas, de hoy o futuras (programadas), hasta un año desde hoy.
        etDate.setOnClickListener(v -> {
            DatePickerDialog dialog = new DatePickerDialog(requireContext(), (picker, year, month, day) -> {
                Calendar picked = (Calendar) selectedDate.clone();
                picked.set(year, month, day);
                String dateError = OrderDateRules.error(picked.getTimeInMillis(), Calendar.getInstance());
                tilDate.setError(dateError);
                if (dateError != null) return;
                selectedDate.set(year, month, day);
                actualizarFecha();
            }, selectedDate.get(Calendar.YEAR), selectedDate.get(Calendar.MONTH),
                    selectedDate.get(Calendar.DAY_OF_MONTH));
            dialog.getDatePicker().setMaxDate(OrderDateRules.maxDate(Calendar.getInstance()));
            dialog.show();
        });
        // Cambiar de cliente reinicia el equipo: solo se ofrecen los equipos del cliente elegido.
        clientSelector.setOnChange(client -> {
            if (client != null) tilClient.setError(null);
            cargarEquipos(client, view);
        });
        equipmentSelector.setOnChange(item -> { if (item != null) tilEquipment.setError(null); });
        new ClientRepository(requireContext()).getAll(new ClientRepository.ClientsCallback() {
            @Override public void onResult(List<ClientEntity> clients) {
                if (!isAdded() || getView() != view) return;
                clientSelector.setItems(clients);
                etClient.setEnabled(!clients.isEmpty());
                if (clients.isEmpty()) tilClient.setError("Registra un cliente antes de crear una orden");
            }
            @Override public void onError(Exception e) {
                if (getView() == view) tilClient.setError("Error al cargar clientes");
            }
        });
        btnCreate.setOnClickListener(v -> guardar());
        view.findViewById(R.id.btnCancelOrder).setOnClickListener(v -> getParentFragmentManager().popBackStack());
    }

    private void cargarEquipos(@Nullable ClientEntity client, View view) {
        equipmentSelector.setItems(java.util.Collections.emptyList());
        etEquipment.setEnabled(false);
        tilEquipment.setError(null);
        if (client == null) return;
        String clientId = client.getId();
        new EquipmentRepository(requireContext()).getByClient(clientId, new ResultCallback<List<EquipmentEntity>>() {
            @Override public void onResult(List<EquipmentEntity> equipment) {
                if (!isAdded() || getView() != view || !isCurrentClient(clientId)) return;
                equipmentSelector.setItems(equipment);
                etEquipment.setEnabled(!equipment.isEmpty());
                tilEquipment.setError(equipment.isEmpty() ? "Este cliente no tiene equipos registrados" : null);
            }
            @Override public void onError(Exception e) {
                if (getView() == view && isCurrentClient(clientId)) {
                    tilEquipment.setError("Error al cargar equipos");
                }
            }
        });
    }

    private void cargarTecnicos(View view) {
        new UserRepository(requireContext()).activeTechnicians(new ResultCallback<List<UserDto>>() {
            @Override public void onResult(List<UserDto> technicians) {
                if (!isAdded() || getView() != view) return;
                technicianSelector.setItems(technicians);
                etTechnician.setEnabled(!technicians.isEmpty());
                if (technicians.isEmpty()) {
                    tilTechnician.setError("No hay técnicos activos registrados. Un administrador debe agregar uno en Perfil → Usuarios");
                    return;
                }
                // Si la sesión actual es de un técnico de la lista, se propone como asignado.
                var currentUser = com.tallertech.app.data.repository.AuthRepository.getCurrentUser();
                for (UserDto technician : technicians) {
                    if (currentUser != null && technician.id.equals(currentUser.id)) technicianSelector.select(technician);
                }
            }
            @Override public void onError(Exception e) {
                if (getView() == view) tilTechnician.setError("Error al cargar técnicos");
            }
        });
    }

    private boolean isCurrentClient(String clientId) {
        ClientEntity current = clientSelector.getSelected();
        return current != null && clientId.equals(current.getId());
    }

    private void actualizarFecha() {
        etDate.setText(new SimpleDateFormat("dd MMM yyyy", new Locale("es", "SV")).format(selectedDate.getTime()));
    }

    private void guardar() {
        if (saving) return;
        tilClient.setError(null);
        tilEquipment.setError(null);
        tilIssue.setError(null);
        tilTechnician.setError(null);
        tilDate.setError(null);
        boolean valid = true;
        ClientEntity selectedClient = clientSelector.getSelected();
        EquipmentEntity selectedEquipment = equipmentSelector.getSelected();
        if (selectedClient == null) {
            tilClient.setError("Selecciona un cliente de la lista");
            valid = false;
        }
        if (selectedEquipment == null || selectedClient == null || !selectedEquipment.getClientId().equals(selectedClient.getId())) {
            tilEquipment.setError("Selecciona un equipo del cliente de la lista");
            valid = false;
        }
        String issue = etIssue.getText().toString().trim();
        if (issue.isEmpty()) {
            tilIssue.setError("Describe el problema reportado");
            valid = false;
        }
        UserDto selectedTechnician = technicianSelector.getSelected();
        if (selectedTechnician == null) {
            tilTechnician.setError("Selecciona un técnico activo de la lista");
            valid = false;
        }
        // Se vuelve a validar al guardar: la fecha pudo quedar fuera del límite si la pantalla siguió abierta.
        String dateError = OrderDateRules.error(selectedDate.getTimeInMillis(), Calendar.getInstance());
        if (dateError != null) {
            tilDate.setError(dateError);
            valid = false;
        }
        if (!valid) return;
        saving = true;
        btnCreate.setEnabled(false);
        View view = getView();
        // Contrato actual de la orden: technician guarda el nombre del técnico elegido.
        new ServiceOrderRepository(requireContext()).create(selectedClient.getId(), selectedEquipment.getId(), issue,
                selectedDate.getTimeInMillis(), selectedTechnician.name, new ResultCallback<String>() {
                    @Override public void onResult(String code) {
                        if (!isAdded() || getView() != view) return;
                        Toast.makeText(requireContext(), "Orden registrada: " + code, Toast.LENGTH_SHORT).show();
                        getParentFragmentManager().popBackStack();
                    }
                    @Override public void onError(Exception e) {
                        if (!isAdded() || getView() != view) return;
                        saving = false;
                        btnCreate.setEnabled(true);
                        Toast.makeText(requireContext(), "Error al guardar la orden; verifica cliente y equipo", Toast.LENGTH_LONG).show();
                    }
                });
    }
}
