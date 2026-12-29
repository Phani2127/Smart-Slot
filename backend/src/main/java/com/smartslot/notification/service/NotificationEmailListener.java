package com.smartslot.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Sends booking and shop-approval emails asynchronously ONLY AFTER the database
 * transaction commits — rolled-back double-bookings never trigger phantom emails.
 */
@Component
public class NotificationEmailListener {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailListener.class);

    private final JavaMailSender mailSender;
    private final String fromEmail;
    private final boolean enabled;

    public NotificationEmailListener(
            JavaMailSender mailSender,
            @Value("${app.password-reset.from-email:no-reply@smartslot.local}") String fromEmail,
            @Value("${app.notifications.email-enabled:true}") boolean enabled) {
        this.mailSender = mailSender;
        this.fromEmail = fromEmail;
        this.enabled = enabled;
    }

    @Async("notificationExecutor")
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotification(NotificationEmailEvent event) {
        if (!enabled || event.recipientEmail() == null || event.recipientEmail().isBlank()) {
            return;
        }
        String name = (event.recipientName() == null || event.recipientName().isBlank())
                ? "there"
                : event.recipientName();

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(fromEmail);
        mail.setTo(event.recipientEmail());
        mail.setSubject("SmartSlot — " + event.title());
        mail.setText("""
                Hi %s,

                %s

                — SmartSlot Team
                """.formatted(name, event.message()));

        try {
            mailSender.send(mail);
            log.debug("Sent async {} email to {}", event.type(), event.recipientEmail());
        } catch (MailException ex) {
            log.warn("Could not send async {} email to {}: {}", event.type(), event.recipientEmail(), ex.getMessage());
        }
    }
}
