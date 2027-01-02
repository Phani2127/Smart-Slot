package com.smartslot.notification.kafka;

import com.smartslot.notification.reminder.channel.PushNotificationSender;
import com.smartslot.notification.reminder.channel.SmsNotificationSender;
import com.smartslot.notification.service.NotificationChannelEvent;
import com.smartslot.notification.service.NotificationEmailSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

/**
 * Consumes outbound notifications from {@code smartslot.notifications} and dispatches them
 * through the configured Email, SMS, or Push adapter.
 *
 * <p>Errors propagate to {@code DefaultErrorHandler} (3 retries with 2s backoff),
 * after which persistently failing messages are automatically routed to
 * {@code smartslot.notifications.dlq}.
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class KafkaNotificationConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaNotificationConsumer.class);

    private final NotificationEmailSender emailSender;
    private final SmsNotificationSender smsSender;
    private final PushNotificationSender pushSender;
    private final boolean smsEnabled;
    private final boolean pushEnabled;

    public KafkaNotificationConsumer(
            NotificationEmailSender emailSender,
            SmsNotificationSender smsSender,
            PushNotificationSender pushSender,
            @Value("${app.notifications.sms-enabled:false}") boolean smsEnabled,
            @Value("${app.notifications.push-enabled:false}") boolean pushEnabled) {
        this.emailSender = emailSender;
        this.smsSender = smsSender;
        this.pushSender = pushSender;
        this.smsEnabled = smsEnabled;
        this.pushEnabled = pushEnabled;
    }

    @KafkaListener(
            topics = "${app.kafka.topics.notifications:smartslot.notifications}",
            groupId = "${spring.kafka.consumer.group-id:smartslot-notifications-group}",
            containerFactory = "notificationKafkaListenerContainerFactory"
    )
    public void consume(NotificationKafkaMessage payload) {
        if (payload == null || payload.channel() == null) {
            log.warn("Skipping empty Kafka notification message");
            return;
        }
        NotificationChannelEvent.Channel channel = payload.channel();
        switch (channel) {
            case EMAIL -> emailSender.send(
                    payload.recipientEmail(),
                    payload.recipientName(),
                    payload.type() != null ? payload.type().name() : "NOTIFICATION",
                    payload.title(),
                    payload.message()
            );
            case SMS -> {
                if (smsEnabled && payload.recipientPhone() != null && !payload.recipientPhone().isBlank()) {
                    smsSender.send(payload.recipientPhone(), payload.message());
                }
            }
            case PUSH -> {
                if (pushEnabled && payload.recipientUserId() != null) {
                    pushSender.send(payload.recipientUserId(), payload.title(), payload.message());
                }
            }
        }
        log.debug("Processed Kafka notification {} on channel {}", payload.eventId(), channel);
    }

    @KafkaListener(
            topics = "${app.kafka.topics.notifications-dlq:smartslot.notifications.dlq}",
            groupId = "${spring.kafka.consumer.group-id:smartslot-notifications-group}-dlq",
            containerFactory = "dlqKafkaListenerContainerFactory"
    )
    public void consumeDeadLetter(
            NotificationKafkaMessage payload,
            @Header(value = KafkaHeaders.DLT_EXCEPTION_MESSAGE, required = false) String reason) {
        log.error("Notification moved to DLQ [eventId={}, channel={}, userId={}, email={}, reason={}]",
                payload != null ? payload.eventId() : null,
                payload != null ? payload.channel() : null,
                payload != null ? payload.recipientUserId() : null,
                payload != null ? payload.recipientEmail() : null,
                reason != null ? reason : "unknown");
    }
}
