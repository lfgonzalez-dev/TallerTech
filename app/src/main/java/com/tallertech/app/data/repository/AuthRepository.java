package com.tallertech.app.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.tallertech.app.data.remote.*;
import com.tallertech.app.data.remote.api.TallerTechApi;
import com.tallertech.app.data.remote.dto.auth.*;
import com.tallertech.app.data.remote.session.SessionOwner;
import com.tallertech.app.data.remote.session.TokenManager;
import com.tallertech.app.data.sync.UnsyncedRecords;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import retrofit2.*;

/** Authentication only: never writes remote business records into Room. */
public final class AuthRepository {
    private static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private static volatile UserDto currentUser;
    private static volatile boolean offlineSession;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final TallerTechApi api;
    private final TokenManager tokens;
    private final com.tallertech.app.data.local.TallerTechDatabase database;
    private final SessionOwner owner;
    public interface Result {
        void success(); void error(String message);
        /** Otra cuenta intentó entrar con registros sin resolver de la cuenta anterior. */
        default void blockedByUnsynced(int pending, int errors) {
            error("Hay registros sin sincronizar de la cuenta anterior");
        }
        /** Cuenta validada por el servidor, pero hay registros sin resolver sin propietario guardado. */
        default void ownerUnknown(PendingAccount account, int pending, int errors) {
            error("Hay registros sin sincronizar sin propietario confirmado");
        }
    }
    /**
     * Cuenta validada a la espera de que el usuario decida qué hacer con registros sin propietario.
     * El token solo vive en memoria; es null si la sesión ya estaba guardada (restauración).
     */
    public static final class PendingAccount {
        public final UserDto user;
        private final String token;
        private final boolean remember;
        private PendingAccount(UserDto user, String token, boolean remember) {
            this.user = user; this.token = token; this.remember = remember;
        }
    }
    private enum Ownership { OK, OTHER_OWNER, UNKNOWN_OWNER }
    /** Decide si {@code userId} puede tomar la sesión sin mezclar registros PENDING/ERROR. */
    private Ownership ownership(String userId, int[] counts) {
        String previous = owner.get();
        if (previous != null && previous.equals(userId)) return Ownership.OK;
        int[] unresolved = new UnsyncedRecords(database).counts();
        counts[0] = unresolved[0]; counts[1] = unresolved[1];
        if (counts[0] + counts[1] == 0) return Ownership.OK;
        return previous == null ? Ownership.UNKNOWN_OWNER : Ownership.OTHER_OWNER;
    }
    /** Se llama en el hilo IO; guarda la sesión solo si la propiedad está resuelta. */
    private void establish(UserDto user, String token, boolean remember, boolean claimUnowned, Result result) {
        int[] counts = new int[2];
        Ownership ownership = ownership(user.id, counts);
        if (ownership == Ownership.OTHER_OWNER) { main.post(() -> result.blockedByUnsynced(counts[0], counts[1])); return; }
        if (ownership == Ownership.UNKNOWN_OWNER && !claimUnowned) {
            PendingAccount account = new PendingAccount(user, token, remember);
            main.post(() -> result.ownerUnknown(account, counts[0], counts[1])); return;
        }
        // "Recordarme": cifrado en disco con Keystore; si no, solo en memoria (arranque en frío = login).
        if (token != null) tokens.saveToken(token, remember);
        cacheUser(user); owner.set(user.id);
        currentUser = user; offlineSession = false; expiredSession.postValue(false); main.post(result::success);
    }
    /**
     * Respuesta del usuario a {@link Result#ownerUnknown}: con {@code claimUnowned} los registros quedan
     * vinculados a esta cuenta; sin él solo entra si ya no quedan registros sin resolver.
     */
    public void confirmPendingAccount(PendingAccount account, boolean claimUnowned, Result result) {
        IO.execute(() -> {
            try { establish(account.user, account.token, account.remember, claimUnowned, result); }
            catch (RuntimeException ex) { main.post(() -> result.error("No se pudo guardar la sesión local")); }
        });
    }
    public AuthRepository(Context context) {
        api = RetrofitClient.getApi(context); tokens = new TokenManager(context);
        owner = new SessionOwner(context);
        database = com.tallertech.app.data.local.TallerTechDatabase.getInstance(context);
    }
    private void cacheUser(UserDto user) {
        var entity = new com.tallertech.app.data.local.entity.UserEntity(
                user.id, user.name, user.email, user.role, user.updatedAt);
        entity.setStatus(statusToCache(database, user));
        database.userDao().insert(entity);
    }
    /**
     * Estado de la cuenta tal como lo devolvió el servidor (ACTIVE, PENDING o DISABLED). Si una
     * respuesta no lo trae, se conserva el último confirmado; nunca se asume ACTIVE.
     */
    static String statusToCache(com.tallertech.app.data.local.TallerTechDatabase database, UserDto user) {
        if (user.status != null) return user.status;
        var previous = database.userDao().getById(user.id);
        return previous == null ? null : previous.getStatus();
    }
    public static final androidx.lifecycle.MutableLiveData<Boolean> expiredSession = new androidx.lifecycle.MutableLiveData<>(false);
    public static void invalidateSession() { currentUser = null; offlineSession = false; expiredSession.postValue(true); }
    public static UserDto getCurrentUser() { return currentUser; }
    static void updateCurrentUser(UserDto user) {
        UserDto current = currentUser;
        if (current != null && current.id.equals(user.id)) currentUser = user;
    }
    public static boolean isOfflineSession() { return offlineSession; }
    public void login(String email, String password, boolean remember, Result result) {
        // Con "Recordarme" el servidor emite la sesión larga; sin él, la normal y solo en memoria.
        api.login(new LoginRequest(email, password), remember).enqueue(new Callback<LoginResponse>() {
            @Override public void onResponse(Call<LoginResponse> call, Response<LoginResponse> response) {
                if (!response.isSuccessful() || response.body() == null) {
                    result.error(response.code() == 401 ? "Correo o contraseña incorrectos" : ApiErrors.message(response)); return;
                }
                LoginResponse body = response.body();
                if (body.user == null || body.token == null || body.token.trim().isEmpty() || !"Bearer".equals(body.tokenType)) {
                    result.error("Respuesta de autenticación inválida"); return;
                }
                IO.execute(() -> {
                    // Antes de guardar el token: no se cambia de usuario ni se asumen registros sin propietario.
                    try { establish(body.user, body.token, remember, false, result); }
                    catch (RuntimeException ex) { main.post(() -> result.error("No se pudo guardar la sesión local")); }
                });
            }
            @Override public void onFailure(Call<LoginResponse> call, Throwable error) { result.error(ApiErrors.message(error)); }
        });
    }
    public void validateSession(Result result) {
        IO.execute(() -> {
            if (!tokens.hasToken()) { currentUser = null; main.post(() -> result.error(null)); return; }
            main.post(() -> api.me().enqueue(new Callback<UserDto>() {
                @Override public void onResponse(Call<UserDto> call, Response<UserDto> response) {
                    if (response.isSuccessful() && response.body() != null) {
                        UserDto user = response.body();
                        IO.execute(() -> {
                            // Misma protección al restaurar: el token ya está guardado, pero no se crea sesión
                            // hasta resolver la propiedad de los registros.
                            try { establish(user, null, tokens.isPersistent(), false, result); }
                            catch (RuntimeException ex) {
                                main.post(() -> result.error("No se pudo cargar la sesión local"));
                            }
                        });
                    } else if (response.code() >= 500) {
                        // Servidor no disponible: no rechazó la sesión; se usa la recordada si sigue vigente.
                        restoreOffline(ApiErrors.message(response), result);
                    } else {
                        // Rechazada (401: caducada, revocada o cuenta desactivada): se limpia y se vuelve al
                        // formulario, con el correo recordado. Room y los pendientes no se tocan.
                        currentUser = null;
                        String message = ApiErrors.message(response);
                        if (response.code() == 401) IO.execute(() -> { tokens.clearToken(); main.post(() -> result.error(message)); });
                        else result.error(message);
                    }
                }
                @Override public void onFailure(Call<UserDto> call, Throwable error) {
                    if (error instanceof java.io.IOException) restoreOffline(ApiErrors.message(error), result);
                    else { currentUser = null; result.error(ApiErrors.message(error)); }
                }
            }));
        });
    }
    /** Sin servidor: entra con la sesión recordada solo si el token guardado no ha caducado. */
    private void restoreOffline(String message, Result result) {
        IO.execute(() -> {
            // offlineUser() comprueba la caducidad y borra el token si ya no es válido.
            UserDto cached = tokens.offlineUser();
            if (cached != null) {
                var local = database.userDao().getById(cached.id);
                // El token no trae nombre ni estado: se toman de la última respuesta del servidor.
                if (local != null) { cached.name = local.getName(); cached.status = local.getStatus(); }
            }
            currentUser = cached; offlineSession = cached != null;
            main.post(() -> {
                if (cached != null) result.success(); else result.error(message);
            });
        });
    }
    /**
     * Sin "Recordarme" la sesión solo vive mientras la app está abierta: al salir de ella se
     * descarta el token en memoria. Con "Recordarme" no hace nada.
     */
    public void endTemporarySession() {
        IO.execute(() -> {
            if (tokens.isPersistent()) return;
            tokens.clearToken(); currentUser = null; offlineSession = false;
        });
    }
    public void logout(Runnable done) {
        IO.execute(() -> { tokens.clearToken(); currentUser = null; offlineSession = false; main.post(done); });
    }

