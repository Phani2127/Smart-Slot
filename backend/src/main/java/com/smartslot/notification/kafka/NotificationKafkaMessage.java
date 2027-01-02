package com.smartslot.notification.kafka;

import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.service.NotificationChannelEvent;

import java.time.Instant;
import java.util.UUID;

/**
 * JSON payload published to the {@code smartslot.notifications} Kafka topic.
 * Partitioned by {@code recipientUserId} so a single user's notifications stay ordered.
 */
public record NotificationKafkaMessage(
        UUID eventId,
        UUID recipientUserId,
        String recipientEmail,
        String recipientName,
        String recipientPhone,
        NotificationChannelEvent.Channel channel,
        NotificationType type,
        String title,
        String message,
        Instant createdAt
) {
    public static NotificationKafkaMessage from(NotificationChannelEvent event, Instant now) {
        return new NotificationKafkaMessage(
                UUID.randomUUID(),
                event.recipientUserId(),
                event.recipientEmail(),
                event.recipientName(),
                event.recipientPhone(),
                event.channel(),
                event.type(),
                event.title(),
                event.message(),
                now
        );
    }
}
