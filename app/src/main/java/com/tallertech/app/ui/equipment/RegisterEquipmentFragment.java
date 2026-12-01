package com.tallertech.app.ui.equipment;

import android.os.Bundle;
import com.tallertech.app.data.local.entity.ClientEntity;
import com.tallertech.app.data.local.entity.EquipmentEntity;
import com.tallertech.app.data.repository.ClientRepository;
import com.tallertech.app.data.repository.EquipmentRepository;
import java.util.List;
import java.util.UUID;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.tallertech.app.R;
import com.tallertech.app.ui.common.SearchableSelector;

public class RegisterEquipmentFragment extends Fragment {

    private SearchableSelector<ClientEntity> clientSelector;
    private MaterialButton btnSave;
    private boolean saving;

    private TextInputLayout tilClient;
    private TextInputLayout tilType;
    private TextInputLayout tilBrand;
    private TextInputLayout tilModel;
    private TextInputLayout tilSerial;

    private AutoCompleteTextView etClient;
    private AutoCompleteTextView etType;

    private TextInputEditText etBrand;
    private TextInputEditText etModel;
    private TextInputEditText etSerial;
    private TextInputEditText etDescription;

    public RegisterEquipmentFragment() {
        super(R.layout.fragment_register_equipment);
    }

    @Override
    public void onViewCreated(
            @NonNull View view,
            @Nullable Bundle savedInstanceState) {

        super.onViewCreated(view, savedInstanceState);
        // Solo ADMIN crea o edita clientes y equipos; TECNICO solo los consulta.
        if (!com.tallertech.app.data.repository.UserRepository.canManageClientsAndEquipment()) {
            getParentFragmentManager().popBackStack();
            return;
        }

        // Referencias a los campos del formulario.
        tilClient = view.findViewById(R.id.tilEquipmentClient);
        tilType = view.findViewById(R.id.tilEquipmentType);
        tilBrand = view.findViewById(R.id.tilEquipmentBrand);
        tilModel = view.findViewById(R.id.tilEquipmentModel);
        tilSerial = view.findViewById(R.id.tilEquipmentSerial);

        etClient = view.findViewById(R.id.etEquipmentClient);
        etType = view.findViewById(R.id.etEquipmentType);

        etBrand = view.findViewById(R.id.etEquipmentBrand);
        etModel = view.findViewById(R.id.etEquipmentModel);
        etSerial = view.findViewById(R.id.etEquipmentSerial);
        etDescription = view.findViewById(R.id.etEquipmentDescription);

        saving = false;
        btnSave =
                view.findViewById(R.id.btnSaveEquipment);

        MaterialButton btnCancel =
                view.findViewById(R.id.btnCancelEquipment);

        // Configurar los selectores de cliente y tipo.
        configurarDropdowns();

        btnSave.setOnClickListener(v ->
                validarFormulario()
        );

        btnCancel.setOnClickListener(v ->
                requireActivity()
                        .getSupportFragmentManager()
                        .popBackStack()
        );
    }

    private void configurarDropdowns() {

        String[] equipmentTypes = {
                "Laptop",
                "Smartphone",
                "Tablet",
                "Computadora",
                "Monitor",
                "Impresora",
                "Otro"
        };

        ArrayAdapter<String> typeAdapter =
                new ArrayAdapter<>(
                        requireContext(),
                        android.R.layout.simple_dropdown_item_1line,
                        equipmentTypes
                );

        cargarClientes();
        etType.setAdapter(typeAdapter);
    }

    private void cargarClientes() {
        View currentView = getView();
        // Búsqueda por nombre, teléfono o correo sobre los clientes guardados en Room.
        clientSelector = new SearchableSelector<>(etClient,
                client -> client.getName() + " · " + client.getPhone(),
                client -> new String[]{client.getName(), client.getPhone(), client.getEmail()});
        clientSelector.setOnChange(client -> { if (client != null) tilClient.setError(null); });
        etClient.setEnabled(false);
        new ClientRepository(requireContext()).getAll(new ClientRepository.ClientsCallback() {
            @Override
            public void onResult(List<ClientEntity> clients) {
                if (!isAdded() || getView() != currentView || currentView == null) return;
                clientSelector.setItems(clients);
                etClient.setEnabled(!clients.isEmpty());
                if (clients.isEmpty()) tilClient.setError("Registra un cliente antes de agregar equipos");
            }
            @Override
            public void onError(Exception e) {
                if (!isAdded() || getView() != currentView || currentView == null) return;
                tilClient.setError("Error al cargar clientes");
            }
        });
    }

    private void validarFormulario() {

        if (saving) return;
        String type = etType.getText().toString().trim();
        String brand = etBrand.getText().toString().trim();
        String model = etModel.getText().toString().trim();
        String serial = etSerial.getText().toString().trim();

        // Limpiar errores anteriores.
        tilClient.setError(null);
        tilType.setError(null);
        tilBrand.setError(null);
        tilModel.setError(null);
        tilSerial.setError(null);

        boolean formularioValido = true;

        ClientEntity selectedClient = clientSelector.getSelected();
        if (selectedClient == null) {
            tilClient.setError("Selecciona un cliente de la lista");
            formularioValido = false;
        }

        if (type.isEmpty()) {
            tilType.setError("Selecciona el tipo de equipo");
            formularioValido = false;
        }

        if (brand.isEmpty()) {
            tilBrand.setError("Ingresa la marca");
            formularioValido = false;
        }

        if (model.isEmpty()) {
            tilModel.setError("Ingresa el modelo");
            formularioValido = false;
        }

        if (serial.isEmpty()) {
            tilSerial.setError("Ingresa el número de serie");
            formularioValido = false;
        }

        if (formularioValido) {

            guardarEquipo(selectedClient, type, brand, model, serial);
        }
    }

    private void guardarEquipo(ClientEntity selectedClient, String type, String brand, String model, String serial) {
        EquipmentEntity equipment = new EquipmentEntity(UUID.randomUUID().toString(),
                selectedClient.getId(), type, brand, model, serial,
                etDescription.getText().toString().trim(), System.currentTimeMillis(), "PENDING");
        saving = true;
        btnSave.setEnabled(false);
        View currentView = getView();
        new EquipmentRepository(requireContext()).insert(equipment,
                new EquipmentRepository.OperationCallback() {
                    @Override
                    public void onSuccess() {
                        if (!isAdded() || getView() != currentView || currentView == null) return;
                        Toast.makeText(requireContext(), "Equipo registrado correctamente", Toast.LENGTH_SHORT).show();
                        getParentFragmentManager().popBackStack();
                    }
                    @Override
                    public void onError(Exception e) {
                        if (!isAdded() || getView() != currentView || currentView == null) return;
                        saving = false;
                        btnSave.setEnabled(true);
                        Toast.makeText(requireContext(), "Error al guardar: verifica la serie única y el cliente",
                                Toast.LENGTH_LONG).show();
                    }
                });
    }
}
