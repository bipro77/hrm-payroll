package com.hrm.payroll.service;

import com.hrm.payroll.dto.NotificationDtos.NotificationPage;
import com.hrm.payroll.enums.NotificationType;

import java.util.Collection;
import java.util.List;

public interface NotificationService {

    /**
     * Stores a notification for each user and pushes it to the ones who have the site open.
     * Runs inside the caller's transaction, so nothing is announced if the change itself fails.
     */
    void notify(Collection<Long> userIds, NotificationType type, String title, String body, String link);

    NotificationPage list(String username, int page, int size);

    /** Marks the given notifications read; a null or empty list marks all of the user's own. */
    void markRead(String username, List<Long> ids);
}
