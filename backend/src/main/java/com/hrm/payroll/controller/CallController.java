package com.hrm.payroll.controller;

import com.hrm.payroll.dto.CallDtos.*;
import com.hrm.payroll.dto.PagedResponse;
import com.hrm.payroll.service.CallService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/calls")
@RequiredArgsConstructor
public class CallController {

    private final CallService calls;

    @PostMapping
    public JoinResponse start(@Valid @RequestBody StartCallRequest request, Authentication auth) {
        return calls.start(auth.getName(), request);
    }

    @PostMapping("/{id}/join")
    public JoinResponse join(@PathVariable Long id, Authentication auth) {
        return calls.join(auth.getName(), id);
    }

    @PostMapping("/{id}/decline")
    public ResponseEntity<Void> decline(@PathVariable Long id, Authentication auth) {
        calls.decline(auth.getName(), id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/leave")
    public ResponseEntity<Void> leave(@PathVariable Long id, Authentication auth) {
        calls.leave(auth.getName(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/live")
    public List<CallResponse> live(Authentication auth) {
        return calls.live(auth.getName());
    }

    @GetMapping
    public PagedResponse<CallResponse> history(@RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size,
                                               Authentication auth) {
        return calls.history(auth.getName(), page, size);
    }
}
