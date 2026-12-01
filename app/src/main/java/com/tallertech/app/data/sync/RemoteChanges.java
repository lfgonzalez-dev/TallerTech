package com.tallertech.app.data.sync;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import com.tallertech.app.BuildConfig;
import com.tallertech.app.data.remote.RetrofitClient;
import java.io.IOException;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okio.BufferedSource;

/**
 * Avisos de cambios remotos por SSE (GET /api/events) mientras la app está visible.
 * El aviso no trae datos: solo pide una sincronización, que sigue siendo la fuente de verdad.
 * Si el servidor o el proxy no admiten SSE, la app sigue funcionando con la sincronización normal.
 */
public final class RemoteChanges {
    private static final String TAG = "TallerTechEvents";
    private static final long DEBOUNCE_MS = 2_000;
    private static final long MAX_BACKOFF_MS = 60_000;
    // Backend sin el endpoint (404): no insistir cada minuto.
    private static final long UNSUPPORTED_RETRY_MS = 10 * 60_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Context app;
    private static Call call;
    private static boolean running;
    private static int failures;
    private static final Runnable SYNC = () -> { if (app != null) SyncManager.request(app); };
    private static final Runnable RECONNECT = RemoteChanges::connect;

    private RemoteChanges() {}

    public static synchronized void start(Context context) {
        app = context.getApplicationContext();
        if (running) return;
        running = true; failures = 0;
        connect();
    }

    public static synchronized void stop() {
        running = false;
        MAIN.removeCallbacks(RECONNECT);
        if (call != null) { call.cancel(); call = null; }
    }

    private static synchronized void connect() {
        if (!running || call != null || app == null) return;
        // Sin límite de lectura total; el servidor envía un ping cada 25 s, así que 70 s sin datos = conexión muerta.
        OkHttpClient client = RetrofitClient.httpClient(app).newBuilder()
                .readTimeout(70, TimeUnit.SECONDS).callTimeout(0, TimeUnit.MILLISECONDS).build();
        Request request = new Request.Builder().url(BuildConfig.API_BASE_URL + "api/events")
                .header("Accept", "text/event-stream").build();
        Call current = client.newCall(request);
        call = current;
        current.enqueue(new Callback() {
            @Override public void onFailure(Call c, IOException e) { finished(c, false, MAX_BACKOFF_MS); }
            @Override public void onResponse(Call c, Response response) {
                try (response) {
                    if (response.code() == 401 || response.code() == 403) {
                        // Sesión inválida: el AuthInterceptor ya limpió el token; la sincronización lo gestiona.
                        synchronized (RemoteChanges.class) { running = false; call = null; }
                        return;
                    }
                    if (!response.isSuccessful() || response.body() == null) {
                        finished(c, false, response.code() == 404 ? UNSUPPORTED_RETRY_MS : MAX_BACKOFF_MS);
                        return;
                    }
                    read(response.body().source());
                    finished(c, true, MAX_BACKOFF_MS);
                } catch (IOException ex) {
                    finished(c, false, MAX_BACKOFF_MS);
                }
            }
        });
    }

    // Formato SSE: líneas "event:" y "data:", evento terminado por línea vacía; ":" = comentario (ping).
    private static void read(BufferedSource source) throws IOException {
        String event = null;
        String line;
        while ((line = source.readUtf8Line()) != null) {
            if (line.startsWith("event:")) event = line.substring(6).trim();
            else if (line.isEmpty() && event != null) {
                synchronized (RemoteChanges.class) { failures = 0; }
                // "ready" al (re)conectar y "change" en cada cambio: ambos piden sincronizar.
                if (event.equals("change") || event.equals("ready")) requestSync();
                event = null;
            }
        }
    }

    // Varios avisos seguidos se agrupan en una sola sincronización.
    private static void requestSync() {
        MAIN.removeCallbacks(SYNC);
        MAIN.postDelayed(SYNC, DEBOUNCE_MS);
    }

    private static synchronized void finished(Call finishedCall, boolean clean, long maxDelay) {
        if (call == finishedCall) call = null;
        if (!running) return;
        failures = clean ? 0 : failures + 1;
        long delay = Math.min(maxDelay, Math.max(clean ? 1_000 : 2_000, (1L << Math.min(failures, 6)) * 1_000));
        if (maxDelay == UNSUPPORTED_RETRY_MS) delay = UNSUPPORTED_RETRY_MS;
        Log.d(TAG, "Reconexión en " + delay + " ms");
        MAIN.postDelayed(RECONNECT, delay);
    }
}
