package com.tallertech.app.ui.common;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.appcompat.app.AppCompatDelegate;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.tallertech.app.R;

/** Guarda y aplica el tema elegido: claro, oscuro o automático (según el sistema). */
public final class ThemePreferences {
    public static final String LIGHT = "LIGHT", DARK = "DARK", SYSTEM = "SYSTEM";
    private static final String PREFS = "app_settings", KEY_THEME = "theme_mode";
    // Mismo orden que las opciones del diálogo.
    private static final String[] MODES = {LIGHT, DARK, SYSTEM};

    private ThemePreferences() {}

    public static String get(Context context) {
        String mode = prefs(context).getString(KEY_THEME, SYSTEM);
        return LIGHT.equals(mode) || DARK.equals(mode) ? mode : SYSTEM;
    }

    /** Se llama al iniciar la app y al cambiar la preferencia. */
    public static void apply(Context context) {
        String mode = get(context);
        AppCompatDelegate.setDefaultNightMode(
                LIGHT.equals(mode) ? AppCompatDelegate.MODE_NIGHT_NO
                        : DARK.equals(mode) ? AppCompatDelegate.MODE_NIGHT_YES
                        : AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
    }

    public static String label(Context context) {
        return context.getString(labelRes(get(context)));
    }

    /** Muestra el selector; al aceptar, guarda y aplica (la Activity se recrea si cambia el modo). */
    public static void showPicker(Context context) {
        String[] labels = new String[MODES.length];
        int selected = 0;
        String current = get(context);
        for (int i = 0; i < MODES.length; i++) {
            labels[i] = context.getString(labelRes(MODES[i]));
            if (MODES[i].equals(current)) selected = i;
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.profile_theme_title)
                .setSingleChoiceItems(labels, selected, (dialog, which) -> {
                    dialog.dismiss();
                    if (MODES[which].equals(current)) return;
                    prefs(context).edit().putString(KEY_THEME, MODES[which]).apply();
                    apply(context);
                })
                .show();
    }

    private static int labelRes(String mode) {
        if (LIGHT.equals(mode)) return R.string.theme_light;
        if (DARK.equals(mode)) return R.string.theme_dark;
        return R.string.theme_system;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }
}
