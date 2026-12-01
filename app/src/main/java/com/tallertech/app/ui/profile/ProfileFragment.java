package com.tallertech.app.ui.profile;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import com.tallertech.app.R;
import com.tallertech.app.data.repository.AuthRepository;
import com.tallertech.app.data.repository.ResultCallback;
import com.tallertech.app.ui.common.LogoutFlow;
import com.tallertech.app.ui.common.ThemePreferences;
import com.tallertech.app.ui.common.BiometricGate;
import com.tallertech.app.ui.common.FormDialog;
import com.tallertech.app.ui.common.WorkshopLocation;
import com.tallertech.app.data.remote.session.SessionPreferences;
import com.tallertech.app.data.remote.session.TokenManager;

public class ProfileFragment extends Fragment {
    public ProfileFragment() { super(R.layout.fragment_profile); }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        var user = AuthRepository.getCurrentUser();
        if (user != null) {
            ((TextView) view.findViewById(R.id.sessionUser)).setText(user.name);
            ((TextView) view.findViewById(R.id.profileEmail)).setText(user.email);
            ((TextView) view.findViewById(R.id.profileRole)).setText(com.tallertech.app.data.repository.UserRepository.roleLabel(user.role));
            StringBuilder initials = new StringBuilder();
            for (String part : user.name.trim().split("\\s+")) {
                if (!part.isEmpty() && initials.length() < 2) initials.append(part.substring(0, 1));
            }
            ((TextView) view.findViewById(R.id.profileInitials)).setText(initials.toString().toUpperCase(java.util.Locale.ROOT));
        }
        view.findViewById(R.id.btnProfileSync).setOnClickListener(v -> open(new com.tallertech.app.ui.sync.SyncFragment()));
        view.findViewById(R.id.btnProfileHistory).setOnClickListener(v -> open(new com.tallertech.app.ui.history.HistoryFragment()));
        View users = view.findViewById(R.id.btnProfileUsers);
        users.setVisibility(com.tallertech.app.data.repository.UserRepository.isAdmin(user) ? View.VISIBLE : View.GONE);
        users.setOnClickListener(v -> open(new com.tallertech.app.ui.users.UsersFragment()));
        ((TextView) view.findViewById(R.id.profileThemeValue)).setText(ThemePreferences.label(requireContext()));
        view.findViewById(R.id.btnProfileTheme).setOnClickListener(v -> ThemePreferences.showPicker(requireContext()));
        view.findViewById(R.id.btnProfileEditName).setOnClickListener(v -> editName());
        view.findViewById(R.id.btnProfileChangePassword).setOnClickListener(v -> changePassword());
        view.findViewById(R.id.btnProfileBiometric).setOnClickListener(v -> toggleBiometric());
        refreshBiometric();
        view.findViewById(R.id.btnProfileDeleted).setOnClickListener(v ->
                open(new com.tallertech.app.ui.history.DeletedRecordsFragment()));
        ((TextView) view.findViewById(R.id.profileWorkshopValue)).setText(WorkshopLocation.label());
        // Mapa dentro de la app (misma navegación por fragments: conserva la barra inferior y Atrás).
        view.findViewById(R.id.btnProfileWorkshop).setOnClickListener(v -> open(new WorkshopMapFragment()));
        // Mismo flujo que el menú de Inicio: bloqueo con pendientes, confirmación y cierre.
        view.findViewById(R.id.btnLogout).setOnClickListener(v -> LogoutFlow.start(this, v));
    }
    // Requiere conexión: el nombre se valida y guarda en el servidor.
    private void editName() {
        var user = AuthRepository.getCurrentUser();
        FormDialog form = new FormDialog(requireContext()).field("Nombre", FormDialog.TEXT, user == null ? "" : user.name);
        form.show("Editar nombre", null, "Guardar", f -> {
            String name = f.value(0).trim();
            if (name.isEmpty()) { f.error(0, "Ingresa tu nombre"); return; }
            if (name.length() > 255) { f.error(0, "Máximo 255 caracteres"); return; }
            f.busy(true);
            View view = getView();
            new AuthRepository(requireContext()).updateName(name, new ResultCallback<com.tallertech.app.data.remote.dto.auth.UserDto>() {
                @Override public void onResult(com.tallertech.app.data.remote.dto.auth.UserDto saved) {
                    f.dismiss();
                    if (getView() == view) ((TextView) view.findViewById(R.id.sessionUser)).setText(saved.name);
                }
                @Override public void onError(Exception error) { f.busy(false); toast(error); }
            });
        });
    }
    private void changePassword() {
        FormDialog form = new FormDialog(requireContext())
                .field("Contraseña actual", FormDialog.PASSWORD, null)
                .field("Nueva contraseña", FormDialog.PASSWORD, null)
                .field("Confirmar nueva contraseña", FormDialog.PASSWORD, null);
        form.show("Cambiar contraseña", "Se cerrará la sesión en tus otros dispositivos.", "Cambiar", f -> {
            String current = f.value(0), next = f.value(1);
            String problem = FormDialog.passwordProblem(next);
            if (current.isEmpty()) { f.error(0, "Ingresa tu contraseña actual"); return; }
            if (problem != null) { f.error(1, problem); return; }
            if (!next.equals(f.value(2))) { f.error(2, "Las contraseñas no coinciden"); return; }
            f.busy(true);
            new AuthRepository(requireContext()).changePassword(current, next, new ResultCallback<Void>() {
                @Override public void onResult(Void ignored) {
                    f.dismiss();
                    if (isAdded()) Toast.makeText(requireContext(), "Contraseña actualizada. Las sesiones en otros dispositivos se cerraron.", Toast.LENGTH_LONG).show();
                }
                @Override public void onError(Exception error) { f.busy(false); toast(error); }
            });
        });
    }
    // El desbloqueo biométrico solo protege una sesión recordada; no guarda contraseñas.
    private void toggleBiometric() {
        SessionPreferences prefs = new SessionPreferences(requireContext());
        if (prefs.biometricUnlock()) { prefs.setBiometricUnlock(false); refreshBiometric(); return; }
        if (!BiometricGate.available(requireContext())) {
            Toast.makeText(requireContext(), "Este dispositivo no tiene biometría ni bloqueo de pantalla configurados.", Toast.LENGTH_LONG).show();
            return;
        }
        if (!new TokenManager(requireContext()).hasStoredToken()) {
            Toast.makeText(requireContext(), "Inicia sesión con «Recordarme» activado para usar el desbloqueo.", Toast.LENGTH_LONG).show();
            return;
        }
        BiometricGate.prompt(requireActivity(), "Activar desbloqueo", () -> {
            prefs.setBiometricUnlock(true);
            if (isAdded()) refreshBiometric();
        }, () -> { });
    }
    private void refreshBiometric() {
        View view = getView();
        if (view == null) return;
        boolean enabled = new SessionPreferences(requireContext()).biometricUnlock();
        ((TextView) view.findViewById(R.id.profileBiometricValue)).setText(enabled
                ? "Activado: se pedirá al abrir la app"
                : BiometricGate.available(requireContext()) ? "Desactivado" : "No disponible en este dispositivo");
    }
    private void toast(Exception error) {
        if (!isAdded()) return;
        String message = error instanceof java.io.IOException
                ? com.tallertech.app.data.remote.ApiErrors.message(error) + ". Esta opción requiere conexión."
                : error.getMessage();
        Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
    }
    private void open(Fragment fragment) {
        getParentFragmentManager().beginTransaction().replace(R.id.fragmentContainer, fragment).addToBackStack(null).commit();
    }
}
