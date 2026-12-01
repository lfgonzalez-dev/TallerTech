package com.tallertech.backend.controller;

import com.tallertech.backend.service.ChangeEvents;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequestMapping("/api/events")
public class EventController {
    private final ChangeEvents events;
    public EventController(ChangeEvents events) { this.events = events; }

    /** Requiere sesión activa (JwtAuthenticationFilter). */
    @GetMapping(produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletResponse response) {
        // Pide a proxies tipo nginx que no acumulen el flujo.
        response.setHeader("X-Accel-Buffering", "no");
        response.setHeader("Cache-Control", "no-cache");
        return events.subscribe();
    }
}
