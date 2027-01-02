package com.smartslot.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

/**
 * Shared SMTP email delivery helper used by both the Kafka notification consumer
 * and the direct (non-Kafka) async fallback listener.
 */
@Service
public class NotificationEmailSender {

    private static final Logger log = LoggerFactory.getLogger(NotificationEmailSender.class);

    private final JavaMailSender mailSender;
    private final String fromEmail;
    private final boolean enabled;

    public NotificationEmailSender(
            JavaMailSender mailSender,
            @Value("${app.password-reset.from-email:no-reply@smartslot.local}") String fromEmail,
            @Value("${app.notifications.email-enabled:true}") boolean enabled) {
        this.mailSender = mailSender;
        this.fromEmail = fromEmail;
        this.enabled = enabled;
    }

    /**
     * Sends an email notification. Throws {@link org.springframework.mail.MailException} on SMTP
     * failure so Kafka consumers can trigger retries and route persistent failures to the DLQ.
     */
    public void send(String recipientEmail, String recipientName, String typeLabel, String title, String message) {
        if (!enabled || recipientEmail == null || recipientEmail.isBlank()) {
            return;
        }
        String name = (recipientName == null || recipientName.isBlank()) ? "there" : recipientName;

        SimpleMailMessage mail = new SimpleMailMessage();
        mail.setFrom(fromEmail);
        mail.setTo(recipientEmail);
        mail.setSubject("SmartSlot — " + title);
        mail.setText("""
                Hi %s,

                %s

                — SmartSlot Team
                """.formatted(name, message));

        mailSender.send(mail);
        log.debug("Sent {} email to {}", typeLabel, recipientEmail);
    }
}
