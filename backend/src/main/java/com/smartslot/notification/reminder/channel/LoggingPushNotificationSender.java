package com.smartslot.notification.reminder.channel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.UUID;

/**
 * Safe dev/default push adapter that logs outbound push reminders until FCM /
 * Web Push device subscriptions are configured.
 */
@Component
public class LoggingPushNotificationSender implements PushNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPushNotificationSender.class);

    @Override
    public void send(UUID userId, String title, String message) {
        log.info("[PUSH-DEV] To user {}: {} — {}", userId, title, message);
    }
}
