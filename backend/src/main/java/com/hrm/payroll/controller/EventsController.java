package com.hrm.payroll.controller;

import com.hrm.payroll.realtime.RealtimeHub;
import com.hrm.payroll.service.ChatDirectory;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
@RequiredArgsConstructor
public class EventsController {

    private final RealtimeHub hub;
    private final ChatDirectory directory;

    @GetMapping(path = "/api/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> events(Authentication auth) {
        return ResponseEntity.ok()
                // Tells nginx to pass events on at once instead of collecting them.
                .header("X-Accel-Buffering", "no")
                .header("Cache-Control", "no-cache")
                .body(hub.open(directory.require(auth.getName()).getId()));
    }
}
