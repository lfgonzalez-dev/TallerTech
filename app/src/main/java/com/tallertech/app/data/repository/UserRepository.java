package com.tallertech.app.data.repository;

import android.content.Context;
import com.tallertech.app.data.remote.*;
import com.tallertech.app.data.remote.api.TallerTechApi;
import com.tallertech.app.data.remote.dto.auth.*;
import java.util.*;
import retrofit2.Response;

public final class UserRepository {
    private final TallerTechApi api;
    private final com.tallertech.app.data.local.TallerTechDatabase database;
    public UserRepository(Context context) {
        api = RetrofitClient.getApi(context);
        database = com.tallertech.app.data.local.TallerTechDatabase.getInstance(context);
    }
    public static boolean isAdmin(UserDto user) {
        return user != null && ("ADMIN".equalsIgnoreCase(user.role) || "Administrador".equalsIgnoreCase(user.role));
    }
    /** Crear, editar y eliminar clientes y equipos: solo ADMIN. TECNICO solo los consulta. */
    public static boolean canManageClientsAndEquipment(UserDto user) { return isAdmin(user); }
    public static boolean canManageClientsAndEquipment() { return canManageClientsAndEquipment(AuthRepository.getCurrentUser()); }
    /** Barrera en el repositorio: ocultar botones no basta. El servidor también responde 403. */
    static void requireClientsAndEquipmentPermission() {
        if (!canManageClientsAndEquipment())
            throw new SecurityException("Solo un administrador puede crear, editar o eliminar clientes y equipos");
    }
    /** Rol de técnico, con o sin tilde (hay cuentas guardadas como "Técnico"). */
    public static boolean isTechnician(String role) {
        if (role == null) return false;
        String value = java.text.Normalizer.normalize(role, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").trim().toUpperCase(Locale.ROOT);
        return "TECNICO".equals(value);
    }
    /** Técnicos activos; sin estado se trata como activo, igual que en la pantalla Usuarios. */
    static List<UserDto> onlyActiveTechnicians(List<UserDto> users) {
        List<UserDto> result = new ArrayList<>();
        for (UserDto user : users) {
            if (isTechnician(user.role) && (user.status == null || "ACTIVE".equals(user.status))) result.add(user);
        }
        result.sort((a, b) -> String.CASE_INSENSITIVE_ORDER.compare(a.name == null ? "" : a.name, b.name == null ? "" : b.name));
        return result;
    }
    /**
     * Técnicos activos que esta sesión puede consultar sin salirse de sus permisos.
     * ADMIN: GET /api/users; si no hay conexión o falla, los usuarios guardados en Room.
     * TECNICO: solo Room. /api/users es exclusivo de ADMIN y Room solo guarda las cuentas que
     * iniciaron sesión en este dispositivo, así que normalmente solo aparece el propio técnico.
     */
    public void activeTechnicians(ResultCallback<List<UserDto>> callback) {
        RepositoryExecutor.run(() -> {
            if (isAdmin(AuthRepository.getCurrentUser())) {
                try {
                    return onlyActiveTechnicians(classified("GET /api/users", api.getUsers()));
                } catch (RemoteError ignored) {
                    // Se continúa con los datos locales.
                }
            }
            List<UserDto> local = new ArrayList<>();
            for (var entity : database.userDao().getAll()) {
                UserDto user = new UserDto();
                user.id = entity.getId(); user.name = entity.getName(); user.email = entity.getEmail();
                user.role = entity.getRole(); user.status = entity.getStatus(); user.updatedAt = entity.getUpdatedAt();
                local.add(user);
            }
            return onlyActiveTechnicians(local);
        }, callback);
    }
    public static String roleLabel(String role) {
        if ("ADMIN".equalsIgnoreCase(role) || "Administrador".equalsIgnoreCase(role)) return "Administrador";
        return "Técnico";
    }
    private void requireAdmin() {
        if (!isAdmin(AuthRepository.getCurrentUser())) throw new IllegalStateException("Solo un administrador puede gestionar usuarios");
    }
    private <T> T read(Response<T> response) throws Exception {
        try {
            if (response.code() == 401) AuthRepository.invalidateSession();
            if (!response.isSuccessful() || response.body() == null) throw new IllegalStateException(ApiErrors.message(response));
            return response.body();
        } finally { if (response.errorBody() != null) response.errorBody().close(); }
    }
    /**
     * Lista completa de usuarios. Los errores llegan como {@link RemoteError} con su causa (sin red,
     * tiempo agotado, 401, 403, error del servidor o respuesta no válida). Un 401 no cierra la sesión
     * desde aquí: la pantalla lo informa y ofrece ir al inicio de sesión.
     */
    public void list(ResultCallback<List<UserDto>> callback) {
        RepositoryExecutor.run(() -> { requireAdmin(); return classified("GET /api/users", api.getUsers()); }, callback);
    }
    private static <T> T classified(String label, retrofit2.Call<T> call) throws RemoteError {
        Response<T> response;
        try {
            response = call.execute();
        } catch (java.io.IOException error) {
            throw logged(label, RemoteError.io(error));
        } catch (RuntimeException error) {
            // Gson lanza excepciones no comprobadas si el JSON no coincide con el modelo.
            throw logged(label, RemoteError.invalid(error));
        }
        try {
            if (!response.isSuccessful() || response.body() == null) throw logged(label, RemoteError.http(response));
            return response.body();
        } finally { if (response.errorBody() != null) response.errorBody().close(); }
    }
    // Solo tipo, código HTTP y clase de la excepción: nunca tokens, cuerpos ni contraseñas.
    private static RemoteError logged(String label, RemoteError error) {
        android.util.Log.w("TallerTechNet", label + ": " + error.diagnostic());
        return error;
    }
    public void get(String id, ResultCallback<UserDto> callback) {
        RepositoryExecutor.run(() -> { requireAdmin(); return read(api.getUser(id).execute()); }, callback);
    }
    public static String statusLabel(String status) {
        if ("PENDING".equals(status)) return "Pendiente de aprobación";
        if ("DISABLED".equals(status)) return "Desactivado";
        return "Activo";
    }
    /** Aprobar o reactivar (ACTIVE) y desactivar (DISABLED). Desactivar revoca sus sesiones en el servidor. */
    public void setStatus(String id, String status, ResultCallback<UserDto> callback) {
        RepositoryExecutor.run(() -> {
            requireAdmin();
            AccountRequests.Status request = new AccountRequests.Status();
            request.status = status;
            return read(api.setUserStatus(id, request).execute());
        }, callback);
    }
    /** Código de un solo uso (30 min) para que el usuario restablezca su contraseña. */
    public void issueResetCode(String id, ResultCallback<AccountRequests.ResetCode> callback) {
        RepositoryExecutor.run(() -> { requireAdmin(); return read(api.issueResetCode(id).execute()); }, callback);
    }
    public void save(String id, UserRequest request, ResultCallback<UserDto> callback) {
        RepositoryExecutor.run(() -> {
            requireAdmin();
            UserDto saved = read(id == null ? api.createUser(request).execute() : api.updateUser(id, request).execute());
            UserDto current = AuthRepository.getCurrentUser();
            if (current != null && current.id.equals(saved.id)) {
                var entity = new com.tallertech.app.data.local.entity.UserEntity(
                        saved.id, saved.name, saved.email, saved.role, saved.updatedAt);
                entity.setStatus(AuthRepository.statusToCache(database, saved));
                database.userDao().insert(entity);
                AuthRepository.updateCurrentUser(saved);
            }
            return saved;
        }, callback);
    }
}