    // ---- Cuenta propia y flujos públicos (requieren conexión) ----

    private <T> T read(Response<T> response) throws Exception {
        try {
            if (!response.isSuccessful() || response.body() == null) throw new IllegalStateException(ApiErrors.message(response));
            return response.body();
        } finally { if (response.errorBody() != null) response.errorBody().close(); }
    }

    /** Solicitud de cuenta de técnico; queda pendiente de aprobación. El mensaje no revela si el correo existe. */
    public void register(String name, String email, String password, ResultCallback<String> callback) {
        RepositoryExecutor.run(() -> {
            AccountRequests.Register request = new AccountRequests.Register();
            request.name = name; request.email = email; request.password = password;
            return read(api.register(request).execute()).message;
        }, callback);
    }

    public void requestPasswordReset(String email, ResultCallback<String> callback) {
        RepositoryExecutor.run(() -> {
            AccountRequests.ResetRequest request = new AccountRequests.ResetRequest();
            request.email = email;
            return read(api.requestPasswordReset(request).execute()).message;
        }, callback);
    }

    public void confirmPasswordReset(String email, String code, String newPassword, ResultCallback<String> callback) {
        RepositoryExecutor.run(() -> {
            AccountRequests.ResetConfirm request = new AccountRequests.ResetConfirm();
            request.email = email; request.code = code; request.newPassword = newPassword;
            return read(api.confirmPasswordReset(request).execute()).message;
        }, callback);
    }

