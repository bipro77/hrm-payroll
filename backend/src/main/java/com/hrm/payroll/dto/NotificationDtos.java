package com.hrm.payroll.dto;

import com.hrm.payroll.enums.NotificationType;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationResponse(Long id, NotificationType type, String title, String body,
                                       String link, boolean read, Instant createdAt) {
    }

    /** One page of notifications plus how many are unread in total, for the bell badge. */
    public record NotificationPage(List<NotificationResponse> content, long unread, boolean hasMore) {
    }

    /** Which notifications to mark read. Leave {@code ids} out to mark all of them. */
    public record MarkReadRequest(@Size(max = 100, message = "Too many notifications at once") List<Long> ids) {
    }
}
