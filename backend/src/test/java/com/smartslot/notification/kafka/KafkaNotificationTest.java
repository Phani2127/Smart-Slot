package com.smartslot.notification.kafka;

import com.smartslot.notification.entity.NotificationType;
import com.smartslot.notification.reminder.channel.PushNotificationSender;
import com.smartslot.notification.reminder.channel.SmsNotificationSender;
import com.smartslot.notification.service.NotificationChannelEvent;
import com.smartslot.notification.service.NotificationEmailSender;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.mail.MailSendException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KafkaNotificationTest {

    private static final Instant NOW = Instant.parse("2027-01-02T12:00:00Z");

    @Mock
    private KafkaTemplate<String, NotificationKafkaMessage> kafkaTemplate;
    @Mock
    private NotificationEmailSender emailSender;
    @Mock
    private SmsNotificationSender smsSender;
    @Mock
    private PushNotificationSender pushSender;

    @Test
    void producerPublishesEventKeyedByRecipientUserId() {
        UUID userId = UUID.randomUUID();
        when(kafkaTemplate.send(eq("smartslot.notifications"), eq(userId.toString()), any(NotificationKafkaMessage.class)))
                .thenReturn(CompletableFuture.completedFuture(null));

        KafkaNotificationProducer producer = new KafkaNotificationProducer(
                kafkaTemplate,
                "smartslot.notifications",
                Clock.fixed(NOW, ZoneOffset.UTC)
        );

        NotificationChannelEvent event = new NotificationChannelEvent(
                userId,
                "cust@smartslot.local",
                "Ananya",
                "+919876543210",
                NotificationChannelEvent.Channel.EMAIL,
                NotificationType.BOOKING_CONFIRMED,
                "Booking Confirmed",
                "Your slot is confirmed."
        );
        producer.onChannelEvent(event);

        ArgumentCaptor<NotificationKafkaMessage> captor = ArgumentCaptor.forClass(NotificationKafkaMessage.class);
        verify(kafkaTemplate).send(eq("smartslot.notifications"), eq(userId.toString()), captor.capture());
        assertEquals(NotificationChannelEvent.Channel.EMAIL, captor.getValue().channel());
        assertEquals("cust@smartslot.local", captor.getValue().recipientEmail());
        assertEquals(NOW, captor.getValue().createdAt());
    }

    @Test
    void consumerRoutesEmailSmsAndPushAccordingToChannelAndFlags() {
        UUID userId = UUID.randomUUID();
        KafkaNotificationConsumer consumer = new KafkaNotificationConsumer(emailSender, smsSender, pushSender, true, true);

        consumer.consume(new NotificationKafkaMessage(
                UUID.randomUUID(), userId, "a@ss.local", "A", "+911234567890",
                NotificationChannelEvent.Channel.EMAIL, NotificationType.BOOKING_CONFIRMED, "Title", "Body", NOW));
        consumer.consume(new NotificationKafkaMessage(
                UUID.randomUUID(), userId, "a@ss.local", "A", "+911234567890",
                NotificationChannelEvent.Channel.SMS, NotificationType.BOOKING_REMINDER, "Reminder", "SMS Body", NOW));
        consumer.consume(new NotificationKafkaMessage(
                UUID.randomUUID(), userId, "a@ss.local", "A", "+911234567890",
                NotificationChannelEvent.Channel.PUSH, NotificationType.BOOKING_REMINDER, "Push Title", "Push Body", NOW));

        verify(emailSender).send("a@ss.local", "A", "BOOKING_CONFIRMED", "Title", "Body");
        verify(smsSender).send("+911234567890", "SMS Body");
        verify(pushSender).send(userId, "Push Title", "Push Body");
    }

    @Test
    void consumerSkipsSmsAndPushWhenDisabled() {
        UUID userId = UUID.randomUUID();
        KafkaNotificationConsumer consumer = new KafkaNotificationConsumer(emailSender, smsSender, pushSender, false, false);

        consumer.consume(new NotificationKafkaMessage(
                UUID.randomUUID(), userId, "a@ss.local", "A", "+911234567890",
                NotificationChannelEvent.Channel.SMS, NotificationType.BOOKING_REMINDER, "Reminder", "SMS Body", NOW));
        consumer.consume(new NotificationKafkaMessage(
                UUID.randomUUID(), userId, "a@ss.local", "A", "+911234567890",
                NotificationChannelEvent.Channel.PUSH, NotificationType.BOOKING_REMINDER, "Push Title", "Push Body", NOW));

        verify(smsSender, never()).send(any(), any());
        verify(pushSender, never()).send(any(), any(), any());
    }

    @Test
    void consumerPropagatesMailFailureSoKafkaRetriesAndSendsToDlq() {
        KafkaNotificationConsumer consumer = new KafkaNotificationConsumer(emailSender, smsSender, pushSender, false, false);
        doThrow(new MailSendException("SMTP down"))
                .when(emailSender).send(any(), any(), any(), any(), any());

        NotificationKafkaMessage msg = new NotificationKafkaMessage(
                UUID.randomUUID(), UUID.randomUUID(), "a@ss.local", "A", null,
                NotificationChannelEvent.Channel.EMAIL, NotificationType.BOOKING_CONFIRMED, "Title", "Body", NOW);

        assertThrows(MailSendException.class, () -> consumer.consume(msg));
    }
}
