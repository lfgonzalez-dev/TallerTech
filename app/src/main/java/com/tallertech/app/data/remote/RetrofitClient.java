package com.tallertech.app.data.remote;
import android.content.Context;
import com.tallertech.app.BuildConfig;
import com.tallertech.app.data.remote.api.TallerTechApi;
import com.tallertech.app.data.remote.interceptor.AuthInterceptor;
import com.tallertech.app.data.remote.session.TokenManager;
import java.util.concurrent.TimeUnit;
import okhttp3.ConnectionPool;
import okhttp3.OkHttpClient;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

public final class RetrofitClient {
    /** Menor que el keepalive_timeout de nginx (75 s por defecto) del servidor de la API. */
    static final long IDLE_CONNECTION_SECONDS = 30;
    private static volatile TallerTechApi api;
    private static volatile OkHttpClient httpClient;
    private RetrofitClient() {}
    /** Cliente compartido (TLS, timeouts y AuthInterceptor); el flujo de eventos lo reutiliza. */
    public static OkHttpClient httpClient(Context context) {
        getApi(context);
        return httpClient;
    }
    public static TallerTechApi getApi(Context context) {
        if (api == null) synchronized (RetrofitClient.class) {
            if (api == null) {
                OkHttpClient client = new OkHttpClient.Builder()
                        .connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS)
                        .writeTimeout(15, TimeUnit.SECONDS).callTimeout(25, TimeUnit.SECONDS)
                        .retryOnConnectionFailure(false).followRedirects(false).followSslRedirects(false)
                        // nginx cierra conexiones keep-alive inactivas a los 75 s y OkHttp las guardaba 5 min:
                        // reutilizar una ya cerrada fallaba con "unexpected end of stream". Sin reintentos
                        // automáticos (evitan duplicar POST/PUT), se descartan antes de ese límite.
                        .connectionPool(new ConnectionPool(5, IDLE_CONNECTION_SECONDS, TimeUnit.SECONDS))
                        .addInterceptor(new AuthInterceptor(new TokenManager(context))).build();
                httpClient = client;
                api = new Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client)
                        .addConverterFactory(GsonConverterFactory.create()).build().create(TallerTechApi.class);
            }
        }
        return api;
    }
}
