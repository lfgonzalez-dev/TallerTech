package com.tallertech.app.ui.history;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tallertech.app.R;
import com.tallertech.app.data.local.*;
import com.tallertech.app.data.local.entity.*;
import com.tallertech.app.data.repository.*;
import com.tallertech.app.ui.common.RecordAdapter;
import java.text.DateFormat;
import java.util.*;
import java.util.function.Consumer;

/** Registros con borrado lógico. Todos pueden consultarlos; solo un administrador los restaura. */
public final class DeletedRecordsFragment extends Fragment {
    private RecordAdapter adapter;
    public DeletedRecordsFragment() { super(R.layout.fragment_records); }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        ((TextView) view.findViewById(R.id.recordsTitle)).setText("Registros eliminados");
        ((TextView) view.findViewById(R.id.recordsSubtitle)).setText(DeletionRepository.canRestore()
                ? "Toca un registro para restaurarlo." : "Solo un administrador puede restaurar registros.");
        view.findViewById(R.id.btnRecordsAction).setVisibility(View.GONE);
        view.findViewById(R.id.btnRecordsBack).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        adapter = new RecordAdapter();
        RecyclerView list = view.findViewById(R.id.recordsList);
        list.setLayoutManager(new LinearLayoutManager(requireContext())); list.setAdapter(adapter);
        LocalDataObserver.observe(this, this::load);
    }

    private void load() {
        View view = getView();
        if (view == null) return;
        DeletionRepository repository = new DeletionRepository(requireContext());
        repository.loadDeleted(new ResultCallback<DeletionRepository.Deleted>() {
            @Override public void onResult(DeletionRepository.Deleted deleted) {
                if (getView() != view) return;
                boolean admin = DeletionRepository.canRestore();
                List<RecordAdapter.Row> rows = new ArrayList<>();
                for (ClientEntity c : deleted.clients) rows.add(RecordAdapter.Row.user(c.getName(),
                        "Cliente · " + date(c.getDeletedAt()), badge(c.getSyncStatus()),
                        admin ? () -> confirm("cliente " + c.getName(), cb -> repository.restoreClient(c.getId(), cb)) : null));
                for (EquipmentEntity e : deleted.equipment) rows.add(RecordAdapter.Row.user(e.getBrand() + " " + e.getModel(),
                        "Equipo · " + date(e.getDeletedAt()), badge(e.getSyncStatus()),
                        admin ? () -> confirm("equipo " + e.getBrand() + " " + e.getModel(), cb -> repository.restoreEquipment(e.getId(), cb)) : null));
                for (OrderDetails o : deleted.orders) rows.add(RecordAdapter.Row.user(o.order.getCode(),
                        "Orden · " + o.clientName + " · " + date(o.order.getDeletedAt()), badge(o.order.getSyncStatus()),
                        admin ? () -> confirm("orden " + o.order.getCode(), cb -> repository.restoreOrder(o.order.getId(), cb)) : null));
                adapter.submit(rows);
                ((TextView) view.findViewById(R.id.recordsStatus)).setText(rows.isEmpty()
                        ? "No hay registros eliminados" : rows.size() + " registros eliminados");
            }
            @Override public void onError(Exception error) {
                if (getView() == view) ((TextView) view.findViewById(R.id.recordsStatus)).setText("No se pudieron cargar los registros eliminados");
            }
        });
    }

    private void confirm(String label, Consumer<ResultCallback<Void>> restore) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle("Restaurar registro")
                .setMessage("¿Restaurar " + label + "? Volverá a estar activo en todos los dispositivos al sincronizar.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Restaurar", (d, w) -> restore.accept(new ResultCallback<Void>() {
                    @Override public void onResult(Void ignored) {
                        if (isAdded()) Toast.makeText(requireContext(), "Restaurado. Se sincronizará con el servidor.", Toast.LENGTH_SHORT).show();
                    }
                    @Override public void onError(Exception error) {
                        if (isAdded()) Toast.makeText(requireContext(), error.getMessage() == null ? "No se pudo restaurar" : error.getMessage(), Toast.LENGTH_LONG).show();
                    }
                }))
                .show();
    }

    private static String date(Long time) {
        return time == null ? "" : DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(new Date(time));
    }

    private static String badge(String syncStatus) {
        return "SYNCED".equals(syncStatus) ? "Eliminado" : "ERROR".equals(syncStatus) ? "Error al sincronizar" : "Pendiente de sincronizar";
    }
}
