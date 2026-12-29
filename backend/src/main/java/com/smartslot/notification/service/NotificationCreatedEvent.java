package com.smartslot.notification.service;

import com.smartslot.notification.dto.NotificationResponse;

import java.util.UUID;

/**
 * Published inside {@link NotificationService#notifyUser} and pushed to open browser
 * SSE connections only after the surrounding database transaction commits.
 */
public record NotificationCreatedEvent(
        UUID userId,
        NotificationResponse notification
) {
}
