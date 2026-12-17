package com.hrm.payroll.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public final class PushDtos {

    private PushDtos() {
    }

    public record SubscribeRequest(@NotBlank @Size(max = 1000) String endpoint,
                                   @NotBlank @Size(max = 128) String p256dh,
                                   @NotBlank @Size(max = 64) String auth) {
    }

    public record UnsubscribeRequest(@NotBlank @Size(max = 1000) String endpoint) {
    }

    /** Null public key: push notifications are not configured on this server. */
    public record PushConfig(String publicKey) {
    }
}
