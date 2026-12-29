package com.smartslot.notification.reminder.channel;

import java.util.UUID;

/**
 * Pluggable push-notification contract. Implement with Firebase Cloud Messaging (FCM)
 * or Web Push (VAPID) once client device tokens / subscriptions are registered.
 */
public interface PushNotificationSender {
    void send(UUID userId, String title, String message);
}
