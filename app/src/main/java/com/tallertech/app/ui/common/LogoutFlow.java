package com.tallertech.app.ui.common;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tallertech.app.LoginActivity;
import com.tallertech.app.R;
import com.tallertech.app.data.repository.AuthRepository;
import com.tallertech.app.data.repository.ResultCallback;
import com.tallertech.app.data.sync.SyncManager;
import com.tallertech.app.data.sync.SyncRepository;
import com.tallertech.app.ui.sync.SyncFragment;

/**
 * Cierre de sesión compartido por Perfil y el menú de Inicio. Con registros PENDING o ERROR se
 * bloquea (para no mezclarlos con otro usuario); si no, pide confirmación. Solo borra el token y la
 * sesión recordada: Room, los pendientes y la preferencia de tema se conservan.
 */
public final class LogoutFlow {
    private LogoutFlow() {}

    /** {@code trigger} se desactiva mientras se decide, para evitar toques repetidos. */
    public static void start(Fragment fragment, @Nullable View trigger) {
        if (trigger != null) trigger.setEnabled(false);
        new SyncRepository(fragment.requireContext()).load(new ResultCallback<SyncRepository.State>() {
            @Override public void onResult(SyncRepository.State state) {
                if (trigger != null) trigger.setEnabled(true);
                if (!fragment.isAdded()) return;
                if (state.pending > 0 || state.errors > 0) showBlocked(fragment, state);
                else confirm(fragment);
            }
            @Override public void onError(Exception error) {
                if (trigger != null) trigger.setEnabled(true);
                if (fragment.isAdded())
                    Toast.makeText(fragment.requireContext(), R.string.logout_check_failed, Toast.LENGTH_LONG).show();
            }
        });
    }

    private static void showBlocked(Fragment fragment, SyncRepository.State state) {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.logout_blocked_title)
                .setMessage(fragment.getString(R.string.logout_blocked_message, state.pending, state.errors))
                .setPositiveButton(R.string.logout_blocked_open_sync, (dialog, which) -> {
                    // Reanuda con la sesión actual; no se toca el token ni los registros.
                    SyncManager.resume(fragment.requireContext());
                    fragment.getParentFragmentManager().beginTransaction()
                            .replace(R.id.fragmentContainer, new SyncFragment()).addToBackStack(null).commit();
                })
                .setNegativeButton(R.string.logout_blocked_cancel, null)
                .show();
    }

    private static void confirm(Fragment fragment) {
        new MaterialAlertDialogBuilder(fragment.requireContext())
                .setTitle(R.string.logout_confirm_title)
                .setMessage(R.string.logout_confirm_message)
                .setPositiveButton(R.string.profile_logout_title, (dialog, which) -> logout(fragment.requireActivity()))
                .setNegativeButton(R.string.logout_blocked_cancel, null)
                .show();
    }

    private static void logout(Activity activity) {
        new AuthRepository(activity).logout(() -> {
            if (activity.isDestroyed()) return;
            // CLEAR_TASK: Atrás no puede volver a pantallas autenticadas.
            activity.startActivity(new Intent(activity, LoginActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            activity.finish();
        });
    }
}
