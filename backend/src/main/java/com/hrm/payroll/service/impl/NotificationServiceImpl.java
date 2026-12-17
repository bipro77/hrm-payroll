package com.hrm.payroll.service.impl;

import com.hrm.payroll.dto.NotificationDtos.NotificationPage;
import com.hrm.payroll.dto.NotificationDtos.NotificationResponse;
import com.hrm.payroll.entity.Notification;
import com.hrm.payroll.entity.User;
import com.hrm.payroll.enums.NotificationType;
import com.hrm.payroll.exception.ResourceNotFoundException;
import com.hrm.payroll.realtime.RealtimeHub;
import com.hrm.payroll.repository.NotificationRepository;
import com.hrm.payroll.repository.UserRepository;
import com.hrm.payroll.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final int MAX_PAGE_SIZE = 50;
    /** Read notifications are kept this long, then removed by the nightly clean-up. */
    private static final Duration READ_RETENTION = Duration.ofDays(90);

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final RealtimeHub hub;

    @Override
    public void notify(Collection<Long> userIds, NotificationType type, String title, String body, String link) {
        // One notification per person, even if the same user is listed twice.
        List<Long> recipients = List.copyOf(new LinkedHashSet<>(userIds));
        if (recipients.isEmpty()) {
            return;
        }
        Instant now = Instant.now();
        notifications.saveAll(recipients.stream()
                .map(userId -> Notification.builder()
                        .userId(userId).type(type).title(title).body(body).link(link).createdAt(now).build())
                .toList());
        // The event only says "something new": the browser fetches the list, which is the one
        // place that decides what a user may see.
        hub.publish(recipients, "notification", Map.of("type", type.name()));
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationPage list(String username, int page, int size) {
        Long userId = userId(username);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Page<Notification> result = notifications.findByUserIdOrderByCreatedAtDescIdDesc(
                userId, PageRequest.of(Math.max(page, 0), safeSize));
        return new NotificationPage(
                result.getContent().stream().map(NotificationServiceImpl::toResponse).toList(),
                notifications.countByUserIdAndReadAtIsNull(userId),
                result.hasNext());
    }

    @Override
    public void markRead(String username, List<Long> ids) {
        Long userId = userId(username);
        Instant now = Instant.now();
        if (ids == null || ids.isEmpty()) {
            notifications.markAllRead(userId, now);
        } else {
            notifications.markRead(userId, ids, now);
        }
    }

    @Scheduled(cron = "0 30 3 * * *")
    public void removeOldRead() {
        int removed = notifications.deleteReadBefore(Instant.now().minus(READ_RETENTION));
        if (removed > 0) {
            log.info("Removed {} old read notifications", removed);
        }
    }

    private Long userId(String username) {
        return users.findByUsername(username).map(User::getId)
                .orElseThrow(() -> new ResourceNotFoundException("User", "username", username));
    }

    private static NotificationResponse toResponse(Notification n) {
        return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getBody(), n.getLink(),
                n.getReadAt() != null, n.getCreatedAt());
    }
}
