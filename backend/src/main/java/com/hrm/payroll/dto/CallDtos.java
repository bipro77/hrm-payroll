package com.hrm.payroll.dto;

import com.hrm.payroll.enums.CallStatus;
import com.hrm.payroll.enums.ParticipantStatus;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.util.List;

public final class CallDtos {

    private CallDtos() {
    }

    public record StartCallRequest(@NotNull Long conversationId, boolean video) {
    }

    public record Participant(Long userId, String name, ParticipantStatus status) {
    }

    public record CallResponse(Long id, Long conversationId, String title, boolean group, boolean video,
                               CallStatus status, Long startedBy, int keyVersion, Instant createdAt,
                               Instant answeredAt, Instant endedAt, List<Participant> participants) {
    }

    /** What the browser needs to enter the media room. The encryption key is not part of it. */
    public record JoinResponse(CallResponse call, String url, String token) {
    }
}
