package com.tallertech.app.ui.common;

import android.widget.Toast;
import androidx.fragment.app.Fragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tallertech.app.data.repository.ResultCallback;
import java.util.function.Consumer;

/** Confirmación común para la eliminación lógica desde las pantallas de detalle. */
public final class DeleteActions {
    private DeleteActions() {}

    public static void confirm(Fragment fragment, String title, String message, Consumer<ResultCallback<Void>> delete) {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(title)
                .setMessage(message + "\n\nNo se borra del historial: podrá consultarse en Perfil › Registros eliminados y solo un administrador puede restaurarlo.")
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Eliminar", (d, w) -> delete.accept(new ResultCallback<Void>() {
                    @Override public void onResult(Void ignored) {
                        if (!fragment.isAdded()) return;
                        Toast.makeText(fragment.requireContext(), "Eliminado. Se sincronizará con el servidor.", Toast.LENGTH_SHORT).show();
                        fragment.getParentFragmentManager().popBackStack();
                    }
                    @Override public void onError(Exception error) {
                        if (!fragment.isAdded()) return;
                        String text = error.getMessage() == null ? "No se pudo eliminar" : error.getMessage();
                        Toast.makeText(fragment.requireContext(), text, Toast.LENGTH_LONG).show();
                    }
                }))
                .show();
    }
}
