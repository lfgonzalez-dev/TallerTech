package com.tallertech.app.data.remote.session;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * ID del último usuario validado por el servidor. Los registros PENDING/ERROR locales se
 * consideran suyos. Se guarda aparte de TokenManager para que cerrar sesión o un 401 no lo borren.
 */
public final class SessionOwner {
    private static final String PREFS = "session_owner", KEY_USER_ID = "lastUserId";
    private final SharedPreferences prefs;

    public SessionOwner(Context context) {
        prefs = context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public String get() { return prefs.getString(KEY_USER_ID, null); }

    public void set(String userId) {
        if (userId != null && !userId.equals(get())) prefs.edit().putString(KEY_USER_ID, userId).commit();
    }
}
