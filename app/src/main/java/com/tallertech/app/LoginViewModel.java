package com.tallertech.app;

import android.content.Context;
import androidx.lifecycle.*;
import com.tallertech.app.data.repository.AuthRepository;

/** Keeps a single authentication request across Activity recreation. */
public final class LoginViewModel extends ViewModel {
    public static final class State {
        final boolean loading, authenticated;
        final String error;
        // > 0 cuando otra cuenta fue rechazada por registros sin resolver de la anterior.
        final int blockedPending, blockedErrors;
        // Distinto de null cuando los registros no tienen propietario y hay que preguntar.
        final AuthRepository.PendingAccount unknownOwnerAccount;
        State(boolean loading, boolean authenticated, String error) { this(loading, authenticated, error, 0, 0, null); }
        State(boolean loading, boolean authenticated, String error, int blockedPending, int blockedErrors,
              AuthRepository.PendingAccount unknownOwnerAccount) {
            this.loading = loading; this.authenticated = authenticated; this.error = error;
            this.blockedPending = blockedPending; this.blockedErrors = blockedErrors;
            this.unknownOwnerAccount = unknownOwnerAccount;
        }
        boolean blocked() { return blockedPending + blockedErrors > 0; }
    }
    // Cuenta en espera durante exportar/descartar; sobrevive a la recreación de la Activity.
    AuthRepository.PendingAccount heldAccount;
    final MutableLiveData<State> state = new MutableLiveData<>(new State(true, false, null));
    private AuthRepository auth;
    // Sesión recordada a la espera del desbloqueo biométrico (sobrevive a la rotación).
    boolean locked;
    /** requireUnlock: hay sesión recordada y el usuario activó el desbloqueo biométrico. */
    void initialize(Context context, boolean requireUnlock) {
        if (auth != null) return;
        auth = new AuthRepository(context.getApplicationContext());
        if (requireUnlock) { locked = true; state.setValue(new State(false, false, null)); }
        else auth.validateSession(result());
    }
    void unlock() {
        if (!locked) return;
        locked = false;
        state.setValue(new State(true, false, null)); auth.validateSession(result());
    }
    /** Desbloqueo cancelado: se pide la contraseña; la sesión guardada no se usa ni se borra. */
    void skipUnlock() { locked = false; }
    // Credenciales del intento en curso, solo en memoria: se guardan (si "Recordarme" está marcado)
    // únicamente cuando el inicio de sesión termina bien, y se descartan si falla.
    private String attemptEmail, attemptPassword;
    void login(String email, String password, boolean remember) {
        if (state.getValue() != null && state.getValue().loading) return;
        attemptEmail = email; attemptPassword = password;
        state.setValue(new State(true, false, null)); auth.login(email, password, remember, result());
    }
    /** Devuelve y olvida las credenciales del último intento; null si la entrada fue una sesión restaurada. */
    String[] takeAttempt() {
        String[] attempt = attemptEmail == null || attemptPassword == null ? null : new String[]{attemptEmail, attemptPassword};
        attemptEmail = null; attemptPassword = null;
        return attempt;
    }
    @Override protected void onCleared() { attemptEmail = null; attemptPassword = null; }
    private AuthRepository.Result result() {
        return new AuthRepository.Result() {
            @Override public void success() { state.setValue(new State(false, true, null)); }
            @Override public void error(String message) {
                attemptEmail = null; attemptPassword = null;
                state.setValue(new State(false, false, message));
            }
            @Override public void blockedByUnsynced(int pending, int errors) {
                attemptEmail = null; attemptPassword = null;
                state.setValue(new State(false, false, null, pending, errors, null));
            }
            @Override public void ownerUnknown(AuthRepository.PendingAccount account, int pending, int errors) {
                state.setValue(new State(false, false, null, pending, errors, account));
            }
        };
    }
    /** "Estos registros pertenecen a esta cuenta". */
    void claimRecords(AuthRepository.PendingAccount account) {
        heldAccount = null;
        state.setValue(new State(true, false, null)); auth.confirmPendingAccount(account, true, result());
    }
    /** Tras descartar: entra solo si ya no quedan registros sin resolver. */
    void continueWithoutRecords(AuthRepository.PendingAccount account) {
        heldAccount = null;
        state.setValue(new State(true, false, null)); auth.confirmPendingAccount(account, false, result());
    }
    /** Evita volver a mostrar el aviso de bloqueo al recrear la Activity. */
    void blockedShown() {
        State current = state.getValue();
        if (current != null && current.blocked()) state.setValue(new State(false, false, null));
    }
}
