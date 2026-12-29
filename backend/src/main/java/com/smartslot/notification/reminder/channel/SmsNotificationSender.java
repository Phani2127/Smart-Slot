package com.smartslot.notification.reminder.channel;

/**
 * Pluggable SMS provider contract. Implement with Twilio, AWS SNS, or MSG91
 * and replace {@link LoggingSmsNotificationSender} when SMS credentials are configured.
 */
public interface SmsNotificationSender {
    void send(String phoneNumber, String message);
}
