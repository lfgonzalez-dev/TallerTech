package com.tallertech.app.ui.users;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import androidx.annotation.*;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.tallertech.app.R;
import com.tallertech.app.data.remote.ApiErrors;
import com.tallertech.app.data.remote.dto.auth.*;
import com.tallertech.app.data.repository.*;
import com.tallertech.app.ui.common.RecordAdapter;
import java.util.*;

public final class UsersFragment extends Fragment {
    private static final String ACTIVE = "ACTIVE", DISABLED = "DISABLED", PENDING = "PENDING";
    private RecordAdapter adapter;
    private boolean busy;
    private boolean loading, reloadPending;
    // Lista completa del servidor; los chips solo filtran lo que se muestra (no cambian datos).
    private List<UserDto> allUsers = new ArrayList<>();
    private String filter = ACTIVE;
    public UsersFragment() { super(R.layout.fragment_records); }
    @Override public void onSaveInstanceState(@NonNull Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("usersFilter", filter);
    }
    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle state) {
        super.onViewCreated(view, state);
        // Pantalla solo para ADMIN: si se llega sin ese rol (p. ej. estado restaurado), se cierra sin cargar nada.
        if (!UserRepository.isAdmin(AuthRepository.getCurrentUser())) {
            getParentFragmentManager().popBackStack();
            return;
        }
        ((TextView) view.findViewById(R.id.recordsTitle)).setText("Usuarios");
        ((TextView) view.findViewById(R.id.recordsSubtitle)).setText(R.string.users_subtitle);
        view.findViewById(R.id.recordsSummary).setVisibility(View.VISIBLE);
        view.findViewById(R.id.btnRecordsBack).setOnClickListener(v -> getParentFragmentManager().popBackStack());
        Button create = view.findViewById(R.id.btnRecordsAction); create.setText("Crear usuario");
        create.setVisibility(UserRepository.isAdmin(AuthRepository.getCurrentUser()) ? View.VISIBLE : View.GONE);
        create.setOnClickListener(v -> editor(null));
        adapter = new RecordAdapter();
        RecyclerView list = view.findViewById(R.id.recordsList);
        list.setLayoutManager(new LinearLayoutManager(requireContext())); list.setAdapter(adapter);
        if (state != null) filter = state.getString("usersFilter", ACTIVE);
        com.google.android.material.chip.ChipGroup chips = view.findViewById(R.id.usersStatusFilter);
        chips.setVisibility(View.VISIBLE);
        chips.check(chipFor(filter));
        chips.setOnCheckedStateChangeListener((group, checked) -> {
            if (checked.isEmpty()) return;
            int id = checked.get(0);
            filter = id == R.id.chipUsersDisabled ? DISABLED : id == R.id.chipUsersPending ? PENDING : ACTIVE;
            render();
        });
        load();
    }
    private static int chipFor(String status) {
        return DISABLED.equals(status) ? R.id.chipUsersDisabled
                : PENDING.equals(status) ? R.id.chipUsersPending : R.id.chipUsersActive;
    }
    // Sin estado se trata como activo, igual que el backend con documentos antiguos.
    private static String statusOf(UserDto user) {
        return user.status == null ? ACTIVE : user.status;
    }
    /** Muestra todos los usuarios del estado elegido y los conteos separados por estado. */
    private void render() {
        View view = getView();
        if (view == null) return;
        view.findViewById(R.id.btnRecordsRetry).setVisibility(View.GONE);
        int active = 0, disabled = 0, pending = 0;
        for (UserDto user : allUsers) {
            String status = statusOf(user);
            if (DISABLED.equals(status)) disabled++;
            else if (PENDING.equals(status)) pending++;
            else active++;
        }
        ((TextView) view.findViewById(R.id.chipUsersActive)).setText(getString(R.string.users_filter_active, active));
        ((TextView) view.findViewById(R.id.chipUsersDisabled)).setText(getString(R.string.users_filter_disabled, disabled));
        View pendingChip = view.findViewById(R.id.chipUsersPending);
        ((TextView) pendingChip).setText(getString(R.string.users_filter_pending, pending));
        // Las solicitudes pendientes solo aparecen si existen, para poder aprobarlas o rechazarlas.
        pendingChip.setVisibility(pending > 0 ? View.VISIBLE : View.GONE);
        if (PENDING.equals(filter) && pending == 0) {
            filter = ACTIVE;
            ((com.google.android.material.chip.ChipGroup) view.findViewById(R.id.usersStatusFilter)).check(R.id.chipUsersActive);
        }

        List<RecordAdapter.Row> rows = new ArrayList<>();
        for (UserDto user : allUsers) {
            if (!filter.equals(statusOf(user))) continue;
            rows.add(RecordAdapter.Row.user(user.name, user.email,
                    UserRepository.roleLabel(user.role) + " · " + UserRepository.statusLabel(user.status)
                            + (user.resetRequested ? " · Pidió restablecer" : ""),
                    () -> actions(user)));
        }
        adapter.submit(rows);
        ((TextView) view.findViewById(R.id.recordsCount)).setText(getString(R.string.users_count, allUsers.size()));
        int message = DISABLED.equals(filter)
                ? (rows.isEmpty() ? R.string.users_none_disabled : R.string.users_select_disabled)
                : PENDING.equals(filter)
                ? (rows.isEmpty() ? R.string.users_none_pending : R.string.users_select_pending)
                : (rows.isEmpty() ? R.string.users_none_active : R.string.users_select_active);
        ((TextView) view.findViewById(R.id.recordsStatus)).setText(message);
    }
    private String message(Exception error) {
        return error instanceof java.io.IOException ? ApiErrors.message(error) : error.getMessage();
    }
    /**
     * Una sola petición GET /api/users a la vez. Si se pide otra mientras una está en curso (p. ej. tras
     * aprobar una cuenta), se repite al terminar para no mostrar datos anteriores al cambio.
     * El filtro elegido es un campo del fragmento: recargar o reintentar no lo cambia.
     */
    private void load() {
        View view = getView();
        if (view == null) return;
        if (loading) { reloadPending = true; return; }
        loading = true;
        view.findViewById(R.id.btnRecordsAction).setVisibility(
                UserRepository.isAdmin(AuthRepository.getCurrentUser()) ? View.VISIBLE : View.GONE);
        Button retry = view.findViewById(R.id.btnRecordsRetry);
        retry.setVisibility(View.GONE);
        ((TextView) view.findViewById(R.id.recordsStatus)).setText(R.string.users_loading);
        new UserRepository(requireContext()).list(new ResultCallback<List<UserDto>>() {
            @Override public void onResult(List<UserDto> users) {
                if (getView() != view) return;
                loading = false;
                allUsers = new ArrayList<>(users);
                render();
                if (reloadPending) { reloadPending = false; load(); }
            }
            @Override public void onError(Exception error) {
                if (getView() != view) return;
                loading = false;
                reloadPending = false;
                showLoadError(view, error);
            }
        });
    }
    // La respuesta de una vista ya destruida se ignora; la nueva vista puede cargar de inmediato.
    @Override public void onDestroyView() {
        super.onDestroyView();
        loading = false; reloadPending = false;
    }
    /** Mensaje distinto por causa y una acción visible. No borra usuarios ni la lista anterior. */
    private void showLoadError(View view, Exception error) {
        TextView status = view.findViewById(R.id.recordsStatus);
        Button action = view.findViewById(R.id.btnRecordsRetry);
        action.setVisibility(View.VISIBLE);
        action.setText(R.string.records_retry);
        action.setOnClickListener(v -> load());
        if (!(error instanceof com.tallertech.app.data.remote.RemoteError)) {
            // Validación local: la sesión actual no es de administrador.
            status.setText(UserRepository.isAdmin(AuthRepository.getCurrentUser())
                    ? getString(R.string.users_error_other, error.getMessage()) : getString(R.string.users_error_forbidden));
            return;
        }
        switch (((com.tallertech.app.data.remote.RemoteError) error).kind) {
            case OFFLINE: status.setText(R.string.users_error_offline); break;
            case TIMEOUT: status.setText(R.string.users_error_timeout); break;
            case CONNECTION_LOST: status.setText(R.string.users_error_connection_lost); break;
            case UNAUTHORIZED:
                // Se informa primero; ir al inicio de sesión usa el flujo actual de sesión vencida
                // (Room y los pendientes se conservan).
                status.setText(R.string.users_error_unauthorized);
                action.setText(R.string.records_login);
                action.setOnClickListener(v -> AuthRepository.invalidateSession());
                break;
            case FORBIDDEN: status.setText(R.string.users_error_forbidden); break;
            case SERVER: status.setText(R.string.users_error_server); break;
            case INVALID_RESPONSE: status.setText(R.string.users_error_invalid); break;
            default: status.setText(getString(R.string.users_error_other, error.getMessage()));
        }
    }
    // Acciones de administración: editar, aprobar/desactivar/reactivar y código de recuperación.
    private void actions(UserDto user) {
        UserDto me = AuthRepository.getCurrentUser();
        boolean self = me != null && me.id.equals(user.id);
        List<String> labels = new ArrayList<>(); List<Runnable> handlers = new ArrayList<>();
        labels.add("Editar"); handlers.add(() -> detail(user.id));
        if (!self && "PENDING".equals(user.status)) { labels.add("Aprobar cuenta"); handlers.add(() -> changeStatus(user, "ACTIVE")); }
        if (!self && "DISABLED".equals(user.status)) { labels.add("Reactivar cuenta"); handlers.add(() -> changeStatus(user, "ACTIVE")); }
        if (!self && (user.status == null || "ACTIVE".equals(user.status) || "PENDING".equals(user.status))) {
            labels.add("PENDING".equals(user.status) ? "Rechazar (desactivar)" : "Desactivar cuenta");
            handlers.add(() -> changeStatus(user, "DISABLED"));
        }
        if (user.status == null || "ACTIVE".equals(user.status)) { labels.add("Generar código de recuperación"); handlers.add(() -> resetCode(user)); }
        new MaterialAlertDialogBuilder(requireContext()).setTitle(user.name)
                .setItems(labels.toArray(new String[0]), (d, which) -> handlers.get(which).run()).show();
    }
    private void changeStatus(UserDto user, String status) {
        View view = getView();
        new UserRepository(requireContext()).setStatus(user.id, status, new ResultCallback<UserDto>() {
            @Override public void onResult(UserDto saved) {
                if (getView() != view) return;
                Toast.makeText(requireContext(), user.name + ": " + UserRepository.statusLabel(saved.status), Toast.LENGTH_SHORT).show();
                load();
            }
            @Override public void onError(Exception error) {
                if (getView() == view) Toast.makeText(requireContext(), message(error), Toast.LENGTH_LONG).show();
            }
        });
    }
    private void resetCode(UserDto user) {
        View view = getView();
        new UserRepository(requireContext()).issueResetCode(user.id, new ResultCallback<com.tallertech.app.data.remote.dto.auth.AccountRequests.ResetCode>() {
            @Override public void onResult(com.tallertech.app.data.remote.dto.auth.AccountRequests.ResetCode code) {
                if (getView() != view) return;
                String until = java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(new Date(code.expiresAt));
                // Se muestra una sola vez; el servidor solo guarda su hash.
                new MaterialAlertDialogBuilder(requireContext()).setTitle("Código de recuperación")
                        .setMessage("Entrega este código a " + user.name + " por un medio seguro:\n\n" + code.code
                                + "\n\nVálido hasta las " + until + " y para un solo uso. No se volverá a mostrar.")
                        .setPositiveButton("Listo", null).show();
                load();
            }
            @Override public void onError(Exception error) {
                if (getView() == view) Toast.makeText(requireContext(), message(error), Toast.LENGTH_LONG).show();
            }
        });
    }
    private void detail(String id) {
        if (busy) return;
        busy = true; View view = getView();
        new UserRepository(requireContext()).get(id, new ResultCallback<UserDto>() {
            @Override public void onResult(UserDto user) { busy = false; if (getView() == view) editor(user); }
            @Override public void onError(Exception error) { busy = false; if (getView() == view) Toast.makeText(requireContext(), message(error), Toast.LENGTH_LONG).show(); }
        });
    }
    private void editor(UserDto user) {
        View fields = getLayoutInflater().inflate(R.layout.dialog_user, null);
        TextInputEditText name = fields.findViewById(R.id.userName), email = fields.findViewById(R.id.userEmail),
                password = fields.findViewById(R.id.userPassword);
        Spinner role = fields.findViewById(R.id.userRole);
        role.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item, new String[]{"Técnico", "Administrador"}));
        if (user != null) {
            name.setText(user.name); email.setText(user.email);
            role.setSelection(UserRepository.isAdmin(user) ? 1 : 0);
            ((com.google.android.material.textfield.TextInputLayout) fields.findViewById(R.id.tilUserPassword))
                    .setHint("Nueva contraseña (opcional)");
        }
        var dialog = new MaterialAlertDialogBuilder(requireContext()).setTitle(user == null ? "Crear usuario" : "Editar usuario")
                .setView(fields).setNegativeButton("Cancelar", null).setPositiveButton("Guardar", null).create();
        dialog.setOnDismissListener(d -> password.setText(""));
        dialog.setOnShowListener(d -> dialog.getButton(-1).setOnClickListener(v -> {
            UserRequest request = new UserRequest();
            request.name = name.getText().toString().trim(); request.email = email.getText().toString().trim();
            request.role = role.getSelectedItemPosition() == 1 ? "ADMIN" : "TECNICO";
            String secret = password.getText().toString();
            if (request.name.isBlank()) { name.setError("Ingresa el nombre"); return; }
            if (!android.util.Patterns.EMAIL_ADDRESS.matcher(request.email).matches()) { email.setError("Correo inválido"); return; }
            if (user == null || !secret.isEmpty()) {
                if (secret.length() < 12 || secret.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72) {
                    password.setError("Usa al menos 12 caracteres y máximo 72 bytes"); return;
                }
                request.password = secret;
            }
            dialog.getButton(-1).setEnabled(false); dialog.getButton(-2).setEnabled(false); dialog.setCancelable(false);
            View view = getView();
            new UserRepository(requireContext()).save(user == null ? null : user.id, request, new ResultCallback<UserDto>() {
                @Override public void onResult(UserDto saved) {
                    request.password = null; password.setText(""); dialog.dismiss();
                    if (getView() == view) load();
                }
                @Override public void onError(Exception error) {
                    request.password = null; password.setText("");
                    dialog.getButton(-1).setEnabled(true); dialog.getButton(-2).setEnabled(true); dialog.setCancelable(true);
                    if (getView() == view) Toast.makeText(requireContext(), message(error), Toast.LENGTH_LONG).show();
                }
            });
        }));
        dialog.show();
    }
}
