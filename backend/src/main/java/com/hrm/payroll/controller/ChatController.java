package com.hrm.payroll.controller;

import com.hrm.payroll.dto.ChatAvailability;
import com.hrm.payroll.dto.ChatRequest;
import com.hrm.payroll.dto.ChatResponse;
import com.hrm.payroll.service.ChatService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Chat search. Open to every signed-in user; which questions a role may ask is decided in the
 * service. It only reads.
 */
@RestController
@RequestMapping("/api/chat")
@RequiredArgsConstructor
public class ChatController {

    private final ChatService chatService;

    @GetMapping
    public ChatAvailability availability(Authentication authentication) {
        return chatService.availability(authentication.getName());
    }

    /** A POST so the question stays out of URLs and access logs. */
    @PostMapping
    public ChatResponse ask(@Valid @RequestBody ChatRequest request, Authentication authentication) {
        return chatService.ask(authentication.getName(), request.question());
    }
}
