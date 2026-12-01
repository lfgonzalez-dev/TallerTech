package com.tallertech.app.data.remote.session;

import android.content.Context;
import android.content.SharedPreferences;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * Credenciales de "Recordarme" (correo y contraseña) para rellenar el formulario de login.
 * Separadas del token: otro archivo y otra clave AES-256-GCM dentro de Android Keystore, así que
 * cerrar sesión o un token caducado no las afectan, y borrarlas no cierra la sesión.
 * En disco solo hay texto cifrado; el archivo está excluido de las copias de seguridad y nunca se
 * registra en logs ni en Room.
 */
public final class CredentialStore {
    public static final class Credentials {
        public final String email, password;
        Credentials(String email, String password) { this.email = email; this.password = password; }
    }

    private static final String ALIAS = "tallertech_credentials_aes";
    private static final String PREFS = "saved_credentials";
    private final SharedPreferences prefs;

    public CredentialStore(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Guarda ambos valores cifrados (cada uno con su propio IV). Si falla, no deja nada guardado. */
    public synchronized void save(String email, String password) {
        if (email == null || email.isEmpty() || password == null || password.isEmpty()) return;
        try {
            SecretKey key = key();
            String[] mail = encrypt(key, email), pass = encrypt(key, password);
            boolean saved = prefs.edit()
                    .putString("email", mail[0]).putString("email_iv", mail[1])
                    .putString("password", pass[0]).putString("password_iv", pass[1])
                    .commit();
            if (!saved) clear();
        } catch (Exception ex) {
            clear();
        }
    }

    /** Credenciales guardadas, o null si no hay o no se pueden descifrar (en ese caso se borran). */
    public synchronized Credentials load() {
        if (!prefs.contains("password")) return null;
        try {
            SecretKey key = key();
            return new Credentials(decrypt(key, "email"), decrypt(key, "password"));
        } catch (Exception ex) {
            clear();
            return null;
        }
    }

    /** Olvida las credenciales para futuros inicios de sesión. No toca el token ni la sesión. */
    public synchronized void clear() { prefs.edit().clear().commit(); }

    private SecretKey key() throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (store.containsAlias(ALIAS)) return (SecretKey) store.getKey(ALIAS, null);
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build());
        return generator.generateKey();
    }

    private static String[] encrypt(SecretKey key, String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, key);
        return new String[]{
                Base64.encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)), Base64.NO_WRAP),
                Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP)};
    }

    private String decrypt(SecretKey key, String name) throws Exception {
        String encrypted = prefs.getString(name, null), iv = prefs.getString(name + "_iv", null);
        if (encrypted == null || iv == null) throw new IllegalStateException();
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)));
        return new String(cipher.doFinal(Base64.decode(encrypted, Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
}
