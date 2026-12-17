package com.hrm.payroll.controller;

import com.hrm.payroll.dto.NotificationDtos.MarkReadRequest;
import com.hrm.payroll.dto.NotificationDtos.NotificationPage;
import com.hrm.payroll.service.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/** A user's own notifications. There is no way to name another user, so none can be read. */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notifications;

    @GetMapping
    public NotificationPage list(@RequestParam(defaultValue = "0") int page,
                                 @RequestParam(defaultValue = "20") int size,
                                 Authentication authentication) {
        return notifications.list(authentication.getName(), page, size);
    }

    /** One path for "mark these" and "mark all", so a read-only demo account can be allowed it. */
    @PostMapping("/read")
    public ResponseEntity<Void> markRead(@Valid @RequestBody(required = false) MarkReadRequest request,
                                         Authentication authentication) {
        notifications.markRead(authentication.getName(), request == null ? null : request.ids());
        return ResponseEntity.noContent().build();
    }
}
