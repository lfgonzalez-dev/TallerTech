package com.tallertech.app.data.remote.session;

import android.content.Context;
import android.content.SharedPreferences;

/** Preferencias de sesión no secretas: "Recordarme" y desbloqueo biométrico. Excluidas de las copias. */
public final class SessionPreferences {
    private static final String PREFS = "session_settings";
    private final SharedPreferences prefs;

    public SessionPreferences(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // Por defecto activado: conserva el comportamiento anterior (sesión restaurada al abrir).
    public boolean rememberSession() { return prefs.getBoolean("remember", true); }
    public void setRememberSession(boolean remember) { prefs.edit().putBoolean("remember", remember).apply(); }

    // El correo para rellenar el login ahora solo se guarda con "Recordarme", cifrado en CredentialStore.
    // Borra el correo en texto plano que guardaba la versión anterior.
    public void clearLegacyLastEmail() {
        if (prefs.contains("last_email")) prefs.edit().remove("last_email").apply();
    }

    public boolean biometricUnlock() { return prefs.getBoolean("biometric", false); }
    public void setBiometricUnlock(boolean enabled) { prefs.edit().putBoolean("biometric", enabled).apply(); }
}
