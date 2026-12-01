package com.tallertech.app;

import android.app.Application;

import com.tallertech.app.ui.common.ThemePreferences;

public class TallerTechApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        // Aplicar el tema guardado antes de que se cree la primera Activity.
        ThemePreferences.apply(this);
    }
}
