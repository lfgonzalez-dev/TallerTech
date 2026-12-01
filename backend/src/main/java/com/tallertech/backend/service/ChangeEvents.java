package com.tallertech.backend.service;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import com.tallertech.backend.repository.DocumentStore;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * Avisos de cambios remotos por SSE. Solo indica qué recurso cambió (sin datos):
 * los clientes descargan los registros con la sincronización normal, que sigue siendo la fuente de verdad.
 */
@Component
public class ChangeEvents {
    private static final long TIMEOUT_MS = 30 * 60 * 1000L;
    private static final int MAX_SUBSCRIBERS = 200;
    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final DocumentStore store;

    public ChangeEvents(DocumentStore store) { this.store = store; }

    public SseEmitter subscribe() {
        if (emitters.size() >= MAX_SUBSCRIBERS) throw new IllegalStateException("Demasiadas conexiones de eventos");
        SseEmitter emitter = new SseEmitter(TIMEOUT_MS);
        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> { emitters.remove(emitter); emitter.complete(); });
        emitter.onError(e -> emitters.remove(emitter));
        send(emitter, "ready", "{}");
        return emitter;
    }

    /** Publica el aviso cuando la transacción actual confirma; si no hay transacción, de inmediato. */
    public void changed(String resource) {
        store.afterCommit(() -> broadcast(resource));
    }

    private void broadcast(String resource) {
        String json = "{\"resource\":\"" + resource + "\",\"at\":" + System.currentTimeMillis() + "}";
        for (SseEmitter emitter : emitters) send(emitter, "change", json);
    }

    // Mantiene viva la conexión a través de proxies con timeout de inactividad.
    @Scheduled(fixedRate = 25_000)
    public void heartbeat() {
        for (SseEmitter emitter : emitters) {
            try { emitter.send(SseEmitter.event().comment("ping")); }
            catch (IOException | IllegalStateException ex) { emitters.remove(emitter); }
        }
    }

    private void send(SseEmitter emitter, String name, String json) {
        try { emitter.send(SseEmitter.event().name(name).data(json, MediaType.APPLICATION_JSON)); }
        catch (IOException | IllegalStateException ex) { emitters.remove(emitter); }
    }
}
