package com.tallertech.app.data.remote;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.google.gson.stream.MalformedJsonException;
import java.io.EOFException;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.SocketException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import javax.net.ssl.SSLHandshakeException;
import okhttp3.MediaType;
import okhttp3.ResponseBody;
import org.junit.Test;
import retrofit2.Response;

public class RemoteErrorTest {
    private static Response<Object> http(int code) {
        return Response.error(code, ResponseBody.create("{\"status\":" + code + "}", MediaType.get("application/json")));
    }

    @Test public void networkFailuresAreOffline() {
        assertEquals(RemoteError.Kind.OFFLINE, RemoteError.io(new UnknownHostException("host")).kind);
        assertEquals(RemoteError.Kind.OFFLINE, RemoteError.io(new ConnectException("refused")).kind);
    }

    @Test public void readAndCallTimeoutsAreTimeouts() {
        assertEquals(RemoteError.Kind.TIMEOUT, RemoteError.io(new SocketTimeoutException("read")).kind);
        // callTimeout de OkHttp: InterruptedIOException("timeout"), no SocketTimeoutException.
        assertEquals(RemoteError.Kind.TIMEOUT, RemoteError.io(new InterruptedIOException("timeout")).kind);
    }

    @Test public void unreadableResponsesAreNotReportedAsMissingConnection() {
        assertEquals(RemoteError.Kind.INVALID_RESPONSE, RemoteError.io(new EOFException()).kind);
        assertEquals(RemoteError.Kind.INVALID_RESPONSE, RemoteError.io(new SSLHandshakeException("tls")).kind);
        assertEquals(RemoteError.Kind.INVALID_RESPONSE, RemoteError.invalid(new IllegalStateException("json")).kind);
    }

    // Causa comprobada en Logcat: reutilizar una conexión keep-alive que nginx ya cerró lanza
    // IOException("unexpected end of stream"); no debe informarse como respuesta ilegible.
    @Test public void droppedConnectionsAreConnectionLostNotInvalidResponse() {
        assertEquals(RemoteError.Kind.CONNECTION_LOST,
                RemoteError.io(new IOException("unexpected end of stream on https://host/...")).kind);
        assertEquals(RemoteError.Kind.CONNECTION_LOST, RemoteError.io(new SocketException("Connection reset")).kind);
        // Cuerpo vacío o JSON mal formado (subclases de IOException que lanza Gson) siguen siendo respuesta no válida.
        assertEquals(RemoteError.Kind.INVALID_RESPONSE, RemoteError.io(new MalformedJsonException("json")).kind);
    }

    @Test public void idleConnectionsAreDiscardedBeforeNginxClosesThem() {
        assertTrue(RetrofitClient.IDLE_CONNECTION_SECONDS < 75);
    }

    @Test public void httpCodesMapToTheirKind() {
        assertEquals(RemoteError.Kind.UNAUTHORIZED, RemoteError.http(http(401)).kind);
        assertEquals(RemoteError.Kind.FORBIDDEN, RemoteError.http(http(403)).kind);
        assertEquals(RemoteError.Kind.SERVER, RemoteError.http(http(500)).kind);
        assertEquals(RemoteError.Kind.SERVER, RemoteError.http(http(503)).kind);
        assertEquals(401, RemoteError.http(http(401)).httpCode);
    }

    @Test public void diagnosticNeverContainsTheErrorMessageText() {
        String diagnostic = RemoteError.io(new UnknownHostException("Bearer secret-token")).diagnostic();
        assertFalse(diagnostic.contains("secret-token"));
        assertEquals("OFFLINE causa=UnknownHostException", diagnostic);
    }
}