    public void updateName(String name, ResultCallback<UserDto> callback) {
        RepositoryExecutor.run(() -> {
            AccountRequests.Profile request = new AccountRequests.Profile();
            request.name = name;
            Response<UserDto> response = api.updateProfile(request).execute();
            if (response.code() == 401) invalidateSession();
            UserDto saved = read(response);
            cacheUser(saved); updateCurrentUser(saved);
            return saved;
        }, callback);
    }

    /**
     * El servidor revoca todos los tokens anteriores (otros dispositivos) y devuelve uno nuevo para
     * este dispositivo, que reemplaza la sesión guardada respetando "Recordarme".
     */
    public void changePassword(String currentPassword, String newPassword, ResultCallback<Void> callback) {
        RepositoryExecutor.run(() -> {
            AccountRequests.PasswordChange request = new AccountRequests.PasswordChange();
            request.currentPassword = currentPassword; request.newPassword = newPassword;
            Response<LoginResponse> response = api.changePassword(request, tokens.isPersistent()).execute();
            if (response.code() == 401) invalidateSession();
            LoginResponse body = read(response);
            if (body.token == null || body.user == null) throw new IllegalStateException("Respuesta de autenticación inválida");
            tokens.saveToken(body.token, tokens.isPersistent());
            cacheUser(body.user); updateCurrentUser(body.user);
            return null;
        }, callback);
    }
}
