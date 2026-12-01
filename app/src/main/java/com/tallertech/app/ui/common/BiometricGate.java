package com.tallertech.app.ui.common;

import android.app.Activity;
import android.app.KeyguardManager;
import android.content.Context;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.Build;
import android.os.CancellationSignal;

/**
 * Desbloqueo local antes de restaurar una sesión recordada. Usa la API de la plataforma
 * (minSdk 29, sin dependencias nuevas) y no guarda contraseñas: solo condiciona el uso del token.
 */
public final class BiometricGate {
    private BiometricGate() {}

    public static boolean available(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            BiometricManager manager = context.getSystemService(BiometricManager.class);
            return manager != null && manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS;
        }
        KeyguardManager keyguard = context.getSystemService(KeyguardManager.class);
        return keyguard != null && keyguard.isDeviceSecure();
    }

    @SuppressWarnings("deprecation") // setDeviceCredentialAllowed es la única opción en API 29.
    public static void prompt(Activity activity, String title, Runnable onSuccess, Runnable onCancel) {
        BiometricPrompt.Builder builder = new BiometricPrompt.Builder(activity)
                .setTitle(title).setSubtitle("Usa tu huella, rostro o el bloqueo del dispositivo");
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG
                    | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
        } else {
            builder.setDeviceCredentialAllowed(true);
        }
        builder.build().authenticate(new CancellationSignal(), activity.getMainExecutor(),
                new BiometricPrompt.AuthenticationCallback() {
                    @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) { onSuccess.run(); }
                    @Override public void onAuthenticationError(int code, CharSequence message) { onCancel.run(); }
                });
    }
}
