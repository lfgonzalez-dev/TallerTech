package com.tallertech.app.data.remote;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.ConnectException;
import java.net.NoRouteToHostException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import retrofit2.Response;

/**
 * Error de una llamada remota clasificado para mostrar un mensaje distinto por causa. Solo guarda el
 * tipo, el código HTTP y el nombre de la excepción: nunca tokens, cuerpos ni contraseñas.
 */
public final class RemoteError extends Exception {
    public enum Kind { OFFLINE, TIMEOUT, CONNECTION_LOST, UNAUTHORIZED, FORBIDDEN, SERVER, INVALID_RESPONSE, REQUEST }

    public final Kind kind;
    public final int httpCode;
    /** Nombre de la clase de la excepción original (diagnóstico seguro para Logcat). */
    public final String cause;

    private RemoteError(Kind kind, int httpCode, String cause, String message) {
        super(message);
        this.kind = kind; this.httpCode = httpCode; this.cause = cause;
    }

    /** Respuesta HTTP no exitosa. 403/400/409 conservan el mensaje del servidor si lo hay. */
    public static RemoteError http(Response<?> response) {
        int code = response.code();
        Kind kind = code == 401 ? Kind.UNAUTHORIZED : code == 403 ? Kind.FORBIDDEN
                : code >= 500 ? Kind.SERVER : Kind.REQUEST;
        return new RemoteError(kind, code, "HTTP", ApiErrors.message(response));
    }

    /** Falla de red o de lectura de la respuesta. */
    public static RemoteError io(IOException error) {
        String cause = error.getClass().getSimpleName();
        if (error instanceof SocketTimeoutException
                || (error instanceof InterruptedIOException && "timeout".equals(error.getMessage())))
            return new RemoteError(Kind.TIMEOUT, 0, cause, "El servidor tardó demasiado en responder");
        if (error instanceof UnknownHostException || error instanceof ConnectException
                || error instanceof NoRouteToHostException)
            return new RemoteError(Kind.OFFLINE, 0, cause, "No se pudo conectar con el servidor");
        // IOException genérica o SocketException: la conexión se cerró antes de recibir la respuesta
        // (p. ej. "unexpected end of stream" al reutilizar una conexión que el proxy ya cerró). No es JSON inválido.
        if (error.getClass() == IOException.class || error instanceof java.net.SocketException)
            return new RemoteError(Kind.CONNECTION_LOST, 0, cause, "Se perdió la conexión con el servidor");
        // La conexión funcionó pero la respuesta no se pudo leer (cuerpo vacío o JSON mal formado, TLS).
        return new RemoteError(Kind.INVALID_RESPONSE, 0, cause, "El servidor envió una respuesta no válida");
    }

    /** La respuesta llegó (HTTP 2xx) pero su contenido no coincide con lo esperado. */
    public static RemoteError invalid(RuntimeException error) {
        return new RemoteError(Kind.INVALID_RESPONSE, 0, error.getClass().getSimpleName(),
                "El servidor envió una respuesta no válida");
    }

    /** Resumen seguro para Logcat. */
    public String diagnostic() {
        return kind + (httpCode > 0 ? " http=" + httpCode : "") + " causa=" + cause;
    }
}
