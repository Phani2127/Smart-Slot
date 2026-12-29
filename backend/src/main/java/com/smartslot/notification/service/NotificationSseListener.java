package com.smartslot.notification.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Pushes newly saved notifications to connected SSE clients only after commit,
 * preventing ghost notifications if a booking or action rolls back.
 */
@Component
public class NotificationSseListener {

    private final NotificationSseService sseService;

    public NotificationSseListener(NotificationSseService sseService) {
        this.sseService = sseService;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onNotificationCreated(NotificationCreatedEvent event) {
        sseService.pushToUser(event.userId(), event.notification());
    }
}
