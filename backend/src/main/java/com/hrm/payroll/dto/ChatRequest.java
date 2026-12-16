package com.hrm.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** A question typed into the chat search. */
public record ChatRequest(
        @NotBlank(message = "Type a question")
        @Size(max = 300, message = "Question cannot exceed 300 characters")
        String question) {
}
