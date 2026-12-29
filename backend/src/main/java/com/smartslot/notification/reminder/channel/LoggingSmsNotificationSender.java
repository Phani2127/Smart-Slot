package com.smartslot.notification.reminder.channel;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Safe dev/default SMS adapter that logs outbound SMS reminders until a real
 * gateway (Twilio, AWS SNS, etc.) is configured.
 */
@Component
public class LoggingSmsNotificationSender implements SmsNotificationSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingSmsNotificationSender.class);

    @Override
    public void send(String phoneNumber, String message) {
        log.info("[SMS-DEV] To {}: {}", phoneNumber, message);
    }
}
