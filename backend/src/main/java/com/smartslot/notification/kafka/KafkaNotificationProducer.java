package com.smartslot.notification.kafka;

import com.smartslot.notification.service.NotificationChannelEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.Clock;

/**
 * Publishes outbound notification events (Email, SMS, Push) to Apache Kafka
 * ONLY AFTER the enclosing PostgreSQL transaction commits — rolled-back bookings
 * never trigger phantom Kafka messages.
 */
@Component
@ConditionalOnProperty(name = "app.kafka.enabled", havingValue = "true")
public class KafkaNotificationProducer {

    private static final Logger log = LoggerFactory.getLogger(KafkaNotificationProducer.class);

    private final KafkaTemplate<String, NotificationKafkaMessage> kafkaTemplate;
    private final String topic;
    private final Clock clock;

    public KafkaNotificationProducer(
            KafkaTemplate<String, NotificationKafkaMessage> kafkaTemplate,
            @Value("${app.kafka.topics.notifications:smartslot.notifications}") String topic,
            Clock clock) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
        this.clock = clock;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onChannelEvent(NotificationChannelEvent event) {
        NotificationKafkaMessage payload = NotificationKafkaMessage.from(event, clock.instant());
        String key = event.recipientUserId() != null
                ? event.recipientUserId().toString()
                : (event.recipientEmail() != null ? event.recipientEmail() : payload.eventId().toString());

        kafkaTemplate.send(topic, key, payload).whenComplete((result, ex) -> {
            if (ex != null) {
                log.error("Failed to publish notification event {} ({}) to Kafka topic {}: {}",
                        payload.eventId(), event.channel(), topic, ex.getMessage());
            } else {
                log.debug("Published notification event {} ({}) to {}[partition={}, offset={}]",
                        payload.eventId(),
                        event.channel(),
                        result.getRecordMetadata().topic(),
                        result.getRecordMetadata().partition(),
                        result.getRecordMetadata().offset());
            }
        });
    }
}
