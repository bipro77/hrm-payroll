package com.hrm.payroll.controller;

import com.hrm.payroll.dto.PushDtos.*;
import com.hrm.payroll.service.PushService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/push")
@RequiredArgsConstructor
public class PushController {

    private final PushService push;

    @GetMapping("/config")
    public PushConfig config() {
        return push.config();
    }

    @PostMapping("/subscribe")
    public ResponseEntity<Void> subscribe(@Valid @RequestBody SubscribeRequest request, Authentication auth) {
        push.subscribe(auth.getName(), request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/unsubscribe")
    public ResponseEntity<Void> unsubscribe(@Valid @RequestBody UnsubscribeRequest request, Authentication auth) {
        push.unsubscribe(auth.getName(), request.endpoint());
        return ResponseEntity.noContent().build();
    }
}
