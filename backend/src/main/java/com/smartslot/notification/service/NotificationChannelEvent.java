package com.smartslot.notification.service;

import com.smartslot.notification.entity.NotificationType;

import java.util.UUID;

/**
 * Internal application event published for outbound notification delivery across
 * Email, SMS, or Push. Routed to Apache Kafka when {@code app.kafka.enabled=true},
 * or handled directly via async Spring event listeners otherwise.
 */
public record NotificationChannelEvent(
        UUID recipientUserId,
        String recipientEmail,
        String recipientName,
        String recipientPhone,
        Channel channel,
        NotificationType type,
        String title,
        String message
) {
    public enum Channel {
        EMAIL,
        SMS,
        PUSH
    }
}
