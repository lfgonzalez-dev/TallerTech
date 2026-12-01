package com.tallertech.app;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.util.Patterns;
import android.widget.Toast;
import androidx.activity.EdgeToEdge;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.*;
import com.tallertech.app.data.repository.AuthRepository;
import com.tallertech.app.data.repository.ResultCallback;
import com.tallertech.app.data.repository.UnsyncedRecordsRepository;
import com.tallertech.app.data.sync.UnsyncedRecords;
import com.tallertech.app.data.remote.session.CredentialStore;
import com.tallertech.app.data.remote.session.SessionPreferences;
import com.tallertech.app.data.remote.session.TokenManager;
import com.tallertech.app.ui.common.BiometricGate;
import com.tallertech.app.ui.common.FormDialog;

public class LoginActivity extends AppCompatActivity {
    private TextInputLayout tilEmail, tilPassword;
    private TextInputEditText etEmail, etPassword;
    private MaterialButton btnLogin;
    private LoginViewModel model;
    private boolean busy;
    private SessionPreferences sessionPrefs;
    private com.google.android.material.chip.Chip chipRemember;
    private CredentialStore credentials;
    // Registrado como campo para que exista antes de que la Activity pase a STARTED.
    private final ActivityResultLauncher<String> exportLauncher = registerForActivityResult(
            new ActivityResultContracts.CreateDocument("application/json"), this::onExportDestination);
    @Override protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.Theme_TallerTech);
        super.onCreate(savedInstanceState); EdgeToEdge.enable(this); setContentView(R.layout.activity_login);
        tilEmail = findViewById(R.id.tilEmail); tilPassword = findViewById(R.id.tilPassword);
        etEmail = findViewById(R.id.etMail); etPassword = findViewById(R.id.etPassword);
        etPassword.setSaveEnabled(false);
        btnLogin = findViewById(R.id.btnLogin);
        model = new androidx.lifecycle.ViewModelProvider(this).get(LoginViewModel.class);
        btnLogin.setOnClickListener(v -> validarFormulario());
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom); return insets;
        });
        model.state.observe(this, state -> {
            if (!state.loading || state.authenticated) {
                findViewById(R.id.brandSplash).setVisibility(android.view.View.GONE);
            }
            loading(state.loading);
            if (state.authenticated) {
                if (AuthRepository.isOfflineSession()) Toast.makeText(this, "Sin conexión: trabajando con datos locales", Toast.LENGTH_LONG).show();
                result().success();
            } else if (state.unknownOwnerAccount != null) {
                showOwnerUnknown(state.unknownOwnerAccount, state.blockedPending, state.blockedErrors);
                model.blockedShown();
            } else if (state.blocked()) {
                showUnsyncedBlocked(state.blockedPending, state.blockedErrors);
                model.blockedShown();
            } else if (state.error != null) Toast.makeText(this, state.error, Toast.LENGTH_LONG).show();
        });
        sessionPrefs = new SessionPreferences(this);
        chipRemember = findViewById(R.id.chipRemember);
        credentials = new CredentialStore(this);
        sessionPrefs.clearLegacyLastEmail();
        chipRemember.setChecked(sessionPrefs.rememberSession());
        // "Recordarme" marcado: rellena correo y contraseña guardados (cifrados con Keystore).
        // Desmarcado: los campos empiezan vacíos.
        if (savedInstanceState == null && chipRemember.isChecked()) {
            CredentialStore.Credentials saved = credentials.load();
            if (saved != null) { etEmail.setText(saved.email); etPassword.setText(saved.password); }
        }
        // Desmarcar borra al instante las credenciales guardadas; lo que se está escribiendo se conserva.
        chipRemember.setOnCheckedChangeListener((chip, checked) -> {
            sessionPrefs.setRememberSession(checked);
            if (!checked) credentials.clear();
        });
        findViewById(R.id.tvForgotPassword).setOnClickListener(v -> showPasswordRecovery());
        findViewById(R.id.tvCreateAccount).setOnClickListener(v -> showRegister());
        // Desbloqueo biométrico opcional antes de usar una sesión recordada.
        boolean requireUnlock = sessionPrefs.biometricUnlock() && new TokenManager(this).hasStoredToken()
                && BiometricGate.available(this);
        model.initialize(getApplicationContext(), requireUnlock);
        if (model.locked) BiometricGate.prompt(this, "Desbloquear TallerTech", model::unlock, model::skipUnlock);
    }
    private void showRegister() {
        FormDialog form = new FormDialog(this)
                .field("Nombre completo", FormDialog.TEXT, null)
                .field(getString(R.string.login_email), FormDialog.EMAIL, null)
                .field("Contraseña (mínimo 12 caracteres)", FormDialog.PASSWORD, null)
                .field("Confirmar contraseña", FormDialog.PASSWORD, null);
        form.show("Solicitar cuenta de técnico",
                "Un administrador debe aprobar la cuenta antes de que puedas iniciar sesión.", "Enviar", f -> {
            String name = f.value(0).trim(), email = f.value(1).trim(), password = f.value(2);
            String problem = FormDialog.passwordProblem(password);
            if (name.isEmpty()) { f.error(0, "Ingresa tu nombre"); return; }
            if (!FormDialog.validEmail(email)) { f.error(1, "Ingresa un correo electrónico válido"); return; }
            if (problem != null) { f.error(2, problem); return; }
            if (!password.equals(f.value(3))) { f.error(3, "Las contraseñas no coinciden"); return; }
            f.busy(true);
            new AuthRepository(this).register(name, email, password, messageCallback(f));
        });
    }
    private void showPasswordRecovery() {
        new MaterialAlertDialogBuilder(this).setTitle(R.string.login_forgot_password)
                .setItems(new String[]{"Solicitar restablecimiento", "Ya tengo un código"}, (d, which) -> {
                    if (which == 0) requestReset(); else confirmReset();
                }).show();
    }
    // Sin correo saliente: la solicitud aparece al administrador en Usuarios, que genera un código.
    private void requestReset() {
        FormDialog form = new FormDialog(this).field(getString(R.string.login_email), FormDialog.EMAIL, textOf(etEmail));
        form.show("Solicitar restablecimiento", "Un administrador verá tu solicitud y te entregará un código de un solo uso.",
                "Solicitar", f -> {
            String email = f.value(0).trim();
            if (!FormDialog.validEmail(email)) { f.error(0, "Ingresa un correo electrónico válido"); return; }
            f.busy(true);
            new AuthRepository(this).requestPasswordReset(email, messageCallback(f));
        });
    }
    private void confirmReset() {
        FormDialog form = new FormDialog(this)
                .field(getString(R.string.login_email), FormDialog.EMAIL, textOf(etEmail))
                .field("Código de recuperación", FormDialog.CODE, null)
                .field("Nueva contraseña", FormDialog.PASSWORD, null)
                .field("Confirmar contraseña", FormDialog.PASSWORD, null);
        form.show("Restablecer contraseña", null, "Restablecer", f -> {
            String email = f.value(0).trim(), code = f.value(1).trim(), password = f.value(2);
            String problem = FormDialog.passwordProblem(password);
            if (!FormDialog.validEmail(email)) { f.error(0, "Ingresa un correo electrónico válido"); return; }
            if (code.isEmpty()) { f.error(1, "Ingresa el código"); return; }
            if (problem != null) { f.error(2, problem); return; }
            if (!password.equals(f.value(3))) { f.error(3, "Las contraseñas no coinciden"); return; }
            f.busy(true);
            new AuthRepository(this).confirmPasswordReset(email, code, password, messageCallback(f));
        });
    }
    private ResultCallback<String> messageCallback(FormDialog form) {
        return new ResultCallback<String>() {
            @Override public void onResult(String message) {
                if (isFinishing() || isDestroyed()) return;
                form.dismiss();
                new MaterialAlertDialogBuilder(LoginActivity.this).setMessage(message).setPositiveButton("Entendido", null).show();
            }
            @Override public void onError(Exception error) {
                if (isFinishing() || isDestroyed()) return;
                form.busy(false);
                String message = error instanceof java.io.IOException
                        ? com.tallertech.app.data.remote.ApiErrors.message(error) : error.getMessage();
                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
            }
        };
    }
    private static String textOf(TextInputEditText field) {
        return field.getText() == null ? "" : field.getText().toString().trim();
    }
    // Registros sin propietario guardado: la cuenta ya fue validada, pero no entra hasta que se elija.
    private void showOwnerUnknown(AuthRepository.PendingAccount account, int pending, int errors) {
        String who = account.user.name == null || account.user.name.trim().isEmpty()
                ? account.user.email : account.user.name + " (" + account.user.email + ")";
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.login_unowned_title)
                .setMessage(getString(R.string.login_unowned_message, pending, errors, who))
                .setCancelable(false)
                .setPositiveButton(R.string.login_unowned_claim, (d, w) -> model.claimRecords(account))
                .setNeutralButton(R.string.login_unowned_export, (d, w) -> {
                    model.heldAccount = account;
                    exportLauncher.launch("tallertech-sin-sincronizar-" + System.currentTimeMillis() + ".json");
                })
                .setNegativeButton(R.string.login_discard_cancel, (d, w) -> model.heldAccount = null)
                .show();
    }
    // La cuenta nueva no entra: no hay token, sesión ni sincronización para ella.
    private void showUnsyncedBlocked(int pending, int errors) {
        model.heldAccount = null;
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.login_blocked_title)
                .setMessage(getString(R.string.login_blocked_message, pending, errors))
                .setNegativeButton(R.string.login_blocked_ok, null)
                .setPositiveButton(R.string.login_blocked_export, (d, w) ->
                        exportLauncher.launch("tallertech-sin-sincronizar-" + System.currentTimeMillis() + ".json"))
                .show();
    }
    private void onExportDestination(Uri destination) {
        if (destination == null) return; // El usuario canceló el selector.
        new UnsyncedRecordsRepository(this).export(destination, new ResultCallback<UnsyncedRecords.Snapshot>() {
            @Override public void onResult(UnsyncedRecords.Snapshot exported) {
                if (isFinishing() || isDestroyed()) return;
                if (exported.size() == 0) { Toast.makeText(LoginActivity.this, R.string.login_export_empty, Toast.LENGTH_LONG).show(); return; }
                confirmDiscard(exported);
            }
            @Override public void onError(Exception error) {
                if (isFinishing() || isDestroyed()) return;
                Toast.makeText(LoginActivity.this, R.string.login_export_failed, Toast.LENGTH_LONG).show();
            }
        });
    }
    // Segunda confirmación: solo se llega aquí si la exportación terminó correctamente.
    private void confirmDiscard(UnsyncedRecords.Snapshot exported) {
        int count = exported.size();
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.login_discard_title)
                .setMessage(getString(R.string.login_discard_message, count))
                .setNegativeButton(R.string.login_discard_cancel, null)
                .setPositiveButton(getString(R.string.login_discard_confirm, count), (d, w) ->
                        new UnsyncedRecordsRepository(this).discard(exported, new ResultCallback<Integer>() {
                            @Override public void onResult(Integer deleted) {
                                if (isFinishing() || isDestroyed()) return;
                                AuthRepository.PendingAccount account = model.heldAccount;
                                if (account != null) {
                                    // Sin registros sin propietario: entra con la cuenta ya validada (se vuelve a comprobar).
                                    Toast.makeText(LoginActivity.this, getString(R.string.login_discard_done_continue, deleted), Toast.LENGTH_LONG).show();
                                    model.continueWithoutRecords(account);
                                } else {
                                    Toast.makeText(LoginActivity.this, getString(R.string.login_discard_done, deleted), Toast.LENGTH_LONG).show();
                                }
                            }
                            @Override public void onError(Exception error) {
                                if (isFinishing() || isDestroyed()) return;
                                boolean unowned = model.heldAccount != null;
                                int message = error instanceof UnsyncedRecords.UnsafeDiscardException
                                        ? (unowned ? R.string.login_unowned_discard_unsafe : R.string.login_discard_unsafe)
                                        : error instanceof UnsyncedRecords.ChangedException ? R.string.login_discard_changed
                                        : R.string.login_discard_failed;
                                Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        }))
                .show();
    }
    private void validarFormulario() {
        if (busy) return;
        String email = etEmail.getText() == null ? "" : etEmail.getText().toString().trim();
        String password = etPassword.getText() == null ? "" : etPassword.getText().toString();
        tilEmail.setError(null); tilPassword.setError(null);
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) { tilEmail.setError("Ingresa un correo electrónico válido"); return; }
        if (password.isEmpty()) { tilPassword.setError("Ingresa tu contraseña"); return; }
        sessionPrefs.setRememberSession(chipRemember.isChecked());
        model.login(email, password, chipRemember.isChecked());
    }
    private AuthRepository.Result result() {
        return new AuthRepository.Result() {
            @Override public void success() {
                if (isFinishing() || isDestroyed()) return;
                // Solo tras un inicio de sesión correcto con contraseña (no al restaurar una sesión).
                String[] attempt = model.takeAttempt();
                if (attempt != null) {
                    if (chipRemember.isChecked()) credentials.save(attempt[0], attempt[1]);
                    else credentials.clear();
                }
                etPassword.setText("");
                startActivity(new Intent(LoginActivity.this, MainActivity.class)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK)); finish();
            }
            @Override public void error(String message) {
                if (isFinishing() || isDestroyed()) return;
                loading(false);
                if (message != null) Toast.makeText(LoginActivity.this, message, Toast.LENGTH_LONG).show();
            }
        };
    }
    private void loading(boolean loading) {
        busy = loading; btnLogin.setEnabled(!loading); etEmail.setEnabled(!loading); etPassword.setEnabled(!loading);
        btnLogin.setText(loading ? "Conectando…" : getString(R.string.login_button));
    }
}
