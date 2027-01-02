package com.smartslot.notification.service;

import com.smartslot.notification.reminder.channel.PushNotificationSender;
import com.smartslot.notification.reminder.channel.SmsNotificationSender;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.mail.MailException;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Direct in-process async listener used ONLY when Kafka is disabled
 * ({@code app.kafka.enabled=false}, the default for lightweight dev and unit tests).
 * When Kafka is enabled, {@code KafkaNotificationProducer} and
 * {@code KafkaNotificationConsumer} handle Email, SMS, and Push delivery with retries &amp; DLQ.
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "false", matchIfMissing = true)
public class NotificationEmailListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailListener.class);

    private final NotificationEmailSender emailSender;
    private final SmsNotificationSender smsSender;
    private final PushNotificationSender pushSender;
    private final boolean smsEnabled;
    private final boolean pushEnabled;

    @Autowired
    public NotificationEmailListener(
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

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChannelEvent(NotificationChannelEvent event) {
        if (event == null || event.channel() == null) {
            return;
        }
        switch (event.channel()) {
            case EMAIL -> {
                try {
                    emailSender.send(
                            event.recipientEmail(),
                            event.recipientName(),
                            event.type() != null ? event.type().name() : "NOTIFICATION",
                            event.title(),
                            event.message()
                    );
                } catch (MailException ex) {
                    log.warn("Could not send async {} email to {}: {}",
                            event.type(), event.recipientEmail(), ex.getMessage());
                }
            }
            case SMS -> {
                if (smsEnabled && event.recipientPhone() != null && !event.recipientPhone().isBlank()) {
                    smsSender.send(event.recipientPhone(), event.message());
                }
            }
            case PUSH -> {
                if (pushEnabled && event.recipientUserId() != null) {
                    pushSender.send(event.recipientUserId(), event.title(), event.message());
                }
            }
        }
    }
}
